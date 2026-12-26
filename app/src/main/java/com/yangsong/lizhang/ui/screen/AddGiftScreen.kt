package com.yangsong.lizhang.ui.screen

import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yangsong.lizhang.R
import com.yangsong.lizhang.domain.model.Contact
import com.yangsong.lizhang.ui.component.*
import com.yangsong.lizhang.ui.viewmodel.*
import com.yangsong.lizhang.ui.onboarding.FeatureGuideTarget
import com.yangsong.lizhang.ui.onboarding.featureGuideTarget
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import java.util.Calendar
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddGiftScreen(
    viewModel: GiftEditorViewModel,
    onBack: () -> Unit,
    onCreateContact: () -> Unit = {},
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbar=remember{SnackbarHostState()}
    var showContacts by remember{mutableStateOf(false)}
    var showDatePicker by remember{mutableStateOf(false)}
    var showDiscardConfirmation by remember { mutableStateOf(false) }
    val savedMessage=stringResource(if(state.isEditing)R.string.record_updated else R.string.saved_success)
    val operationFailed=stringResource(R.string.record_save_failed)
    val requestCreateContact = {
        val current = viewModel.uiState.value
        if (!current.isSaving && !current.isSaved) onCreateContact()
    }
    val requestContactSelection = {
        val current = viewModel.uiState.value
        if (!current.isSaving && !current.isSaved) showContacts = true
    }
    val requestBack = {
        when {
            state.isSaving || state.isSaved -> Unit
            state.hasUnsavedChanges -> showDiscardConfirmation = true
            else -> onBack()
        }
    }
    BackHandler(enabled = state.hasUnsavedChanges || state.isSaving || state.isSaved) {
        requestBack()
    }
    GiftSaveFeedbackEffects(state.isSaved, state.operationFailed, snackbar, savedMessage, operationFailed,
        onFailureConsumed = viewModel::consumeOperationFailure, onBack = onBack)
    AddGiftContent(
        state = state,
        onBack = requestBack,
        onContactClick = requestContactSelection,
        onCreateContact = requestCreateContact,
        onAmountChange = { value -> viewModel.update { it.copy(amount = value) } },
        onDateClick = { showDatePicker = true },
        onDirectionChange = { value -> viewModel.update { it.copy(direction = value) } },
        onEventTypeChange = viewModel::selectEvent,
        onNotesChange = { value -> viewModel.update { it.copy(notes = value) } },
        onSave = viewModel::save,
        onRetry = viewModel::retryLoad,
        onCustomEventChange = viewModel::setCustomEvent,
        snackbarHost = { GlassSnackbarHost(snackbar, Modifier.padding(horizontal = 24.dp)) },
    )
    if (showContacts) ContactPickerSheet(
        state.contacts,
        state.contactId,
        onSelect = { contact -> viewModel.update { it.copy(contactId = contact.id) } },
        enabled = !state.isSaving && !state.isSaved,
        onCreate = requestCreateContact,
        onDismiss = { showContacts = false },
    )
    if(showDatePicker)GiftDatePicker(state.eventDate,{millis->viewModel.update{it.copy(eventDate=millis)};showDatePicker=false},{showDatePicker=false})
    if (showDiscardConfirmation) {
        DiscardGiftChangesDialog(
            onConfirm = onBack,
            onDismiss = { showDiscardConfirmation = false },
        )
    }
}

