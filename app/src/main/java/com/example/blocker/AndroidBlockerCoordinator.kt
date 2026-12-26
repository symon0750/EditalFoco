package com.example.blocker

import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.VpnService
import android.os.Build
import android.os.Process
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.example.data.SettingsDataStore
import com.example.domain.BlockTargetType
import com.example.domain.BlockerCoordinator
import com.example.domain.BlockerEnforcementMode
import com.example.domain.BlockerPermissionStatus
import com.example.domain.InstalledAppInfo
import com.example.domain.StudyRepository
import com.example.timer.FocusNotificationChannels
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object BlockerModeResolver {
    fun resolve(
        hasUsageStats: Boolean,
        hasOverlay: Boolean,
        hasVpnPermission: Boolean,
        redirectModeEnabled: Boolean,
        hasEnabledAppRules: Boolean,
        hasEnabledSiteRules: Boolean,
        otherVpnActive: Boolean,
    ): BlockerEnforcementMode {
        val canRunLocalVpn = hasVpnPermission && hasEnabledSiteRules && !otherVpnActive
        return when {
            hasUsageStats && redirectModeEnabled && hasOverlay && hasEnabledAppRules ->
                BlockerEnforcementMode.REDIRECT_ACTIVE
            hasUsageStats && !hasEnabledAppRules && canRunLocalVpn ->
                BlockerEnforcementMode.DNS_ONLY
            hasUsageStats && redirectModeEnabled && hasOverlay ->
                BlockerEnforcementMode.REDIRECT_ACTIVE
            hasUsageStats ->
                BlockerEnforcementMode.WARNING_ONLY
            canRunLocalVpn ->
                BlockerEnforcementMode.DNS_ONLY
            else ->
                BlockerEnforcementMode.OFF
        }
    }
}

class AndroidBlockerCoordinator(
    private val context: Context,
    private val repository: StudyRepository,
    private val settingsStore: SettingsDataStore,
) : BlockerCoordinator {

    private val _permissionStatus = MutableStateFlow(BlockerPermissionStatus())
    override val permissionStatus: StateFlow<BlockerPermissionStatus> = _permissionStatus.asStateFlow()

    override suspend fun refreshStatus() {
        val usage = hasUsageStatsPermission()
        val overlay = Settings.canDrawOverlays(context)
        val vpn = VpnService.prepare(context) == null
        val notif = FocusNotificationChannels.canPostNotifications(context)
        val privateDns = detectPrivateDnsConflict()
        val otherVpn = detectOtherVpnActive()
        val settings = settingsStore.getSettingsSync()
        val rules = runCatching { repository.getEnabledBlockRulesSync() }.getOrDefault(emptyList())
        val hasAppRules = rules.any { it.targetType == BlockTargetType.APP_PACKAGE }
        val hasSiteRules = rules.any { it.targetType == BlockTargetType.WEBSITE_DOMAIN }

        val mode = BlockerModeResolver.resolve(
            hasUsageStats = usage,
            hasOverlay = overlay,
            hasVpnPermission = vpn,
            redirectModeEnabled = settings.redirectModeEnabled,
            hasEnabledAppRules = hasAppRules,
            hasEnabledSiteRules = hasSiteRules,
            otherVpnActive = otherVpn,
        )

        val cm = context.getSystemService(ConnectivityManager::class.java)
        val dnsList = if (LocalDnsVpnService.activeUpstreamServers.isNotEmpty()) {
            LocalDnsVpnService.activeUpstreamServers
        } else {
            DnsUpstreamResolver.readSystemDnsServers(cm).mapNotNull { it.hostAddress }
        }

        _permissionStatus.value = BlockerPermissionStatus(
            hasUsageStatsAccess = usage,
            hasOverlayPermission = overlay,
            hasVpnPermission = vpn,
            hasPostNotifications = notif,
            hasPrivateDnsConflict = privateDns,
            otherVpnActive = otherVpn,
            isServiceRunning = FocusGuardService.isRunning,
            isVpnRunning = LocalDnsVpnService.isRunning,
            enforcementMode = mode,
            lastBlockedLabel = FocusGuardService.lastBlockedLabel ?: LocalDnsVpnService.lastBlockedDomain,
            activeDnsServers = dnsList,
        )
    }

    override suspend fun activateDuringFocus() {
        val rules = repository.getEnabledBlockRulesSync()
        val hasApps = rules.any { it.targetType == BlockTargetType.APP_PACKAGE }
        val hasSites = rules.any { it.targetType == BlockTargetType.WEBSITE_DOMAIN }
        val otherVpn = detectOtherVpnActive()

        if (hasApps && hasUsageStatsPermission()) {
            val intent = Intent(context, FocusGuardService::class.java)
            runCatching { ContextCompat.startForegroundService(context, intent) }
        }
        if (hasSites && VpnService.prepare(context) == null && !otherVpn) {
            val intent = Intent(context, LocalDnsVpnService::class.java)
            runCatching { ContextCompat.startForegroundService(context, intent) }
        }
        refreshStatus()
    }

    override suspend fun deactivate() {
        if (FocusGuardService.isRunning) {
            val stopGuard = Intent(context, FocusGuardService::class.java).apply {
                action = FocusGuardService.ACTION_STOP
            }
            runCatching { context.startService(stopGuard) }
        }
        if (LocalDnsVpnService.isRunning) {
            val stopVpn = Intent(context, LocalDnsVpnService::class.java).apply {
                action = LocalDnsVpnService.ACTION_STOP
            }
            runCatching { context.startService(stopVpn) }
        }
        refreshStatus()
    }

    override suspend fun setRedirectModeEnabled(enabled: Boolean) {
        settingsStore.updateRedirectModeEnabled(enabled)
        refreshStatus()
    }

    override fun queryLaunchableApps(): List<InstalledAppInfo> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolves = runCatching { pm.queryIntentActivities(intent, 0) }.getOrDefault(emptyList())
        return resolves
            .mapNotNull { info ->
                val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                if (pkg == context.packageName) return@mapNotNull null
                val label = info.loadLabel(pm)?.toString()?.trim().orEmpty().ifEmpty { pkg }
                InstalledAppInfo(packageName = pkg, appLabel = label)
            }
            .distinctBy { it.packageName }
            .sortedBy { it.appLabel.lowercase() }
    }

    private fun hasUsageStatsPermission(): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName,
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName,
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    private fun detectPrivateDnsConflict(): Boolean {
        return runCatching {
            val mode = Settings.Global.getString(context.contentResolver, "private_dns_mode")
            mode == "hostname" || mode == "opportunistic"
        }.getOrDefault(false)
    }

    private fun detectOtherVpnActive(): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
        return runCatching {
            @Suppress("DEPRECATION")
            val vpnNetworks = cm.allNetworks.count { network ->
                cm.getNetworkCapabilities(network)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
            }
            if (LocalDnsVpnService.isRunning) vpnNetworks > 1 else vpnNetworks > 0
        }.getOrDefault(false)
    }
}
