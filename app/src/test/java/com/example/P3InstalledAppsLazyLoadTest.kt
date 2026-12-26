package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.domain.BlockerCoordinator
import com.example.domain.BlockerPermissionStatus
import com.example.domain.InstalledAppInfo
import com.example.ui.screens.blocker.AppPickerDialog
import com.example.ui.theme.EditalFocoTheme
import com.example.ui.viewmodel.MainViewModel
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class P3InstalledAppsLazyLoadTest {

    @get:Rule
    val composeRule = createComposeRule()

    private class CountingBlockerCoordinator(
        private val apps: List<InstalledAppInfo>,
    ) : BlockerCoordinator {
        val queryCount = AtomicInteger(0)
        override val permissionStatus: StateFlow<BlockerPermissionStatus> =
            MutableStateFlow(BlockerPermissionStatus()).asStateFlow()
        override suspend fun refreshStatus() = Unit
        override fun queryLaunchableApps(): List<InstalledAppInfo> {
            queryCount.incrementAndGet()
            return apps
        }
        override suspend fun activateDuringFocus() = Unit
        override suspend fun deactivate() = Unit
        override suspend fun setRedirectModeEnabled(enabled: Boolean) = Unit
    }

    @Test
    fun `MainViewModel does not query launchable apps on init caches first load and refreshes explicitly`() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<EditalFocoApp>()
        val expectedApps = listOf(
            InstalledAppInfo("com.example.instagram", "Instagram"),
            InstalledAppInfo("com.example.youtube", "YouTube"),
        )
        val fakeBlocker = CountingBlockerCoordinator(expectedApps)
        val container = app.container
        val field = AppContainer::class.java.getDeclaredField("blockerCoordinator").apply { isAccessible = true }
        val original = field.get(container)
        field.set(container, fakeBlocker)
        val vmStore = androidx.lifecycle.ViewModelStore()
        try {
            val vm = androidx.lifecycle.ViewModelProvider(
                vmStore,
                object : androidx.lifecycle.ViewModelProvider.Factory {
                    @Suppress("UNCHECKED_CAST")
                    override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T =
                        MainViewModel(app) as T
                },
            )[MainViewModel::class.java]
            shadowOf(android.os.Looper.getMainLooper()).idle()
            delay(100L)
            shadowOf(android.os.Looper.getMainLooper()).idle()

            assertEquals("queryLaunchableApps must NOT run in MainViewModel.init", 0, fakeBlocker.queryCount.get())
            assertFalse(vm.installedAppsState.value.hasLoaded)

            vm.ensureInstalledAppsLoaded()
            val deadline1 = System.currentTimeMillis() + 3_000L
            while (!vm.installedAppsState.value.hasLoaded && System.currentTimeMillis() < deadline1) {
                delay(20L)
            }
            assertEquals(1, fakeBlocker.queryCount.get())
            assertTrue(vm.installedAppsState.value.hasLoaded)
            assertFalse(vm.installedAppsState.value.isLoading)
            assertEquals(expectedApps, vm.installedAppsState.value.apps)

            // Re-opening picker reuses cache with zero redundant PackageManager calls
            vm.ensureInstalledAppsLoaded()
            vm.ensureInstalledAppsLoaded()
            delay(80L)
            assertEquals(1, fakeBlocker.queryCount.get())

            // Explicit refresh forces reload
            vm.refreshInstalledApps()
            val deadline2 = System.currentTimeMillis() + 3_000L
            while (fakeBlocker.queryCount.get() < 2 && System.currentTimeMillis() < deadline2) {
                delay(20L)
            }
            assertEquals(2, fakeBlocker.queryCount.get())
        } finally {
            vmStore.clear()
            field.set(container, original)
        }
    }

    @Test
    fun `AppPickerContent renders loading state`() {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            EditalFocoTheme {
                com.example.ui.screens.blocker.AppPickerContent(
                    installedApps = emptyList(),
                    isLoading = true,
                    onSelectApp = {},
                )
            }
        }
        composeRule.mainClock.advanceTimeBy(100L)
        composeRule.onNodeWithTag("app_picker_loading").assertIsDisplayed()
        composeRule.onNodeWithText("Carregando aplicativos...").assertIsDisplayed()
    }

    @Test
    fun `AppPickerContent renders empty state when device returns zero apps`() {
        composeRule.setContent {
            EditalFocoTheme {
                com.example.ui.screens.blocker.AppPickerContent(
                    installedApps = emptyList(),
                    isLoading = false,
                    onSelectApp = {},
                )
            }
        }
        composeRule.onNodeWithTag("app_picker_empty").assertIsDisplayed()
        composeRule.onNodeWithText("Nenhum aplicativo encontrado.").assertIsDisplayed()
    }

    @Test
    fun `AppPickerContent renders loaded apps filters search-empty and selects app`() {
        val selected = mutableListOf<InstalledAppInfo>()
        val apps = listOf(
            InstalledAppInfo("com.example.insta", "Instagram"),
            InstalledAppInfo("com.example.yt", "YouTube"),
        )
        composeRule.setContent {
            EditalFocoTheme {
                com.example.ui.screens.blocker.AppPickerContent(
                    installedApps = apps,
                    isLoading = false,
                    onSelectApp = { selected += it },
                )
            }
        }
        composeRule.onNodeWithTag("app_picker_list").assertIsDisplayed()
        composeRule.onNodeWithText("Instagram").performClick()
        assertEquals(listOf(apps[0]), selected)

        composeRule.onNodeWithTag("app_picker_search_input").performTextInput("zzzzzz")
        composeRule.onNodeWithTag("app_picker_search_empty").assertIsDisplayed()
    }
}