@Composable
fun AddGiftContent(
    state: GiftEditorUiState,
    onBack: () -> Unit,
    onContactClick: () -> Unit,
    onAmountChange: (String) -> Unit,
    onDateClick: () -> Unit,
    onDirectionChange: (com.yangsong.lizhang.domain.model.GiftDirection) -> Unit,
    onEventTypeChange: (com.yangsong.lizhang.domain.model.EventType) -> Unit,
    onNotesChange: (String) -> Unit,
    onSave: () -> Unit,
    onRetry: () -> Unit = {},
    snackbarHost: @Composable () -> Unit = {},
    onCustomEventChange: (String) -> Unit = {},
    onCreateContact: () -> Unit = {},
) {
    val hazeState = rememberHazeState()
    var showCustomEvent by rememberSaveable { mutableStateOf(false) }
    // 修改金额和备注时复用已选联系人，未选择时无需遍历通讯录。
    val selectedContact = remember(state.contacts, state.contactId) {
        state.contactId?.let { id -> state.contacts.firstOrNull { it.id == id } }
    }
    Box(Modifier.fillMaxSize()) {
    AppScaffold(
        modifier = Modifier.hazeSource(hazeState),
        topBar={AppTopBar(stringResource(if(state.isEditing)R.string.record_edit else R.string.nav_add_gift),onBack)},
    ){padding->
        when{state.isLoading->Box(Modifier.fillMaxSize().padding(padding)){LoadingState()};state.loadFailed->Box(Modifier.fillMaxSize().padding(padding)){ErrorState(onRetry)};else->Column(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding().verticalScroll(rememberScrollState()).padding(horizontal=16.dp),verticalArrangement=Arrangement.spacedBy(14.dp)){
            GlassCard(Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().padding(18.dp),verticalArrangement=Arrangement.spacedBy(18.dp)){
                    Column(
                        Modifier.fillMaxWidth().featureGuideTarget(FeatureGuideTarget.RECORD_CONTACT),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(stringResource(R.string.field_contact), style = MaterialTheme.typography.titleMedium)
                        Column {
                            SelectionRow(
                                text = selectedContact?.name ?: stringResource(R.string.field_contact_hint),
                                icon = if (selectedContact == null) LiZhangIcons.UserSearch else LiZhangIcons.CircleUserRound,
                                onClick = onContactClick,
                                enabled = !state.isSaving && !state.isSaved,
                                highlight = selectedContact != null,
                            )
                            LedgerVisibility(state.validationError == GiftRecordValidationError.CONTACT_REQUIRED) {
                                FieldWarning(stringResource(R.string.error_contact_required))
                            }
                        }
                        CreateContactButton(
                            onClick = onCreateContact,
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !state.isSaving && !state.isSaved,
                        )
                    }
                    Box(Modifier.fillMaxWidth().featureGuideTarget(FeatureGuideTarget.RECORD_AMOUNT)) {
                        AmountTextField(state.amount,onAmountChange,if(state.validationError==GiftRecordValidationError.AMOUNT_INVALID)stringResource(R.string.error_amount_invalid)else null)
                    }
                    Column {
                        SelectionRow(com.yangsong.lizhang.ui.mapper.displayDate(state.eventDate), LiZhangIcons.CalendarDays, onDateClick)
                        LedgerVisibility(state.validationError == GiftRecordValidationError.DATE_IN_FUTURE) {
                            FieldWarning(stringResource(R.string.error_date_in_future))
                        }
                    }
                    Box(Modifier.fillMaxWidth().featureGuideTarget(FeatureGuideTarget.RECORD_DIRECTION)) {
                        DirectionSelector(state.direction,onDirectionChange)
                    }
                    EventTypeSelector(state.eventType, onEventTypeChange, state.customEventName) { showCustomEvent = true }
                    AppMultilineTextField(
                        state.notes,
                        onNotesChange,
                        stringResource(R.string.field_notes),
                        placeholder = stringResource(R.string.field_notes_hint),
                    )
                }
            }
            Spacer(Modifier.height(124.dp).testTag("记账底部留白"))
        }}
    }
    if (!state.isLoading && !state.loadFailed) {
        // 内容与反馈共用覆盖层，不改变 Scaffold 可用高度。
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().imePadding().navigationBarsPadding()) {
            Box(Modifier.fillMaxWidth().padding(bottom = 6.dp)) { snackbarHost() }
            GiftSaveBar(state.isSaving, onSave, enabled = !state.isSaved, hazeState = hazeState)
        }
    }
    }
    if (showCustomEvent) CustomEventDialog(state.customEventName.orEmpty(),
        onConfirm = { onCustomEventChange(it); showCustomEvent = false },
        onDismiss = { showCustomEvent = false })
}

@Composable
fun GiftSaveBar(
    isSaving: Boolean,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    hazeState: HazeState,
) {
    val glassShape = RoundedCornerShape(GlassTokens.FloatingRadius)
    // 保存栏与底部导航共用透明磨砂材质，保存状态只改变内容与点击能力。
    val saveTextColor = MaterialTheme.colorScheme.primary
    Column(modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            Row(
                Modifier.fillMaxWidth().height(76.dp)
                    .testTag("礼金保存栏")
                    .featureGuideTarget(FeatureGuideTarget.RECORD_SAVE)
                    .pressClickable(enabled = enabled && !isSaving, role = Role.Button, shape = glassShape, onClick = onSave)
                    .frostedGlassFrame(hazeState, glassShape),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Crossfade(isSaving, animationSpec = tween(120), label = "保存状态") { saving ->
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        if (saving) {
                            CircularProgressIndicator(Modifier.size(24.dp).testTag("礼金保存中"),
                                strokeWidth = 2.dp, color = saveTextColor)
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(LiZhangIcons.Check, null, tint = featureIconColor())
                                Spacer(Modifier.width(10.dp))
                                Text(stringResource(R.string.action_save_record), fontWeight = FontWeight.SemiBold,
                                    color = saveTextColor, style = MaterialTheme.typography.titleMedium)
                            }
                        }
                    }
                }
            }
        }
    }
}
@Composable
fun DiscardGiftChangesDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    GlassDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.record_discard_title)) },
        text = { Text(stringResource(R.string.record_discard_message)) },
        confirmButton = {
            GlassButton(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
            ) {
                Text(stringResource(R.string.record_discard_confirm))
            }
        },
        dismissButton = {
            GlassTextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_continue_editing))
            }
        },
    )
}

