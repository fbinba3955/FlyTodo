package com.flytodo.android.feature.events

import android.net.Uri
import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.flytodo.android.AppContainer
import com.flytodo.android.core.designsystem.AiStatusBadge
import com.flytodo.android.core.designsystem.AudioPlayerPill
import com.flytodo.android.core.designsystem.ConfirmArchiveEventDialog
import com.flytodo.android.core.designsystem.ConfirmConvertToNoteDialog
import com.flytodo.android.core.designsystem.ConfirmDeleteEventDialog
import com.flytodo.android.core.designsystem.FlyCard
import com.flytodo.android.core.designsystem.FlyMarkdownView
import com.flytodo.android.core.designsystem.SelectableLinkText
import com.flytodo.android.core.designsystem.FlyTodoDimens
import com.flytodo.android.core.designsystem.FlyTodoTheme
import com.flytodo.android.core.designsystem.NoteEntryBadge
import com.flytodo.android.core.designsystem.PriorityDot
import com.flytodo.android.core.designsystem.TagChip
import com.flytodo.android.core.designsystem.flymby.FlyGlassDropdownMenu
import com.flytodo.android.core.designsystem.flymby.FlyGlassDropdownMenuItem
import com.flytodo.android.core.designsystem.flymby.MobileGlassButton
import com.flytodo.android.core.designsystem.flymby.MobileGlassButtonDefaults
import com.flytodo.android.core.designsystem.flymby.MobileGlassButtonVariant
import com.flytodo.android.core.designsystem.flymby.MobileGlassMenuGroupDivider
import com.flytodo.android.core.designsystem.flymby.MobileTopBarActionButton
import com.flytodo.android.core.designsystem.flymby.mobileTitleBarBlurBackdrop
import com.flytodo.android.core.designsystem.flymby.mobileTitleBarBlurSource
import com.flytodo.android.core.designsystem.flymby.rememberMobileTitleBarBlurState
import com.flytodo.android.core.designsystem.flymby.rememberMobileTitleBarScrollFraction
import com.flytodo.android.core.model.AttachmentType
import com.flytodo.android.core.model.EventItem
import com.flytodo.android.core.model.EventUpdateRequest
import com.flytodo.android.core.model.LlmProviderOption
import com.flytodo.android.core.model.TagItem
import com.flytodo.android.core.model.TodoCreateRequest
import com.flytodo.android.core.model.TodoItem
import com.flytodo.android.core.model.TodoUpdateRequest
import com.flytodo.android.core.util.DateTimeUtils
import com.flytodo.android.feature.todos.TodoEditSheet
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

