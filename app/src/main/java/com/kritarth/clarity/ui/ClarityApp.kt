package com.kritarth.clarity.ui

import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.kritarth.clarity.appGraph
import com.kritarth.clarity.domain.repository.AppGraph
import com.kritarth.clarity.ui.components.BackdropState
import com.kritarth.clarity.ui.components.CIcon
import com.kritarth.clarity.ui.components.ClarityBackdrop
import com.kritarth.clarity.ui.components.ErrorCard
import com.kritarth.clarity.ui.components.GlassBottomBar
import com.kritarth.clarity.ui.components.GlassBudget
import com.kritarth.clarity.ui.components.LocalBackdrop
import com.kritarth.clarity.ui.components.LocalGlassBudget
import com.kritarth.clarity.ui.components.LocalHaptics
import com.kritarth.clarity.ui.components.LocalNoise
import com.kritarth.clarity.ui.components.SharedGlassOverlay
import com.kritarth.clarity.ui.components.SharedGlassState
import com.kritarth.clarity.ui.components.TabSpec
import com.kritarth.clarity.ui.components.rememberHaptics
import com.kritarth.clarity.ui.components.rememberNoiseTile
import com.kritarth.clarity.ui.screens.lock.LockScreen
import com.kritarth.clarity.ui.screens.lock.LockViewModel
import com.kritarth.clarity.ui.screens.lock.findFragmentActivity
import com.kritarth.clarity.ui.screens.onboarding.UsageAccessScreen
import com.kritarth.clarity.ui.screens.onboarding.openUsageAccessSettings
import com.kritarth.clarity.ui.screens.settings.SettingsScreen
import com.kritarth.clarity.ui.screens.settings.SettingsViewModel
import com.kritarth.clarity.ui.screens.sleep.SleepScreen
import com.kritarth.clarity.ui.screens.sleep.SleepViewModel
import com.kritarth.clarity.ui.screens.today.TodayScreen
import com.kritarth.clarity.ui.screens.today.TodayViewModel
import com.kritarth.clarity.ui.screens.trends.TrendsScreen
import com.kritarth.clarity.ui.screens.trends.TrendsViewModel
import com.kritarth.clarity.ui.theme.ClarityEasing
import com.kritarth.clarity.ui.theme.Dim
import com.kritarth.clarity.ui.theme.LocalClarityMotion
import com.kritarth.clarity.R

private const val ROUTE_TODAY = "today"
private const val ROUTE_TRENDS = "trends"
private const val ROUTE_SLEEP = "sleep"
private const val ROUTE_SETTINGS = "settings"

private val Tabs = listOf(
    TabSpec(ROUTE_TODAY, R.string.nav_today, CIcon.Today),
    TabSpec(ROUTE_TRENDS, R.string.nav_trends, CIcon.Trends),
    TabSpec(ROUTE_SLEEP, R.string.nav_sleep, CIcon.Sleep),
    TabSpec(ROUTE_SETTINGS, R.string.nav_settings, CIcon.Settings),
)

/**
 * Root composable: [backdrop] + the current stage (lock, onboarding, main tabs) recorded into one
 * layer, with the floating glass bottom bar drawn on top of it so it can blur the live content.
 */
