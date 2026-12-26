package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.io.InputStream
import java.io.OutputStream
import com.example.EditalFocoApp
import com.example.data.AppDatabase
import com.example.domain.ActivityType
import com.example.domain.BlockRule
import com.example.domain.BlockTargetType
import com.example.domain.BlockerPermissionStatus
import com.example.domain.CycleItem
import com.example.domain.DateRange
import com.example.domain.DateUtils
import com.example.domain.DomainValidationException
import com.example.domain.InstalledAppInfo
import com.example.domain.MetricsPeriod
import com.example.domain.PomodoroConfig
import com.example.domain.PomodoroState
import com.example.domain.PomodoroTick
import com.example.domain.ReviewMigrationState
import com.example.domain.ReviewTask
import com.example.domain.ScheduleBlock
import com.example.domain.ScheduledReviewDraft
import com.example.domain.SessionContext
import com.example.domain.SessionMode
import com.example.domain.StudyCycle
import com.example.domain.StudyMetrics
import com.example.domain.StudySession
import com.example.domain.Subject
import com.example.domain.ThemeMode
import com.example.domain.Topic
import com.example.domain.TopicReviewSummary
import com.example.domain.TopicStatus
import com.example.domain.UserSettings
import com.example.domain.WeeklySchedule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class InstalledAppsUiState(
    val apps: List<InstalledAppInfo> = emptyList(),
    val isLoading: Boolean = false,
    val hasLoaded: Boolean = false,
)

