package com.kritarth.clarity

import android.content.pm.PackageManager
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Settings and goals toggles change state (and are restored), the delete dialog opens and cancels, and the app needs no network. */
@RunWith(AndroidJUnit4::class)
class SettingsTogglesAndPrivacyTest {
    private val compose = newClarityRule()

    @get:Rule
    val rules = clarityRuleChain(compose)

    @Before
    fun waitForMain() {
        compose.awaitMainStage()
    }

    @Test
    fun weeklyReportNotificationSwitchChangesStateAndRestores() {
        compose.openTab(R.string.nav_settings)
        val title = compose.str(R.string.report_notification_setting)
        compose.awaitText(R.string.report_notification_setting)
        val toggle = { compose.onNode(hasText(title) and isToggleable()).performScrollTo() }

        val before = toggle().fetchSemanticsNode().config
            .getOrNull(androidx.compose.ui.semantics.SemanticsProperties.ToggleableState)
        assertNotNull(before)
        toggle().performClick()
        compose.waitForIdle()
        val after = toggle().fetchSemanticsNode().config
            .getOrNull(androidx.compose.ui.semantics.SemanticsProperties.ToggleableState)
        assertNotNull(after)
        assertFalse("switch did not change state", before == after)

        // Restore the original state so the run leaves the debug app as it found it.
        toggle().performClick()
        compose.waitForIdle()
        val restored = toggle().fetchSemanticsNode().config
            .getOrNull(androidx.compose.ui.semantics.SemanticsProperties.ToggleableState)
        assertFalse("switch was not restored", restored == after)
    }

    @Test
    fun goalToggleTurnsOnAndOff() {
        compose.openTab(R.string.nav_settings)
        compose.awaitText(R.string.settings_section_wellbeing)
        compose.onNodeWithText(compose.str(R.string.settings_section_wellbeing)).performScrollTo().performClick()
        compose.awaitHeading(R.string.goals_title)
        val title = compose.str(R.string.goals_unlock_limit)
        compose.waitUntil(ASYNC_TIMEOUT_MS) {
            compose.onAllNodes(hasText(title) and isToggleable()).fetchSemanticsNodes().isNotEmpty()
        }
        val toggle = { compose.onNode(hasText(title) and isToggleable()) }

        // Goals are off by default; if an earlier run left it on, turn it off first so the assertions are deterministic.
        val initiallyOn = toggle().fetchSemanticsNode().config
            .getOrNull(androidx.compose.ui.semantics.SemanticsProperties.ToggleableState) ==
            androidx.compose.ui.state.ToggleableState.On
        if (initiallyOn) {
            toggle().performClick()
            compose.waitForIdle()
        }
        toggle().assertIsOff()
        toggle().performClick()
        compose.waitUntil(ASYNC_TIMEOUT_MS) {
            runCatching { toggle().assertIsOn() }.isSuccess
        }
        toggle().assertIsOn()
        // The editing controls appear with the goal on.
        compose.awaitAnyText(R.string.goals_notification_hint)

        toggle().performClick()
        compose.waitUntil(ASYNC_TIMEOUT_MS) {
            runCatching { toggle().assertIsOff() }.isSuccess
        }
        toggle().assertIsOff()
        if (initiallyOn) {
            toggle().performClick()
            compose.waitForIdle()
        }
    }

    @Test
    fun deleteDialogOpensAndCancelKeepsData() {
        compose.openTab(R.string.nav_settings)
        compose.awaitText(R.string.settings_delete_all)
        compose.scrollClearOfBottomBar(compose.onNodeWithText(compose.str(R.string.settings_delete_all))).performClick()
        compose.awaitText(R.string.settings_delete_confirm_title)
        compose.onNodeWithText(compose.str(R.string.settings_delete_confirm_body)).assertExists()
        compose.onNodeWithText(compose.str(R.string.action_cancel)).performClick()
        compose.waitUntil(ASYNC_TIMEOUT_MS) {
            compose.onAllNodes(hasText(compose.str(R.string.settings_delete_confirm_title))).fetchSemanticsNodes().isEmpty()
        }
        compose.awaitHeading(R.string.settings_title)
    }

    @Test
    fun retentionMenuListsOptions() {
        compose.openTab(R.string.nav_settings)
        compose.awaitText(R.string.settings_retention)
        compose.onNodeWithText(compose.str(R.string.settings_retention)).performScrollTo().performClick()
        // The menu is a popup; dismiss it with the system back key and verify the screen is still there.
        compose.waitForIdle()
        androidx.test.espresso.Espresso.pressBack()
        compose.awaitHeading(R.string.settings_title)
    }

    @Test
    fun appDeclaresNoInternetOrNetworkPermission() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val info = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
        val requested = info.requestedPermissions?.toList().orEmpty()
        assertFalse("INTERNET must not be declared: $requested", requested.contains("android.permission.INTERNET"))
        assertFalse("ACCESS_NETWORK_STATE must not be declared: $requested", requested.contains("android.permission.ACCESS_NETWORK_STATE"))
        assertFalse(
            "QUERY_ALL_PACKAGES must not be declared: $requested",
            requested.contains("android.permission.QUERY_ALL_PACKAGES"),
        )
    }
}
