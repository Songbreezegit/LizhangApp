package com.yangsong.lizhang.ui.screen

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yangsong.lizhang.R
import com.yangsong.lizhang.domain.model.GiftDirection
import com.yangsong.lizhang.domain.model.GiftRecordWithContact
import com.yangsong.lizhang.ui.component.*
import com.yangsong.lizhang.ui.mapper.labelRes
import com.yangsong.lizhang.ui.viewmodel.ContactDetailViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContactDetailScreen(
    viewModel: ContactDetailViewModel,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onAdd: () -> Unit,
    onRecordClick: (Long) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var filter by remember { mutableStateOf<GiftDirection?>(null) }
    var showFilter by remember { mutableStateOf(false) }
    val visibleRecords = remember(state.records, filter) {
        val direction = filter
        if (direction == null) state.records else state.records.filter { it.direction == direction }
    }
    val contact = state.contact
    AppScaffold(
        topBar = {
            AppTopBar(contact?.name ?: stringResource(R.string.nav_contact_detail), onBack) {
                if (contact != null) {
                    GlassIconButton(onEdit) {
                        Icon(LiZhangIcons.Pencil, stringResource(R.string.contact_edit), tint = featureIconColor())
                    }
                }
            }
        },
    ) { padding ->
        when {
            state.isLoading -> LoadingState()
            state.error -> ErrorState(viewModel::retry)
            contact == null -> EmptyState(
                stringResource(R.string.contact_not_found),
                action = stringResource(R.string.action_back),
                onAction = onBack,
                image = R.drawable.page_contacts_cat,
            )
            else -> LazyColumn(
                Modifier.fillMaxSize().padding(padding).testTag("联系人往来列表"),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            ) {
                item(key = "联系人资料") {
                    GlassCard {
                        Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            ContactAvatar(contact.name, 48.dp)
                            Column(Modifier.weight(1f)) {
                                Text(contact.name, style = MaterialTheme.typography.titleLarge)
                                val detail = listOfNotNull(contact.relationship, contact.phone)
                                    .filter(String::isNotBlank).joinToString(" · ")
                                if (detail.isNotBlank()) Text(detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                }
                item(key = "联系人收送") {
                    LedgerSummaryPair(
                        stringResource(R.string.contact_received), state.received,
                        stringResource(R.string.contact_given), state.given,
                    )
                    Spacer(Modifier.height(14.dp))
                }
                item(key = "新增往来") {
                    PrimaryButton(stringResource(R.string.contact_add_history), onAdd, Modifier.fillMaxWidth())
                    Spacer(Modifier.height(14.dp))
                }
                item(key = "往来标题") {
                    Box(Modifier.fillMaxWidth().continuousGlassCardRow(0, 2).padding(horizontal = 16.dp)) {
                        SectionHeader(stringResource(R.string.contact_history),
                            stringResource(filter?.labelRes() ?: R.string.contact_filter)) { showFilter = true }
                    }
                }
                if (visibleRecords.isEmpty()) {
                    item(key = "无往来") {
                        Box(Modifier.ledgerItemMotion(this).fillMaxWidth().continuousGlassCardRow(1, 2)) {
                            EmptyState(stringResource(R.string.home_empty_title), image = R.drawable.page_add_cat)
                        }
                    }
                }
                itemsIndexed(visibleRecords, key = { _, record -> record.id }, contentType = { _, _ -> "往来记录" }) { i, record ->
                    LedgerRecordRow(GiftRecordWithContact(record, contact.name), i, visibleRecords.size,
                        onRecordClick, hasHeader = true)
                }
            }
        }
    }
    if (showFilter) {
        val sheet = rememberModalBottomSheetState()
        val scope = rememberCoroutineScope()
        var closing by remember { mutableStateOf(false) }
        GlassModalBottomSheet(
            sheetState = sheet,
            onDismissRequest = { showFilter = false },
        ) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.contact_filter), style = MaterialTheme.typography.titleLarge)
                (listOf(null) + GiftDirection.entries).forEach { direction ->
                    val chosen = filter == direction
                    GlassClickableSurface(
                        onClick = {
                            if (!closing) {
                                closing = true
                                filter = direction
                                scope.launch {
                                    try {
                                        sheet.hide()
                                        showFilter = false
                                    } finally {
                                        closing = false
                                    }
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().semantics { selected = chosen },
                        shape = RoundedCornerShape(16.dp),
                        color = if (chosen) MaterialTheme.colorScheme.primary.copy(alpha = .12f) else Color.Transparent,
                    ) {
                        Row(Modifier.padding(16.dp)) {
                            Text(stringResource(direction?.labelRes() ?: R.string.action_all), Modifier.weight(1f))
                            LedgerVisibility(chosen) { Icon(LiZhangIcons.Check, null) }
                        }
                    }
                }
            }
        }
    }
}
