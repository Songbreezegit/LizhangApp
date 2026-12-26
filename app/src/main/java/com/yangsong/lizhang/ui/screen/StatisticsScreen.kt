package com.yangsong.lizhang.ui.screen

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yangsong.lizhang.R
import com.yangsong.lizhang.domain.model.GiftDirection
import com.yangsong.lizhang.ui.component.*
import com.yangsong.lizhang.ui.mapper.displayAmount
import com.yangsong.lizhang.ui.mapper.displayMonth
import com.yangsong.lizhang.ui.mapper.labelRes
import com.yangsong.lizhang.ui.onboarding.FeatureGuideTarget
import com.yangsong.lizhang.ui.onboarding.featureGuideTarget
import com.yangsong.lizhang.ui.theme.LocalEffectiveDarkTheme
import com.yangsong.lizhang.ui.viewmodel.EventStat
import com.yangsong.lizhang.ui.viewmodel.MonthStat
import com.yangsong.lizhang.ui.viewmodel.StatisticsViewModel

@Composable
fun StatisticsScreen(viewModel: StatisticsViewModel, onBack: () -> Unit) {
    val state = viewModel.uiState.collectAsStateWithLifecycle().value
    AppScaffold(topBar = { AppTopBar(stringResource(R.string.nav_statistics), onBack) }) { padding ->
        when {
            state.isLoading -> LoadingState()
            state.error -> ErrorState(viewModel::retry)
            else -> LazyColumn(
                Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item(key = "年度选择") {
                    LazyRow(
                        modifier = Modifier.featureGuideTarget(FeatureGuideTarget.STATISTICS),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(state.years, key = { it }) { year ->
                            GlassChip(year == state.year, { viewModel.selectYear(year) },
                                { Text(stringResource(R.string.year_format, year)) }, Modifier.ledgerItemMotion(this))
                        }
                    }
                }
                item(key = "收送汇总") {
                    LedgerSummaryPair(
                        stringResource(R.string.home_year_received), state.received,
                        stringResource(R.string.home_year_given), state.given,
                    )
                }
                item(key = "净往来") {
                    AmountSummaryCard(stringResource(R.string.home_net), state.net, Modifier.fillMaxWidth(),
                        if (state.net >= 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary)
                }
                if (state.received == 0L && state.given == 0L) {
                    item(key = "无往来") {
                        Box(Modifier.ledgerItemMotion(this)) { EmptyState(stringResource(R.string.stats_empty), image = R.drawable.page_statistics_cat) }
                    }
                } else {
                    item(key = "月度统计") {
                        StatsCard(stringResource(R.string.stats_monthly), Modifier.ledgerItemMotion(this)) { MonthlyChart(state.months) }
                    }
                    item(key = "事件统计") {
                        StatsCard(stringResource(R.string.stats_event), Modifier.ledgerItemMotion(this)) {
                            Crossfade(state.events, animationSpec = tween(160), label = "事件分布") { events ->
                                Column { events.forEach { EventStatLine(it) } }
                            }
                        }
                    }
                    item(key = "联系人统计") {
                        StatsCard(stringResource(R.string.stats_contact), Modifier.ledgerItemMotion(this)) {
                            Crossfade(state.contacts, animationSpec = tween(160), label = "往来排行") { contacts ->
                                Column {
                                    contacts.forEach { (name, amount) ->
                                        Row(Modifier.fillMaxWidth().padding(vertical = 9.dp)) {
                                            Text(name, Modifier.weight(1f))
                                            Text(displayAmount(amount), fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatsCard(title: String, modifier: Modifier, content: @Composable () -> Unit) {
    GlassCard(modifier) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionHeader(title)
            content()
        }
    }
}

@Composable
private fun MonthlyChart(months: List<MonthStat>) {
    val max = remember(months) { (months.maxOfOrNull { it.received + it.given } ?: 1L).coerceAtLeast(1L) }
    val dark = LocalEffectiveDarkTheme.current
    val received = if (dark) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primaryContainer
    val given = if (dark) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.secondaryContainer
    val receivedLabel = stringResource(GiftDirection.RECEIVED.labelRes())
    val givenLabel = stringResource(GiftDirection.GIVEN.labelRes())
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        ChartLegend(received, receivedLabel)
        ChartLegend(given, givenLabel)
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        months.forEach { month ->
            val label = "${displayMonth(month.month)}，$receivedLabel ${displayAmount(month.received)}，$givenLabel ${displayAmount(month.given)}"
            val ratios by animateOffsetAsState(
                Offset(month.received.toFloat() / max, month.given.toFloat() / max),
                animationSpec = tween(220), label = "每月收送占比",
            )
            Column(
                Modifier.weight(1f).clearAndSetSemantics { contentDescription = label },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                // 两段共享刻度。仅绘制阶段读取进度，不逐帧改变布局或生成虚假的零值柱。
                Canvas(Modifier.fillMaxWidth().height(100.dp)) {
                    val (income, outgoing) = ratios
                    val height = size.height * (income + outgoing)
                    if (height <= 0f) return@Canvas
                    val top = size.height - height
                    val radius = CornerRadius(minOf(5.dp.toPx(), height / 2, size.width / 2))
                    val split = size.height * (1f - income)
                    clipRect(top = split) {
                        drawRoundRect(received, Offset(0f, top), Size(size.width, height), radius)
                    }
                    clipRect(bottom = split) {
                        drawRoundRect(given, Offset(0f, top), Size(size.width, height), radius)
                    }
                }
                Text(month.month.toString(), style = MaterialTheme.typography.labelSmall, maxLines = 1)
            }
        }
    }
}

@Composable
private fun ChartLegend(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(10.dp).background(color, CircleShape))
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun EventStatLine(stat: EventStat) {
    Column(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(stat.eventType.labelRes()), fontWeight = FontWeight.SemiBold)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(GiftDirection.RECEIVED.labelRes()), style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(displayAmount(stat.received), color = MaterialTheme.colorScheme.primary)
            }
            Column(Modifier.weight(1f)) {
                Text(stringResource(GiftDirection.GIVEN.labelRes()), style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(displayAmount(stat.given), color = MaterialTheme.colorScheme.secondary)
            }
        }
    }
}
