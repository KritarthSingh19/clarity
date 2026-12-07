package com.kritarth.clarity

import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Launch, bottom-bar tabs, main content of each screen and back navigation. Assumes Usage Access is granted and app lock is off. */
@RunWith(AndroidJUnit4::class)
class NavigationAndContentTest {
    private val compose = newClarityRule()

    @get:Rule
    val rules = clarityRuleChain(compose)

    @Before
    fun waitForMain() {
        compose.awaitMainStage()
    }

    @Test
    fun appLaunchesAndShowsAllFourTabs() {
        listOf(R.string.nav_today, R.string.nav_trends, R.string.nav_sleep, R.string.nav_settings).forEach { id ->
            compose.onNode(tabMatcher(compose.str(id))).assertExists()
        }
        compose.onNode(tabMatcher(compose.str(R.string.nav_today))).assertIsSelected()
    }

    @Test
    fun todayShowsTitleAndMainContent() {
        compose.awaitHeading(R.string.today_title)
        compose.awaitAnyText(R.string.today_screen_time, R.string.today_unlocks, R.string.today_no_data)
    }

    @Test
    fun trendsTabOpensAndShowsContent() {
        compose.openTab(R.string.nav_trends)
        compose.awaitHeading(R.string.trends_title)
        compose.onNode(tabMatcher(compose.str(R.string.nav_trends))).assertIsSelected()
        compose.awaitText(R.string.trends_range_7)
        compose.awaitDescription(R.string.trends_avg_screen_time)
        // Switching the range works.
        compose.awaitText(R.string.trends_range_30)
        compose.onNodeWithText(compose.str(R.string.trends_range_30)).performClick()
        compose.waitForIdle()
        compose.awaitDescription(R.string.trends_avg_screen_time)
    }

    @Test
    fun sleepTabOpensAndShowsContent() {
        compose.openTab(R.string.nav_sleep)
        compose.awaitHeading(R.string.sleep_title)
        compose.onNode(tabMatcher(compose.str(R.string.nav_sleep))).assertIsSelected()
        compose.awaitAnyText(
            R.string.sleep_last_night,
            R.string.sleep_no_data,
            R.string.sleep_timeline_empty,
            R.string.wind_down_title,
            R.string.sleep_previous_nights,
        )
    }

    @Test
    fun settingsTabOpensAndShowsContent() {
        compose.openTab(R.string.nav_settings)
        compose.awaitHeading(R.string.settings_title)
        compose.onNode(tabMatcher(compose.str(R.string.nav_settings))).assertIsSelected()
        compose.awaitText(R.string.settings_app_lock)
        compose.onNodeWithText(compose.str(R.string.settings_retention)).performScrollTo().assertExists()
        compose.onNodeWithText(compose.str(R.string.settings_export_csv)).performScrollTo().assertExists()
        compose.onNodeWithText(compose.str(R.string.settings_delete_all)).performScrollTo().assertExists()
        compose.onNodeWithText(compose.str(R.string.settings_privacy_note)).performScrollTo().assertExists()
    }

    @Test
    fun returningToTodayTabWorks() {
        compose.openTab(R.string.nav_sleep)
        compose.awaitHeading(R.string.sleep_title)
        compose.openTab(R.string.nav_today)
        compose.awaitHeading(R.string.today_title)
        compose.onNode(tabMatcher(compose.str(R.string.nav_today))).assertIsSelected()
    }

    @Test
    fun goalsScreenOpensFromSettingsAndBackButtonReturns() {
        compose.openTab(R.string.nav_settings)
        compose.awaitText(R.string.settings_section_wellbeing)
        compose.onNodeWithText(compose.str(R.string.settings_section_wellbeing)).performScrollTo().performClick()
        compose.awaitHeading(R.string.goals_title)
        compose.awaitText(R.string.goals_screen_time_limit)
        compose.awaitText(R.string.goals_unlock_limit)
        compose.awaitBackButton()
        compose.backButton().performClick()
        compose.awaitHeading(R.string.settings_title)
    }

    @Test
    fun backupScreenOpensFromSettingsAndSystemBackReturns() {
        compose.openTab(R.string.nav_settings)
        compose.awaitText(R.string.backup_title)
        compose.onNodeWithText(compose.str(R.string.backup_title)).performScrollTo().performClick()
        compose.awaitHeading(R.string.backup_title)
        compose.awaitAnyText(R.string.backup_export, R.string.backup_restore)
        Espresso.pressBack()
        compose.awaitHeading(R.string.settings_title)
        assertFalse(compose.activity.isFinishing)
    }

    @Test
    fun weeklyReportOpensFromSettingsAndBackButtonReturns() {
        compose.openTab(R.string.nav_settings)
        compose.awaitText(R.string.report_open)
        compose.onNodeWithText(compose.str(R.string.report_open)).performScrollTo().performClick()
        compose.awaitHeading(R.string.report_title)
        compose.awaitBackButton()
        compose.backButton().performClick()
        compose.awaitHeading(R.string.settings_title)
    }

    @Test
    fun tapOnSettingsTabFromDetailReturnsToSettingsRoot() {
        compose.openTab(R.string.nav_settings)
        compose.awaitText(R.string.settings_section_wellbeing)
        compose.onNodeWithText(compose.str(R.string.settings_section_wellbeing)).performScrollTo().performClick()
        compose.awaitHeading(R.string.goals_title)
        compose.openTab(R.string.nav_settings)
        compose.awaitHeading(R.string.settings_title)
        assertTrue(compose.onAllNodesWithText(compose.str(R.string.goals_subtitle)).fetchSemanticsNodes().isEmpty())
    }
}
