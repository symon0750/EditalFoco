package com.example.data

import android.database.sqlite.SQLiteConstraintException
import androidx.room.withTransaction
import com.example.domain.ActivityType
import com.example.domain.BlockRule
import com.example.domain.BlockTargetType
import com.example.domain.CycleItem
import com.example.domain.DateRange
import com.example.domain.DomainNormalizer
import com.example.domain.DomainValidationException
import com.example.domain.MetricsPeriod
import com.example.domain.PostSessionResult
import com.example.domain.ReviewSequenceCalculator
import com.example.domain.ReviewTask
import com.example.domain.ScheduleBlock
import com.example.domain.ScheduledReviewDraft
import com.example.domain.StudyCycle
import com.example.domain.StudyMetrics
import com.example.domain.StudyRepository
import com.example.domain.StudySession
import com.example.domain.Subject
import com.example.domain.Topic
import com.example.domain.TopicReviewSummary
import com.example.domain.TopicStatus
import com.example.domain.WeeklySchedule
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class StudyRepositoryImpl(
    private val db: AppDatabase,
) : StudyRepository {

    private val subjectDao = db.subjectDao()
    private val topicDao = db.topicDao()
    private val activityDao = db.activityTypeDao()
    private val cycleDao = db.cycleDao()
    private val scheduleDao = db.scheduleDao()
    private val blockRuleDao = db.blockRuleDao()
    private val helper = SessionAndReviewRepositoryHelper(db)

    // Subjects & Topics
    override fun observeSubjects(includeArchived: Boolean): Flow<List<Subject>> =
        subjectDao.observeSubjectsWithStats(includeArchived).map { rows -> rows.map { it.toDomain() } }

    override fun observeTopics(subjectId: Long): Flow<List<Topic>> =
        topicDao.observeBySubject(subjectId).map { rows -> rows.map { it.toDomain() } }

    override fun observeAllTopics(): Flow<List<Topic>> =
        topicDao.observeAll().map { rows -> rows.map { it.toDomain() } }

    override suspend fun saveSubject(subject: Subject): Long {
        val trimmed = subject.name.trim()
        if (trimmed.isEmpty()) throw DomainValidationException("Informe o nome da disciplina.")
        val key = DomainNormalizer.normalizeNameKey(trimmed)
        if (!subject.isArchived && subjectDao.countActiveByNameKey(key, subject.id) > 0) {
            throw DomainValidationException("Já existe uma disciplina ativa com este nome.")
        }
        val entity = SubjectEntity(
            id = subject.id,
            name = trimmed,
            nameKey = key,
            colorToken = subject.colorToken,
            isArchived = subject.isArchived,
        )
        return if (subject.id == 0L) subjectDao.insert(entity) else {
            subjectDao.update(entity)
            subject.id
        }
    }

    override suspend fun archiveSubject(subjectId: Long, archived: Boolean) {
        if (!archived) {
            val entity = subjectDao.getByIdSync(subjectId) ?: return
            if (subjectDao.countActiveByNameKey(entity.nameKey, subjectId) > 0) {
                throw DomainValidationException("Já existe outra disciplina ativa chamada \"${entity.name}\".")
            }
        }
        subjectDao.setArchived(subjectId, archived)
    }

    override suspend fun deleteSubject(subjectId: Long) {
        if (subjectDao.countCycleReferences(subjectId) > 0 || subjectDao.countScheduleReferences(subjectId) > 0) {
            throw DomainValidationException(
                "Esta disciplina está em uso em ciclos ou agendas. Arquive-a para preservar o planejamento.",
            )
        }
        try {
            subjectDao.deleteById(subjectId)
        } catch (_: SQLiteConstraintException) {
            throw DomainValidationException(
                "Esta disciplina está em uso em ciclos ou agendas. Arquive-a para preservar o planejamento.",
            )
        }
    }

    override suspend fun saveTopic(topic: Topic): Long {
        val title = topic.title.trim()
        if (title.isEmpty()) throw DomainValidationException("Informe o título do assunto.")
        val sortOrder = if (topic.id == 0L && topic.sortOrder == 0) topicDao.nextSortOrder(topic.subjectId) else topic.sortOrder
        val normalizedCsv = ReviewSequenceCalculator.formatIntervalsCsv(
            ReviewSequenceCalculator.parseValidIntervalsCsv(topic.reviewIntervalsCsv),
        )
        val entity = TopicEntity(
            id = topic.id,
            subjectId = topic.subjectId,
            title = title,
            status = topic.status,
            lastStudiedAtMillis = topic.lastStudiedAtMillis,
            notes = topic.notes.trim(),
            sortOrder = sortOrder,
            isArchived = topic.isArchived,
            reviewIntervalsCsv = normalizedCsv,
        )
        return if (topic.id == 0L) topicDao.insert(entity) else {
            topicDao.update(entity)
            topic.id
        }
    }

    override suspend fun updateTopicStatus(topicId: Long, status: TopicStatus) = topicDao.updateStatus(topicId, status)
    override suspend fun deleteTopic(topicId: Long) = topicDao.deleteById(topicId)

    // Activity Types (RN012)
    override fun observeActivityTypes(onlyActive: Boolean): Flow<List<ActivityType>> =
        activityDao.observeAll(onlyActive).map { rows -> rows.map { it.toDomain() } }

    override suspend fun saveActivityType(activityType: ActivityType): Long {
        val name = activityType.name.trim()
        if (name.isEmpty()) throw DomainValidationException("Informe o nome do tipo de atividade.")
        val key = DomainNormalizer.normalizeNameKey(name)
        if (activityDao.countByNameKey(key, activityType.id) > 0) {
            throw DomainValidationException("Já existe um tipo de atividade com este nome.")
        }
        val entity = ActivityTypeEntity(activityType.id, name, key, activityType.iconName, activityType.isDefault, activityType.isActive)
        return if (activityType.id == 0L) activityDao.insert(entity) else {
            activityDao.update(entity)
            activityType.id
        }
    }

    override suspend fun renameActivityType(id: Long, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) throw DomainValidationException("Informe o nome do tipo de atividade.")
        val key = DomainNormalizer.normalizeNameKey(trimmed)
        if (activityDao.countByNameKey(key, id) > 0) {
            throw DomainValidationException("Já existe um tipo de atividade com este nome.")
        }
        activityDao.rename(id, trimmed, key)
    }

    override suspend fun setActivityTypeActive(id: Long, active: Boolean) {
        db.withTransaction {
            if (!active && activityDao.countActiveExcluding(id) == 0) {
                throw DomainValidationException("Mantenha pelo menos um tipo de atividade disponível para uso nas sessões.")
            }
            activityDao.setActive(id, active)
        }
    }

    override suspend fun countActivityTypeReferences(id: Long): Int =
        activityDao.countSessionReferences(id)

    override suspend fun deleteActivityType(id: Long) {
        db.withTransaction {
            val existing = activityDao.getByIdSync(id) ?: return@withTransaction
            if (existing.isActive && activityDao.countActiveExcluding(id) == 0) {
                throw DomainValidationException("Mantenha pelo menos um tipo de atividade ativo.")
            }
            val refs = activityDao.countSessionReferences(id)
            if (refs > 0) {
                throw DomainValidationException(
                    "Este tipo possui $refs sessão(ões) no histórico. Oculte-o em vez de excluir para preservar os dados.",
                )
            }
            activityDao.deleteById(id)
        }
    }

    // Study Cycles
    override fun observeCycles(): Flow<List<StudyCycle>> =
        cycleDao.observeCycles().map { rows -> rows.map { it.toDomain() } }

    override fun observeActiveCycle(): Flow<StudyCycle?> =
        cycleDao.observeActiveCycle().map { it?.toDomain() }

    override fun observeCycleItems(cycleId: Long): Flow<List<CycleItem>> =
        cycleDao.observeItems(cycleId).map { rows -> rows.map { it.toDomain() } }

    override suspend fun saveCycle(cycle: StudyCycle): Long {
        val name = cycle.name.trim()
        if (name.isEmpty()) throw DomainValidationException("Informe o nome do ciclo de estudos.")
        return db.withTransaction {
            if (cycle.isActive) cycleDao.deactivateAllCycles()
            val entity = StudyCycleEntity(cycle.id, name, cycle.isActive, cycle.currentIndex, cycle.completedLaps)
            if (cycle.id == 0L) cycleDao.insertCycle(entity) else {
                cycleDao.updateCycle(entity)
                cycle.id
            }
        }
    }

    override suspend fun setActiveCycle(cycleId: Long) = db.withTransaction {
        cycleDao.deactivateAllCycles()
        cycleDao.activateCycle(cycleId)
    }

    override suspend fun duplicateCycle(cycleId: Long, newName: String): Long {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) throw DomainValidationException("Informe o nome do novo ciclo.")
        return db.withTransaction {
            if (cycleDao.getCycleByIdSync(cycleId) == null) {
                throw DomainValidationException("Ciclo não encontrado.")
            }
            val items = cycleDao.getItemsSync(cycleId)
            val newId = cycleDao.insertCycle(StudyCycleEntity(0L, trimmed, false, 0, 0))
            items.forEachIndexed { idx, item ->
                cycleDao.insertItem(CycleItemEntity(0L, newId, item.subjectId, item.targetMinutes, 0, idx))
            }
            newId
        }
    }

    override suspend fun deleteCycle(cycleId: Long) = cycleDao.deleteCycle(cycleId)

    override suspend fun saveCycleItem(item: CycleItem): Long {
        if (item.targetMinutes !in 5..600) throw DomainValidationException("A meta do item deve ficar entre 5 e 600 minutos.")
        val order = if (item.id == 0L && item.sortOrder == 0) cycleDao.nextSortOrder(item.cycleId) else item.sortOrder
        val entity = CycleItemEntity(item.id, item.cycleId, item.subjectId, item.targetMinutes, item.accumulatedMinutes.coerceAtLeast(0), order)
        return if (item.id == 0L) cycleDao.insertItem(entity) else {
            cycleDao.updateItem(entity)
            item.id
        }
    }

    override suspend fun deleteCycleItem(itemId: Long) {
        db.withTransaction {
            val item = cycleDao.getItemByIdSync(itemId) ?: return@withTransaction
            cycleDao.deleteItem(itemId)
            val remaining = cycleDao.getItemsSync(item.cycleId)
            val cycle = cycleDao.getCycleByIdSync(item.cycleId) ?: return@withTransaction
            val clampedIdx = if (remaining.isEmpty()) 0 else cycle.currentIndex.coerceIn(0, remaining.lastIndex)
            if (clampedIdx != cycle.currentIndex) cycleDao.updatePointer(cycle.id, clampedIdx, 0)
        }
    }

    override suspend fun moveCycleItem(cycleId: Long, itemId: Long, direction: Int) {
        db.withTransaction {
            val items = cycleDao.getItemsSync(cycleId).toMutableList()
            val pos = items.indexOfFirst { it.id == itemId }
            if (pos < 0) return@withTransaction
            val targetPos = (pos + direction).coerceIn(0, items.lastIndex)
            if (targetPos == pos) return@withTransaction
            val moved = items.removeAt(pos)
            items.add(targetPos, moved)
            items.forEachIndexed { idx, row -> cycleDao.updateItemOrder(row.id, idx) }
        }
    }

    override suspend fun advanceCycleProgress(cycleItemId: Long, addedMinutes: Int) {
        if (addedMinutes <= 0) return
        db.withTransaction { helper.advanceCycleProgressInternal(cycleItemId, addedMinutes) }
    }

    // Weekly Schedules
    override fun observeSchedules(): Flow<List<WeeklySchedule>> =
        scheduleDao.observeSchedules().map { rows -> rows.map { it.toDomain() } }

    override fun observeActiveSchedule(): Flow<WeeklySchedule?> =
        scheduleDao.observeActiveSchedule().map { it?.toDomain() }

    override fun observeScheduleBlocks(scheduleId: Long): Flow<List<ScheduleBlock>> =
        scheduleDao.observeBlocks(scheduleId).map { rows -> rows.map { it.toDomain() } }

    override suspend fun saveSchedule(schedule: WeeklySchedule): Long {
        val name = schedule.name.trim()
        if (name.isEmpty()) throw DomainValidationException("Informe o nome da agenda semanal.")
        return db.withTransaction {
            if (schedule.isActive) scheduleDao.deactivateAllSchedules()
            val entity = WeeklyScheduleEntity(schedule.id, name, schedule.isActive)
            if (schedule.id == 0L) scheduleDao.insertSchedule(entity) else {
                scheduleDao.updateSchedule(entity)
                schedule.id
            }
        }
    }

    override suspend fun setActiveSchedule(scheduleId: Long) = db.withTransaction {
        scheduleDao.deactivateAllSchedules()
        scheduleDao.activateSchedule(scheduleId)
    }

    override suspend fun duplicateSchedule(scheduleId: Long, newName: String): Long {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) throw DomainValidationException("Informe o nome da nova agenda.")
        return db.withTransaction {
            if (scheduleDao.getScheduleByIdSync(scheduleId) == null) {
                throw DomainValidationException("Agenda não encontrada.")
            }
            val blocks = scheduleDao.getBlocksSync(scheduleId)
            val newId = scheduleDao.insertSchedule(WeeklyScheduleEntity(0L, trimmed, false))
            blocks.forEach { block ->
                scheduleDao.insertBlock(
                    ScheduleBlockEntity(0L, newId, block.dayOfWeek, block.subjectId, block.targetMinutes, block.startTimeMinutes, block.sortOrder, block.topicId),
                )
            }
            newId
        }
    }

    override suspend fun deleteSchedule(scheduleId: Long) = scheduleDao.deleteSchedule(scheduleId)

    override suspend fun saveScheduleBlock(block: ScheduleBlock): Long {
        if (block.dayOfWeek !in 1..7) throw DomainValidationException("Dia da semana inválido.")
        if (block.targetMinutes !in 5..600) throw DomainValidationException("A duração do bloco deve ficar entre 5 e 600 minutos.")
        val order = if (block.id == 0L && block.sortOrder == 0) scheduleDao.nextSortOrder(block.scheduleId, block.dayOfWeek) else block.sortOrder
        val entity = ScheduleBlockEntity(
            block.id, block.scheduleId, block.dayOfWeek, block.subjectId,
            block.targetMinutes, block.startTimeMinutes?.coerceIn(0, 1439), order, block.topicId,
        )
        return if (block.id == 0L) scheduleDao.insertBlock(entity) else {
            scheduleDao.updateBlock(entity)
            block.id
        }
    }

    override suspend fun deleteScheduleBlock(blockId: Long) = scheduleDao.deleteBlock(blockId)

    // Sessions, Metrics & Reviews (delegated)
    override fun observeSessions(range: DateRange?): Flow<List<StudySession>> =
        helper.observeSessions(range)

    override suspend fun getSessionsPage(
        range: DateRange?,
        subjectId: Long?,
        cursorMillis: Long?,
        cursorId: Long?,
        limit: Int,
    ): List<StudySession> = helper.getSessionsPage(range, subjectId, cursorMillis, cursorId, limit)

    override fun observeTodayStats(): Flow<Pair<Int, Int>> = helper.observeTodayStats()
    override fun observePendingPostSummarySession(): Flow<StudySession?> = helper.observePendingPostSummarySession()
    override suspend fun recordSessionAndAdvance(session: StudySession): Long = helper.recordSessionAndAdvanceIdempotent(session).sessionId
    override suspend fun recordSessionAndAdvanceIdempotent(session: StudySession): PostSessionResult = helper.recordSessionAndAdvanceIdempotent(session)
    override suspend fun markPostSummaryCompleted(sessionId: Long, notes: String?) = helper.markPostSummaryCompleted(sessionId, notes)
    override suspend fun dismissPostSummaryPermanently(sessionId: Long) = helper.dismissPostSummaryPermanently(sessionId)
    override suspend fun updateSessionNotes(sessionId: Long, notes: String) = helper.updateSessionNotes(sessionId, notes)
    override suspend fun deleteSession(sessionId: Long) = helper.deleteSession(sessionId)
    override suspend fun computeMetrics(period: MetricsPeriod): StudyMetrics = helper.computeMetrics(period)
    override fun observeMetricsInvalidation(): Flow<Unit> = helper.observeMetricsInvalidation()

    override fun observeReviewTasks(): Flow<List<ReviewTask>> = helper.observeReviewTasks()
    override fun observePendingReviewTasks(): Flow<List<ReviewTask>> = helper.observePendingReviewTasks()
    override fun observePendingDueDaysForTopic(topicId: Long): Flow<Set<Long>> = helper.observePendingDueDaysForTopic(topicId)
    override fun observeTopicReviewSummaries(todayEpochDay: Long): Flow<List<TopicReviewSummary>> = helper.observeTopicReviewSummaries(todayEpochDay)
    override fun observeReviewTasksForTopic(topicId: Long): Flow<List<ReviewTask>> = helper.observeReviewTasksForTopic(topicId)
    override fun observePendingReviewsCount(upToEpochDay: Long): Flow<Int> = helper.observePendingReviewsCount(upToEpochDay)
    override suspend fun saveSelectedReviews(
        topicId: Long,
        drafts: List<ScheduledReviewDraft>,
        sourceSessionId: Long?,
    ): Int = helper.saveSelectedReviews(topicId, drafts, sourceSessionId)

    override suspend fun updateTopicReviewIntervals(topicId: Long, intervals: List<Int>): String {
        val normalizedCsv = ReviewSequenceCalculator.formatIntervalsCsv(intervals)
        topicDao.updateReviewIntervals(topicId, normalizedCsv)
        return normalizedCsv
    }

    override suspend fun countPendingReviewsForTopic(topicId: Long): Int =
        helper.countPendingReviewsForTopic(topicId)

    override suspend fun backfillEmptyTopicReviewIntervals(effectiveCsv: String): Int {
        val resolved = ReviewSequenceCalculator.resolveMigratedIntervalsCsv(effectiveCsv)
        return db.withTransaction {
            topicDao.backfillEmptyReviewIntervals(resolved)
        }
    }

    override suspend fun completeReviewTask(taskId: Long) = helper.completeReviewTask(taskId)
    override suspend fun snoozeReviewTask(taskId: Long, days: Int) = helper.snoozeReviewTask(taskId, days)
    override suspend fun skipReviewTask(taskId: Long) = helper.skipReviewTask(taskId)
    override suspend fun deleteReviewTask(taskId: Long) = helper.deleteReviewTask(taskId)
    override suspend fun getPendingReviewsCountSync(upToEpochDay: Long): Int = helper.getPendingReviewsCountSync(upToEpochDay)

    // Blocker Rules
    override fun observeBlockRules(): Flow<List<BlockRule>> =
        blockRuleDao.observeAll().map { rows -> rows.map { it.toDomain() } }

    override suspend fun addBlockRule(targetType: BlockTargetType, rawIdentifier: String, label: String): Long {
        val identifier = when (targetType) {
            BlockTargetType.APP_PACKAGE -> rawIdentifier.trim().ifEmpty {
                throw DomainValidationException("Pacote do aplicativo inválido.")
            }
            BlockTargetType.WEBSITE_DOMAIN -> {
                val normalized = DomainNormalizer.normalizeDomain(rawIdentifier)
                if (!DomainNormalizer.isValidDomain(normalized)) {
                    throw DomainValidationException("Informe um domínio válido, como instagram.com ou youtube.com.")
                }
                normalized
            }
        }
        val display = label.trim().ifEmpty { identifier }
        return try {
            blockRuleDao.insert(BlockRuleEntity(targetType = targetType, identifier = identifier, displayLabel = display, isEnabled = true))
        } catch (_: SQLiteConstraintException) {
            throw DomainValidationException("Este item já está cadastrado nas regras de bloqueio.")
        }
    }

    override suspend fun toggleBlockRule(ruleId: Long, enabled: Boolean) = blockRuleDao.setEnabled(ruleId, enabled)
    override suspend fun deleteBlockRule(ruleId: Long) = blockRuleDao.deleteById(ruleId)
    override suspend fun getEnabledBlockRulesSync(): List<BlockRule> = blockRuleDao.getEnabledSync().map { it.toDomain() }
}