@Composable
private fun FieldWarning(text: String) {
    Text(
        text,
        Modifier.padding(start = 16.dp, top = 4.dp),
        color = MaterialTheme.colorScheme.error,
        style = MaterialTheme.typography.bodySmall,
    )
}

@Composable
private fun SelectionRow(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    enabled: Boolean = true,
    highlight: Boolean = false,
) {
    GlassClickableSurface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        enabled = enabled,
        shape = RoundedCornerShape(18.dp),
        color = if (highlight) MaterialTheme.colorScheme.primary.copy(alpha = .08f) else glassColor(),
    ) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = featureIconColor())
            Spacer(Modifier.width(12.dp))
            Crossfade(text, Modifier.weight(1f), animationSpec = tween(140), label = "已选内容") { label ->
                Text(
                    label,
                    modifier = if (label == text) Modifier else Modifier.clearAndSetSemantics {},
                    fontWeight = if (highlight) FontWeight.SemiBold else FontWeight.Normal,
                )
            }
            Icon(LiZhangIcons.ChevronRight, null, tint = featureIconColor())
        }
    }
}

@Composable
private fun CreateContactButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    GlassButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = 52.dp),
        enabled = enabled,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ),
    ) {
        Icon(LiZhangIcons.UserRoundPlus, null, tint = featureIconColor())
        Spacer(Modifier.width(8.dp))
        Text(stringResource(R.string.contact_create))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ContactPickerSheet(
    contacts: List<Contact>,
    selectedId: Long?,
    onSelect: (Contact) -> Unit,
    onCreate: () -> Unit,
    onDismiss: () -> Unit,
    enabled: Boolean = true,
) {
    var query by remember { mutableStateOf("") }
    // 输入时保持当前列表的高度，上一轮结果在本轮筛选完成前不可选。
    val keyword = query
    var result by remember(contacts) { mutableStateOf("" to contacts) }
    LaunchedEffect(contacts, keyword) {
        if (keyword.isNotEmpty()) {
            val matches = withContext(Dispatchers.Default) {
                contacts.filter { contact ->
                    ensureActive()
                    contact.name.contains(keyword, ignoreCase = true) || contact.phone.orEmpty().contains(keyword)
                }
            }
            result = keyword to matches
        }
    }
    val shown = if (keyword.isEmpty()) contacts else result.second
    val ready = keyword.isEmpty() || result.first == keyword
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var closing by remember { mutableStateOf(false) }

    // 选中时立即更新草稿。面板收起后再移除窗口或进入新建页，避免快速连点重复导航。
    fun finish(contact: Contact?) {
        if (closing || !enabled || (contact != null && !ready)) return
        closing = true
        if (contact != null) onSelect(contact)
        scope.launch {
            try {
                sheet.hide()
            } catch (cancelled: CancellationException) {
                // 手势中断收起后仍可操作。正常关闭保持锁定直到窗口移除。
                closing = false
                throw cancelled
            }
            onDismiss()
            if (contact == null) onCreate()
        }
    }

    GlassModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet) {
        Column(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.85f)
                .padding(horizontal = 18.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                stringResource(R.string.contact_choose),
                style = MaterialTheme.typography.titleLarge,
            )
            AppTextField(
                value = query,
                onValueChange = { query = it },
                label = stringResource(R.string.contact_search_hint),
                leadingIcon = LiZhangIcons.Search,
                readOnly = closing,
            )
            LazyColumn(
                Modifier.fillMaxWidth().weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (shown.isEmpty()) {
                    item(key = "无联系人", contentType = "空状态") {
                        Box(Modifier.ledgerItemMotion(this)) {
                            EmptyState(stringResource(R.string.contact_no_result))
                        }
                    }
                }
                items(shown, key = Contact::id, contentType = { "联系人" }) { contact ->
                    val chosen = contact.id == selectedId
                    GlassClickableSurface(
                        onClick = { finish(contact) },
                        modifier = Modifier.ledgerItemMotion(this).fillMaxWidth().semantics { selected = chosen },
                        enabled = enabled && ready && !closing,
                        shape = RoundedCornerShape(16.dp),
                        color = if (chosen) MaterialTheme.colorScheme.primary.copy(alpha = .12f)
                            else androidx.compose.ui.graphics.Color.Transparent,
                    ) {
                        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            ContactAvatar(contact.name, 36.dp, Modifier.clearAndSetSemantics {})
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(contact.name, style = MaterialTheme.typography.titleMedium)
                                val detail = contact.phone?.takeIf { it.isNotBlank() } ?: contact.relationship
                                if (!detail.isNullOrBlank()) {
                                    Text(
                                        detail,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Box(Modifier.size(24.dp)) {
                                LedgerVisibility(chosen) {
                                    Icon(LiZhangIcons.Check, null, tint = featureIconColor())
                                }
                            }
                        }
                    }
                }
            }
            CreateContactButton(
                onClick = { finish(null) },
                modifier = Modifier.fillMaxWidth().testTag("选择面板新增联系人"),
                enabled = enabled && !closing,
            )
        }
    }
}

