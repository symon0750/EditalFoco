package com.example

import android.app.Application
import com.example.blocker.AndroidBlockerCoordinator
import com.example.data.AppDatabase
import com.example.data.LocalBackupManager
import com.example.data.SettingsDataStore
import com.example.data.StudyRepositoryImpl
import com.example.domain.BlockerCoordinator
import com.example.domain.StudyRepository
import com.example.timer.FocusNotificationChannels
import com.example.timer.FocusNotificationDispatcher
import com.example.timer.PomodoroController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AppContainer(context: Application) {
    val database: AppDatabase = AppDatabase.build(context)
    val settingsDataStore: SettingsDataStore = SettingsDataStore(context)
    val backupManager: LocalBackupManager = LocalBackupManager(database, settingsDataStore, context.cacheDir)
    val repository: StudyRepository = StudyRepositoryImpl(database)
    val notificationDispatcher: FocusNotificationDispatcher = FocusNotificationDispatcher(context)
    val blockerCoordinator: BlockerCoordinator = AndroidBlockerCoordinator(context, repository, settingsDataStore)
    val pomodoroController: PomodoroController = PomodoroController(
        context = context,
        repository = repository,
        settingsStore = settingsDataStore,
        notifications = notificationDispatcher,
        blockerCoordinator = blockerCoordinator,
    )
}

class EditalFocoApp : Application() {
    lateinit var container: AppContainer
        private set

    fun hasContainer(): Boolean = ::container.isInitialized

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        FocusNotificationChannels.ensureCreated(this)
        container = AppContainer(this)
        appScope.launch {
            container.blockerCoordinator.refreshStatus()
        }
    }
}
