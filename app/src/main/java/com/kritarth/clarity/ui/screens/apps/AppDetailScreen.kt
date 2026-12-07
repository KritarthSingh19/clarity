package com.kritarth.clarity.ui.screens.apps

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kritarth.clarity.R
import com.kritarth.clarity.ui.components.AppIcon
import com.kritarth.clarity.ui.components.AppTrendChart
import com.kritarth.clarity.ui.components.BackHeader
import com.kritarth.clarity.ui.components.CIcon
import com.kritarth.clarity.ui.components.EmptyState
import com.kritarth.clarity.ui.components.ErrorCard
import com.kritarth.clarity.ui.components.GlassSurface
import com.kritarth.clarity.ui.components.LoadPhase
import com.kritarth.clarity.ui.components.RollingText
import com.kritarth.clarity.ui.components.ShimmerBox
import com.kritarth.clarity.ui.components.contentWidth
import com.kritarth.clarity.ui.components.rememberFormatters
import com.kritarth.clarity.ui.components.screenContentPadding
import com.kritarth.clarity.ui.theme.ClarityType
import com.kritarth.clarity.ui.theme.Dim
import com.kritarth.clarity.ui.theme.LocalClarityColors

/** One app: icon, name, 7-day bar chart, average per day and how often it was the first app after an unlock. */
@Composable
fun AppDetailScreen(
    viewModel: AppDetailViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ui by viewModel.state.collectAsStateWithLifecycle()
    val c = LocalClarityColors.current
    val formatters = rememberFormatters()
    val trend = ui.trend
    val loading = ui.phase == LoadPhase.Loading

    LazyColumn(
        modifier = modifier,
        contentPadding = screenContentPadding(),
        verticalArrangement = Arrangement.spacedBy(Dim.cardGap),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item(key = "header", contentType = "header") {
            BackHeader(stringResource(R.string.app_detail_title), onBack, Modifier.contentWidth())
        }
        item(key = "identity", contentType = "identity") {
            Row(
                Modifier.contentWidth().padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                AppIcon(
                    packageName = viewModel.packageName,
                    label = ui.label,
                    resolver = viewModel.resolver,
                    iconSize = 56.dp,
                    installed = ui.installed,
                )
                Column(Modifier.weight(1f)) {
                    Text(ui.label, style = ClarityType.headline, color = c.ink, modifier = Modifier.semantics { heading() })
                    SelectionContainer {
                        Text(viewModel.packageName, style = ClarityType.label, color = c.inkTertiary)
                    }
                    if (!ui.installed && !loading) {
                        Text(stringResource(R.string.app_detail_uninstalled), style = ClarityType.label, color = c.inkSecondary)
                    }
                }
            }
        }

        when {
            ui.phase == LoadPhase.Failed -> item(key = "error", contentType = "error") {
                ErrorCard(onRetry = viewModel::retry, modifier = Modifier.contentWidth())
            }
            loading || trend == null -> item(key = "loading", contentType = "loading") {
                GlassSurface(Modifier.contentWidth(), radius = Dim.radiusL) {
                    Column(Modifier.fillMaxWidth().padding(Dim.cardPadding), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        ShimmerBox(Modifier.size(120.dp, 20.dp))
                        ShimmerBox(Modifier.fillMaxWidth().height(160.dp), radius = 8.dp)
                    }
                }
            }
            else -> {
                item(key = "trend", contentType = "trend") {
                    GlassSurface(Modifier.contentWidth(), radius = Dim.radiusL) {
                        Column(Modifier.fillMaxWidth().padding(Dim.cardPadding), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(
                                stringResource(R.string.app_detail_trend_title),
                                style = ClarityType.title,
                                color = c.ink,
                                modifier = Modifier.semantics { heading() },
                            )
                            if (trend.totalForegroundMs <= 0L) {
                                EmptyState(CIcon.EmptyDay, stringResource(R.string.app_detail_empty))
                            } else {
                                AppTrendChart(
                                    days = trend.days,
                                    averageMs = trend.averageForegroundMs,
                                    formatters = formatters,
                                    summary = stringResource(
                                        R.string.app_detail_chart_summary,
                                        ui.label,
                                        formatters.duration(trend.totalForegroundMs),
                                    ),
                                )
                            }
                        }
                    }
                }
                item(key = "stats", contentType = "stats") {
                    Row(
                        Modifier.contentWidth().height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(Dim.cardGap),
                    ) {
                        StatTile(
                            value = formatters.duration(trend.averageForegroundMs),
                            label = stringResource(R.string.app_detail_average_label),
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                        StatTile(
                            value = trend.totalFirstAfterUnlock.toString(),
                            label = stringResource(R.string.app_detail_first_label),
                            note = stringResource(R.string.app_detail_first_total, trend.totalFirstAfterUnlock),
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatTile(value: String, label: String, modifier: Modifier = Modifier, note: String? = null) {
    val c = LocalClarityColors.current
    GlassSurface(
        modifier.clearAndSetSemantics { contentDescription = "$label $value" + (note?.let { ". $it" } ?: "") },
        radius = Dim.radiusM,
    ) {
        Column(Modifier.fillMaxWidth().heightIn(min = 104.dp).padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            RollingText(value, ClarityType.statValue, c.ink)
            Text(label, style = ClarityType.label, color = c.inkSecondary, maxLines = 2)
            if (note != null) Text(note, style = ClarityType.label, color = c.inkTertiary)
        }
    }
}
