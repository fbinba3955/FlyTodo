package com.flytodo.android.feature.composer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.flytodo.android.AppContainer
import com.flytodo.android.core.designsystem.EmptyStateView
import com.flytodo.android.core.designsystem.FlyCard
import com.flytodo.android.core.designsystem.FlyTodoDimens
import com.flytodo.android.core.designsystem.FlyTodoTheme
import com.flytodo.android.core.designsystem.flymby.MobileGlassButton
import com.flytodo.android.core.designsystem.flymby.MobileGlassButtonDefaults
import com.flytodo.android.core.designsystem.flymby.MobileGlassButtonVariant
import com.flytodo.android.core.designsystem.flymby.MobileStandardTitleBar
import com.flytodo.android.core.designsystem.flymby.flymbyClickable
import com.flytodo.android.core.designsystem.flymby.mobileTitleBarBlurSource
import com.flytodo.android.core.designsystem.flymby.rememberMobileTitleBarBlurState
import com.flytodo.android.core.designsystem.flymby.rememberMobileTitleBarScrollFraction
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
 * 全屏沉浸式 + Flymby 液态玻璃标题栏与胶囊操作按钮。
 */
@Composable
fun DraftBoxScreen(
    container: AppContainer,
    onNavigateBack: () -> Unit,
    onEditDraft: (draftId: String) -> Unit,
) {
    val colors = FlyTodoTheme.colors
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val listState = rememberLazyListState()
    val titleBlurState = rememberMobileTitleBarBlurState()
    val titleBlurFraction = rememberMobileTitleBarScrollFraction(listState)
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    var headerHeightPx by remember { mutableIntStateOf(0) }
    val headerHeightDp = if (headerHeightPx > 0) with(density) { headerHeightPx.toDp() } else statusBarTop + 56.dp

    val activeProfile by container.repository.activeProfileState.collectAsState()
    val profileId = activeProfile?.profileId
    val drafts by remember(profileId) {
        if (profileId != null) container.repository.observeDrafts(profileId) else flowOf(emptyList())
    }.collectAsState(initial = emptyList())

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bgCanvas),
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .mobileTitleBarBlurSource(titleBlurState),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = headerHeightDp + 10.dp,
                bottom = navBarBottom + 24.dp,
            ),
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

        MobileStandardTitleBar(
            title = "离线草稿箱",
            onBack = onNavigateBack,
            blurState = titleBlurState,
            blurFraction = titleBlurFraction,
            modifier = Modifier
                .align(Alignment.TopStart)
                .onSizeChanged { headerHeightPx = it.height },
        ) {
            if (drafts.isNotEmpty() && profileId != null) {
                MobileGlassButton(
                    onClick = { scope.launch { container.repository.retryAllDrafts(profileId) } },
                    variant = MobileGlassButtonVariant.Primary,
                    minHeight = 36.dp,
                    contentPadding = MobileGlassButtonDefaults.CompactContentPadding,
                ) {
                    Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("全部续传", fontSize = 12.5.sp, maxLines = 1, softWrap = false)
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
    val actionBg = if (colors.isDark) Color(0xFF222733) else Color(0xFFF1F3F6)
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
                    maxLines = 1,
                    softWrap = false,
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

        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MobileGlassButton(
                onClick = onEdit,
                variant = MobileGlassButtonVariant.Normal,
                minHeight = 34.dp,
                contentPadding = MobileGlassButtonDefaults.CompactContentPadding,
            ) {
                Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("编辑", fontSize = 12.5.sp, maxLines = 1, softWrap = false)
            }

            if (draft.status != DraftStatus.UPLOADING) {
                MobileGlassButton(
                    onClick = onRetry,
                    variant = MobileGlassButtonVariant.Primary,
                    minHeight = 34.dp,
                    contentPadding = MobileGlassButtonDefaults.CompactContentPadding,
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (draft.status == DraftStatus.LOCAL_DRAFT) "立即上传" else "重试上传",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(actionBg)
                    .flymbyClickable(onClick = onDelete),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "删除草稿", tint = colors.red, modifier = Modifier.size(16.dp))
            }
        }
    }
}
