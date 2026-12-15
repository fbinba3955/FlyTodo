package com.flytodo.android.feature.composer

import android.Manifest
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import coil3.compose.AsyncImage
import com.flytodo.android.AppContainer
import com.flytodo.android.core.designsystem.FlyMarkdownView
import com.flytodo.android.core.designsystem.FlyTodoDimens
import com.flytodo.android.core.designsystem.FlyTodoTheme
import com.flytodo.android.core.designsystem.TagChip
import com.flytodo.android.core.designsystem.flymby.MobileGlassButton
import com.flytodo.android.core.designsystem.flymby.MobileGlassButtonDefaults
import com.flytodo.android.core.designsystem.flymby.MobileGlassButtonVariant
import com.flytodo.android.core.designsystem.flymby.MobileTopBarActionButton
import com.flytodo.android.core.model.AttachmentType
import com.flytodo.android.core.model.DraftAttachment
import com.flytodo.android.core.model.DraftEvent
import com.flytodo.android.core.model.DraftStatus
import com.flytodo.android.core.model.EventBookItem
import com.flytodo.android.core.model.LlmProviderOption
import com.flytodo.android.core.model.QuickCaptureAction
import com.flytodo.android.core.model.TagItem
import com.flytodo.android.core.util.DateTimeUtils
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