@Composable
private fun GiftDatePicker(initial:Long,onConfirm:(Long)->Unit,onDismiss:()->Unit){
    val today = remember { Calendar.getInstance() }
    val currentYear = today.get(Calendar.YEAR)
    val currentMonth = today.get(Calendar.MONTH) + 1
    val currentDay = today.get(Calendar.DAY_OF_MONTH)
    val initialDate = remember(initial) { Calendar.getInstance().apply { timeInMillis = initial } }
    var year by remember { mutableIntStateOf(initialDate.get(Calendar.YEAR).coerceIn(MIN_GIFT_YEAR, currentYear)) }
    var month by remember { mutableIntStateOf(initialDate.get(Calendar.MONTH) + 1) }
    var day by remember { mutableIntStateOf(initialDate.get(Calendar.DAY_OF_MONTH)) }
    val maxMonth = if (year == currentYear) currentMonth else 12
    val calendarMaxDay = remember(year, month) {
        java.time.YearMonth.of(year, month).lengthOfMonth()
    }
    val maxDay = if (year == currentYear && month == currentMonth) {
        minOf(calendarMaxDay, currentDay)
    } else {
        calendarMaxDay
    }
    LaunchedEffect(maxMonth) {
        if (month > maxMonth) month = maxMonth
    }
    LaunchedEffect(maxDay) {
        if (day > maxDay) day = maxDay
    }
    GlassDialog(
        onDismissRequest=onDismiss,
        title={Text(stringResource(R.string.date_choose))},
        text={Column(verticalArrangement=Arrangement.spacedBy(12.dp)){
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween){
                GlassIconButton({year--},enabled=year>MIN_GIFT_YEAR){Icon(LiZhangIcons.ChevronLeft,stringResource(R.string.date_previous_year), tint = featureIconColor())}
                Text(stringResource(R.string.year_format,year),style=MaterialTheme.typography.titleMedium)
                GlassIconButton({year++},enabled=year<currentYear){Icon(LiZhangIcons.ChevronRight,stringResource(R.string.date_next_year), tint = featureIconColor())}
            }
            LazyRow(
                state = rememberLazyListState(initialFirstVisibleItemIndex = month - 1),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(count = maxMonth, key = { it + 1 }) { index ->
                    val value = index + 1
                    GlassChip(value == month, { month = value },
                        { Text(com.yangsong.lizhang.ui.mapper.displayMonth(value)) }, Modifier.ledgerItemMotion(this))
                }
            }
            LazyRow(
                state = rememberLazyListState(initialFirstVisibleItemIndex = day - 1),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(count = maxDay, key = { it + 1 }) { index ->
                    val value = index + 1
                    GlassChip(value == day, { day = value },
                        { Text(stringResource(R.string.day_format, value)) }, Modifier.ledgerItemMotion(this))
                }
            }
        }},
        confirmButton={GlassTextButton({val date=Calendar.getInstance().apply{set(year,month-1,day,0,0,0);set(Calendar.MILLISECOND,0)};onConfirm(date.timeInMillis)}){Text(stringResource(R.string.action_done))}},
        dismissButton={GlassTextButton(onDismiss){Text(stringResource(R.string.action_cancel))}},
    )
}

private const val MIN_GIFT_YEAR = 1900
