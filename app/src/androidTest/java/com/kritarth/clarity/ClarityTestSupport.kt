package com.kritarth.clarity

import android.Manifest
import androidx.annotation.StringRes
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runners.model.Statement
import androidx.test.ext.junit.rules.ActivityScenarioRule

/** How long async data (usage backfill, database reads) may take before a test fails. */
const val ASYNC_TIMEOUT_MS = 20_000L

typealias ClarityRule = AndroidComposeTestRule<ActivityScenarioRule<MainActivity>, MainActivity>

/** Grants the notification permission first so no system dialog steals focus from the toggles under test. */
fun clarityRuleChain(compose: ClarityRule): TestRule =
    RuleChain
        .outerRule(grantRule(Manifest.permission.POST_NOTIFICATIONS))
        .around(compose)

private fun grantRule(permission: String): TestRule = TestRule { base, _ ->
    object : Statement() {
        override fun evaluate() {
            val instrumentation = InstrumentationRegistry.getInstrumentation()
            instrumentation.uiAutomation.grantRuntimePermission(instrumentation.targetContext.packageName, permission)
            base.evaluate()
        }
    }
}

fun newClarityRule(): ClarityRule = createAndroidComposeRule<MainActivity>()

fun ClarityRule.str(@StringRes id: Int): String = activity.getString(id)

private val IsTab = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)
private val IsHeading = SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)

fun tabMatcher(label: String): SemanticsMatcher = IsTab and hasText(label)

fun headingMatcher(title: String): SemanticsMatcher = IsHeading and hasText(title)

/** Waits until the main stage is up (bottom bar visible), i.e. past splash, lock and onboarding. */
fun ClarityRule.awaitMainStage() {
    val today = str(R.string.nav_today)
    waitUntil(ASYNC_TIMEOUT_MS) { onAllNodes(tabMatcher(today)).fetchSemanticsNodes().isNotEmpty() }
}

fun ClarityRule.openTab(@StringRes labelRes: Int) {
    onNode(tabMatcher(str(labelRes))).performClick()
}

fun ClarityRule.awaitHeading(@StringRes titleRes: Int) {
    val title = str(titleRes)
    waitUntil(ASYNC_TIMEOUT_MS) { onAllNodes(headingMatcher(title)).fetchSemanticsNodes().isNotEmpty() }
}

fun ClarityRule.awaitAnyText(vararg ids: Int) {
    val texts = ids.map { str(it) }
    waitUntil(ASYNC_TIMEOUT_MS) {
        texts.any { onAllNodes(hasText(it, substring = true)).fetchSemanticsNodes().isNotEmpty() }
    }
}

fun ClarityRule.awaitText(@StringRes id: Int) = awaitAnyText(id)

fun ClarityRule.backButton(): SemanticsNodeInteraction = onNodeWithContentDescription(str(R.string.action_back))

/** Waits for a node whose content description contains the string resource (e.g. merged-semantics tiles). */
fun ClarityRule.awaitDescription(@StringRes id: Int) {
    val d = str(id)
    waitUntil(ASYNC_TIMEOUT_MS) {
        onAllNodes(hasContentDescription(d, substring = true)).fetchSemanticsNodes().isNotEmpty()
    }
}

/** Scrolls the node into view, then swipes the list up so the row clears the floating bottom bar overlay. */
fun ClarityRule.scrollClearOfBottomBar(node: SemanticsNodeInteraction): SemanticsNodeInteraction {
    node.performScrollTo()
    onAllNodes(hasScrollAction()).onFirst().performTouchInput {
        swipeUp(startY = bottom * 0.5f, endY = top + height * 0.2f)
    }
    waitForIdle()
    return node
}

fun ClarityRule.awaitBackButton() {
    val d = str(R.string.action_back)
    waitUntil(ASYNC_TIMEOUT_MS) { onAllNodes(hasContentDescription(d)).fetchSemanticsNodes().isNotEmpty() }
}
