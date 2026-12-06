package com.kritarth.clarity.ui.screens.lock

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.kritarth.clarity.R
import com.kritarth.clarity.ui.components.CIcon
import com.kritarth.clarity.ui.components.ClarityIcon
import com.kritarth.clarity.ui.components.GlassSurface
import com.kritarth.clarity.ui.components.LocalHaptics
import com.kritarth.clarity.ui.components.PillButton
import com.kritarth.clarity.ui.theme.ClarityType
import com.kritarth.clarity.ui.theme.LocalClarityColors
import com.kritarth.clarity.ui.theme.LocalClarityMotion
import kotlinx.coroutines.launch

/**
 * Lock screen: backdrop only, no app content is composed behind it. The system prompt opens once
 * automatically; the button opens it again after the user cancelled.
 */
@Composable
fun LockScreen(viewModel: LockViewModel, modifier: Modifier = Modifier) {
    val c = LocalClarityColors.current
    val motion = LocalClarityMotion.current
    val haptics = LocalHaptics.current
    val context = LocalContext.current
    val activity = context.findFragmentActivity()
    val scope = rememberCoroutineScope()
    var available by remember { mutableStateOf(Biometrics.isAvailable(context)) }
    var messageRes by remember { mutableStateOf<Int?>(null) }
    val shake = remember { Animatable(0f) }
    val promptTitle = stringResource(R.string.lock_prompt_title)
    val promptSubtitle = stringResource(R.string.lock_prompt_subtitle)

    val startPrompt: () -> Unit = {
        if (activity != null && Biometrics.isAvailable(context)) {
            messageRes = null
            Biometrics.authenticate(
                activity = activity,
                title = promptTitle,
                subtitle = promptSubtitle,
                onSuccess = {
                    haptics.confirm()
                    viewModel.onAuthenticated()
                },
                onFailedAttempt = {
                    haptics.reject()
                    messageRes = R.string.lock_failed
                    scope.launch {
                        shake.snapTo(6f)
                        shake.animateTo(0f, motion.shake)
                    }
                },
                onError = { code ->
                    if (!Biometrics.isUserCancel(code)) messageRes = R.string.error_generic
                },
            )
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { available = Biometrics.isAvailable(context) }
    LaunchedEffect(Unit) { startPrompt() }

    Column(
        modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        GlassSurface(
            Modifier
                .size(96.dp)
                .graphicsLayer { translationX = shake.value.dp.toPx() },
            radius = 48.dp,
            contentAlignment = Alignment.Center,
        ) {
            ClarityIcon(
                CIcon.Fingerprint,
                c.accent,
                size = 48.dp,
                contentDescription = stringResource(R.string.lock_icon_description),
            )
        }
        Spacer(Modifier.height(24.dp))
        Text(
            stringResource(R.string.lock_title),
            style = ClarityType.headline,
            color = c.ink,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(Modifier.height(24.dp))
        PillButton(
            text = stringResource(R.string.lock_unlock),
            onClick = startPrompt,
            height = 56.dp,
            icon = CIcon.Lock,
            enabled = available,
            modifier = Modifier.widthIn(min = 200.dp),
        )
        val shownMessage = messageRes
        if (!available || shownMessage != null) {
            Spacer(Modifier.height(16.dp))
            Text(
                text = stringResource(if (!available) R.string.lock_unavailable else shownMessage ?: R.string.error_generic),
                style = ClarityType.body,
                color = c.warning,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 320.dp),
            )
        }
    }
}
