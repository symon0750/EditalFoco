package com.example.data

import android.database.sqlite.SQLiteConstraintException
import android.util.JsonReader
import android.util.JsonToken
import android.util.JsonWriter
import androidx.room.TransactionScope
import androidx.room.Transactor
import androidx.room.useReaderConnection
import androidx.room.withTransaction
import androidx.sqlite.SQLITE_DATA_BLOB
import androidx.sqlite.SQLITE_DATA_FLOAT
import androidx.sqlite.SQLITE_DATA_INTEGER
import androidx.sqlite.SQLITE_DATA_NULL
import androidx.sqlite.SQLITE_DATA_TEXT
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteStatement
import com.example.domain.PomodoroConfig
import com.example.domain.ReviewSequenceCalculator
import com.example.domain.ThemeMode
import com.example.domain.UserSettings
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.io.OutputStreamWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

data class BackupSummary(
    val schemaVersion: Int,
    val exportedAtMillis: Long,
    val subjectsCount: Int,
    val topicsCount: Int,
    val sessionsCount: Int,
    val reviewsCount: Int,
)

/**
 * Streaming local JSON backup and restore manager (RF021 / P7) using Android's native
 * JsonWriter/JsonReader over buffered streams and compiled SQLiteStatements.
 * Exports schema v5 (independent of Room version) and restores v1–v5 backups with constant
 * bounded heap regardless of total record count or root key order.
 */
