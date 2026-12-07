package com.kritarth.clarity.ui.screens.onboarding

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.kritarth.clarity.R
import com.kritarth.clarity.ui.components.CIcon
import com.kritarth.clarity.ui.components.ClarityIcon
import com.kritarth.clarity.ui.components.GlassSurface
import com.kritarth.clarity.ui.components.PillButton
import com.kritarth.clarity.ui.theme.ClarityType
import com.kritarth.clarity.ui.theme.LocalClarityColors

/**
 * First-run onboarding. Explains why Clarity needs the Usage Access special permission, lists the
 * three taps it takes, and opens the system screen for it. Re-checking happens on every resume (root).
 */
@Composable
fun UsageAccessScreen(onOpenSettings: () -> Unit, modifier: Modifier = Modifier) {
    val c = LocalClarityColors.current
    val insets = WindowInsets.systemBars.asPaddingValues()
    val steps = listOf(
        stringResource(R.string.usage_access_step_1),
        stringResource(R.string.usage_access_step_2),
        stringResource(R.string.usage_access_step_3),
    )
    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(
                start = 24.dp,
                end = 24.dp,
                top = insets.calculateTopPadding() + 24.dp,
                bottom = insets.calculateBottomPadding() + 48.dp,
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        GlassSurface(Modifier.size(120.dp), radius = 60.dp, contentAlignment = Alignment.Center) {
            ClarityIcon(CIcon.Key, c.accent, size = 72.dp)
        }
        Spacer(Modifier.height(32.dp))
        Text(
            stringResource(R.string.usage_access_title),
            style = ClarityType.headlineLarge,
            color = c.ink,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(12.dp))
        Text(
            stringResource(R.string.usage_access_body),
            style = ClarityType.bodyLarge,
            color = c.inkSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 320.dp),
        )
        Spacer(Modifier.height(24.dp))
        GlassSurface(Modifier.widthIn(max = 360.dp).fillMaxWidth()) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                steps.forEachIndexed { index, text ->
                    val spoken = stringResource(R.string.usage_access_step_label, index + 1, text)
                    Row(
                        Modifier.clearAndSetSemantics { contentDescription = spoken },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            Modifier.size(28.dp).background(c.accentVivid.copy(alpha = 0.16f), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("${index + 1}", style = ClarityType.label, color = c.accent)
                        }
                        Text(text, style = ClarityType.body, color = c.ink)
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.widthIn(max = 360.dp),
        ) {
            ClarityIcon(CIcon.Privacy, c.inkSecondary, size = 20.dp)
            Text(stringResource(R.string.usage_access_privacy), style = ClarityType.label, color = c.inkSecondary)
        }
        Spacer(Modifier.height(32.dp))
        PillButton(
            text = stringResource(R.string.usage_access_open_settings),
            onClick = onOpenSettings,
            height = 56.dp,
            icon = CIcon.Key,
            modifier = Modifier.widthIn(min = 240.dp),
        )
    }
}

/** Opens the system Usage Access screen, pre-selecting Clarity when the platform supports it. */
fun openUsageAccessSettings(context: Context) {
    val direct = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, Uri.parse("package:${context.packageName}"))
    try {
        context.startActivity(direct)
    } catch (e: ActivityNotFoundException) {
        android.util.Log.w("ClarityUsageAccess", "Direct Usage Access page unavailable, opening the list", e)
        context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
    }
}