/**
 * 笔记式事件详情与全量编辑页（独立入栈路由：event_detail/{eventId}）：
 * - 无框大标题、跨事件簿迁移、内联标签增删
 * - ai_brief 列表摘要 + ai_summary Markdown（FlyMarkdownView + 编辑/预览）
 * - note 正文 Markdown（FlyMarkdownView + 编辑/预览）
 * - 独立关联待办清单与行内快速新增/编辑
 * - 图片画廊（追加、删除、排序、点击入栈高清原图查看器）与音频附件（追加、删除、播放）
 * - 重跑 AI 弹窗（选模型 + replace_uncompleted / append）
 * - 搞定归档/恢复 与 删除事件二次确认弹窗
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EventDetailScreen(
    container: AppContainer,
    eventId: String,
    onNavigateBack: () -> Unit,
    onOpenImageViewer: (eventId: String, initialIndex: Int) -> Unit,
) {
    val colors = FlyTodoTheme.colors
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val density = LocalDensity.current
    val snackbarHostState = remember { SnackbarHostState() }

    val listState = rememberLazyListState()
    val titleBlurState = rememberMobileTitleBarBlurState()
    val titleBlurFraction = rememberMobileTitleBarScrollFraction(listState)
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    var headerHeightPx by remember { mutableIntStateOf(0) }
    val headerHeightDp = if (headerHeightPx > 0) {
        with(density) { headerHeightPx.toDp() }
    } else {
        statusBarTop + 56.dp
    }

    val activeProfile by container.repository.activeProfileState.collectAsState()
    val profileId = activeProfile?.profileId
    val playbackState by container.audioPlaybackController.state.collectAsState()
    val books by remember(profileId) {
        if (profileId != null) container.repository.observeCachedBooks(profileId) else flowOf(emptyList())
    }.collectAsState(initial = emptyList())

    var event by remember { mutableStateOf<EventItem?>(null) }
    var loading by remember { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }

    // 可编辑文本态
    var title by remember { mutableStateOf("") }
    var aiBrief by remember { mutableStateOf("") }
    var aiSummary by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }

    var editingAi by remember { mutableStateOf(false) }
    var editingNote by remember { mutableStateOf(false) }

    var bookTags by remember { mutableStateOf<List<TagItem>>(emptyList()) }
    var llmOptions by remember { mutableStateOf<List<LlmProviderOption>>(emptyList()) }
    var quickTodoTitle by remember { mutableStateOf("") }

    var showMoreMenu by remember { mutableStateOf(false) }
    var showMoveBookSheet by remember { mutableStateOf(false) }
    var showTagPickerSheet by remember { mutableStateOf(false) }
    var showReanalyzeDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showArchiveDialog by remember { mutableStateOf(false) }
    var showConvertToNoteDialog by remember { mutableStateOf(false) }
    var showDirtyDialog by remember { mutableStateOf(false) }
    var editingTodo by remember { mutableStateOf<TodoItem?>(null) }

    val isDirty = remember(event, title, aiBrief, aiSummary, note) {
        val ev = event ?: return@remember false
        title != ev.title || aiBrief != ev.aiBrief || aiSummary != ev.aiSummary || note != ev.note
    }

    fun applyLoadedEvent(loaded: EventItem, forceResetFields: Boolean) {
        val shouldSyncFields = forceResetFields || !isDirty
        event = loaded
        if (shouldSyncFields) {
            title = loaded.title
            aiBrief = loaded.aiBrief
            aiSummary = loaded.aiSummary
            note = loaded.note
            if (loaded.note.isBlank()) editingNote = true
        }
    }

    fun loadEvent(forceResetFields: Boolean = false) {
        scope.launch {
            if (event == null) {
                container.repository.getCachedEvent(eventId)?.let {
                    applyLoadedEvent(it, forceResetFields = true)
                }
            }
            container.repository.getEventDetail(eventId).onSuccess { loaded ->
                applyLoadedEvent(loaded, forceResetFields = forceResetFields)
                container.repository.listBookTags(loaded.bookId).onSuccess { bookTags = it }
            }.onFailure { err ->
                if (event == null) snackbarHostState.showSnackbar(err.message ?: "加载事件失败")
            }
            loading = false
        }
    }

    LaunchedEffect(eventId) {
        loadEvent(forceResetFields = true)
        container.repository.listLlmOptions().onSuccess { llmOptions = it }
    }

    // 监听 SSE / 其他变更推送刷新当前事件
    LaunchedEffect(eventId) {
        container.repository.eventChanges.collect { changedId ->
            if (changedId == eventId) {
                loadEvent(forceResetFields = false)
            }
        }
    }

    fun saveTextChanges(popAfterSave: Boolean = false) {
        if (saving) return
        scope.launch {
            saving = true
            container.repository.updateEvent(
                eventId = eventId,
                request = EventUpdateRequest(
                    title = title.trim().take(120),
                    note = note.trim().take(5000),
                    aiBrief = aiBrief.trim().take(300),
                    aiSummary = aiSummary.trim().take(5000),
                ),
            ).onSuccess { updated ->
                applyLoadedEvent(updated, forceResetFields = true)
                editingAi = false
                if (updated.note.isNotBlank()) editingNote = false
                snackbarHostState.showSnackbar("已保存修改")
                if (popAfterSave) onNavigateBack()
            }.onFailure { err ->
                snackbarHostState.showSnackbar(err.message ?: "保存失败")
            }
            saving = false
        }
    }

    // 追加图片
    val appendImagesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 9),
    ) { uris: List<Uri> ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            val tempId = "append_img_${UUID.randomUUID().toString().take(8)}"
            val files = mutableListOf<Pair<File, String>>()
            uris.forEachIndexed { idx, uri ->
                container.sandboxFileManager.copyUriToDraftSandbox(
                    uri = uri,
                    draftId = tempId,
                    type = AttachmentType.IMAGE,
                    sortOrder = idx,
                ).onSuccess { att -> files.add(File(att.localPath) to att.mimeType) }
            }
            if (files.isNotEmpty()) {
                container.repository.appendEventImages(eventId, files)
                    .onSuccess { updated ->
                        applyLoadedEvent(updated, forceResetFields = false)
                        snackbarHostState.showSnackbar("已追加 ${files.size} 张图片")
                    }
                    .onFailure { err -> snackbarHostState.showSnackbar(err.message ?: "追加图片失败") }
            }
            container.sandboxFileManager.deleteDraftDir(tempId)
        }
    }

    // 追加音频
    val appendAudioLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val tempId = "append_aud_${UUID.randomUUID().toString().take(8)}"
            container.sandboxFileManager.copyUriToDraftSandbox(
                uri = uri,
                draftId = tempId,
                type = AttachmentType.AUDIO,
                sortOrder = 0,
                maxSizeMb = 30,
            ).onSuccess { att ->
                container.repository.appendEventAudios(eventId, listOf(File(att.localPath) to att.mimeType))
                    .onSuccess { updated ->
                        applyLoadedEvent(updated, forceResetFields = false)
                        snackbarHostState.showSnackbar("已追加音频附件")
                    }
                    .onFailure { err -> snackbarHostState.showSnackbar(err.message ?: "追加音频失败") }
            }.onFailure { err ->
                snackbarHostState.showSnackbar(err.message ?: "读取音频失败")
            }
            container.sandboxFileManager.deleteDraftDir(tempId)
        }
    }

    BackHandler {
        if (isDirty) showDirtyDialog = true else onNavigateBack()
    }

    val currentEvent = event

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bgCanvas),
    ) {
        if (loading && currentEvent == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = headerHeightDp),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = colors.accentBlue)
            }
        } else if (currentEvent != null) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .mobileTitleBarBlurSource(titleBlurState)
                    .imePadding(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = headerHeightDp + 8.dp,
                    bottom = navBarBottom + 32.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // 1. 无框大标题 + 元信息 + 内联标签行
                item {
                    FlyCard {
                        Box(modifier = Modifier.fillMaxWidth()) {
                            if (title.isEmpty()) {
                                Text(
                                    text = "输入事件标题…",
                                    style = MaterialTheme.typography.displaySmall,
                                    color = colors.ink3,
                                )
                            }
                            BasicTextField(
                                value = title,
                                onValueChange = { if (it.length <= 120) title = it },
                                textStyle = TextStyle(
                                    fontSize = 21.sp,
                                    lineHeight = 29.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.ink1,
                                ),
                                cursorBrush = SolidColor(colors.accentBlue),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (currentEvent.isNote) {
                                NoteEntryBadge()
                            }
                            Text(
                                text = DateTimeUtils.formatRelative(currentEvent.convertedToNoteAt ?: currentEvent.createdAt),
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.ink3,
                            )
                            AiStatusBadge(aiStatus = currentEvent.aiStatus, saveMode = currentEvent.saveMode)
                            if (!currentEvent.isNote && currentEvent.isArchived) {
                                Surface(
                                    color = colors.bgSubtle,
                                    shape = RoundedCornerShape(FlyTodoDimens.radiusPill),
                                ) {
                                    Text(
                                        text = "已归档",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.ink3,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        // 内联标签行 + 「+ 标签」
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            currentEvent.tags.forEach { tag ->
                                TagChip(
                                    name = tag.name,
                                    colorHex = tag.color,
                                    isAi = tag.source == "ai",
                                    onRemove = {
                                        val remainingIds = currentEvent.tags.filterNot { it.id == tag.id }.map { it.id }
                                        scope.launch {
                                            container.repository.updateEvent(
                                                eventId,
                                                EventUpdateRequest(tagIds = remainingIds),
                                            ).onSuccess { applyLoadedEvent(it, forceResetFields = false) }
                                        }
                                    },
                                )
                            }
                            Surface(
                                onClick = { showTagPickerSheet = true },
                                shape = RoundedCornerShape(FlyTodoDimens.radiusPill),
                                color = colors.bgSubtle,
                                border = BorderStroke(1.dp, colors.line),
                            ) {
                                Text(
                                    text = "+ 标签",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.accentBlue,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                )
                            }
                        }
                    }
                }

                // 2. AI 总结与关键信息区（ai_brief + ai_summary Markdown + 编辑/预览）
                if (currentEvent.aiStatus == "failed" || aiBrief.isNotBlank() || aiSummary.isNotBlank() || editingAi) {
                    item {
                        FlyCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = colors.accentBlue, modifier = Modifier.size(16.dp))
                                    Text("AI 总结与关键信息", style = MaterialTheme.typography.titleMedium, color = colors.ink1)
                                }
                                TextButton(onClick = { editingAi = !editingAi }) {
                                    Text(if (editingAi) "预览" else "编辑", color = colors.accentBlue)
                                }
                            }

                            if (currentEvent.aiStatus == "failed") {
                                Surface(
                                    color = colors.redSoft,
                                    shape = RoundedCornerShape(FlyTodoDimens.radiusMd),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = "AI 解析失败：${currentEvent.aiError.ifBlank { "未知错误" }}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = colors.red,
                                        )
                                        MobileGlassButton(
                                            text = "重试 AI 分析",
                                            onClick = { showReanalyzeDialog = true },
                                            variant = MobileGlassButtonVariant.Normal,
                                            minHeight = 36.dp,
                                            contentPadding = MobileGlassButtonDefaults.CompactContentPadding,
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                            }

                            if (editingAi) {
                                OutlinedTextField(
                                    value = aiBrief,
                                    onValueChange = { if (it.length <= 300) aiBrief = it },
                                    label = { Text("一句话列表摘要 (ai_brief)") },
                                    maxLines = 3,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                OutlinedTextField(
                                    value = aiSummary,
                                    onValueChange = { if (it.length <= 5000) aiSummary = it },
                                    label = { Text("AI 完整总结 (Markdown)") },
                                    minLines = 5,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            } else {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    if (aiBrief.isNotBlank()) {
                                        SelectableLinkText(
                                            text = aiBrief,
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                fontWeight = FontWeight.Medium,
                                                color = colors.ink1,
                                            ),
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }
                                    if (aiSummary.isNotBlank()) {
                                        FlyMarkdownView(markdown = aiSummary)
                                    }
                                }
                            }
                        }
                    }
                }

                // 3. 正文记录区（note Markdown + 编辑/预览）
                item {
                    FlyCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("正文记录", style = MaterialTheme.typography.titleMedium, color = colors.ink1)
                            TextButton(onClick = { editingNote = !editingNote }) {
                                Text(if (editingNote) "预览" else "编辑", color = colors.accentBlue)
                            }
                        }

                        if (editingNote) {
                            OutlinedTextField(
                                value = note,
                                onValueChange = { if (it.length <= 5000) note = it },
                                placeholder = { Text("支持 Markdown 语法记录事件正文…") },
                                minLines = 4,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        } else if (note.isBlank()) {
                            Text(
                                text = "点击右上角「编辑」补充 Markdown 笔记…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.ink3,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { editingNote = true }
                                    .padding(vertical = 6.dp),
                            )
                        } else {
                            FlyMarkdownView(
                                markdown = note,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }

                // 4. 独立关联待办清单 + 行内快速新增（仅事件展示；笔记隐藏待办区，原待办已合入正文 Markdown）
                if (!currentEvent.isNote) {
                    item {
                        FlyCard {
                            Text(
                                text = "关联待办 (${currentEvent.todos.size})",
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.ink1,
                            )
                            Spacer(modifier = Modifier.height(8.dp))

                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                currentEvent.todos.forEach { todo ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(FlyTodoDimens.radiusMd))
                                            .background(colors.bgSubtle)
                                            .clickable { editingTodo = todo }
                                            .padding(horizontal = 8.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Icon(
                                            imageVector = if (todo.isDone) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank,
                                            contentDescription = "完成",
                                            tint = if (todo.isDone) colors.green else colors.chkBorder,
                                            modifier = Modifier
                                                .size(22.dp)
                                                .clickable {
                                                    scope.launch {
                                                        val next = if (todo.isDone) "pending" else "done"
                                                        container.repository.updateTodo(todo.id, TodoUpdateRequest(status = next))
                                                            .onSuccess {
                                                                view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                                                                loadEvent(forceResetFields = false)
                                                            }
                                                    }
                                                },
                                        )
                                        PriorityDot(priority = todo.priority, size = 7.dp)
                                        Text(
                                            text = todo.title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = if (todo.isDone) colors.ink3 else colors.ink1,
                                            textDecoration = if (todo.isDone) TextDecoration.LineThrough else null,
                                            modifier = Modifier.weight(1f),
                                        )
                                        if (!todo.dueAt.isNullOrBlank()) {
                                            val overdue = DateTimeUtils.isOverdue(todo.dueAt, todo.isDone)
                                            Text(
                                                text = DateTimeUtils.formatDueDisplay(todo.dueAt),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (overdue) colors.red else colors.ink3,
                                            )
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                OutlinedTextField(
                                    value = quickTodoTitle,
                                    onValueChange = { quickTodoTitle = it },
                                    placeholder = { Text("+ 添加关联待办…", style = MaterialTheme.typography.bodyMedium) },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                    keyboardActions = KeyboardActions(onDone = {
                                        val cleaned = quickTodoTitle.trim()
                                        if (cleaned.isNotEmpty()) {
                                            scope.launch {
                                                container.repository.createTodo(
                                                    TodoCreateRequest(
                                                        bookId = currentEvent.bookId,
                                                        eventId = currentEvent.id,
                                                        title = cleaned,
                                                    )
                                                ).onSuccess {
                                                    quickTodoTitle = ""
                                                    loadEvent(forceResetFields = false)
                                                }
                                            }
                                        }
                                    }),
                                )
                                MobileGlassButton(
                                    onClick = {
                                        val cleaned = quickTodoTitle.trim()
                                        if (cleaned.isNotEmpty()) {
                                            scope.launch {
                                                container.repository.createTodo(
                                                    TodoCreateRequest(
                                                        bookId = currentEvent.bookId,
                                                        eventId = currentEvent.id,
                                                        title = cleaned,
                                                    )
                                                ).onSuccess {
                                                    quickTodoTitle = ""
                                                    loadEvent(forceResetFields = false)
                                                }
                                            }
                                        }
                                    },
                                    enabled = quickTodoTitle.isNotBlank(),
                                    variant = MobileGlassButtonVariant.Primary,
                                    minWidth = 46.dp,
                                    minHeight = 44.dp,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = "添加待办", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }

                // 5. 图片画廊（追加 / 删除 / 左移右移排序 / 点击入栈高清原图查看器）
                item {
                    FlyCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "图片画廊 (${currentEvent.images.size})",
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.ink1,
                            )
                            MobileGlassButton(
                                onClick = {
                                    appendImagesLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                },
                                variant = MobileGlassButtonVariant.Normal,
                                minHeight = 32.dp,
                                contentPadding = MobileGlassButtonDefaults.CompactContentPadding,
                            ) {
                                Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("追加图片", fontSize = 13.sp)
                            }
                        }

                        if (currentEvent.images.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                itemsIndexed(currentEvent.images, key = { _, img -> img.id }) { idx, img ->
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Box(modifier = Modifier.size(112.dp)) {
                                            AsyncImage(
                                                model = container.repository.resolveMediaUrl(img.thumbUrl.ifBlank { img.originalUrl }),
                                                contentDescription = img.originalFilename,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .clip(RoundedCornerShape(FlyTodoDimens.radiusMd))
                                                    .border(1.dp, colors.line, RoundedCornerShape(FlyTodoDimens.radiusMd))
                                                    .clickable { onOpenImageViewer(currentEvent.id, idx) },
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .padding(4.dp)
                                                    .size(22.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(0xAA000000))
                                                    .clickable {
                                                        scope.launch {
                                                            container.repository.deleteEventImage(eventId, img.id)
                                                                .onSuccess { applyLoadedEvent(it, forceResetFields = false) }
                                                                .onFailure { snackbarHostState.showSnackbar(it.message ?: "删除图片失败") }
                                                        }
                                                    },
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(Icons.Rounded.Close, contentDescription = "删除图片", tint = Color.White, modifier = Modifier.size(14.dp))
                                            }
                                        }

                                        // 排序微调按钮（调用 PATCH /events/{id}/images/reorder）
                                        if (currentEvent.images.size > 1) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                IconButton(
                                                    onClick = {
                                                        if (idx > 0) {
                                                            val mutable = currentEvent.images.map { it.id }.toMutableList()
                                                            val tmp = mutable[idx - 1]
                                                            mutable[idx - 1] = mutable[idx]
                                                            mutable[idx] = tmp
                                                            scope.launch {
                                                                container.repository.reorderEventImages(eventId, mutable)
                                                                    .onSuccess { applyLoadedEvent(it, forceResetFields = false) }
                                                            }
                                                        }
                                                    },
                                                    enabled = idx > 0,
                                                    modifier = Modifier.size(26.dp),
                                                ) {
                                                    Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, contentDescription = "前移", modifier = Modifier.size(16.dp))
                                                }
                                                IconButton(
                                                    onClick = {
                                                        if (idx < currentEvent.images.lastIndex) {
                                                            val mutable = currentEvent.images.map { it.id }.toMutableList()
                                                            val tmp = mutable[idx + 1]
                                                            mutable[idx + 1] = mutable[idx]
                                                            mutable[idx] = tmp
                                                            scope.launch {
                                                                container.repository.reorderEventImages(eventId, mutable)
                                                                    .onSuccess { applyLoadedEvent(it, forceResetFields = false) }
                                                            }
                                                        }
                                                    },
                                                    enabled = idx < currentEvent.images.lastIndex,
                                                    modifier = Modifier.size(26.dp),
                                                ) {
                                                    Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = "后移", modifier = Modifier.size(16.dp))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            Text("暂无图片附件", style = MaterialTheme.typography.bodyMedium, color = colors.ink3)
                        }
                    }
                }

                // 6. 音频附件（追加 / 删除 / 播放）
                item {
                    FlyCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "音频附件 (${currentEvent.audios.size})",
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.ink1,
                            )
                            MobileGlassButton(
                                onClick = { appendAudioLauncher.launch(arrayOf("audio/*")) },
                                variant = MobileGlassButtonVariant.Normal,
                                minHeight = 32.dp,
                                contentPadding = MobileGlassButtonDefaults.CompactContentPadding,
                            ) {
                                Icon(Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("追加音频", fontSize = 13.sp)
                            }
                        }

                        if (currentEvent.audios.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                currentEvent.audios.forEach { audio ->
                                    AudioPlayerPill(
                                        audio = audio,
                                        resolvedUrl = container.repository.resolveMediaUrl(audio.audioUrl),
                                        playbackState = playbackState,
                                        onTogglePlay = { id, url -> container.audioPlaybackController.togglePlay(id, url) },
                                        trailingAction = {
                                            IconButton(
                                                onClick = {
                                                    scope.launch {
                                                        container.repository.deleteEventAudio(eventId, audio.id)
                                                            .onSuccess { applyLoadedEvent(it, forceResetFields = false) }
                                                            .onFailure { snackbarHostState.showSnackbar(it.message ?: "删除音频失败") }
                                                    }
                                                },
                                                modifier = Modifier.size(28.dp),
                                            ) {
                                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "删除音频", tint = colors.red, modifier = Modifier.size(18.dp))
                                            }
                                        },
                                    )
                                }
                            }
                        } else {
                            Text("暂无音频附件", style = MaterialTheme.typography.bodyMedium, color = colors.ink3)
                        }
                    }
                }

            }
        }

        // 悬浮沉浸式顶栏（Flymby 三阶渐进模糊 + 圆形液态玻璃按钮）
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth()
                .mobileTitleBarBlurBackdrop(
                    state = titleBlurState,
                    blurFraction = titleBlurFraction,
                )
                .onSizeChanged { headerHeightPx = it.height }
                .statusBarsPadding()
                .height(56.dp)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            MobileTopBarActionButton(
                onClick = {
                    if (isDirty) showDirtyDialog = true else onNavigateBack()
                },
                circleSize = 38.dp,
                touchTargetSize = 40.dp,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                    contentDescription = "返回",
                    modifier = Modifier.size(22.dp),
                )
            }

            // 所属事件簿胶囊（点击跨簿迁移）
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (currentEvent != null) {
                    Surface(
                        onClick = { showMoveBookSheet = true },
                        shape = RoundedCornerShape(FlyTodoDimens.radiusPill),
                        color = colors.bgSubtle,
                        border = BorderStroke(1.dp, colors.line),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = currentEvent.bookName.ifBlank { "事件簿" },
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.ink1,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = "迁移事件簿",
                                tint = colors.ink3,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }

            // 非笔记事件顶栏直接提供「转笔记」圆形玻璃按钮
            if (currentEvent != null && !currentEvent.isNote && !isDirty) {
                MobileTopBarActionButton(
                    onClick = { showConvertToNoteDialog = true },
                    contentColor = colors.amber,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Description,
                        contentDescription = "转笔记",
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            // 触发/重跑 AI
            MobileTopBarActionButton(
                onClick = { showReanalyzeDialog = true },
                enabled = currentEvent != null,
                contentColor = colors.accentBlue,
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = "AI 解析",
                    modifier = Modifier.size(18.dp),
                )
            }

            if (isDirty) {
                MobileGlassButton(
                    text = if (saving) "保存中" else "保存",
                    onClick = { saveTextChanges(popAfterSave = false) },
                    enabled = !saving,
                    variant = MobileGlassButtonVariant.Primary,
                    fontSize = 13.sp,
                    contentPadding = MobileGlassButtonDefaults.CompactContentPadding,
                    minWidth = 52.dp,
                    minHeight = 36.dp,
                )
            }

            Box {
                MobileTopBarActionButton(onClick = { showMoreMenu = true }) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "更多操作",
                        modifier = Modifier.size(19.dp),
                    )
                }
                FlyGlassDropdownMenu(
                    expanded = showMoreMenu,
                    onDismissRequest = { showMoreMenu = false },
                    alignToTrailingAnchor = true,
                ) {
                    if (currentEvent != null) {
                        if (!currentEvent.isNote) {
                            FlyGlassDropdownMenuItem(
                                leadingIcon = {
                                    Icon(Icons.Rounded.Description, null, Modifier.size(16.dp))
                                },
                                text = { Text("转为笔记") },
                                contentColor = colors.amber,
                                onClick = {
                                    showMoreMenu = false
                                    showConvertToNoteDialog = true
                                },
                            )
                            FlyGlassDropdownMenuItem(
                                leadingIcon = {
                                    Icon(
                                        if (currentEvent.isArchived) Icons.Rounded.Replay else Icons.Rounded.Check,
                                        null,
                                        Modifier.size(16.dp),
                                    )
                                },
                                text = { Text(if (currentEvent.isArchived) "恢复进行中" else "搞定归档") },
                                onClick = {
                                    showMoreMenu = false
                                    val pendingTodos = currentEvent.todos.count { !it.isDone }
                                    if (!currentEvent.isArchived && pendingTodos > 0) {
                                        showArchiveDialog = true
                                    } else {
                                        scope.launch {
                                            container.repository.updateEvent(
                                                eventId,
                                                EventUpdateRequest(isArchived = !currentEvent.isArchived),
                                            ).onSuccess {
                                                applyLoadedEvent(it, forceResetFields = false)
                                                snackbarHostState.showSnackbar(
                                                    if (it.isArchived) "已归档" else "已恢复进行中"
                                                )
                                            }
                                        }
                                    }
                                },
                            )
                            MobileGlassMenuGroupDivider(darkTheme = colors.isDark)
                        }
                        FlyGlassDropdownMenuItem(
                            leadingIcon = {
                                Icon(Icons.Rounded.DeleteOutline, null, Modifier.size(16.dp))
                            },
                            text = { Text(if (currentEvent.isNote) "删除笔记" else "删除事件") },
                            contentColor = colors.red,
                            onClick = {
                                showMoreMenu = false
                                showDeleteDialog = true
                            },
                        )
                    }
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .imePadding()
                .padding(bottom = navBarBottom + 12.dp),
        )
    }

    // 跨事件簿迁移 Sheet
    if (showMoveBookSheet && currentEvent != null) {
        ModalBottomSheet(onDismissRequest = { showMoveBookSheet = false }, containerColor = colors.bgSurface) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("移动至其他事件簿", style = MaterialTheme.typography.headlineSmall, color = colors.ink1)
                Text("跨簿移动将自动迁移图片、音频、关联待办并按标签名重建标签关联。", style = MaterialTheme.typography.bodyMedium, color = colors.ink3)
                books.forEach { book ->
                    val selected = book.id == currentEvent.bookId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(FlyTodoDimens.radiusMd))
                            .background(if (selected) colors.accentBlueSoft else colors.bgSubtle)
                            .clickable {
                                showMoveBookSheet = false
                                if (!selected) {
                                    scope.launch {
                                        container.repository.updateEvent(eventId, EventUpdateRequest(bookId = book.id))
                                            .onSuccess { updated ->
                                                applyLoadedEvent(updated, forceResetFields = false)
                                                container.repository.listBookTags(updated.bookId).onSuccess { bookTags = it }
                                                snackbarHostState.showSnackbar("已迁移至「${book.name}」")
                                            }
                                            .onFailure { snackbarHostState.showSnackbar(it.message ?: "迁移失败") }
                                    }
                                }
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                    ) {
                        Text(book.name, color = if (selected) colors.accentBlue else colors.ink1)
                    }
                }
                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }

    // 内联标签选择器
    if (showTagPickerSheet && currentEvent != null) {
        var newTagInput by remember { mutableStateOf("") }
        val boundIds = currentEvent.tags.map { it.id }.toSet()
        ModalBottomSheet(onDismissRequest = { showTagPickerSheet = false }, containerColor = colors.bgSurface) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("添加或切换事件标签", style = MaterialTheme.typography.headlineSmall, color = colors.ink1)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = newTagInput,
                        onValueChange = { newTagInput = it },
                        placeholder = { Text("输入新标签名") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    MobileGlassButton(
                        text = "添加",
                        onClick = {
                            val cleaned = newTagInput.trim()
                            if (cleaned.isNotEmpty()) {
                                scope.launch {
                                    container.repository.updateEvent(
                                        eventId,
                                        EventUpdateRequest(
                                            tagIds = boundIds.toList(),
                                            newTags = listOf(cleaned),
                                        ),
                                    ).onSuccess { updated ->
                                        applyLoadedEvent(updated, forceResetFields = false)
                                        container.repository.listBookTags(updated.bookId).onSuccess { bookTags = it }
                                        newTagInput = ""
                                    }
                                }
                            }
                        },
                        enabled = newTagInput.isNotBlank(),
                        variant = MobileGlassButtonVariant.Primary,
                        minHeight = 44.dp,
                    )
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    bookTags.forEach { tag ->
                        val isBound = tag.id in boundIds
                        TagChip(
                            name = tag.name,
                            colorHex = tag.color,
                            selected = isBound,
                            onClick = {
                                val nextIds = if (isBound) boundIds - tag.id else boundIds + tag.id
                                scope.launch {
                                    container.repository.updateEvent(
                                        eventId,
                                        EventUpdateRequest(tagIds = nextIds.toList()),
                                    ).onSuccess { applyLoadedEvent(it, forceResetFields = false) }
                                }
                            },
                        )
                    }
                }
                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }

    // 重跑 AI 分析弹窗（选模型 + replace_uncompleted / append）
    if (showReanalyzeDialog) {
        var selectedModelId by remember {
            mutableStateOf(
                currentEvent?.aiProviderId ?: llmOptions.firstOrNull { it.isDefault }?.id ?: llmOptions.firstOrNull()?.id
            )
        }
        var strategy by remember { mutableStateOf("replace_uncompleted") }
        AlertDialog(
            onDismissRequest = { showReanalyzeDialog = false },
            containerColor = colors.bgSurface,
            title = { Text("触发 / 重跑 AI 分析", color = colors.ink1) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (llmOptions.isNotEmpty()) {
                        Text("选择大模型", style = MaterialTheme.typography.labelMedium, color = colors.ink2)
                        llmOptions.forEach { opt ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selectedModelId = opt.id },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                RadioButton(selected = selectedModelId == opt.id, onClick = { selectedModelId = opt.id })
                                Column {
                                    Text(opt.name, color = colors.ink1)
                                    Text(opt.modelName, style = MaterialTheme.typography.labelSmall, color = colors.ink3)
                                }
                            }
                        }
                    }
                    Text("关联待办合并策略", style = MaterialTheme.typography.labelMedium, color = colors.ink2)
                    listOf(
                        "replace_uncompleted" to "替换未完成的 AI 待办（保留手工与已完成）",
                        "append" to "仅追加新识别的待办",
                    ).forEach { (key, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { strategy = key },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = strategy == key, onClick = { strategy = key })
                            Text(label, style = MaterialTheme.typography.bodyMedium, color = colors.ink1)
                        }
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showReanalyzeDialog = false }) { Text("取消", color = colors.ink2) }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showReanalyzeDialog = false
                        scope.launch {
                            container.repository.analyzeEvent(eventId, selectedModelId, strategy)
                                .onSuccess { updated ->
                                    applyLoadedEvent(updated, forceResetFields = false)
                                    snackbarHostState.showSnackbar("已提交 AI 队列，分析完成后将自动更新")
                                }
                                .onFailure { snackbarHostState.showSnackbar(it.message ?: "触发 AI 失败") }
                        }
                    },
                ) { Text("开始分析", color = colors.accentBlue, fontWeight = FontWeight.SemiBold) }
            },
        )
    }

    if (showArchiveDialog && currentEvent != null) {
        ConfirmArchiveEventDialog(
            eventTitle = currentEvent.title,
            uncompletedTodoCount = currentEvent.todos.count { !it.isDone },
            onDismiss = { showArchiveDialog = false },
            onConfirm = { archiveTodos ->
                showArchiveDialog = false
                scope.launch {
                    container.repository.updateEvent(
                        eventId,
                        EventUpdateRequest(isArchived = true, archiveTodos = archiveTodos),
                    ).onSuccess {
                        applyLoadedEvent(it, forceResetFields = false)
                        snackbarHostState.showSnackbar("事件已搞定归档")
                    }
                }
            },
        )
    }

    if (showConvertToNoteDialog && currentEvent != null) {
        ConfirmConvertToNoteDialog(
            eventTitle = currentEvent.title,
            todoCount = currentEvent.todos.size,
            onDismiss = { showConvertToNoteDialog = false },
            onConfirm = {
                showConvertToNoteDialog = false
                scope.launch {
                    container.repository.convertEventToNote(eventId)
                        .onSuccess { converted ->
                            view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                            applyLoadedEvent(converted, forceResetFields = true)
                            editingNote = false
                            snackbarHostState.showSnackbar("已转化为笔记，原待办已合入正文")
                        }
                        .onFailure { err ->
                            snackbarHostState.showSnackbar(err.message ?: "转化笔记失败")
                        }
                }
            },
        )
    }

    if (showDeleteDialog && currentEvent != null) {
        ConfirmDeleteEventDialog(
            eventTitle = currentEvent.title,
            todoCount = if (currentEvent.isNote) 0 else currentEvent.todos.size,
            onDismiss = { showDeleteDialog = false },
            onConfirm = { deleteTodos ->
                showDeleteDialog = false
                scope.launch {
                    container.repository.deleteEvent(eventId, deleteTodos = deleteTodos)
                        .onSuccess { onNavigateBack() }
                        .onFailure { snackbarHostState.showSnackbar(it.message ?: "删除失败") }
                }
            },
        )
    }

    if (showDirtyDialog) {
        AlertDialog(
            onDismissRequest = { showDirtyDialog = false },
            containerColor = colors.bgSurface,
            title = { Text("有未保存的编辑", color = colors.ink1) },
            text = { Text("是否保存对标题、正文或 AI 摘要的修改后再离开？", color = colors.ink2) },
            dismissButton = {
                TextButton(onClick = {
                    showDirtyDialog = false
                    onNavigateBack()
                }) { Text("放弃修改", color = colors.red) }
            },
            confirmButton = {
                TextButton(onClick = {
                    showDirtyDialog = false
                    saveTextChanges(popAfterSave = true)
                }) { Text("保存离开", color = colors.accentBlue, fontWeight = FontWeight.SemiBold) }
            },
        )
    }

    editingTodo?.let { target ->
        TodoEditSheet(
            container = container,
            todo = target,
            books = books,
            defaultBookId = target.bookId,
            onDismiss = { editingTodo = null },
            onSaved = { loadEvent(forceResetFields = false) },
            onDeleted = { loadEvent(forceResetFields = false) },
        )
    }
}