class LocalBackupManager(
    private val database: AppDatabase,
    private val settingsDataStore: SettingsDataStore,
    private val tempDir: File,
) {
    /**
     * Synchronous test hook invoked inside the active read transaction immediately after the
     * first table query establishes the SQLite snapshot (kept synchronous so Android's
     * ThreadLocal SQLiteSession remains bound to the same OS thread).
     */
    internal var onAfterFirstTableExportedForTest: (() -> Unit)? = null
    /** Synchronous test hook invoked after the first keyset batch of a table is read. */
    internal var onAfterBatchExportedForTest: ((table: String, batchIndex: Int) -> Unit)? = null
    /** Synchronous test hook invoked after the snapshot transaction has closed, before copying to caller OutputStream. */
    internal var onBeforeCopyToOutputForTest: ((tempFile: File) -> Unit)? = null
    private val insertOrder = listOf(
        "subjects",
        "topics",
        "activity_types",
        "study_cycles",
        "cycle_items",
        "weekly_schedules",
        "schedule_blocks",
        "review_tasks",
        "study_sessions",
        "block_rules",
    )
    private val allowedTables = insertOrder.toSet()

    private data class SettingsPayload(
        val focusMinutes: Int? = null,
        val shortBreakMinutes: Int? = null,
        val longBreakMinutes: Int? = null,
        val cyclesBeforeLongBreak: Int? = null,
        val dailyGoalPomodoros: Int? = null,
        val interruptedMinSeconds: Int? = null,
        val soundEnabled: Boolean? = null,
        val vibrationEnabled: Boolean? = null,
        val autoStartBreak: Boolean? = null,
        val keepScreenOn: Boolean? = null,
        val keepBlockerOnBreak: Boolean? = null,
        val themeMode: String? = null,
        val autoEnableBlockerOnFocus: Boolean? = null,
        val redirectModeEnabled: Boolean? = null,
        val legacyDefaultReviewIntervalsCsv: String? = null,
    )

    private data class BackupMetadata(
        val schemaVersion: Int,
        val exportedAtMillis: Long,
        val settings: SettingsPayload?,
        val hasTables: Boolean,
    )

    suspend fun exportToStream(output: OutputStream) = withContext(Dispatchers.IO) {
        // Capture DataStore settings once before opening the Room snapshot (not jointly atomic with Room).
        val settings = settingsDataStore.getSettingsSync()
        val tempFile = File.createTempFile("editalfoco_backup_", ".json", tempDir)
        try {
            exportSnapshotToFile(tempFile, settings)
            // Snapshot and reader connection are fully released before writing to a potentially slow SAF destination.
            onBeforeCopyToOutputForTest?.invoke(tempFile)
            copyFileToStream(tempFile, output)
        } finally {
            tempFile.delete()
        }
    }

    private suspend fun exportSnapshotToFile(tempFile: File, settings: UserSettings) {
        val ctx = currentCoroutineContext()
        database.useReaderConnection { transactor ->
            transactor.withTransaction(Transactor.SQLiteTransactionType.DEFERRED) {
                OutputStreamWriter(
                    BufferedOutputStream(FileOutputStream(tempFile), STREAM_BUFFER_BYTES),
                    Charsets.UTF_8,
                ).use { osWriter ->
                    val writer = JsonWriter(osWriter)
                    writer.beginObject()
                    writer.name("app").value("EditalFoco")
                    writer.name("schemaVersion").value(CURRENT_SCHEMA_VERSION.toLong())
                    writer.name("exportedAtMillis").value(System.currentTimeMillis())
                    writer.name("settings")
                    writeSettings(writer, settings)
                    writer.name("tables")
                    writer.beginObject()
                    for ((index, table) in insertOrder.withIndex()) {
                        ctx.ensureActive()
                        writer.name(table)
                        exportTable(this, table, writer)
                        if (index == 0) {
                            onAfterFirstTableExportedForTest?.invoke()
                        }
                    }
                    writer.endObject()
                    writer.endObject()
                    writer.flush()
                }
            }
        }
    }

    private suspend fun copyFileToStream(source: File, output: OutputStream) {
        val bufferedOut = BufferedOutputStream(output, STREAM_BUFFER_BYTES)
        val buffer = ByteArray(STREAM_BUFFER_BYTES)
        FileInputStream(source).use { input ->
            while (true) {
                currentCoroutineContext().ensureActive()
                val read = input.read(buffer)
                if (read < 0) break
                bufferedOut.write(buffer, 0, read)
            }
        }
        // Flush without closing caller-owned stream.
        bufferedOut.flush()
    }

    suspend fun importFromStream(openInput: () -> InputStream): BackupSummary = withContext(Dispatchers.IO) {
        // Pass 1: validate JSON syntax, extract schemaVersion/exportedAtMillis/settings regardless of root key order.
        val meta = readMetadataPass(openInput)
        if (meta.schemaVersion !in 1..CURRENT_SCHEMA_VERSION) {
            throw IllegalArgumentException("Versão de backup não suportada (${meta.schemaVersion}).")
        }
        if (!meta.hasTables) {
            throw IllegalArgumentException("Estrutura de backup inválida: seção 'tables' ausente.")
        }
        val legacyCsv = meta.settings?.legacyDefaultReviewIntervalsCsv?.takeIf { it.isNotBlank() }
        val migratedFallbackCsv = ReviewSequenceCalculator.resolveMigratedIntervalsCsv(legacyCsv)

        var subjectsCount = 0
        var topicsCount = 0
        var sessionsCount = 0
        var reviewsCount = 0

        // Pass 2: stream tables row-by-row inside a single atomic Room transaction.
        database.withTransaction {
            val db = database.openHelper.writableDatabase
            // Defer FK verification until commit so tables may appear in any JSON order while preserving strict FK integrity.
            db.execSQL("PRAGMA defer_foreign_keys = ON")
            for (table in insertOrder.asReversed()) {
                db.delete(table, null, null)
            }
            AppDatabase.createPartialIndices(db)

            val counts = importTablesPass(openInput, db, meta.schemaVersion, migratedFallbackCsv)
            // Verify FKs explicitly before COMMIT so Room executes a clean ROLLBACK on violation.
            db.query("PRAGMA foreign_key_check").use { cursor ->
                if (cursor.moveToFirst()) {
                    val table = cursor.getString(0)
                    throw SQLiteConstraintException("Violação de chave estrangeira na tabela '$table'.")
                }
            }
            subjectsCount = counts.subjects
            topicsCount = counts.topics
            sessionsCount = counts.sessions
            reviewsCount = counts.reviews
        }

        meta.settings?.let { restoreSettings(it) }
        settingsDataStore.setV5TopicIntervalsMigrated(true)

        BackupSummary(
            schemaVersion = meta.schemaVersion,
            exportedAtMillis = meta.exportedAtMillis,
            subjectsCount = subjectsCount,
            topicsCount = topicsCount,
            sessionsCount = sessionsCount,
            reviewsCount = reviewsCount,
        )
    }

    private fun newReader(stream: InputStream): JsonReader =
        JsonReader(InputStreamReader(BufferedInputStream(stream, STREAM_BUFFER_BYTES), Charsets.UTF_8))

    private fun readMetadataPass(openInput: () -> InputStream): BackupMetadata {
        val raw = runCatching {
            openInput().use { stream ->
                newReader(stream).use { reader ->
                    var schemaVersion = -1
                    var exportedAtMillis = System.currentTimeMillis()
                    var settings: SettingsPayload? = null
                    var hasTables = false

                    reader.beginObject()
                    while (reader.hasNext()) {
                        when (reader.nextName()) {
                            "schemaVersion" -> schemaVersion = readIntOrDefault(reader, -1)
                            "exportedAtMillis" -> exportedAtMillis = readLongOrDefault(reader, exportedAtMillis)
                            "settings" -> settings = readSettings(reader)
                            "tables" -> {
                                if (reader.peek() != JsonToken.BEGIN_OBJECT) {
                                    throw IllegalArgumentException("Estrutura de backup inválida: seção 'tables' inválida.")
                                }
                                hasTables = true
                                reader.skipValue()
                            }
                            else -> reader.skipValue()
                        }
                    }
                    reader.endObject()
                    if (reader.peek() != JsonToken.END_DOCUMENT) {
                        throw IllegalArgumentException("O arquivo selecionado contém conteúdo JSON inválido após o objeto raiz.")
                    }
                    BackupMetadata(
                        schemaVersion = schemaVersion,
                        exportedAtMillis = exportedAtMillis,
                        settings = settings,
                        hasTables = hasTables,
                    )
                }
            }
        }
        return raw.getOrElse { err ->
            if (err is IllegalArgumentException) throw err
            throw IllegalArgumentException("O arquivo selecionado não é um JSON válido.", err)
        }
    }

    private data class TableCounts(
        var subjects: Int = 0,
        var topics: Int = 0,
        var sessions: Int = 0,
        var reviews: Int = 0,
    )

    private fun importTablesPass(
        openInput: () -> InputStream,
        db: SupportSQLiteDatabase,
        schemaVersion: Int,
        migratedFallbackCsv: String,
    ): TableCounts {
        val counts = TableCounts()
        openInput().use { stream ->
            newReader(stream).use { reader ->
                reader.beginObject()
                while (reader.hasNext()) {
                    when (reader.nextName()) {
                        "tables" -> {
                            reader.beginObject()
                            while (reader.hasNext()) {
                                val table = reader.nextName()
                                if (table !in allowedTables) {
                                    reader.skipValue()
                                    continue
                                }
                                if (reader.peek() != JsonToken.BEGIN_ARRAY) {
                                    throw IllegalArgumentException("Tabela '$table' inválida no backup.")
                                }
                                val existingCols = readTableColumns(db, table)
                                val inserted = importTableRows(reader, db, table, existingCols, schemaVersion, migratedFallbackCsv)
                                when (table) {
                                    "subjects" -> counts.subjects += inserted
                                    "topics" -> counts.topics += inserted
                                    "study_sessions" -> counts.sessions += inserted
                                    "review_tasks" -> counts.reviews += inserted
                                }
                            }
                            reader.endObject()
                        }
                        else -> reader.skipValue()
                    }
                }
                reader.endObject()
                if (reader.peek() != JsonToken.END_DOCUMENT) {
                    throw IllegalArgumentException("Conteúdo inválido após o fim do backup JSON.")
                }
            }
        }
        return counts
    }

    private fun importTableRows(
        reader: JsonReader,
        db: SupportSQLiteDatabase,
        table: String,
        allowedColumns: Set<String>,
        schemaVersion: Int,
        migratedFallbackCsv: String,
    ): Int {
        val stmtCache = HashMap<List<String>, SupportSQLiteStatement>(2)
        val colNames = ArrayList<String>(20)
        val colValues = ArrayList<Any?>(20)
        var count = 0

        try {
            reader.beginArray()
            while (reader.hasNext()) {
                if (reader.peek() != JsonToken.BEGIN_OBJECT) {
                    throw IllegalArgumentException("Registro inválido na tabela '$table'.")
                }
                colNames.clear()
                colValues.clear()
                var hasIntervalsCsv = false

                reader.beginObject()
                while (reader.hasNext()) {
                    val key = reader.nextName()
                    if (key !in allowedColumns) {
                        reader.skipValue()
                        continue
                    }
                    val value = readColumnValue(reader)
                    if (table == "topics" && key == "review_intervals_csv") {
                        hasIntervalsCsv = true
                        val normalized = if (schemaVersion < 5) {
                            migratedFallbackCsv
                        } else {
                            ReviewSequenceCalculator.formatIntervalsCsv(
                                ReviewSequenceCalculator.parseValidIntervalsCsv(value as? String ?: ""),
                            )
                        }
                        colNames.add(key)
                        colValues.add(normalized)
                    } else {
                        colNames.add(key)
                        colValues.add(value)
                    }
                }
                reader.endObject()

                if (table == "topics" && !hasIntervalsCsv && "review_intervals_csv" in allowedColumns) {
                    colNames.add("review_intervals_csv")
                    colValues.add(migratedFallbackCsv)
                }

                if (colNames.isNotEmpty()) {
                    val stmt = stmtCache[colNames] ?: compileInsert(db, table, colNames).also {
                        // Snapshot key because colNames is reused for the next row.
                        stmtCache[ArrayList(colNames)] = it
                    }
                    stmt.clearBindings()
                    for (i in colValues.indices) {
                        val bindIdx = i + 1
                        when (val v = colValues[i]) {
                            null -> stmt.bindNull(bindIdx)
                            is Long -> stmt.bindLong(bindIdx, v)
                            is Double -> stmt.bindDouble(bindIdx, v)
                            is String -> stmt.bindString(bindIdx, v)
                            else -> stmt.bindString(bindIdx, v.toString())
                        }
                    }
                    stmt.executeInsert()
                }
                count++
            }
            reader.endArray()
        } finally {
            stmtCache.values.forEach { runCatching { it.close() } }
        }
        return count
    }

    private fun compileInsert(
        db: SupportSQLiteDatabase,
        table: String,
        columns: List<String>,
    ): SupportSQLiteStatement {
        val colsSql = columns.joinToString(", ") { "`$it`" }
        val placeholders = columns.joinToString(", ") { "?" }
        return db.compileStatement("INSERT OR ABORT INTO `$table` ($colsSql) VALUES ($placeholders)")
    }

    private fun readColumnValue(reader: JsonReader): Any? = when (reader.peek()) {
        JsonToken.NULL -> {
            reader.nextNull()
            null
        }
        JsonToken.BOOLEAN -> if (reader.nextBoolean()) 1L else 0L
        JsonToken.STRING -> reader.nextString()
        JsonToken.NUMBER -> {
            val raw = reader.nextString()
            raw.toLongOrNull() ?: raw.toDoubleOrNull()
                ?: throw IllegalArgumentException("Número inválido no backup JSON: '$raw'.")
        }
        else -> throw IllegalArgumentException("Tipo JSON inesperado em coluna de tabela: ${reader.peek()}.")
    }

    private suspend fun exportTable(
        scope: TransactionScope<Unit>,
        table: String,
        writer: JsonWriter,
    ) {
        writer.beginArray()
        var lastId = Long.MIN_VALUE
        var colNames: List<String>? = null
        var idCol = -1
        var batchIndex = 0
        val ctx = currentCoroutineContext()
        while (true) {
            ctx.ensureActive()
            var rowsInBatch = 0
            scope.usePrepared(
                "SELECT * FROM `$table` WHERE `id` > ? ORDER BY `id` ASC LIMIT $EXPORT_BATCH_SIZE",
            ) { stmt ->
                stmt.bindLong(1, lastId)
                while (stmt.step()) {
                    if (colNames == null) {
                        val names = stmt.getColumnNames()
                        colNames = names
                        idCol = names.indexOf("id")
                        if (idCol < 0) error("Tabela '$table' não possui coluna 'id'.")
                    }
                    val cols = colNames!!
                    lastId = stmt.getLong(idCol)
                    rowsInBatch++
                    writer.beginObject()
                    for (idx in cols.indices) {
                        val type = stmt.getColumnType(idx)
                        if (type == SQLITE_DATA_BLOB) continue
                        writer.name(cols[idx])
                        when (type) {
                            SQLITE_DATA_NULL -> writer.nullValue()
                            SQLITE_DATA_INTEGER -> writer.value(stmt.getLong(idx))
                            SQLITE_DATA_FLOAT -> writer.value(stmt.getDouble(idx))
                            SQLITE_DATA_TEXT -> writer.value(stmt.getText(idx))
                            else -> writer.nullValue()
                        }
                    }
                    writer.endObject()
                }
            }
            if (batchIndex == 0) {
                onAfterBatchExportedForTest?.invoke(table, 0)
            }
            batchIndex++
            if (rowsInBatch < EXPORT_BATCH_SIZE) break
        }
        writer.endArray()
    }

    private fun readTableColumns(db: SupportSQLiteDatabase, table: String): Set<String> {
        val cols = mutableSetOf<String>()
        db.query("PRAGMA table_info(`$table`)").use { cursor ->
            val nameIdx = cursor.getColumnIndex("name")
            while (cursor.moveToNext() && nameIdx >= 0) {
                cols.add(cursor.getString(nameIdx))
            }
        }
        return cols
    }

    private fun writeSettings(writer: JsonWriter, settings: UserSettings) {
        val p = settings.pomodoro
        writer.beginObject()
        writer.name("focusMinutes").value(p.focusMinutes.toLong())
        writer.name("shortBreakMinutes").value(p.shortBreakMinutes.toLong())
        writer.name("longBreakMinutes").value(p.longBreakMinutes.toLong())
        writer.name("cyclesBeforeLongBreak").value(p.cyclesBeforeLongBreak.toLong())
        writer.name("dailyGoalPomodoros").value(p.dailyGoalPomodoros.toLong())
        writer.name("interruptedMinSeconds").value(p.interruptedMinSeconds.toLong())
        writer.name("soundEnabled").value(p.soundEnabled)
        writer.name("vibrationEnabled").value(p.vibrationEnabled)
        writer.name("autoStartBreak").value(p.autoStartBreak)
        writer.name("keepScreenOn").value(p.keepScreenOn)
        writer.name("keepBlockerOnBreak").value(p.keepBlockerOnBreak)
        writer.name("themeMode").value(settings.themeMode.name)
        writer.name("autoEnableBlockerOnFocus").value(settings.autoEnableBlockerOnFocus)
        writer.name("redirectModeEnabled").value(settings.redirectModeEnabled)
        writer.endObject()
    }

    private fun readSettings(reader: JsonReader): SettingsPayload? {
        if (reader.peek() == JsonToken.NULL) {
            reader.nextNull()
            return null
        }
        if (reader.peek() != JsonToken.BEGIN_OBJECT) {
            throw IllegalArgumentException("Estrutura de backup inválida: seção 'settings' inválida.")
        }
        var focusMinutes: Int? = null
        var shortBreakMinutes: Int? = null
        var longBreakMinutes: Int? = null
        var cyclesBeforeLongBreak: Int? = null
        var dailyGoalPomodoros: Int? = null
        var interruptedMinSeconds: Int? = null
        var soundEnabled: Boolean? = null
        var vibrationEnabled: Boolean? = null
        var autoStartBreak: Boolean? = null
        var keepScreenOn: Boolean? = null
        var keepBlockerOnBreak: Boolean? = null
        var themeMode: String? = null
        var autoEnableBlockerOnFocus: Boolean? = null
        var redirectModeEnabled: Boolean? = null
        var legacyDefaultReviewIntervalsCsv: String? = null

        reader.beginObject()
        while (reader.hasNext()) {
            when (reader.nextName()) {
                "focusMinutes" -> focusMinutes = readNullableInt(reader)
                "shortBreakMinutes" -> shortBreakMinutes = readNullableInt(reader)
                "longBreakMinutes" -> longBreakMinutes = readNullableInt(reader)
                "cyclesBeforeLongBreak" -> cyclesBeforeLongBreak = readNullableInt(reader)
                "dailyGoalPomodoros" -> dailyGoalPomodoros = readNullableInt(reader)
                "interruptedMinSeconds" -> interruptedMinSeconds = readNullableInt(reader)
                "soundEnabled" -> soundEnabled = readNullableBoolean(reader)
                "vibrationEnabled" -> vibrationEnabled = readNullableBoolean(reader)
                "autoStartBreak" -> autoStartBreak = readNullableBoolean(reader)
                "keepScreenOn" -> keepScreenOn = readNullableBoolean(reader)
                "keepBlockerOnBreak" -> keepBlockerOnBreak = readNullableBoolean(reader)
                "themeMode" -> themeMode = readNullableString(reader)
                "autoEnableBlockerOnFocus" -> autoEnableBlockerOnFocus = readNullableBoolean(reader)
                "redirectModeEnabled" -> redirectModeEnabled = readNullableBoolean(reader)
                "defaultReviewIntervalsCsv" -> legacyDefaultReviewIntervalsCsv = readNullableString(reader)
                else -> reader.skipValue()
            }
        }
        reader.endObject()

        return SettingsPayload(
            focusMinutes = focusMinutes,
            shortBreakMinutes = shortBreakMinutes,
            longBreakMinutes = longBreakMinutes,
            cyclesBeforeLongBreak = cyclesBeforeLongBreak,
            dailyGoalPomodoros = dailyGoalPomodoros,
            interruptedMinSeconds = interruptedMinSeconds,
            soundEnabled = soundEnabled,
            vibrationEnabled = vibrationEnabled,
            autoStartBreak = autoStartBreak,
            keepScreenOn = keepScreenOn,
            keepBlockerOnBreak = keepBlockerOnBreak,
            themeMode = themeMode,
            autoEnableBlockerOnFocus = autoEnableBlockerOnFocus,
            redirectModeEnabled = redirectModeEnabled,
            legacyDefaultReviewIntervalsCsv = legacyDefaultReviewIntervalsCsv,
        )
    }

    private fun readIntOrDefault(reader: JsonReader, default: Int): Int = when (reader.peek()) {
        JsonToken.NUMBER -> reader.nextString().toDoubleOrNull()?.toInt() ?: default
        JsonToken.STRING -> reader.nextString().toIntOrNull() ?: default
        else -> {
            reader.skipValue()
            default
        }
    }

    private fun readLongOrDefault(reader: JsonReader, default: Long): Long = when (reader.peek()) {
        JsonToken.NUMBER -> {
            val raw = reader.nextString()
            raw.toLongOrNull() ?: raw.toDoubleOrNull()?.toLong() ?: default
        }
        JsonToken.STRING -> reader.nextString().toLongOrNull() ?: default
        else -> {
            reader.skipValue()
            default
        }
    }

    private fun readNullableInt(reader: JsonReader): Int? = when (reader.peek()) {
        JsonToken.NULL -> { reader.nextNull(); null }
        JsonToken.NUMBER -> reader.nextString().toDoubleOrNull()?.toInt()
        JsonToken.STRING -> reader.nextString().toIntOrNull()
        else -> { reader.skipValue(); null }
    }

    private fun readNullableBoolean(reader: JsonReader): Boolean? = when (reader.peek()) {
        JsonToken.NULL -> { reader.nextNull(); null }
        JsonToken.BOOLEAN -> reader.nextBoolean()
        JsonToken.STRING -> reader.nextString().toBooleanStrictOrNull()
        else -> { reader.skipValue(); null }
    }

    private fun readNullableString(reader: JsonReader): String? = when (reader.peek()) {
        JsonToken.NULL -> { reader.nextNull(); null }
        JsonToken.STRING -> reader.nextString()
        else -> { reader.skipValue(); null }
    }

    private suspend fun restoreSettings(s: SettingsPayload) {
        val defaults = UserSettings()
        val pDef = defaults.pomodoro
        val config = PomodoroConfig(
            focusMinutes = (s.focusMinutes ?: pDef.focusMinutes).coerceIn(1, 240),
            shortBreakMinutes = (s.shortBreakMinutes ?: pDef.shortBreakMinutes).coerceIn(1, 60),
            longBreakMinutes = (s.longBreakMinutes ?: pDef.longBreakMinutes).coerceIn(1, 120),
            cyclesBeforeLongBreak = (s.cyclesBeforeLongBreak ?: pDef.cyclesBeforeLongBreak).coerceIn(1, 12),
            dailyGoalPomodoros = (s.dailyGoalPomodoros ?: pDef.dailyGoalPomodoros).coerceIn(1, 50),
            interruptedMinSeconds = (s.interruptedMinSeconds ?: pDef.interruptedMinSeconds).coerceIn(10, 300),
            soundEnabled = s.soundEnabled ?: pDef.soundEnabled,
            vibrationEnabled = s.vibrationEnabled ?: pDef.vibrationEnabled,
            autoStartBreak = s.autoStartBreak ?: pDef.autoStartBreak,
            keepScreenOn = s.keepScreenOn ?: pDef.keepScreenOn,
            keepBlockerOnBreak = s.keepBlockerOnBreak ?: pDef.keepBlockerOnBreak,
        )
        settingsDataStore.updatePomodoroConfig(config)
        val theme = s.themeMode
            ?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.SYSTEM
        settingsDataStore.updateThemeMode(theme)
        settingsDataStore.updateAutoEnableBlocker(s.autoEnableBlockerOnFocus ?: defaults.autoEnableBlockerOnFocus)
        settingsDataStore.updateRedirectModeEnabled(s.redirectModeEnabled ?: defaults.redirectModeEnabled)
    }

    companion object {
        const val CURRENT_SCHEMA_VERSION = 5
        private const val STREAM_BUFFER_BYTES = 16 * 1024
        private const val EXPORT_BATCH_SIZE = 500
    }
}
