package com.example.blocker

import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import androidx.core.app.NotificationCompat
import com.example.EditalFocoApp
import com.example.R
import com.example.domain.BlockTargetType
import com.example.timer.FocusNotificationChannels
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Layers 1-3: Foreground app detection via UsageStatsManager.queryEvents,
 * heads-up warning notification, and optional FocusRedirectActivity when the user
 * explicitly grants SYSTEM_ALERT_WINDOW and enables Redirect Mode.
 */
class FocusGuardService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var monitorJob: Job? = null
    private var lastAlertPackage: String? = null
    private var lastAlertTimestamp: Long = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        FocusNotificationChannels.ensureCreated(this)
        val notification = NotificationCompat.Builder(this, FocusNotificationChannels.BLOCKER)
            .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
            .setContentTitle(getString(R.string.notif_blocker_active_title))
            .setContentText(getString(R.string.notif_blocker_active_body))
            .setOngoing(true)
            .setContentIntent(FocusNotificationChannels.mainActivityIntent(this, "focus"))
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                FocusNotificationChannels.NOTIF_ID_BLOCKER_SERVICE,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            )
        } else {
            startForeground(FocusNotificationChannels.NOTIF_ID_BLOCKER_SERVICE, notification)
        }

        isRunning = true
        startMonitoring()
        return START_STICKY
    }

    private fun startMonitoring() {
        monitorJob?.cancel()
        monitorJob = serviceScope.launch {
            val app = applicationContext as? EditalFocoApp ?: return@launch
            val usageStats = getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
                ?: return@launch
            var lastQueryEnd = System.currentTimeMillis() - 3_000L

            while (isActive) {
                delay(1_200L)
                val now = System.currentTimeMillis()
                val blockedApps = app.container.repository.getEnabledBlockRulesSync()
                    .filter { it.targetType == BlockTargetType.APP_PACKAGE }
                    .associateBy { it.identifier }
                if (blockedApps.isEmpty()) {
                    lastQueryEnd = now
                    continue
                }

                val events = runCatching { usageStats.queryEvents(lastQueryEnd, now) }.getOrNull()
                lastQueryEnd = now
                if (events == null) continue

                val event = UsageEvents.Event()
                var foregroundPackage: String? = null
                while (events.hasNextEvent()) {
                    events.getNextEvent(event)
                    if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED) {
                        foregroundPackage = event.packageName
                    }
                }

                if (foregroundPackage != null && foregroundPackage != packageName) {
                    val rule = blockedApps[foregroundPackage]
                    if (rule != null) {
                        val cooldownPassed = foregroundPackage != lastAlertPackage || (now - lastAlertTimestamp) > 4_000L
                        if (cooldownPassed) {
                            lastAlertPackage = foregroundPackage
                            lastAlertTimestamp = now
                            lastBlockedLabel = rule.displayLabel

                            // Layer 2: Heads-up alert
                            app.container.notificationDispatcher.showDistractionAlert(rule.displayLabel)

                            // Layer 3: Active redirection only with explicit opt-in & overlay permission
                            val settings = app.container.settingsDataStore.getSettingsSync()
                            val canOverlay = Settings.canDrawOverlays(this@FocusGuardService)
                            if (settings.redirectModeEnabled && canOverlay) {
                                val timerState = app.container.pomodoroController.state.value
                                val redirectIntent = Intent(
                                    this@FocusGuardService,
                                    FocusRedirectActivity::class.java,
                                ).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                                    putExtra(FocusRedirectActivity.EXTRA_BLOCKED_LABEL, rule.displayLabel)
                                    putExtra(FocusRedirectActivity.EXTRA_REMAINING_MILLIS, timerState.remainingMillis)
                                    timerState.context.subjectName?.let {
                                        putExtra(FocusRedirectActivity.EXTRA_SUBJECT_NAME, it)
                                    }
                                }
                                runCatching { startActivity(redirectIntent) }
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        isRunning = false
        monitorJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "com.example.blocker.STOP_GUARD"

        @Volatile
        var isRunning: Boolean = false
            private set

        @Volatile
        var lastBlockedLabel: String? = null
            private set
    }
}