/**
 * 一体化事件记录页（独立入栈路由：composer?bookId={bookId}&action={action}&draftId={draftId}）：
 * - 大输入框支持 Markdown +「编辑 / 预览」切换
 * - 拍照 + PickMultipleVisualMedia(9) 多选相册 + 剪贴板图片粘贴 + 现场 M4A 录音（实时振幅 + 试听）+ 音频文件选择
 * - 事件簿 / AI-原样 / 大模型 / 标签选择
 * - 保存 -> 落盘本地草稿表 + client_request_id 幂等防重 + DraftUploadWorker 后台上传
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ComposerScreen(
    container: AppContainer,
    initialBookId: String?,
    initialAction: QuickCaptureAction,
    editDraftId: String?,
    initialEntryType: String = "event",
    onNavigateBack: () -> Unit,
) {
    val colors = FlyTodoTheme.colors
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val activeProfile by container.repository.activeProfileState.collectAsState()
    val profileId = activeProfile?.profileId.orEmpty()
    val capabilities = activeProfile?.serverCapabilities
    val hasDefaultLlm = capabilities?.hasDefaultLlm ?: true
    val maxImages = (capabilities?.maxImagesPerEvent ?: 9).coerceIn(1, 20)
    val maxImageSizeMb = capabilities?.maxImageSizeMb ?: 10
    val maxAudioSizeMb = maxOf(30, maxImageSizeMb)

    val books by remember(profileId) {
        if (profileId.isNotBlank()) container.repository.observeCachedBooks(profileId) else flowOf(emptyList())
    }.collectAsState(initial = emptyList())

    val draftId = remember(editDraftId) { editDraftId ?: UUID.randomUUID().toString() }
    var clientRequestId by remember { mutableStateOf(UUID.randomUUID().toString()) }

    var selectedBookId by remember { mutableStateOf(initialBookId ?: activeProfile?.lastActiveBookId ?: activeProfile?.defaultBookId) }
    var note by remember { mutableStateOf("") }
    var isPreviewMode by remember { mutableStateOf(false) }
    var entryType by remember(initialEntryType) {
        mutableStateOf(if (initialEntryType.equals("note", ignoreCase = true)) "note" else "event")
    }
    var saveMode by remember { mutableStateOf(if (hasDefaultLlm) "ai" else "raw") }
    var llmOptions by remember { mutableStateOf<List<LlmProviderOption>>(emptyList()) }
    var selectedProviderId by remember { mutableStateOf<String?>(null) }

    var bookTags by remember { mutableStateOf<List<TagItem>>(emptyList()) }
    var selectedTagIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var newTags by remember { mutableStateOf<List<String>>(emptyList()) }

    var attachments by remember { mutableStateOf<List<DraftAttachment>>(emptyList()) }
    var showBookSheet by remember { mutableStateOf(false) }
    var showModelSheet by remember { mutableStateOf(false) }
    var showTagSheet by remember { mutableStateOf(false) }
    var showDiscardDialog by remember { mutableStateOf(false) }
    var showRecorderPanel by remember { mutableStateOf(false) }
    var submitting by remember { mutableStateOf(false) }

    val audioRecorder = remember { container.createAudioRecorder() }
    val recordingState by audioRecorder.state.collectAsState()
    val playbackState by container.audioPlaybackController.state.collectAsState()

    var pendingCameraFile by remember { mutableStateOf<File?>(null) }
    var initialActionTriggered by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose {
            audioRecorder.cancel()
        }
    }

    val imageAttachments = attachments.filter { it.type == AttachmentType.IMAGE }
    val audioAttachments = attachments.filter { it.type == AttachmentType.AUDIO }
    val hasContent = note.isNotBlank() || attachments.isNotEmpty()

    // 载入草稿（从草稿箱进入再编辑）
    LaunchedEffect(editDraftId) {
        if (!editDraftId.isNullOrBlank()) {
            val draft = container.repository.getDraft(editDraftId)
            if (draft != null) {
                clientRequestId = draft.clientRequestId
                selectedBookId = draft.bookId ?: selectedBookId
                note = draft.note
                saveMode = draft.saveMode
                entryType = draft.entryType.ifBlank { "event" }
                selectedProviderId = draft.providerId
                selectedTagIds = draft.tagIds.toSet()
                newTags = draft.newTags
                attachments = draft.attachments
            }
        }
    }

    LaunchedEffect(Unit) {
        container.repository.listLlmOptions().onSuccess { list ->
            llmOptions = list
            if (selectedProviderId == null) {
                selectedProviderId = list.firstOrNull { it.isDefault }?.id ?: list.firstOrNull()?.id
            }
        }
    }

    LaunchedEffect(selectedBookId) {
        val bid = selectedBookId ?: return@LaunchedEffect
        container.repository.listBookTags(bid).onSuccess { bookTags = it }
    }

    // 拍照 Launcher
    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture(),
    ) { success ->
        val file = pendingCameraFile
        pendingCameraFile = null
        if (success && file != null && file.exists()) {
            scope.launch {
                container.sandboxFileManager.copyLocalFileToDraftSandbox(
                    sourceFile = file,
                    draftId = draftId,
                    type = AttachmentType.IMAGE,
                    mimeType = "image/jpeg",
                    sortOrder = imageAttachments.size,
                    maxSizeMb = maxImageSizeMb,
                ).onSuccess { att ->
                    attachments = attachments + att
                    file.delete()
                }.onFailure { err ->
                    snackbarHostState.showSnackbar(err.message ?: "保存拍照图片失败")
                }
            }
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            val (file, uri) = container.sandboxFileManager.createCameraCaptureFileAndUri()
            pendingCameraFile = file
            cameraLauncher.launch(uri)
        } else {
            scope.launch { snackbarHostState.showSnackbar("需要相机权限才能拍照") }
        }
    }

    fun launchCamera() {
        if (imageAttachments.size >= maxImages) {
            scope.launch { snackbarHostState.showSnackbar("最多上传 $maxImages 张图片") }
            return
        }
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            val (file, uri) = container.sandboxFileManager.createCameraCaptureFileAndUri()
            pendingCameraFile = file
            cameraLauncher.launch(uri)
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    // 多图相册选择器（最多 9 张）
    val multiPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 9),
    ) { uris: List<Uri> ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        val remaining = (maxImages - imageAttachments.size).coerceAtLeast(0)
        if (remaining == 0) {
            scope.launch { snackbarHostState.showSnackbar("图片数量已达上限 ($maxImages 张)") }
            return@rememberLauncherForActivityResult
        }
        val slice = uris.take(remaining)
        scope.launch {
            val added = mutableListOf<DraftAttachment>()
            slice.forEachIndexed { idx, uri ->
                container.sandboxFileManager.copyUriToDraftSandbox(
                    uri = uri,
                    draftId = draftId,
                    type = AttachmentType.IMAGE,
                    sortOrder = imageAttachments.size + idx,
                    maxSizeMb = maxImageSizeMb,
                ).onSuccess { added.add(it) }
                    .onFailure { snackbarHostState.showSnackbar(it.message ?: "读取图片失败") }
            }
            if (added.isNotEmpty()) {
                attachments = attachments + added
            }
            if (uris.size > remaining) {
                snackbarHostState.showSnackbar("已截取前 $remaining 张图片（单事件上限 $maxImages 张）")
            }
        }
    }

    // 音频文件选择器
    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        if (audioAttachments.size >= 5) {
            scope.launch { snackbarHostState.showSnackbar("单个事件最多附加 5 个音频文件") }
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            container.sandboxFileManager.copyUriToDraftSandbox(
                uri = uri,
                draftId = draftId,
                type = AttachmentType.AUDIO,
                sortOrder = audioAttachments.size,
                maxSizeMb = maxAudioSizeMb,
            ).onSuccess { att ->
                attachments = attachments + att
            }.onFailure { err ->
                snackbarHostState.showSnackbar(err.message ?: "导入音频失败")
            }
        }
    }

    // 录音权限与启动
    fun startAudioRecording() {
        if (audioAttachments.size >= 5) {
            scope.launch { snackbarHostState.showSnackbar("单个事件最多附加 5 个音频") }
            return
        }
        showRecorderPanel = true
        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        audioRecorder.start(container.sandboxFileManager.draftDir(draftId)).onFailure { err ->
            scope.launch { snackbarHostState.showSnackbar(err.message ?: "录音启动失败") }
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            startAudioRecording()
        } else {
            scope.launch { snackbarHostState.showSnackbar("需要麦克风权限才能现场录音") }
        }
    }

    fun requestStartRecording() {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            startAudioRecording()
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    // 处理从 Speed-Dial「📷 相机」或「🎙️ 麦克风」直接进入的快捷动作
    LaunchedEffect(initialAction) {
        if (!initialActionTriggered && editDraftId == null) {
            initialActionTriggered = true
            when (initialAction) {
                QuickCaptureAction.CAMERA -> {
                    multiPhotoLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
                QuickCaptureAction.AUDIO -> {
                    requestStartRecording()
                }
                QuickCaptureAction.NOTE -> Unit
            }
        }
    }

    fun pasteClipboardImage() {
        if (imageAttachments.size >= maxImages) {
            scope.launch { snackbarHostState.showSnackbar("图片数量已达上限 ($maxImages 张)") }
            return
        }
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = cm.primaryClip
        if (clip == null || clip.itemCount == 0) {
            scope.launch { snackbarHostState.showSnackbar("剪贴板为空") }
            return
        }
        val uri = clip.getItemAt(0).uri
        if (uri == null) {
            val text = clip.getItemAt(0).coerceToText(context)?.toString().orEmpty()
            if (text.isNotBlank()) {
                note = if (note.isBlank()) text else "$note\n$text"
                scope.launch { snackbarHostState.showSnackbar("已粘贴剪贴板文字") }
            } else {
                scope.launch { snackbarHostState.showSnackbar("剪贴板中没有图片") }
            }
            return
        }
        scope.launch {
            container.sandboxFileManager.copyUriToDraftSandbox(
                uri = uri,
                draftId = draftId,
                type = AttachmentType.IMAGE,
                sortOrder = imageAttachments.size,
                maxSizeMb = maxImageSizeMb,
            ).onSuccess { att ->
                attachments = attachments + att
                snackbarHostState.showSnackbar("已粘贴剪贴板图片")
            }.onFailure {
                snackbarHostState.showSnackbar("剪贴板内容不是有效图片")
            }
        }
    }

    fun saveAndExit(asLocalDraftOnly: Boolean) {
        if (submitting) return
        if (!hasContent) {
            onNavigateBack()
            return
        }
        if (recordingState.isRecording) {
            audioRecorder.stop()?.let { (file, dur) ->
                attachments = attachments + DraftAttachment(
                    id = UUID.randomUUID().toString(),
                    type = AttachmentType.AUDIO,
                    localPath = file.absolutePath,
                    fileName = file.name,
                    mimeType = "audio/mp4",
                    fileSizeBytes = file.length(),
                    durationMs = dur,
                    sortOrder = audioAttachments.size,
                )
            }
        }
        scope.launch {
            submitting = true
            val now = System.currentTimeMillis()
            val draft = DraftEvent(
                draftId = draftId,
                profileId = profileId,
                clientRequestId = clientRequestId,
                bookId = selectedBookId,
                title = "",
                note = note.trim().take(5000),
                saveMode = saveMode,
                entryType = entryType,
                providerId = if (saveMode == "ai") selectedProviderId else null,
                tagIds = selectedTagIds.toList(),
                newTags = newTags,
                source = "android_app",
                attachments = attachments,
                status = if (asLocalDraftOnly) DraftStatus.LOCAL_DRAFT else DraftStatus.QUEUED,
                retryCount = 0,
                lastError = null,
                createdAt = now,
                updatedAt = now,
            )
            container.repository.saveDraft(draft, enqueueNow = !asLocalDraftOnly)
            selectedBookId?.let { container.repository.updateLastActiveBook(it) }
            submitting = false
            onNavigateBack()
        }
    }

    BackHandler {
        if (hasContent) showDiscardDialog = true else onNavigateBack()
    }

    val activeBookName = books.firstOrNull { it.id == selectedBookId }?.name ?: "默认事件簿"

    Scaffold(
        containerColor = colors.bgSurface,
        contentWindowInsets = WindowInsets(0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.bgSurface)
                    .statusBarsPadding(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MobileTopBarActionButton(
                        onClick = {
                            if (hasContent) showDiscardDialog = true else onNavigateBack()
                        },
                        circleSize = 38.dp,
                        touchTargetSize = 40.dp,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "取消",
                            modifier = Modifier.size(20.dp),
                        )
                    }

                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.Center,
                    ) {
                        Surface(
                            onClick = { showBookSheet = true },
                            shape = RoundedCornerShape(FlyTodoDimens.radiusPill),
                            color = colors.bgSubtle,
                            border = BorderStroke(1.dp, colors.line),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = activeBookName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.ink1,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = "选择事件簿",
                                    tint = colors.ink3,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }

                    MobileGlassButton(
                        text = when {
                            entryType == "note" && saveMode == "ai" -> "AI 存笔记"
                            entryType == "note" -> "保存笔记"
                            saveMode == "ai" -> "AI 保存"
                            else -> "原样保存"
                        },
                        onClick = { saveAndExit(asLocalDraftOnly = false) },
                        enabled = hasContent && !submitting,
                        variant = MobileGlassButtonVariant.Primary,
                        fontSize = 13.sp,
                        contentPadding = MobileGlassButtonDefaults.CompactContentPadding,
                        minHeight = 36.dp,
                    )
                }
                HorizontalDivider(thickness = 1.dp, color = colors.line)
            }
        },
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.bgSurface)
                    .imePadding()
                    .navigationBarsPadding(),
            ) {
                // 现场 M4A 录音面板
                if (showRecorderPanel) {
                    HorizontalDivider(thickness = 1.dp, color = colors.line)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(colors.redSoft)
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(colors.red),
                        )
                        // 实时振幅条
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .height(26.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            val bars = recordingState.amplitudes.ifEmpty { List(12) { 0.15f } }
                            bars.forEach { amp ->
                                Box(
                                    modifier = Modifier
                                        .width(3.dp)
                                        .fillMaxHeight(amp.coerceIn(0.15f, 1f))
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(colors.red),
                                )
                            }
                        }
                        Text(
                            text = DateTimeUtils.formatDurationMs(recordingState.durationMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.red,
                            fontWeight = FontWeight.SemiBold,
                        )
                        IconButton(onClick = {
                            audioRecorder.cancel()
                            showRecorderPanel = false
                        }) {
                            Icon(Icons.Rounded.Close, contentDescription = "取消录音", tint = colors.ink2)
                        }
                        Surface(
                            onClick = {
                                val result = audioRecorder.stop()
                                showRecorderPanel = false
                                if (result != null) {
                                    val (file, durMs) = result
                                    attachments = attachments + DraftAttachment(
                                        id = UUID.randomUUID().toString(),
                                        type = AttachmentType.AUDIO,
                                        localPath = file.absolutePath,
                                        fileName = file.name,
                                        mimeType = "audio/mp4",
                                        fileSizeBytes = file.length(),
                                        durationMs = durMs,
                                        sortOrder = audioAttachments.size,
                                    )
                                }
                            },
                            shape = CircleShape,
                            color = colors.red,
                            modifier = Modifier.size(36.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.Stop, contentDescription = "完成录音", tint = Color.White, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }

                // 轻盈属性胶囊行（统一 32dp 高度与垂直居中，彻底消除事件/笔记与右侧胶囊错位）
                HorizontalDivider(thickness = 1.dp, color = colors.line)
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    item {
                        Row(
                            modifier = Modifier
                                .height(32.dp)
                                .clip(RoundedCornerShape(FlyTodoDimens.radiusPill))
                                .background(colors.bgSubtle)
                                .border(1.dp, colors.line, RoundedCornerShape(FlyTodoDimens.radiusPill))
                                .padding(2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            listOf("event" to "事件", "note" to "笔记").forEach { (typeKey, label) ->
                                val selected = entryType == typeKey
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(FlyTodoDimens.radiusPill))
                                        .background(
                                            when {
                                                selected && typeKey == "note" -> colors.amberSoft
                                                selected -> colors.accentBlueSoft
                                                else -> Color.Transparent
                                            },
                                        )
                                        .clickable { entryType = typeKey }
                                        .padding(horizontal = 10.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                        color = when {
                                            selected && typeKey == "note" -> colors.amber
                                            selected -> colors.accentBlue
                                            else -> colors.ink3
                                        },
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                }
                            }
                        }
                    }

                    item {
                        val isAi = saveMode == "ai"
                        Row(
                            modifier = Modifier
                                .height(32.dp)
                                .clip(RoundedCornerShape(FlyTodoDimens.radiusPill))
                                .background(if (isAi) colors.accentBlueSoft else colors.bgSubtle)
                                .border(
                                    1.dp,
                                    if (isAi) colors.accentBlueBorder else colors.line,
                                    RoundedCornerShape(FlyTodoDimens.radiusPill),
                                )
                                .clickable {
                                    if (!hasDefaultLlm && !isAi) {
                                        scope.launch { snackbarHostState.showSnackbar("当前服务器尚未配置默认大模型，仅支持原样保存") }
                                    } else {
                                        saveMode = if (isAi) "raw" else "ai"
                                    }
                                }
                                .padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = if (isAi) Icons.Rounded.AutoAwesome else Icons.Rounded.Description,
                                contentDescription = null,
                                tint = if (isAi) colors.accentBlue else colors.ink2,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = if (isAi) "AI 分析保存" else "原样保存",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isAi) colors.accentBlue else colors.ink2,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }

                    if (saveMode == "ai" && llmOptions.size > 1) {
                        item {
                            val currentModel = llmOptions.firstOrNull { it.id == selectedProviderId }?.name ?: "默认模型"
                            Box(
                                modifier = Modifier
                                    .height(32.dp)
                                    .clip(RoundedCornerShape(FlyTodoDimens.radiusPill))
                                    .background(colors.bgSubtle)
                                    .border(1.dp, colors.line, RoundedCornerShape(FlyTodoDimens.radiusPill))
                                    .clickable { showModelSheet = true }
                                    .padding(horizontal = 10.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "模型：$currentModel",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.ink2,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }

                    item {
                        val tagTotal = selectedTagIds.size + newTags.size
                        Row(
                            modifier = Modifier
                                .height(32.dp)
                                .clip(RoundedCornerShape(FlyTodoDimens.radiusPill))
                                .background(if (tagTotal > 0) colors.accentBlueSoft else colors.bgSubtle)
                                .border(
                                    1.dp,
                                    if (tagTotal > 0) colors.accentBlueBorder else colors.line,
                                    RoundedCornerShape(FlyTodoDimens.radiusPill),
                                )
                                .clickable { showTagSheet = true }
                                .padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Tag,
                                contentDescription = null,
                                tint = if (tagTotal > 0) colors.accentBlue else colors.ink2,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = if (tagTotal > 0) "标签 ($tagTotal)" else "添加标签",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (tagTotal > 0) colors.accentBlue else colors.ink2,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }

                // 贴底快捷工具栏：拍照 / 相册多选 / 现场录音 / 音频文件 / 粘贴剪贴板图片
                HorizontalDivider(thickness = 1.dp, color = colors.line)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { launchCamera() }) {
                            Icon(Icons.Rounded.CameraAlt, contentDescription = "拍照", tint = colors.ink2)
                        }
                        IconButton(onClick = {
                            multiPhotoLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }) {
                            Icon(Icons.Rounded.PhotoLibrary, contentDescription = "相册多选", tint = colors.ink2)
                        }
                        IconButton(onClick = { requestStartRecording() }) {
                            Icon(
                                imageVector = Icons.Rounded.Mic,
                                contentDescription = "现场录音",
                                tint = if (recordingState.isRecording) colors.red else colors.ink2,
                            )
                        }
                        IconButton(onClick = {
                            audioPickerLauncher.launch(arrayOf("audio/*"))
                        }) {
                            Icon(Icons.Rounded.AttachFile, contentDescription = "选择音频文件", tint = colors.ink2)
                        }
                        IconButton(onClick = { pasteClipboardImage() }) {
                            Icon(Icons.Rounded.ContentPaste, contentDescription = "粘贴剪贴板图片", tint = colors.ink2)
                        }
                    }

                    Text(
                        text = "${note.length}/5000",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.ink3,
                        modifier = Modifier.padding(end = 10.dp),
                    )
                }
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Markdown 编辑 / 预览轻量切换
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "支持 Markdown 语法",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.ink3,
                )
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(FlyTodoDimens.radiusMd))
                        .background(colors.bgSubtle)
                        .border(1.dp, colors.line, RoundedCornerShape(FlyTodoDimens.radiusMd))
                        .padding(2.dp),
                ) {
                    listOf(false to "编辑", true to "预览").forEach { (preview, label) ->
                        val selected = isPreviewMode == preview
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(FlyTodoDimens.radiusSm))
                                .background(if (selected) colors.bgSurface else colors.bgSubtle)
                                .clickable { isPreviewMode = preview }
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) colors.ink1 else colors.ink3,
                            )
                        }
                    }
                }
            }

            // 核心大文本输入区 / Markdown 预览区
            if (isPreviewMode) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                        .clip(RoundedCornerShape(FlyTodoDimens.radiusMd))
                        .background(colors.bgSubtle)
                        .padding(12.dp),
                ) {
                    if (note.isBlank()) {
                        Text("暂无可预览内容", color = colors.ink3, style = MaterialTheme.typography.bodyMedium)
                    } else {
                        FlyMarkdownView(markdown = note)
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp),
                ) {
                    if (note.isEmpty()) {
                        Text(
                            text = "写下事件经过、关键信息或 Markdown 笔记，也可拍张照、录段音…",
                            style = MaterialTheme.typography.bodyLarge,
                            color = colors.ink3,
                        )
                    }
                    BasicTextField(
                        value = note,
                        onValueChange = { if (it.length <= 5000) note = it },
                        textStyle = TextStyle(
                            fontSize = 15.sp,
                            lineHeight = 23.sp,
                            color = colors.ink1,
                        ),
                        cursorBrush = SolidColor(colors.accentBlue),
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            // 图片附件横向托盘
            if (imageAttachments.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "图片 ${imageAttachments.size} / $maxImages",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.ink3,
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        itemsIndexed(imageAttachments, key = { _, it -> it.id }) { idx, att ->
                            Box(modifier = Modifier.size(84.dp)) {
                                AsyncImage(
                                    model = File(att.localPath),
                                    contentDescription = att.fileName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(FlyTodoDimens.radiusMd))
                                        .border(1.dp, colors.line, RoundedCornerShape(FlyTodoDimens.radiusMd)),
                                )
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(4.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(Color(0xAA000000))
                                        .padding(horizontal = 5.dp, vertical = 1.dp),
                                ) {
                                    Text("${idx + 1}", style = MaterialTheme.typography.labelSmall, color = Color.White)
                                }
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(4.dp)
                                        .size(20.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xAA000000))
                                        .clickable {
                                            attachments = attachments.filterNot { it.id == att.id }
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Rounded.Close, contentDescription = "移除图片", tint = Color.White, modifier = Modifier.size(13.dp))
                                }
                            }
                        }
                    }
                }
            }

            // 音频附件列表（支持内联试听与移除）
            if (audioAttachments.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "音频 ${audioAttachments.size} / 5",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.ink3,
                    )
                    audioAttachments.forEach { att ->
                        val isPlaying = playbackState.activeAudioId == att.id && playbackState.isPlaying
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(FlyTodoDimens.radiusLg))
                                .background(colors.bgSubtle)
                                .border(1.dp, colors.line, RoundedCornerShape(FlyTodoDimens.radiusLg))
                                .clickable {
                                    container.audioPlaybackController.togglePlay(att.id, Uri.fromFile(File(att.localPath)).toString())
                                }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(colors.btnBg),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = "试听",
                                    tint = colors.btnInk,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = att.fileName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.ink1,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = buildString {
                                        if (att.durationMs > 0L) append(DateTimeUtils.formatDurationMs(att.durationMs)).append(" · ")
                                        append(DateTimeUtils.formatFileSize(att.fileSizeBytes))
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.ink3,
                                )
                            }
                            IconButton(
                                onClick = {
                                    if (playbackState.activeAudioId == att.id) container.audioPlaybackController.stop()
                                    attachments = attachments.filterNot { it.id == att.id }
                                },
                                modifier = Modifier.size(28.dp),
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "移除音频", tint = colors.ink3, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    // 取消确认对话框（存为草稿 / 放弃 / 继续编辑）
    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            containerColor = colors.bgSurface,
            title = { Text("离开当前记录？", color = colors.ink1) },
            text = { Text("可将已写内容和附件暂存到离线草稿箱，稍后继续编辑上传。", color = colors.ink2) },
            dismissButton = {
                TextButton(onClick = {
                    showDiscardDialog = false
                    if (editDraftId == null) container.sandboxFileManager.deleteDraftDir(draftId)
                    onNavigateBack()
                }) { Text("放弃", color = colors.red) }
            },
            confirmButton = {
                Row {
                    TextButton(onClick = { showDiscardDialog = false }) { Text("继续编辑", color = colors.ink2) }
                    TextButton(onClick = {
                        showDiscardDialog = false
                        saveAndExit(asLocalDraftOnly = true)
                    }) { Text("存为草稿", color = colors.accentBlue, fontWeight = FontWeight.SemiBold) }
                }
            },
        )
    }

    if (showBookSheet) {
        ModalBottomSheet(
            onDismissRequest = { showBookSheet = false },
            containerColor = colors.bgSurface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("选择目标事件簿", style = MaterialTheme.typography.headlineSmall, color = colors.ink1)
                books.forEach { book ->
                    val selected = book.id == selectedBookId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(FlyTodoDimens.radiusMd))
                            .background(if (selected) colors.accentBlueSoft else colors.bgSubtle)
                            .clickable {
                                selectedBookId = book.id
                                selectedTagIds = emptySet()
                                showBookSheet = false
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                    ) {
                        Text(
                            text = book.name,
                            color = if (selected) colors.accentBlue else colors.ink1,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }

    if (showModelSheet) {
        ModalBottomSheet(
            onDismissRequest = { showModelSheet = false },
            containerColor = colors.bgSurface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("选择分析模型", style = MaterialTheme.typography.headlineSmall, color = colors.ink1)
                llmOptions.forEach { opt ->
                    val selected = opt.id == selectedProviderId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(FlyTodoDimens.radiusMd))
                            .background(if (selected) colors.accentBlueSoft else colors.bgSubtle)
                            .clickable {
                                selectedProviderId = opt.id
                                showModelSheet = false
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column {
                            Text(opt.name, color = if (selected) colors.accentBlue else colors.ink1, fontWeight = FontWeight.Medium)
                            Text(opt.modelName, style = MaterialTheme.typography.labelSmall, color = colors.ink3)
                        }
                        if (opt.isDefault) {
                            Text("默认", style = MaterialTheme.typography.labelMedium, color = colors.accentBlue)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }

    if (showTagSheet) {
        var newTagInput by remember { mutableStateOf("") }
        ModalBottomSheet(
            onDismissRequest = { showTagSheet = false },
            containerColor = colors.bgSurface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("选择或新建标签", style = MaterialTheme.typography.headlineSmall, color = colors.ink1)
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
                        onClick = {
                            val cleaned = newTagInput.trim()
                            if (cleaned.isNotEmpty() && newTags.none { it.equals(cleaned, ignoreCase = true) }) {
                                newTags = newTags + cleaned
                                newTagInput = ""
                            }
                        },
                        enabled = newTagInput.isNotBlank(),
                        variant = MobileGlassButtonVariant.Primary,
                        minWidth = 46.dp,
                        minHeight = 44.dp,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                }

                if (newTags.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        newTags.forEach { t ->
                            TagChip(
                                name = t,
                                colorHex = "#2563EB",
                                selected = true,
                                onRemove = { newTags = newTags - t },
                            )
                        }
                    }
                }

                if (bookTags.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        bookTags.forEach { tag ->
                            val selected = tag.id in selectedTagIds
                            TagChip(
                                name = tag.name,
                                colorHex = tag.color,
                                selected = selected,
                                isAi = tag.isAiCreated,
                                onClick = {
                                    selectedTagIds = if (selected) selectedTagIds - tag.id else selectedTagIds + tag.id
                                },
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }
}
