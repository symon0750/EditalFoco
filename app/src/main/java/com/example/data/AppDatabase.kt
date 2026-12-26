package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.room.withTransaction
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.domain.DomainNormalizer
import com.example.domain.ReviewSequenceCalculator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(
    entities = [
        SubjectEntity::class,
        TopicEntity::class,
        ActivityTypeEntity::class,
        StudyCycleEntity::class,
        CycleItemEntity::class,
        WeeklyScheduleEntity::class,
        ScheduleBlockEntity::class,
        ReviewTaskEntity::class,
        StudySessionEntity::class,
        BlockRuleEntity::class,
    ],
    version = 6,
    exportSchema = true,
)
@TypeConverters(AppTypeConverters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun subjectDao(): SubjectDao
    abstract fun topicDao(): TopicDao
    abstract fun activityTypeDao(): ActivityTypeDao
    abstract fun cycleDao(): CycleDao
    abstract fun scheduleDao(): ScheduleDao
    abstract fun reviewDao(): ReviewDao
    abstract fun sessionDao(): SessionDao
    abstract fun blockRuleDao(): BlockRuleDao

    companion object {
        const val DB_NAME = "editalfoco.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE study_sessions ADD COLUMN session_uid TEXT")
                db.execSQL("ALTER TABLE study_sessions ADD COLUMN pending_post_summary INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    """
                    CREATE UNIQUE INDEX IF NOT EXISTS idx_study_sessions_session_uid
                    ON study_sessions(session_uid)
                    """.trimIndent(),
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE exams ADD COLUMN board TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE exams ADD COLUMN is_primary INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE topics ADD COLUMN is_archived INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE schedule_blocks ADD COLUMN topic_id INTEGER")
                db.execSQL("ALTER TABLE review_tasks ADD COLUMN source_session_id INTEGER")
                db.execSQL("ALTER TABLE review_tasks ADD COLUMN profile_id INTEGER")
                db.execSQL("ALTER TABLE review_profiles ADD COLUMN use_subject_weight INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE review_profiles ADD COLUMN use_exam_proximity INTEGER NOT NULL DEFAULT 1")
                // Partial index is created in Callback.onOpen and absent from @Entity; drop before Room validates schema (onOpen recreates it).
                db.execSQL("DROP INDEX IF EXISTS idx_review_tasks_unique_pending")
            }
        }

        /**
         * Drops exams, exam_subjects, review_profiles and obsolete columns/FKs while keeping
         * all remaining records and IDs intact even when PRAGMA foreign_keys = ON inside Room's transaction.
         */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP INDEX IF EXISTS idx_review_tasks_unique_pending")
                db.execSQL("DROP TABLE IF EXISTS exam_subjects")
                db.execSQL("DROP TABLE IF EXISTS exams")

                // Snapshot every table in the parent-child graph so no parent is dropped while referenced
                db.execSQL("CREATE TABLE _v4_bak_subjects AS SELECT id, name, name_key, color_token, is_archived FROM subjects")
                db.execSQL("CREATE TABLE _v4_bak_topics AS SELECT id, subject_id, title, status, last_studied_at_millis, notes, sort_order, is_archived FROM topics")
                db.execSQL("CREATE TABLE _v4_bak_cycles AS SELECT id, name, is_active, current_index, completed_laps FROM study_cycles")
                db.execSQL("CREATE TABLE _v4_bak_cycle_items AS SELECT id, cycle_id, subject_id, target_minutes, accumulated_minutes, sort_order FROM cycle_items")
                db.execSQL("CREATE TABLE _v4_bak_schedules AS SELECT id, name, is_active FROM weekly_schedules")
                db.execSQL("CREATE TABLE _v4_bak_schedule_blocks AS SELECT id, schedule_id, day_of_week, subject_id, target_minutes, start_time_minutes, sort_order, topic_id FROM schedule_blocks")
                db.execSQL("CREATE TABLE _v4_bak_review_tasks AS SELECT id, topic_id, subject_id, due_date_epoch_day, stage_index, interval_days, status, rationale, completed_at_millis, source_session_id FROM review_tasks")
                db.execSQL(
                    """
                    CREATE TABLE _v4_bak_study_sessions AS
                    SELECT id, subject_id, topic_id, activity_type_id, source_type, cycle_item_id,
                           schedule_block_id, review_task_id, mode, status, started_at_millis,
                           ended_at_millis, duration_seconds, pomodoro_count, notes, session_uid,
                           pending_post_summary
                    FROM study_sessions
                    """.trimIndent(),
                )

                // Drop strictly child-first so FK RESTRICT/CASCADE never triggers
                db.execSQL("DROP TABLE study_sessions")
                db.execSQL("DROP TABLE review_tasks")
                db.execSQL("DROP TABLE cycle_items")
                db.execSQL("DROP TABLE schedule_blocks")
                db.execSQL("DROP TABLE topics")
                db.execSQL("DROP TABLE study_cycles")
                db.execSQL("DROP TABLE weekly_schedules")
                db.execSQL("DROP TABLE subjects")
                db.execSQL("DROP TABLE IF EXISTS review_profiles")

                // Recreate tables with exact Room v4 DDL and indices
                db.execSQL(
                    "CREATE TABLE `subjects` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `name_key` TEXT NOT NULL, `color_token` TEXT NOT NULL, `is_archived` INTEGER NOT NULL)",
                )
                db.execSQL("CREATE INDEX `index_subjects_name_key` ON `subjects` (`name_key`)")

                db.execSQL(
                    "CREATE TABLE `topics` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `subject_id` INTEGER NOT NULL, `title` TEXT NOT NULL, `status` TEXT NOT NULL, `last_studied_at_millis` INTEGER, `notes` TEXT NOT NULL, `sort_order` INTEGER NOT NULL, `is_archived` INTEGER NOT NULL DEFAULT 0, FOREIGN KEY(`subject_id`) REFERENCES `subjects`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)",
                )
                db.execSQL("CREATE INDEX `index_topics_subject_id` ON `topics` (`subject_id`)")

                db.execSQL(
                    "CREATE TABLE `study_cycles` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `is_active` INTEGER NOT NULL, `current_index` INTEGER NOT NULL, `completed_laps` INTEGER NOT NULL)",
                )

                db.execSQL(
                    "CREATE TABLE `cycle_items` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `cycle_id` INTEGER NOT NULL, `subject_id` INTEGER NOT NULL, `target_minutes` INTEGER NOT NULL, `accumulated_minutes` INTEGER NOT NULL, `sort_order` INTEGER NOT NULL, FOREIGN KEY(`cycle_id`) REFERENCES `study_cycles`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE, FOREIGN KEY(`subject_id`) REFERENCES `subjects`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT)",
                )
                db.execSQL("CREATE INDEX `index_cycle_items_cycle_id` ON `cycle_items` (`cycle_id`)")
                db.execSQL("CREATE INDEX `index_cycle_items_subject_id` ON `cycle_items` (`subject_id`)")

                db.execSQL(
                    "CREATE TABLE `weekly_schedules` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `is_active` INTEGER NOT NULL)",
                )

                db.execSQL(
                    "CREATE TABLE `schedule_blocks` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `schedule_id` INTEGER NOT NULL, `day_of_week` INTEGER NOT NULL, `subject_id` INTEGER NOT NULL, `target_minutes` INTEGER NOT NULL, `start_time_minutes` INTEGER, `sort_order` INTEGER NOT NULL, `topic_id` INTEGER, FOREIGN KEY(`schedule_id`) REFERENCES `weekly_schedules`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE, FOREIGN KEY(`subject_id`) REFERENCES `subjects`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT)",
                )
                db.execSQL("CREATE INDEX `index_schedule_blocks_schedule_id_day_of_week` ON `schedule_blocks` (`schedule_id`, `day_of_week`)")
                db.execSQL("CREATE INDEX `index_schedule_blocks_subject_id` ON `schedule_blocks` (`subject_id`)")

                db.execSQL(
                    "CREATE TABLE `review_tasks` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `topic_id` INTEGER NOT NULL, `subject_id` INTEGER NOT NULL, `due_date_epoch_day` INTEGER NOT NULL, `stage_index` INTEGER NOT NULL, `interval_days` INTEGER NOT NULL, `status` TEXT NOT NULL, `rationale` TEXT NOT NULL, `completed_at_millis` INTEGER, `source_session_id` INTEGER, FOREIGN KEY(`topic_id`) REFERENCES `topics`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE, FOREIGN KEY(`subject_id`) REFERENCES `subjects`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)",
                )
                db.execSQL("CREATE INDEX `index_review_tasks_topic_id` ON `review_tasks` (`topic_id`)")
                db.execSQL("CREATE INDEX `index_review_tasks_subject_id` ON `review_tasks` (`subject_id`)")
                db.execSQL("CREATE INDEX `index_review_tasks_status_due_date_epoch_day` ON `review_tasks` (`status`, `due_date_epoch_day`)")

                db.execSQL(
                    """
                    CREATE TABLE `study_sessions` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `subject_id` INTEGER,
                        `topic_id` INTEGER,
                        `activity_type_id` INTEGER,
                        `source_type` TEXT NOT NULL,
                        `cycle_item_id` INTEGER,
                        `schedule_block_id` INTEGER,
                        `review_task_id` INTEGER,
                        `mode` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `started_at_millis` INTEGER NOT NULL,
                        `ended_at_millis` INTEGER NOT NULL,
                        `duration_seconds` INTEGER NOT NULL,
                        `pomodoro_count` INTEGER NOT NULL,
                        `notes` TEXT NOT NULL,
                        `session_uid` TEXT,
                        `pending_post_summary` INTEGER NOT NULL DEFAULT 0,
                        FOREIGN KEY(`subject_id`) REFERENCES `subjects`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL,
                        FOREIGN KEY(`topic_id`) REFERENCES `topics`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL,
                        FOREIGN KEY(`activity_type_id`) REFERENCES `activity_types`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL,
                        FOREIGN KEY(`cycle_item_id`) REFERENCES `cycle_items`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL,
                        FOREIGN KEY(`schedule_block_id`) REFERENCES `schedule_blocks`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL,
                        FOREIGN KEY(`review_task_id`) REFERENCES `review_tasks`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX `index_study_sessions_started_at_millis` ON `study_sessions` (`started_at_millis`)")
                db.execSQL("CREATE INDEX `index_study_sessions_subject_id` ON `study_sessions` (`subject_id`)")
                db.execSQL("CREATE INDEX `index_study_sessions_topic_id` ON `study_sessions` (`topic_id`)")
                db.execSQL("CREATE INDEX `index_study_sessions_activity_type_id` ON `study_sessions` (`activity_type_id`)")
                db.execSQL("CREATE INDEX `index_study_sessions_cycle_item_id` ON `study_sessions` (`cycle_item_id`)")
                db.execSQL("CREATE INDEX `index_study_sessions_schedule_block_id` ON `study_sessions` (`schedule_block_id`)")
                db.execSQL("CREATE INDEX `index_study_sessions_review_task_id` ON `study_sessions` (`review_task_id`)")
                db.execSQL("CREATE UNIQUE INDEX `idx_study_sessions_session_uid` ON `study_sessions` (`session_uid`)")

                // Restore strictly parent-first preserving every ID and column
                db.execSQL("INSERT INTO subjects (id, name, name_key, color_token, is_archived) SELECT id, name, name_key, color_token, is_archived FROM _v4_bak_subjects")
                db.execSQL("INSERT INTO topics (id, subject_id, title, status, last_studied_at_millis, notes, sort_order, is_archived) SELECT id, subject_id, title, status, last_studied_at_millis, notes, sort_order, is_archived FROM _v4_bak_topics")
                db.execSQL("INSERT INTO study_cycles (id, name, is_active, current_index, completed_laps) SELECT id, name, is_active, current_index, completed_laps FROM _v4_bak_cycles")
                db.execSQL("INSERT INTO cycle_items (id, cycle_id, subject_id, target_minutes, accumulated_minutes, sort_order) SELECT id, cycle_id, subject_id, target_minutes, accumulated_minutes, sort_order FROM _v4_bak_cycle_items")
                db.execSQL("INSERT INTO weekly_schedules (id, name, is_active) SELECT id, name, is_active FROM _v4_bak_schedules")
                db.execSQL("INSERT INTO schedule_blocks (id, schedule_id, day_of_week, subject_id, target_minutes, start_time_minutes, sort_order, topic_id) SELECT id, schedule_id, day_of_week, subject_id, target_minutes, start_time_minutes, sort_order, topic_id FROM _v4_bak_schedule_blocks")
                db.execSQL("INSERT INTO review_tasks (id, topic_id, subject_id, due_date_epoch_day, stage_index, interval_days, status, rationale, completed_at_millis, source_session_id) SELECT id, topic_id, subject_id, due_date_epoch_day, stage_index, interval_days, status, rationale, completed_at_millis, source_session_id FROM _v4_bak_review_tasks")
                db.execSQL(
                    """
                    INSERT INTO study_sessions (
                        id, subject_id, topic_id, activity_type_id, source_type, cycle_item_id,
                        schedule_block_id, review_task_id, mode, status, started_at_millis,
                        ended_at_millis, duration_seconds, pomodoro_count, notes, session_uid,
                        pending_post_summary
                    )
                    SELECT id, subject_id, topic_id, activity_type_id, source_type, cycle_item_id,
                           schedule_block_id, review_task_id, mode, status, started_at_millis,
                           ended_at_millis, duration_seconds, pomodoro_count, notes, session_uid,
                           pending_post_summary
                    FROM _v4_bak_study_sessions
                    """.trimIndent(),
                )

                db.execSQL("DROP TABLE _v4_bak_study_sessions")
                db.execSQL("DROP TABLE _v4_bak_review_tasks")
                db.execSQL("DROP TABLE _v4_bak_schedule_blocks")
                db.execSQL("DROP TABLE _v4_bak_schedules")
                db.execSQL("DROP TABLE _v4_bak_cycle_items")
                db.execSQL("DROP TABLE _v4_bak_cycles")
                db.execSQL("DROP TABLE _v4_bak_topics")
                db.execSQL("DROP TABLE _v4_bak_subjects")
            }
        }

        /**
         * v4 -> v5: Adds per-topic review interval configuration column defaulting to ''
         * (new topics start unconfigured; existing topics are backfilled idempotently inside
         * runV5ReviewIntervalsBackfill before DataStore flag is persisted).
         */
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Partial index is created in Callback.onOpen and absent from @Entity; drop before Room validates schema (onOpen recreates it).
                db.execSQL("DROP INDEX IF EXISTS idx_review_tasks_unique_pending")
                db.execSQL("ALTER TABLE topics ADD COLUMN review_intervals_csv TEXT NOT NULL DEFAULT ''")
            }
        }

        /**
         * Idempotent post-migration backfill (RNF006): updates only topics with empty
         * review_intervals_csv inside a single SQLite transaction, and writes the DataStore
         * completion flag strictly AFTER the transaction commits.
         */
        suspend fun runV5ReviewIntervalsBackfill(
            db: AppDatabase,
            settingsStore: SettingsDataStore,
        ) {
            if (settingsStore.isV5TopicIntervalsMigrated()) return
            val legacyCsv = settingsStore.getLegacyDefaultReviewIntervalsCsv()
            val effectiveCsv = ReviewSequenceCalculator.resolveMigratedIntervalsCsv(legacyCsv)
            db.withTransaction {
                db.topicDao().backfillEmptyReviewIntervals(effectiveCsv)
            }
            settingsStore.setV5TopicIntervalsMigrated(true)
        }

        /**
         * v5 -> v6 (P6): Introduces partial index idx_study_sessions_pending_summary to eliminate
         * full table scan + temp B-tree sort in SessionDao.observePendingPostSummary().
         * Because Room's @Index cannot declare a partial WHERE clause, both partial indices are
         * dropped here before Room validates @Entity schemas and created immediately after by
         * Callback.onOpen -> createPartialIndices(db). LocalBackupManager.CURRENT_SCHEMA_VERSION stays 5.
         */
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP INDEX IF EXISTS idx_review_tasks_unique_pending")
                db.execSQL("DROP INDEX IF EXISTS idx_study_sessions_pending_summary")
            }
        }

        fun createPartialIndices(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE UNIQUE INDEX IF NOT EXISTS idx_review_tasks_unique_pending
                ON review_tasks(topic_id, due_date_epoch_day)
                WHERE status = 'PENDING'
                """.trimIndent(),
            )
            db.execSQL(
                """
                CREATE INDEX IF NOT EXISTS idx_study_sessions_pending_summary
                ON study_sessions(ended_at_millis DESC, id DESC)
                WHERE pending_post_summary = 1
                """.trimIndent(),
            )
        }

        private val defaultActivityTypes = listOf(
            "Livro / Apostila" to "menu_book",
            "Áudio" to "headphones",
            "Questões" to "quiz",
            "Flashcard" to "style",
            "Jurisprudência" to "gavel",
            "Lei Seca" to "balance",
            "Resumo" to "edit_note",
            "Mapa Mental" to "account_tree",
            "Revisão" to "history",
            "Videoaula" to "play_circle",
            "Aula" to "school",
        )

        fun build(context: Context, inMemory: Boolean = false): AppDatabase {
            val builder = if (inMemory) {
                Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
                    .allowMainThreadQueries()
            } else {
                Room.databaseBuilder(context, AppDatabase::class.java, DB_NAME)
            }

            builder.addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
            builder.addCallback(
                object : Callback() {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        super.onCreate(db)
                        createPartialIndices(db)
                        db.beginTransaction()
                        try {
                            defaultActivityTypes.forEach { (name, icon) ->
                                val key = DomainNormalizer.normalizeNameKey(name)
                                db.execSQL(
                                    "INSERT OR IGNORE INTO activity_types (name, name_key, icon_name, is_default, is_active) VALUES (?, ?, ?, 1, 1)",
                                    arrayOf(name, key, icon),
                                )
                            }
                            db.setTransactionSuccessful()
                        } finally {
                            db.endTransaction()
                        }
                    }

                    override fun onOpen(db: SupportSQLiteDatabase) {
                        super.onOpen(db)
                        createPartialIndices(db)
                    }
                },
            )
            return builder.build()
        }

        suspend fun ensureDefaults(db: AppDatabase) {
            CoroutineScope(Dispatchers.IO).launch {
                val activityDao = db.activityTypeDao()
                defaultActivityTypes.forEach { (name, icon) ->
                    activityDao.insertIgnore(
                        ActivityTypeEntity(
                            name = name,
                            nameKey = DomainNormalizer.normalizeNameKey(name),
                            iconName = icon,
                            isDefault = true,
                            isActive = true,
                        ),
                    )
                }
            }
        }
    }
}
