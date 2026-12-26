package com.yangsong.lizhang.ui.screen
import com.yangsong.lizhang.ui.onboarding.FeatureGuideTarget
import com.yangsong.lizhang.ui.onboarding.featureGuideTarget
import com.yangsong.lizhang.ui.component.AppScaffold
import com.yangsong.lizhang.ui.component.GlassCard
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yangsong.lizhang.R
import com.yangsong.lizhang.ui.component.*
import com.yangsong.lizhang.ui.viewmodel.SearchViewModel
@Composable
fun SearchScreen(
    viewModel: SearchViewModel,
    onBack: () -> Unit,
    onRecordClick: (Long) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    AppScaffold(
        topBar = { AppTopBar(stringResource(R.string.nav_search), onBack) },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            AppTextField(
                value = state.query,
                onValueChange = viewModel::updateQuery,
                label = stringResource(R.string.search_hint),
                leadingIcon = LiZhangIcons.Search,
                modifier = Modifier.featureGuideTarget(FeatureGuideTarget.SEARCH),
            )
            GlassCard(
                Modifier
                    .fillMaxWidth()
                    .weight(1f),
                shape = RoundedCornerShape(GlassTokens.Radius),
            ) {
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    when {
                        state.error -> item(key = "搜索失败") { ErrorState(viewModel::retry) }
                        state.isSearching -> item(key = "查找中") {
                            LinearProgressIndicator(Modifier.fillMaxWidth())
                        }
                        state.records.isEmpty() -> item(key = if (state.query.isBlank()) "搜索引导" else "无结果") {
                            Box(Modifier.ledgerItemMotion(this)) {
                                EmptyState(
                                    stringResource(if (state.query.isBlank()) R.string.search_intro else R.string.search_no_result),
                                    image = R.drawable.page_contacts_cat,
                                )
                            }
                        }
                        else -> {
                            item(key = "搜索结果") {
                                Row(Modifier.ledgerItemMotion(this).fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                    Text(stringResource(R.string.search_result), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                                    Text(androidx.compose.ui.res.pluralStringResource(R.plurals.records_count, state.records.size, state.records.size),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
                                }
                            }
                            itemsIndexed(
                                items = state.records,
                                key = { _, item -> item.record.id },
                                contentType = { _, _ -> "礼金记录" },
                            ) { index, item ->
                                LedgerRecordRow(item, index, state.records.size, onRecordClick, insideCard = true)
                            }
                        }
                    }
                }
            }
        }
    }
}