@Composable
fun ClarityApp(rootViewModel: RootViewModel) {
    val ui by rootViewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val graph = remember(context) { context.appGraph }
    val density = LocalDensity.current
    val haptics = rememberHaptics()
    val noise = rememberNoiseTile()
    val backdropLayer = rememberGraphicsLayer()
    val contentLayer = rememberGraphicsLayer()
    val backdrop = remember(backdropLayer, density) {
        BackdropState(backdropLayer, with(density) { 48.dp.roundToPx() }.toFloat())
    }
    val budget = remember { GlassBudget() }
    val shared = remember { SharedGlassState() }
    val navController = rememberNavController()
    val motion = LocalClarityMotion.current

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { rootViewModel.onForegrounded() }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { rootViewModel.onBackgrounded() }
    SecureWindowEffect(secure = ui.lockEnabled || ui.locked)

    val backStack by navController.currentBackStackEntryAsState()
    val route = backStack?.destination?.route
    val selectedIndex = Tabs.indexOfFirst { it.route == route }.coerceAtLeast(0)
    val stage = ui.stage

    fun navigateTo(target: String) {
        navController.navigate(target) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    CompositionLocalProvider(
        LocalHaptics provides haptics,
        LocalBackdrop provides backdrop,
        LocalNoise provides noise,
        LocalGlassBudget provides budget,
    ) {
        Box(Modifier.fillMaxSize()) {
            Box(
                Modifier
                    .fillMaxSize()
                    .drawWithContent {
                        contentLayer.record { this@drawWithContent.drawContent() }
                        drawLayer(contentLayer)
                    },
            ) {
                ClarityBackdrop(backdrop)
                Crossfade(
                    targetState = stage,
                    animationSpec = tween(motion.ms(250), easing = ClarityEasing.Standard),
                    label = "stage",
                ) { current ->
                    when (current) {
                        Stage.Splash -> Box(Modifier.fillMaxSize())
                        Stage.Failed -> StartFailed(onRetry = rootViewModel::start)
                        Stage.Lock -> {
                            val lockViewModel: LockViewModel = viewModel(factory = LockViewModel.factory(graph))
                            LockScreen(lockViewModel)
                        }
                        Stage.Onboarding -> UsageAccessScreen(onOpenSettings = { openUsageAccessSettings(context) })
                        Stage.Main -> MainContent(
                            root = ui,
                            graph = graph,
                            navController = navController,
                            shared = shared,
                            rootViewModel = rootViewModel,
                            onOpenUsageSettings = { openUsageAccessSettings(context) },
                            onOpenSleep = { navigateTo(ROUTE_SLEEP) },
                        )
                    }
                }
            }

            SharedGlassOverlay(shared)

            AnimatedVisibility(
                visible = stage == Stage.Main,
                enter = fadeIn(tween(motion.ms(150))),
                exit = fadeOut(tween(motion.ms(150))),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .widthIn(max = Dim.contentMaxWidth + 32.dp)
                    .navigationBarsPadding()
                    .padding(horizontal = Dim.barMarginH)
                    .padding(bottom = Dim.barMarginBottom),
            ) {
                GlassBottomBar(
                    tabs = Tabs,
                    selectedIndex = selectedIndex,
                    onSelect = { index ->
                        if (index != selectedIndex) {
                            haptics.tabSelect()
                            shared.finish()
                            navigateTo(Tabs[index].route)
                        }
                    },
                    contentLayer = contentLayer,
                )
            }
        }
    }
}

@Composable
private fun MainContent(
    root: RootUi,
    graph: AppGraph,
    navController: androidx.navigation.NavHostController,
    shared: SharedGlassState,
    rootViewModel: RootViewModel,
    onOpenUsageSettings: () -> Unit,
    onOpenSleep: () -> Unit,
) {
    val motion = LocalClarityMotion.current
    val reveal = remember { Animatable(0f) }
    LaunchedEffect(Unit) { reveal.animateTo(1f, motion.unlockReveal) }
    val enterMs = if (motion.reduced) 90 else 250
    val exitMs = if (motion.reduced) 90 else 150
    val enterScale = if (motion.reduced) 1f else 0.98f

    NavHost(
        navController = navController,
        startDestination = ROUTE_TODAY,
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                val p = reveal.value
                val s = 1.04f - 0.04f * p
                scaleX = s
                scaleY = s
                alpha = p.coerceIn(0f, 1f)
            },
        enterTransition = {
            fadeIn(tween(enterMs, easing = ClarityEasing.EmphasizedDecelerate)) +
                scaleIn(tween(enterMs, easing = ClarityEasing.EmphasizedDecelerate), initialScale = enterScale)
        },
        exitTransition = { fadeOut(tween(exitMs, easing = ClarityEasing.EmphasizedAccelerate)) },
        popEnterTransition = {
            fadeIn(tween(enterMs, easing = ClarityEasing.EmphasizedDecelerate)) +
                scaleIn(tween(enterMs, easing = ClarityEasing.EmphasizedDecelerate), initialScale = enterScale)
        },
        popExitTransition = { fadeOut(tween(exitMs, easing = ClarityEasing.EmphasizedAccelerate)) },
    ) {
        composable(ROUTE_TODAY) {
            val viewModel: TodayViewModel = viewModel(factory = TodayViewModel.factory(graph))
            TodayScreen(
                viewModel = viewModel,
                root = root,
                shared = shared,
                onOpenUsageSettings = onOpenUsageSettings,
                onRetrySync = rootViewModel::retrySync,
                onOpenSleep = onOpenSleep,
                modifier = Modifier.fillMaxSize(),
            )
        }
        composable(ROUTE_TRENDS) {
            val viewModel: TrendsViewModel = viewModel(factory = TrendsViewModel.factory(graph))
            TrendsScreen(
                viewModel = viewModel,
                root = root,
                onOpenUsageSettings = onOpenUsageSettings,
                modifier = Modifier.fillMaxSize(),
            )
        }
        composable(ROUTE_SLEEP) {
            val viewModel: SleepViewModel = viewModel(factory = SleepViewModel.factory(graph))
            SleepScreen(
                viewModel = viewModel,
                root = root,
                shared = shared,
                onOpenUsageSettings = onOpenUsageSettings,
                modifier = Modifier.fillMaxSize(),
            )
        }
        composable(ROUTE_SETTINGS) {
            val viewModel: SettingsViewModel = viewModel(factory = SettingsViewModel.factory(graph))
            SettingsScreen(viewModel = viewModel, modifier = Modifier.fillMaxSize())
        }
    }
}

@Composable
private fun StartFailed(onRetry: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
    ) {
        ErrorCard(onRetry = onRetry, modifier = Modifier.widthIn(max = 420.dp))
    }
}

/** FLAG_SECURE keeps the app out of screenshots and the recents thumbnail while app lock is in use. */
@Composable
private fun SecureWindowEffect(secure: Boolean) {
    val context = LocalContext.current
    DisposableEffect(context, secure) {
        val window = context.findFragmentActivity()?.window
        if (secure) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        onDispose { }
    }
}
