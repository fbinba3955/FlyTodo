package com.flytodo.android.feature.share

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.IntentCompat
import coil3.compose.AsyncImage
import com.flytodo.android.AppContainer
import com.flytodo.android.FlyTodoApplication
import com.flytodo.android.MainActivity
import com.flytodo.android.core.designsystem.FlyTodoDimens
import com.flytodo.android.core.designsystem.FlyTodoTheme
import com.flytodo.android.core.designsystem.flymby.MobileGlassButton
import com.flytodo.android.core.designsystem.flymby.MobileGlassButtonVariant
import com.flytodo.android.core.model.AttachmentType
import com.flytodo.android.core.model.DraftAttachment
import com.flytodo.android.core.model.DraftEvent
import com.flytodo.android.core.model.DraftStatus
import com.flytodo.android.core.model.EventBookItem
import com.flytodo.android.core.model.ThemeMode
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

/**
 * 系统分享透明半屏接收 Activity（对齐设计文档 3.3 & 5.3 节）：
 * - 接收 ACTION_SEND / ACTION_SEND_MULTIPLE（图片、音频、纯文本）
 * - 立即在 Dispatchers.IO 将 content:// 拷贝到 files/drafts/{draftId}/，释放临时权限依赖
 * - 展示半屏 ModalBottomSheet（附件预览、事件簿快选、补充简介、AI 开关）
 * - 一键提交入队 DraftUploadWorker 并立即 finish() 无缝返回微信/相册原 App
 */
class ShareReceiveActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container = (application as FlyTodoApplication).container

        setContent {
            val themeMode by container.preferencesStore.themeMode.collectAsState(initial = ThemeMode.DARK)
            FlyTodoTheme(themeMode = themeMode) {
                ShareReceiveSheetContent(
                    container = container,
                    shareIntent = intent,
                    onDone = { toastMsg ->
                        if (!toastMsg.isNullOrBlank()) {
                            Toast.makeText(this, toastMsg, Toast.LENGTH_SHORT).show()
                        }
                        finish()
                    },
                    onOpenMainLogin = {
                        startActivity(
                            Intent(this, MainActivity::class.java).apply {
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                            }
                        )
                        finish()
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ShareReceiveSheetContent(
    container: AppContainer,
    shareIntent: Intent?,
    onDone: (String?) -> Unit,
    onOpenMainLogin: () -> Unit,
) {
    val colors = FlyTodoTheme.colors
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val draftId = remember { UUID.randomUUID().toString() }
    val clientRequestId = remember { UUID.randomUUID().toString() }

    var books by remember { mutableStateOf<List<EventBookItem>>(emptyList()) }
    var selectedBookId by remember { mutableStateOf<String?>(null) }
    var note by remember { mutableStateOf("") }
    var useAi by remember { mutableStateOf(true) }
    var attachments by remember { mutableStateOf<List<DraftAttachment>>(emptyList()) }
    var preparing by remember { mutableStateOf(true) }
    var warningMsg by remember { mutableStateOf<String?>(null) }
    var isLoggedIn by remember { mutableStateOf(false) }
    var profileId by remember { mutableStateOf("") }

    // 协程立即将分享内容安全拷贝到应用私有沙箱 files/drafts/{draftId}/
    LaunchedEffect(shareIntent) {
        val profile = container.preferencesStore.snapshotActiveProfile()
        isLoggedIn = profile != null && profile.isLoggedIn &&
            !container.tokenStore.getToken(profile.tokenRefKey).isNullOrBlank()
        profileId = profile?.profileId ?: "unassigned"
        val maxImages = (profile?.serverCapabilities?.maxImagesPerEvent ?: 9).coerceIn(1, 20)
        val maxImageSizeMb = profile?.serverCapabilities?.maxImageSizeMb ?: 10
        useAi = profile?.serverCapabilities?.hasDefaultLlm ?: true

        if (profile != null) {
            books = container.repository.getCachedBooks(profile.profileId)
            selectedBookId = profile.lastActiveBookId ?: profile.defaultBookId ?: books.firstOrNull()?.id
        }

        if (shareIntent != null) {
            val sharedText = listOfNotNull(
                shareIntent.getStringExtra(Intent.EXTRA_SUBJECT)?.takeIf { it.isNotBlank() },
                shareIntent.getStringExtra(Intent.EXTRA_TEXT)?.takeIf { it.isNotBlank() },
            ).joinToString("\n")
            if (sharedText.isNotBlank()) note = sharedText

            val mime = shareIntent.type.orEmpty().lowercase()
            val uris = mutableListOf<Uri>()
            when (shareIntent.action) {
                Intent.ACTION_SEND -> {
                    IntentCompat.getParcelableExtra(shareIntent, Intent.EXTRA_STREAM, Uri::class.java)
                        ?.let { uris.add(it) }
                }
                Intent.ACTION_SEND_MULTIPLE -> {
                    IntentCompat.getParcelableArrayListExtra(shareIntent, Intent.EXTRA_STREAM, Uri::class.java)
                        ?.let { uris.addAll(it) }
                }
            }

            val type = if (mime.startsWith("audio/")) AttachmentType.AUDIO else AttachmentType.IMAGE
            val limit = if (type == AttachmentType.AUDIO) 5 else maxImages
            val maxSizeMb = if (type == AttachmentType.AUDIO) maxOf(30, maxImageSizeMb) else maxImageSizeMb

            val trimmed = uris.take(limit)
            if (uris.size > limit) {
                warningMsg = "分享文件超过上限，已自动保留前 $limit 个"
            }

            val copied = mutableListOf<DraftAttachment>()
            trimmed.forEachIndexed { idx, uri ->
                container.sandboxFileManager.copyUriToDraftSandbox(
                    uri = uri,
                    draftId = draftId,
                    type = type,
                    sortOrder = idx,
                    maxSizeMb = maxSizeMb,
                ).onSuccess { copied.add(it) }
                    .onFailure { warningMsg = it.message }
            }
            attachments = copied
        }
        preparing = false
    }

    Box(modifier = Modifier.fillMaxSize()) {
        ModalBottomSheet(
            onDismissRequest = {
                container.sandboxFileManager.deleteDraftDir(draftId)
                onDone(null)
            },
            sheetState = sheetState,
            containerColor = colors.bgSurface,
            shape = RoundedCornerShape(topStart = FlyTodoDimens.radiusSheet, topEnd = FlyTodoDimens.radiusSheet),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "记入 FlyTodo",
                        style = MaterialTheme.typography.headlineSmall,
                        color = colors.ink1,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = if (useAi) colors.accentBlue else colors.ink3,
                            modifier = Modifier.size(16.dp),
                        )
                        Text("AI 总结", style = MaterialTheme.typography.labelMedium, color = colors.ink2)
                        Switch(checked = useAi, onCheckedChange = { useAi = it })
                    }
                }

                if (preparing) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 20.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = colors.accentBlue)
                        Spacer(modifier = Modifier.size(10.dp))
                        Text("正在安全转存分享内容…", color = colors.ink2)
                    }
                } else {
                    if (attachments.isNotEmpty()) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(vertical = 2.dp),
                        ) {
                            items(attachments, key = { it.id }) { att ->
                                if (att.type == AttachmentType.IMAGE) {
                                    AsyncImage(
                                        model = File(att.localPath),
                                        contentDescription = att.fileName,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(70.dp)
                                            .clip(RoundedCornerShape(FlyTodoDimens.radiusMd))
                                            .border(1.dp, colors.line, RoundedCornerShape(FlyTodoDimens.radiusMd)),
                                    )
                                } else {
                                    Surface(
                                        shape = RoundedCornerShape(FlyTodoDimens.radiusMd),
                                        color = colors.bgSubtle,
                                        border = BorderStroke(1.dp, colors.line),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = colors.accentBlue, modifier = Modifier.size(16.dp))
                                            Text(att.fileName, style = MaterialTheme.typography.labelMedium, color = colors.ink1)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (books.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(books, key = { it.id }) { book ->
                                val selected = book.id == selectedBookId
                                Surface(
                                    onClick = { selectedBookId = book.id },
                                    shape = RoundedCornerShape(FlyTodoDimens.radiusPill),
                                    color = if (selected) colors.accentBlueSoft else colors.bgSubtle,
                                    border = BorderStroke(1.dp, if (selected) colors.accentBlueBorder else colors.line),
                                ) {
                                    Text(
                                        text = book.name,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) colors.accentBlue else colors.ink2,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    )
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = note,
                        onValueChange = { if (it.length <= 5000) note = it },
                        placeholder = { Text("补充一句说明或备注（可选）") },
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    if (!warningMsg.isNullOrBlank()) {
                        Text(warningMsg!!, style = MaterialTheme.typography.labelMedium, color = colors.amber)
                    }

                    if (!isLoggedIn) {
                        Text(
                            text = "尚未登录 FlyTodo 服务器，可先暂存草稿箱或前往登录。",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.amber,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            MobileGlassButton(
                                text = "暂存草稿箱",
                                onClick = {
                                    scope.launch {
                                        val now = System.currentTimeMillis()
                                        container.repository.saveDraft(
                                            DraftEvent(
                                                draftId = draftId,
                                                profileId = profileId,
                                                clientRequestId = clientRequestId,
                                                bookId = selectedBookId,
                                                title = "",
                                                note = note.trim(),
                                                saveMode = if (useAi) "ai" else "raw",
                                                providerId = null,
                                                tagIds = emptyList(),
                                                newTags = emptyList(),
                                                source = "android_share",
                                                attachments = attachments,
                                                status = DraftStatus.LOCAL_DRAFT,
                                                retryCount = 0,
                                                lastError = null,
                                                createdAt = now,
                                                updatedAt = now,
                                            ),
                                            enqueueNow = false,
                                        )
                                        onDone("已暂存到离线草稿箱")
                                    }
                                },
                                variant = MobileGlassButtonVariant.Normal,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp),
                            )
                            MobileGlassButton(
                                text = "去登录",
                                onClick = onOpenMainLogin,
                                variant = MobileGlassButtonVariant.Primary,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp),
                            )
                        }
                    } else {
                        MobileGlassButton(
                            onClick = {
                                scope.launch {
                                    val now = System.currentTimeMillis()
                                    container.repository.saveDraft(
                                        DraftEvent(
                                            draftId = draftId,
                                            profileId = profileId,
                                            clientRequestId = clientRequestId,
                                            bookId = selectedBookId,
                                            title = "",
                                            note = note.trim(),
                                            saveMode = if (useAi) "ai" else "raw",
                                            providerId = null,
                                            tagIds = emptyList(),
                                            newTags = emptyList(),
                                            source = "android_share",
                                            attachments = attachments,
                                            status = DraftStatus.QUEUED,
                                            retryCount = 0,
                                            lastError = null,
                                            createdAt = now,
                                            updatedAt = now,
                                        ),
                                        enqueueNow = true,
                                    )
                                    onDone("已提交，后台上传中")
                                }
                            },
                            enabled = note.isNotBlank() || attachments.isNotEmpty(),
                            variant = MobileGlassButtonVariant.Primary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                        ) {
                            Text(
                                text = if (useAi) "AI 保存并后台上传" else "原样保存并后台上传",
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}