data class SessionHistoryState(
    val items: List<StudySession> = emptyList(),
    val isInitialLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val hasMore: Boolean = false,
    val filterSubjectId: Long? = null,
    val cursorMillis: Long? = null,
    val cursorId: Long? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val container = (application as EditalFocoApp).container
    private val repo = container.repository
    private val settingsStore = container.settingsDataStore
    private val backupManager = container.backupManager
    private val timer = container.pomodoroController
    private val blocker = container.blockerCoordinator

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    val settings: StateFlow<UserSettings> = settingsStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserSettings())

    val pomodoroState: StateFlow<PomodoroState> = timer.state
    val timerTick: StateFlow<PomodoroTick> = timer.tick

    val subjects: StateFlow<List<Subject>> = repo.observeSubjects(includeArchived = false)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val allTopics: StateFlow<List<Topic>> = repo.observeAllTopics()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val activityTypes: StateFlow<List<ActivityType>> = repo.observeActivityTypes(onlyActive = false)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val cycles: StateFlow<List<StudyCycle>> = repo.observeCycles()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val activeCycle: StateFlow<StudyCycle?> = repo.observeActiveCycle()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val activeCycleItems: StateFlow<List<CycleItem>> = activeCycle
        .flatMapLatest { cycle -> if (cycle == null) flowOf(emptyList()) else repo.observeCycleItems(cycle.id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val schedules: StateFlow<List<WeeklySchedule>> = repo.observeSchedules()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val activeSchedule: StateFlow<WeeklySchedule?> = repo.observeActiveSchedule()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val activeScheduleBlocks: StateFlow<List<ScheduleBlock>> = activeSchedule
        .flatMapLatest { sch -> if (sch == null) flowOf(emptyList()) else repo.observeScheduleBlocks(sch.id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val pendingReviewsTodayCount: StateFlow<Int> = repo.observePendingReviewsCount(DateUtils.todayEpochDay())
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val pendingReviewSessionUid: StateFlow<String?> = settingsStore.pendingReviewSessionUidFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    // Temporary in-memory suppression so closing PostSessionSheet via X/Back/"Agora não" doesn't loop
    // while keeping pending_post_summary = 1 in Room for recovery on the next app launch.
    private val _dismissedTempPostSummaryIds = MutableStateFlow<Set<Long>>(emptySet())

    val pendingPostSummarySession: StateFlow<StudySession?> = combine(
        repo.observePendingPostSummarySession(),
        _dismissedTempPostSummaryIds,
    ) { pending, suppressed ->
        if (pending != null && pending.id !in suppressed) pending else null
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val blockRules: StateFlow<List<BlockRule>> = repo.observeBlockRules()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val blockerStatus: StateFlow<BlockerPermissionStatus> = blocker.permissionStatus
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BlockerPermissionStatus())

    private val _selectedMetricsPeriod = MutableStateFlow(MetricsPeriod.DAYS_7)
    val selectedMetricsPeriod: StateFlow<MetricsPeriod> = _selectedMetricsPeriod.asStateFlow()

    private val _metrics = MutableStateFlow(StudyMetrics())
    val metrics: StateFlow<StudyMetrics> = _metrics.asStateFlow()

    private val _sessionHistory = MutableStateFlow(SessionHistoryState())
    val sessionHistory: StateFlow<SessionHistoryState> = _sessionHistory.asStateFlow()

    private val _reviewMigrationState = MutableStateFlow(ReviewMigrationState.PENDING)
    val reviewMigrationState: StateFlow<ReviewMigrationState> = _reviewMigrationState.asStateFlow()

    private val _installedAppsState = MutableStateFlow(InstalledAppsUiState())
    val installedAppsState: StateFlow<InstalledAppsUiState> = _installedAppsState.asStateFlow()

    private var metricsJob: Job? = null
    private var metricsGeneration: Long = 0L
    private var historyJob: Job? = null
    private var historyGeneration: Long = 0L
    private var installedAppsJob: Job? = null

    init {
        retryReviewIntervalsMigration()
        viewModelScope.launch {
            var isInitialEmission = true
            repo.observeMetricsInvalidation()
                .conflate()
                .collect {
                    refreshMetrics()
                    if (!isInitialEmission || historyGeneration == 0L) {
                        reloadSessionHistory(showLoading = _sessionHistory.value.items.isEmpty())
                    }
                    isInitialEmission = false
                }
        }
    }

    fun retryReviewIntervalsMigration() {
        _reviewMigrationState.value = ReviewMigrationState.PENDING
        viewModelScope.launch(Dispatchers.IO) {
            try {
                AppDatabase.runV5ReviewIntervalsBackfill(container.database, settingsStore)
                _reviewMigrationState.value = ReviewMigrationState.COMPLETED
            } catch (_: Exception) {
                _reviewMigrationState.value = ReviewMigrationState.FAILED
            }
        }
    }

    fun observeCycleItems(cycleId: Long) = repo.observeCycleItems(cycleId)
    fun observeScheduleBlocks(scheduleId: Long) = repo.observeScheduleBlocks(scheduleId)
    fun observeTopics(subjectId: Long) = repo.observeTopics(subjectId)

    // Timer controls
    fun selectTimerMode(mode: SessionMode) = timer.selectMode(mode)
    fun confirmModeSwitch(targetMode: SessionMode) = timer.confirmModeSwitch(targetMode)
    fun confirmSkipFocus() = timer.confirmSkipFocus()
    fun hasActiveOrIncompleteFocus(): Boolean = timer.hasActiveOrIncompleteFocus()
    fun currentElapsedFocusedSeconds(): Int = timer.currentElapsedFocusedSeconds()
    fun toggleTimerPlayPause() = timer.togglePlayPause()
    fun skipTimerStage() = timer.skipCurrent()
    fun stopTimer() = timer.stopAndRecord()
    fun dismissFinishedBanner() = timer.dismissFinishedBanner()
    fun updateSessionContext(ctx: SessionContext) = timer.updateContext(ctx)
    fun startSessionWithContext(ctx: SessionContext, mode: SessionMode = SessionMode.FOCUS) =
        timer.startWithContext(ctx, mode)

    // Post-session summary lifecycle (pending_post_summary)
    fun suppressPostSummaryTemporarily(sessionId: Long) {
        _dismissedTempPostSummaryIds.update { it + sessionId }
    }

    fun concludePostSummary(sessionId: Long, notes: String?) = runSafe("Resumo salvo.") {
        repo.markPostSummaryCompleted(sessionId, notes)
        settingsStore.setPendingReviewSessionUid(null)
        _dismissedTempPostSummaryIds.update { it - sessionId }
    }

    fun dismissPostSummaryPermanently(sessionId: Long) = runSafe {
        repo.dismissPostSummaryPermanently(sessionId)
        settingsStore.setPendingReviewSessionUid(null)
        _dismissedTempPostSummaryIds.update { it - sessionId }
    }

    fun clearPendingReviewRequest() = runSafe {
        settingsStore.setPendingReviewSessionUid(null)
    }

    private fun runSafe(successMessage: String? = null, block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
                if (successMessage != null) _messages.tryEmit(successMessage)
            } catch (e: DomainValidationException) {
                _messages.tryEmit(e.message ?: "Verifique os dados informados.")
            } catch (e: Exception) {
                _messages.tryEmit(e.message ?: "Não foi possível concluir a operação.")
            }
        }
    }

    // Subjects & Topics
    fun saveSubject(subject: Subject, onSaved: ((Long) -> Unit)? = null) = runSafe("Disciplina salva.") {
        val id = repo.saveSubject(subject)
        onSaved?.invoke(id)
    }
    fun archiveSubject(id: Long, archived: Boolean) =
        runSafe(if (archived) "Disciplina arquivada." else "Disciplina restaurada.") {
            repo.archiveSubject(id, archived)
        }
    fun deleteSubject(
        id: Long,
        onSuccess: (() -> Unit)? = null,
        onInUse: ((String) -> Unit)? = null,
    ) {
        viewModelScope.launch {
            try {
                repo.deleteSubject(id)
                _messages.tryEmit("Disciplina excluída.")
                onSuccess?.invoke()
            } catch (e: DomainValidationException) {
                val msg = e.message ?: "Esta disciplina está em uso."
                if (onInUse != null) onInUse(msg) else _messages.tryEmit(msg)
            } catch (e: Exception) {
                _messages.tryEmit(e.message ?: "Não foi possível excluir a disciplina.")
            }
        }
    }
    fun saveTopic(topic: Topic) = runSafe("Assunto salvo.") { repo.saveTopic(topic) }
    fun updateTopicStatus(topicId: Long, status: TopicStatus) = runSafe {
        repo.updateTopicStatus(topicId, status)
    }
    fun deleteTopic(topicId: Long) = runSafe("Assunto excluído.") { repo.deleteTopic(topicId) }

    // Activity Types (RN012)
    fun saveActivityType(type: ActivityType) = runSafe("Atividade salva.") { repo.saveActivityType(type) }
    fun renameActivityType(id: Long, newName: String) = runSafe("Atividade renomeada.") {
        repo.renameActivityType(id, newName)
    }
    fun setActivityTypeActive(id: Long, active: Boolean) = runSafe { repo.setActivityTypeActive(id, active) }
    fun deleteActivityType(id: Long) = runSafe("Tipo de atividade excluído.") { repo.deleteActivityType(id) }

    // Cycles
    fun saveCycle(cycle: StudyCycle, activate: Boolean = false) = runSafe("Ciclo salvo.") {
        val id = repo.saveCycle(cycle.copy(isActive = cycle.isActive || activate))
        if (activate) repo.setActiveCycle(id)
    }
    fun setActiveCycle(cycleId: Long) = runSafe("Ciclo definido como ativo.") { repo.setActiveCycle(cycleId) }
    fun duplicateCycle(cycleId: Long, newName: String) = runSafe("Ciclo duplicado.") {
        repo.duplicateCycle(cycleId, newName)
    }
    fun deleteCycle(cycleId: Long) = runSafe("Ciclo excluído.") { repo.deleteCycle(cycleId) }
    fun saveCycleItem(item: CycleItem) = runSafe("Item do ciclo salvo.") { repo.saveCycleItem(item) }
    fun deleteCycleItem(itemId: Long) = runSafe("Item removido do ciclo.") { repo.deleteCycleItem(itemId) }
    fun moveCycleItem(cycleId: Long, itemId: Long, direction: Int) = runSafe {
        repo.moveCycleItem(cycleId, itemId, direction)
    }

    // Schedules
    fun saveSchedule(schedule: WeeklySchedule, activate: Boolean = false) = runSafe("Agenda salva.") {
        val id = repo.saveSchedule(schedule.copy(isActive = schedule.isActive || activate))
        if (activate) repo.setActiveSchedule(id)
    }
    fun setActiveSchedule(scheduleId: Long) = runSafe("Agenda definida como ativa.") {
        repo.setActiveSchedule(scheduleId)
    }
    fun duplicateSchedule(scheduleId: Long, newName: String) = runSafe("Agenda duplicada.") {
        repo.duplicateSchedule(scheduleId, newName)
    }
    fun deleteSchedule(scheduleId: Long) = runSafe("Agenda excluída.") { repo.deleteSchedule(scheduleId) }
    fun saveScheduleBlock(block: ScheduleBlock) = runSafe("Bloco salvo na agenda.") { repo.saveScheduleBlock(block) }
    fun deleteScheduleBlock(blockId: Long) = runSafe("Bloco removido.") { repo.deleteScheduleBlock(blockId) }

    // Reviews (per-topic v5 intervals or manual dates)
    fun observePendingReviewTasks(): Flow<List<ReviewTask>> = repo.observePendingReviewTasks()
    fun observePendingDueDaysForTopic(topicId: Long): Flow<Set<Long>> = repo.observePendingDueDaysForTopic(topicId)
    fun observeTopicReviewSummaries(todayEpochDay: Long): Flow<List<TopicReviewSummary>> = repo.observeTopicReviewSummaries(todayEpochDay)
    fun observeReviewTasksForTopic(topicId: Long): Flow<List<ReviewTask>> = repo.observeReviewTasksForTopic(topicId)

    fun updateTopicReviewIntervals(
        topicId: Long,
        intervals: List<Int>,
        onDone: ((String) -> Unit)? = null,
    ) = runSafe {
        val savedCsv = repo.updateTopicReviewIntervals(topicId, intervals)
        _messages.tryEmit(
            if (savedCsv.isEmpty()) "Intervalos do assunto removidos."
            else "Intervalos do assunto salvos.",
        )
        onDone?.invoke(savedCsv)
    }

    fun saveSelectedReviews(
        topicId: Long,
        drafts: List<ScheduledReviewDraft>,
        sourceSessionId: Long? = null,
        onDone: (() -> Unit)? = null,
    ) = runSafe {
        val count = repo.saveSelectedReviews(topicId, drafts, sourceSessionId)
        if (count == 0) {
            _messages.tryEmit("Essas datas já possuem revisão pendente para este assunto.")
        } else {
            _messages.tryEmit("$count revisão(ões) programada(s).")
        }
        onDone?.invoke()
    }
    fun completeReviewTask(taskId: Long) = runSafe("Revisão concluída.") { repo.completeReviewTask(taskId) }
    fun snoozeReviewTask(taskId: Long, days: Int) = runSafe("Revisão adiada.") { repo.snoozeReviewTask(taskId, days) }
    fun skipReviewTask(taskId: Long) = runSafe("Revisão ignorada.") { repo.skipReviewTask(taskId) }
    fun deleteReviewTask(taskId: Long) = runSafe("Revisão excluída.") { repo.deleteReviewTask(taskId) }

    // Sessions & Metrics
    fun selectMetricsPeriod(period: MetricsPeriod) {
        _selectedMetricsPeriod.value = period
        refreshMetrics()
        reloadSessionHistory(showLoading = true)
    }

    fun selectHistorySubjectFilter(subjectId: Long?) {
        if (_sessionHistory.value.filterSubjectId == subjectId) return
        _sessionHistory.update { it.copy(filterSubjectId = subjectId) }
        reloadSessionHistory(showLoading = true)
    }

    private fun periodToDateRange(period: MetricsPeriod): DateRange? {
        val today = DateUtils.todayEpochDay()
        return when (period) {
            MetricsPeriod.TODAY -> DateRange(DateUtils.startOfDayMillis(today), DateUtils.endOfDayMillis(today))
            MetricsPeriod.DAYS_7 -> DateRange(DateUtils.startOfDayMillis(today - 6), DateUtils.endOfDayMillis(today))
            MetricsPeriod.DAYS_30 -> DateRange(DateUtils.startOfDayMillis(today - 29), DateUtils.endOfDayMillis(today))
            MetricsPeriod.ALL -> null
        }
    }

    private fun reloadSessionHistory(showLoading: Boolean) {
        val range = periodToDateRange(_selectedMetricsPeriod.value)
        val subjectId = _sessionHistory.value.filterSubjectId
        val generation = ++historyGeneration
        historyJob?.cancel()
        if (showLoading) {
            _sessionHistory.value = SessionHistoryState(
                items = emptyList(),
                isInitialLoading = true,
                isLoadingMore = false,
                hasMore = false,
                filterSubjectId = subjectId,
            )
        } else {
            _sessionHistory.update { it.copy(isLoadingMore = false) }
        }
        historyJob = viewModelScope.launch(Dispatchers.IO) {
            // Fetch pageSize + 1 to know if another page exists without an extra query.
            val raw = repo.getSessionsPage(
                range = range,
                subjectId = subjectId,
                cursorMillis = null,
                cursorId = null,
                limit = SESSION_PAGE_SIZE + 1,
            )
            if (!isActive || generation != historyGeneration) return@launch
            val hasMore = raw.size > SESSION_PAGE_SIZE
            val page = if (hasMore) raw.take(SESSION_PAGE_SIZE) else raw
            val last = page.lastOrNull()
            _sessionHistory.value = SessionHistoryState(
                items = page,
                isInitialLoading = false,
                isLoadingMore = false,
                hasMore = hasMore,
                filterSubjectId = subjectId,
                cursorMillis = last?.startedAtMillis,
                cursorId = last?.id,
            )
        }
    }

    fun loadNextSessionsPage() {
        val current = _sessionHistory.value
        val cursorMillis = current.cursorMillis
        val cursorId = current.cursorId
        if (current.isInitialLoading || current.isLoadingMore || !current.hasMore ||
            cursorMillis == null || cursorId == null || historyJob?.isActive == true
        ) {
            return
        }
        val range = periodToDateRange(_selectedMetricsPeriod.value)
        val subjectId = current.filterSubjectId
        val generation = ++historyGeneration
        _sessionHistory.update { it.copy(isLoadingMore = true) }
        historyJob = viewModelScope.launch(Dispatchers.IO) {
            val raw = repo.getSessionsPage(
                range = range,
                subjectId = subjectId,
                cursorMillis = cursorMillis,
                cursorId = cursorId,
                limit = SESSION_PAGE_SIZE + 1,
            )
            if (!isActive || generation != historyGeneration) return@launch
            val hasMore = raw.size > SESSION_PAGE_SIZE
            val page = if (hasMore) raw.take(SESSION_PAGE_SIZE) else raw
            val last = page.lastOrNull()
            _sessionHistory.update { state ->
                val seenIds = state.items.asSequence().map { it.id }.toHashSet()
                val appended = page.filter { seenIds.add(it.id) }
                state.copy(
                    items = state.items + appended,
                    isInitialLoading = false,
                    isLoadingMore = false,
                    hasMore = hasMore,
                    cursorMillis = last?.startedAtMillis ?: state.cursorMillis,
                    cursorId = last?.id ?: state.cursorId,
                )
            }
        }
    }

    private fun refreshMetrics() {
        val period = _selectedMetricsPeriod.value
        val generation = ++metricsGeneration
        metricsJob?.cancel()
        metricsJob = viewModelScope.launch(Dispatchers.IO) {
            val computed = repo.computeMetrics(period)
            if (isActive && generation == metricsGeneration) {
                _metrics.value = computed
            }
        }
    }

    fun updateSessionNotes(sessionId: Long, notes: String) = runSafe("Anotação atualizada.") {
        repo.updateSessionNotes(sessionId, notes)
    }
    fun deleteSession(sessionId: Long) = runSafe("Sessão excluída.") { repo.deleteSession(sessionId) }

    // Blocker
    fun refreshBlockerStatus() {
        viewModelScope.launch { blocker.refreshStatus() }
    }
    fun ensureInstalledAppsLoaded() {
        val current = _installedAppsState.value
        if (current.hasLoaded || current.isLoading || installedAppsJob?.isActive == true) return
        refreshInstalledApps()
    }
    fun refreshInstalledApps() {
        installedAppsJob?.cancel()
        _installedAppsState.update { it.copy(isLoading = true) }
        installedAppsJob = viewModelScope.launch(Dispatchers.IO) {
            val loaded = try {
                blocker.queryLaunchableApps()
            } catch (_: Exception) {
                emptyList()
            }
            if (isActive) {
                _installedAppsState.value = InstalledAppsUiState(
                    apps = loaded,
                    isLoading = false,
                    hasLoaded = true,
                )
            }
        }
    }
    fun addBlockRule(type: BlockTargetType, identifier: String, label: String) =
        runSafe("Regra adicionada.") { repo.addBlockRule(type, identifier, label) }
    fun toggleBlockRule(ruleId: Long, enabled: Boolean) = runSafe { repo.toggleBlockRule(ruleId, enabled) }
    fun deleteBlockRule(ruleId: Long) = runSafe("Regra removida.") { repo.deleteBlockRule(ruleId) }
    fun setRedirectModeEnabled(enabled: Boolean) = runSafe { blocker.setRedirectModeEnabled(enabled) }

    // Settings
    fun updatePomodoroConfig(config: PomodoroConfig) = runSafe("Configurações do temporizador salvas.") {
        settingsStore.updatePomodoroConfig(config)
    }
    fun updateThemeMode(mode: ThemeMode) = runSafe { settingsStore.updateThemeMode(mode) }
    fun updateAutoEnableBlocker(enabled: Boolean) = runSafe { settingsStore.updateAutoEnableBlocker(enabled) }
    fun restoreSuggestedDefaults() = runSafe("Valores sugeridos restaurados.") {
        settingsStore.restoreSuggestedDefaults()
    }

    // Local JSON Backup & Restore (RF021 / P7 streaming)
    suspend fun exportBackupToStream(output: OutputStream) = backupManager.exportToStream(output)

    fun importBackupFromStream(openInput: () -> InputStream) = runSafe {
        val summary = backupManager.importFromStream(openInput)
        _messages.tryEmit(
            "Backup restaurado: ${summary.subjectsCount} disciplina(s), ${summary.topicsCount} assunto(s), ${summary.sessionsCount} sessão(ões).",
        )
    }

    fun notifyMessage(message: String) {
        _messages.tryEmit(message)
    }

    companion object {
        internal const val SESSION_PAGE_SIZE = 30
    }
}
