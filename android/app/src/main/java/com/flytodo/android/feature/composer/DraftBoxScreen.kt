package com.flytodo.android.feature.composer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.flytodo.android.AppContainer
import com.flytodo.android.core.designsystem.EmptyStateView
import com.flytodo.android.core.designsystem.FlyCard
import com.flytodo.android.core.designsystem.FlyTodoDimens
import com.flytodo.android.core.designsystem.FlyTodoTheme
import com.flytodo.android.core.model.AttachmentType
import com.flytodo.android.core.model.DraftEvent
import com.flytodo.android.core.model.DraftStatus
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 离线草稿箱（独立入栈路由：drafts）：
 * 展示 LOCAL_DRAFT / QUEUED / UPLOADING / FAILED_RETRYABLE / FAILED_FATAL，
 * 支持单条重试、全部续传、进入记录器修改重发、删除并清理沙箱文件。
 */
@Composable
fun DraftBoxScreen(
    container: AppContainer,
    onNavigateBack: () -> Unit,
    onEditDraft: (draftId: String) -> Unit,
) {
    val colors = FlyTodoTheme.colors
    val scope = rememberCoroutineScope()
    val activeProfile by container.repository.activeProfileState.collectAsState()
    val profileId = activeProfile?.profileId
    val drafts by remember(profileId) {
        if (profileId != null) container.repository.observeDrafts(profileId) else flowOf(emptyList())
    }.collectAsState(initial = emptyList())

    Scaffold(
        containerColor = colors.bgCanvas,
        topBar = {
            Surface(color = colors.bgSurface) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回", tint = colors.ink1)
                    }
                    Text(
                        text = "离线草稿箱",
                        style = MaterialTheme.typography.headlineSmall,
                        color = colors.ink1,
                        modifier = Modifier.weight(1f),
                    )
                    if (drafts.isNotEmpty() && profileId != null) {
                        TextButton(onClick = {
                            scope.launch { container.repository.retryAllDrafts(profileId) }
                        }) {
                            Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.size(4.dp))
                            Text("全部续传")
                        }
                    }
                }
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (drafts.isEmpty()) {
                item {
                    EmptyStateView(
                        title = "离线草稿箱为空",
                        subtitle = "弱网提交或系统分享的内容会自动保存在此，联网后凭幂等键静默续传不丢失",
                    )
                }
            } else {
                items(drafts, key = { it.draftId }) { draft ->
                    DraftCard(
                        draft = draft,
                        onRetry = { scope.launch { container.repository.retryDraft(draft.draftId) } },
                        onEdit = { onEditDraft(draft.draftId) },
                        onDelete = { scope.launch { container.repository.deleteDraft(draft.draftId) } },
                    )
                }
            }
        }
    }
}

@Composable
private fun DraftCard(
    draft: DraftEvent,
    onRetry: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = FlyTodoTheme.colors
    val imgCount = draft.attachments.count { it.type == AttachmentType.IMAGE }
    val audCount = draft.attachments.count { it.type == AttachmentType.AUDIO }
    val timeStr = remember(draft.updatedAt) {
        SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(draft.updatedAt))
    }

    val (statusLabel, statusBg, statusFg) = when (draft.status) {
        DraftStatus.LOCAL_DRAFT -> Triple("本地草稿", colors.bgSubtle, colors.ink2)
        DraftStatus.QUEUED -> Triple("排队等待上传", colors.accentBlueSoft, colors.accentBlue)
        DraftStatus.UPLOADING -> Triple("正在上传…", colors.accentBlueSoft, colors.accentBlue)
        DraftStatus.FAILED_RETRYABLE -> Triple("待重试 (${draft.retryCount})", colors.amberSoft, colors.amber)
        DraftStatus.FAILED_FATAL -> Triple("上传失败（需修改）", colors.redSoft, colors.red)
        DraftStatus.SYNCED -> Triple("已同步", colors.greenSoft, colors.green)
    }

    FlyCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                color = statusBg,
                shape = RoundedCornerShape(FlyTodoDimens.radiusPill),
            ) {
                Text(
                    text = statusLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = statusFg,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
            Text(timeStr, style = MaterialTheme.typography.labelSmall, color = colors.ink3)
        }

        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = draft.note.ifBlank { "（无文字正文，仅包含媒体附件）" },
            style = MaterialTheme.typography.bodyMedium,
            color = colors.ink1,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )

        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = buildString {
                append(if (draft.entryType == "note") "笔记" else "事件")
                append(" · ")
                append(if (draft.saveMode == "ai") "AI 分析模式" else "原样保存")
                if (imgCount > 0) append(" · $imgCount 张图片")
                if (audCount > 0) append(" · $audCount 段音频")
            },
            style = MaterialTheme.typography.labelMedium,
            color = colors.ink3,
        )

        if (!draft.lastError.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = draft.lastError,
                style = MaterialTheme.typography.labelMedium,
                color = colors.red,
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = onEdit,
                shape = RoundedCornerShape(FlyTodoDimens.radiusMd),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.size(4.dp))
                Text("编辑", style = MaterialTheme.typography.labelMedium)
            }

            if (draft.status != DraftStatus.UPLOADING) {
                Button(
                    onClick = onRetry,
                    shape = RoundedCornerShape(FlyTodoDimens.radiusMd),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.btnBg, contentColor = colors.btnInk),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.size(4.dp))
                    Text(
                        text = if (draft.status == DraftStatus.LOCAL_DRAFT) "立即上传" else "重试上传",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            IconButton(onClick = onDelete) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "删除草稿", tint = colors.red)
            }
        }
    }
}
