package com.kritarth.clarity.ui.screens.apps

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kritarth.clarity.R
import com.kritarth.clarity.ui.RootUi
import com.kritarth.clarity.ui.components.AppRow
import com.kritarth.clarity.ui.components.BackHeader
import com.kritarth.clarity.ui.components.CIcon
import com.kritarth.clarity.ui.components.DayStrip
import com.kritarth.clarity.ui.components.EmptyState
import com.kritarth.clarity.ui.components.ErrorCard
import com.kritarth.clarity.ui.components.GlassBanner
import com.kritarth.clarity.ui.components.GlassSurface
import com.kritarth.clarity.ui.components.LoadPhase
import com.kritarth.clarity.ui.components.LocalHaptics
import com.kritarth.clarity.ui.components.RollingText
import com.kritarth.clarity.ui.components.SharedGlassState
import com.kritarth.clarity.ui.components.ShimmerBox
import com.kritarth.clarity.ui.components.contentWidth
import com.kritarth.clarity.ui.components.rememberFormatters
import com.kritarth.clarity.ui.components.screenContentPadding
import com.kritarth.clarity.ui.components.sharedDestination
import com.kritarth.clarity.ui.theme.ClarityType
import com.kritarth.clarity.ui.theme.Dim
import com.kritarth.clarity.ui.theme.LocalClarityColors
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Rows per glass card: keeps the number of glass surfaces small on a list of up to 100 apps. */
private const val CHUNK = 8

/** All apps of one day. [onOpenApp] gets the package and the selected day's epoch day. */
@Composable
fun AppsScreen(
    viewModel: AppsViewModel,
    root: RootUi,
    shared: SharedGlassState,
    onBack: () -> Unit,
    onOpenApp: (packageName: String, epochDay: Long) -> Unit,
    onOpenUsageSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val list by viewModel.state.collectAsStateWithLifecycle()
    val strip by viewModel.strip.collectAsStateWithLifecycle()
    val date by viewModel.date.collectAsStateWithLifecycle()
    val c = LocalClarityColors.current
    val haptics = LocalHaptics.current
    val formatters = rememberFormatters()
    val dim = if (root.hasUsageAccess) 1f else 0.6f
    val dateText = remember(date) { DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.getDefault()).format(date) }
    val chunks = remember(list.rows) { list.rows.chunked(CHUNK) }

    LazyColumn(
        modifier = modifier,
        contentPadding = screenContentPadding(),
        verticalArrangement = Arrangement.spacedBy(Dim.cardGap),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item(key = "header", contentType = "header") {
            BackHeader(stringResource(R.string.apps_title), onBack, Modifier.contentWidth())
        }
        if (!root.hasUsageAccess) {
            item(key = "banner", contentType = "banner") {
                Box(Modifier.contentWidth()) {
                    GlassBanner(
                        icon = CIcon.Key,
                        text = stringResource(R.string.usage_access_missing_banner),
                        tone = c.warning,
                        actionLabel = stringResource(R.string.usage_access_open_settings),
                        onAction = onOpenUsageSettings,
                    )
                }
            }
        }
        item(key = "strip", contentType = "strip") {
            Column(Modifier.contentWidth()) {
                DayStrip(
                    days = strip,
                    selected = date,
                    onSelect = {
                        if (it != date) {
                            haptics.segment()
                            viewModel.selectDay(it)
                        }
                    },
                )
                Text(dateText, style = ClarityType.label, color = c.inkSecondary, modifier = Modifier.padding(start = 4.dp))
            }
        }
        item(key = "totals", contentType = "totals") {
            GlassSurface(Modifier.contentWidth().alpha(dim).sharedDestination(shared), radius = Dim.radiusXl) {
                Column(Modifier.fillMaxWidth().padding(Dim.heroPadding), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(R.string.apps_time_in_app), style = ClarityType.label, color = c.inkSecondary)
                    if (list.phase == LoadPhase.Loading) {
                        ShimmerBox(Modifier.size(160.dp, 44.dp))
                    } else {
                        RollingText(formatters.duration(list.totalMs), ClarityType.display, c.ink)
                        Text(
                            stringResource(R.string.apps_totals_summary, list.rows.size + list.moreCount, list.attributedUnlocks),
                            style = ClarityType.label,
                            color = c.inkSecondary,
                        )
                    }
                }
            }
        }

        when {
            list.phase == LoadPhase.Failed -> item(key = "error", contentType = "error") {
                ErrorCard(onRetry = viewModel::retry, modifier = Modifier.contentWidth())
            }
            list.phase == LoadPhase.Loading -> item(key = "loading", contentType = "loading") {
                GlassSurface(Modifier.contentWidth(), radius = Dim.radiusL) {
                    Column(Modifier.fillMaxWidth().padding(Dim.cardPadding), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        repeat(5) {
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                ShimmerBox(Modifier.size(40.dp))
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    ShimmerBox(Modifier.size(120.dp, 16.dp))
                                    ShimmerBox(Modifier.size(80.dp, 12.dp))
                                }
                            }
                        }
                    }
                }
            }
            list.rows.isEmpty() -> item(key = "empty", contentType = "empty") {
                GlassSurface(Modifier.contentWidth().alpha(dim), radius = Dim.radiusL) {
                    Column(Modifier.fillMaxWidth().padding(Dim.cardPadding), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        EmptyState(CIcon.Apps, stringResource(R.string.apps_empty_day))
                        Text(stringResource(R.string.apps_empty_hint), style = ClarityType.label, color = c.inkSecondary)
                    }
                }
            }
            else -> {
                items(chunks, key = { it.first().packageName }, contentType = { "apps-chunk" }) { rows ->
                    val offset = list.rows.indexOfFirst { it.packageName == rows.first().packageName }
                    GlassSurface(Modifier.contentWidth().alpha(dim), radius = Dim.radiusL) {
                        Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                            rows.forEachIndexed { i, row ->
                                key(row.packageName) {
                                    AppRow(
                                        row = row,
                                        index = offset + i,
                                        maxMs = list.maxMs,
                                        resolver = viewModel.resolver,
                                        formatters = formatters,
                                        onClick = { onOpenApp(row.packageName, date.toEpochDay()) },
                                        rank = offset + i + 1,
                                    )
                                }
                            }
                        }
                    }
                }
                if (list.moreCount > 0) {
                    item(key = "more", contentType = "more") {
                        Text(
                            stringResource(R.string.apps_more_row, list.moreCount),
                            style = ClarityType.label,
                            color = c.inkSecondary,
                            modifier = Modifier.contentWidth().padding(horizontal = 8.dp),
                        )
                    }
                }
            }
        }
    }
}
