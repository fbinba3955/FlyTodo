package com.flytodo.android.core.designsystem

import androidx.compose.animation.animateColor
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.flytodo.android.core.model.EventAudioItem
import com.flytodo.android.core.model.EventImageItem
import com.flytodo.android.core.model.PlaybackState
import com.flytodo.android.core.util.DateTimeUtils

@Composable
fun FlyCard(
    modifier: Modifier = Modifier,
    archived: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = FlyTodoTheme.colors
    val shape = RoundedCornerShape(FlyTodoDimens.radiusCard)
    val bg = if (archived) colors.bgSubtle else colors.bgSurface
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clip(shape).clickable(onClick = onClick) else Modifier),
        shape = shape,
        color = bg,
        border = BorderStroke(1.dp, colors.line),
        shadowElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier.padding(FlyTodoDimens.cardPadding),
            content = content,
        )
    }
}

@Composable
fun TagChip(
    name: String,
    colorHex: String,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    isAi: Boolean = false,
    count: Int? = null,
    onClick: (() -> Unit)? = null,
    onRemove: (() -> Unit)? = null,
) {
    val colors = FlyTodoTheme.colors
    val dotColor = parseHexColor(colorHex, colors.accentBlue)
    val bg = if (selected) colors.accentBlueSoft else colors.bgSubtle
    val border = if (selected) colors.accentBlueBorder else colors.line
    val textColor = if (selected) colors.accentBlue else colors.ink2

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(FlyTodoDimens.radiusPill))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(FlyTodoDimens.radiusPill))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(dotColor),
        )
        Text(
            text = name,
            style = MaterialTheme.typography.labelMedium,
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (isAi) {
            Text(
                text = "AI",
                fontSize = 9.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.accentBlue,
            )
        }
        if (count != null) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.labelSmall,
                color = colors.ink3,
            )
        }
        if (onRemove != null) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "移除标签",
                tint = colors.ink3,
                modifier = Modifier
                    .size(14.dp)
                    .clickable(onClick = onRemove),
            )
        }
    }
}

@Composable
fun AiStatusBadge(
    aiStatus: String,
    saveMode: String,
    modifier: Modifier = Modifier,
) {
    val colors = FlyTodoTheme.colors
    val (label, bg, fg, showSpinner, isError) = when {
        aiStatus == "processing" -> BadgeSpec("AI 分析中", colors.accentBlueSoft, colors.accentBlue, true, false)
        aiStatus == "pending" -> BadgeSpec("等待 AI", colors.accentBlueSoft, colors.accentBlue, true, false)
        aiStatus == "completed" -> BadgeSpec("AI 已总结", colors.accentBlueSoft, colors.accentBlue, false, false)
        aiStatus == "failed" -> BadgeSpec("分析失败", colors.redSoft, colors.red, false, true)
        saveMode == "raw" -> BadgeSpec("原样记录", colors.bgSubtle, colors.ink3, false, false)
        else -> BadgeSpec("已记录", colors.bgSubtle, colors.ink3, false, false)
    }

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(FlyTodoDimens.radiusPill))
            .background(bg)
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        when {
            showSpinner -> CircularProgressIndicator(
                modifier = Modifier.size(10.dp),
                strokeWidth = 1.6.dp,
                color = fg,
            )
            isError -> Icon(
                imageVector = Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(12.dp),
            )
            aiStatus == "completed" -> Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(11.dp),
            )
        }
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = fg,
        )
    }
}

private data class BadgeSpec(
    val label: String,
    val bg: Color,
    val fg: Color,
    val showSpinner: Boolean,
    val isError: Boolean,
)

@Composable
fun PriorityDot(
    priority: String,
    size: Dp = 8.dp,
    modifier: Modifier = Modifier,
) {
    val colors = FlyTodoTheme.colors
    val dotColor = when (priority) {
        "high" -> colors.red
        "medium" -> colors.amber
        else -> colors.ink3
    }
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(dotColor),
    )
}

@Composable
fun AudioPlayerPill(
    audio: EventAudioItem,
    resolvedUrl: String,
    playbackState: PlaybackState,
    onTogglePlay: (audioId: String, url: String) -> Unit,
    modifier: Modifier = Modifier,
    trailingAction: (@Composable () -> Unit)? = null,
) {
    val colors = FlyTodoTheme.colors
    val isActive = playbackState.activeAudioId == audio.id
    val isPlaying = isActive && playbackState.isPlaying
    val isBuffering = isActive && playbackState.isBuffering
    val durationMs = if (isActive && playbackState.durationMs > 0L) {
        playbackState.durationMs
    } else {
        (audio.durationSeconds * 1000.0).toLong()
    }
    val progress = if (isActive && durationMs > 0L) {
        (playbackState.positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(FlyTodoDimens.radiusLg))
            .background(colors.bgSubtle)
            .border(1.dp, if (isActive) colors.accentBlueBorder else colors.line, RoundedCornerShape(FlyTodoDimens.radiusLg))
            .clickable { onTogglePlay(audio.id, resolvedUrl) }
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(if (isActive) colors.accentBlue else colors.btnBg),
            contentAlignment = Alignment.Center,
        ) {
            if (isBuffering) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = Color.White,
                )
            } else {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (isPlaying) "暂停音频" else "播放音频",
                    tint = if (isActive) Color.White else colors.btnInk,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.GraphicEq,
                    contentDescription = null,
                    tint = if (isActive) colors.accentBlue else colors.ink3,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = audio.originalFilename.ifBlank { "语音记录.m4a" },
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.ink1,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            if (isActive) {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp)),
                    color = colors.accentBlue,
                    trackColor = colors.line,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = if (isActive) {
                        "${DateTimeUtils.formatDurationMs(playbackState.positionMs)} / ${DateTimeUtils.formatDurationMs(durationMs)}"
                    } else if (durationMs > 0L) {
                        DateTimeUtils.formatDurationMs(durationMs)
                    } else {
                        DateTimeUtils.formatFileSize(audio.fileSize)
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.ink3,
                )
                if (audio.fileSize > 0L && durationMs > 0L) {
                    Text(
                        text = DateTimeUtils.formatFileSize(audio.fileSize),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.ink3,
                    )
                }
            }
        }

        trailingAction?.invoke()
    }
}

@Composable
fun ImageAdaptiveGrid(
    images: List<EventImageItem>,
    resolveUrl: (String) -> String,
    onImageClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (images.isEmpty()) return
    val colors = FlyTodoTheme.colors
    val shape = RoundedCornerShape(FlyTodoDimens.radiusMd)

    when (images.size) {
        1 -> {
            AsyncImage(
                model = resolveUrl(images[0].thumbUrl.ifBlank { images[0].originalUrl }),
                contentDescription = images[0].originalFilename,
                contentScale = ContentScale.Crop,
                modifier = modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .clip(shape)
                    .background(colors.bgSubtle)
                    .border(1.dp, colors.line, shape)
                    .clickable { onImageClick(0) },
            )
        }
        2 -> {
            Row(
                modifier = modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                images.forEachIndexed { idx, img ->
                    AsyncImage(
                        model = resolveUrl(img.thumbUrl.ifBlank { img.originalUrl }),
                        contentDescription = img.originalFilename,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(1.1f)
                            .clip(shape)
                            .background(colors.bgSubtle)
                            .border(1.dp, colors.line, shape)
                            .clickable { onImageClick(idx) },
                    )
                }
            }
        }
        else -> {
            val cols = if (images.size == 4) 2 else 3
            val rows = images.chunked(cols)
            Column(
                modifier = modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                rows.forEachIndexed { rowIdx, rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        rowItems.forEachIndexed { colIdx, img ->
                            val globalIdx = rowIdx * cols + colIdx
                            AsyncImage(
                                model = resolveUrl(img.thumbUrl.ifBlank { img.originalUrl }),
                                contentDescription = img.originalFilename,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .clip(shape)
                                    .background(colors.bgSubtle)
                                    .border(1.dp, colors.line, shape)
                                    .clickable { onImageClick(globalIdx) },
                            )
                        }
                        repeat(cols - rowItems.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SkeletonEventCard(modifier: Modifier = Modifier) {
    val colors = FlyTodoTheme.colors
    val transition = rememberInfiniteTransition(label = "skeleton")
    val shimmer by transition.animateColor(
        initialValue = colors.skeletonStart,
        targetValue = colors.skeletonEnd,
        animationSpec = infiniteRepeatable(
            animation = tween(900),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "shimmer",
    )

    FlyCard(modifier = modifier) {
        Box(
            modifier = Modifier
                .fillMaxWidth(0.6f)
                .height(18.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(shimmer),
        )
        Spacer(modifier = Modifier.height(10.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(14.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(shimmer),
        )
        Spacer(modifier = Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth(0.82f)
                .height(14.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(shimmer),
        )
        Spacer(modifier = Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            repeat(2) {
                Box(
                    modifier = Modifier
                        .width(56.dp)
                        .height(22.dp)
                        .clip(RoundedCornerShape(FlyTodoDimens.radiusPill))
                        .background(shimmer),
                )
            }
        }
    }
}

@Composable
fun EmptyStateView(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
) {
    val colors = FlyTodoTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = colors.ink1,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.ink3,
        )
        if (action != null) {
            Spacer(modifier = Modifier.height(16.dp))
            action()
        }
    }
}

@Composable
fun ConfirmDeleteEventDialog(
    eventTitle: String,
    todoCount: Int,
    onDismiss: () -> Unit,
    onConfirm: (deleteTodos: Boolean) -> Unit,
) {
    val colors = FlyTodoTheme.colors
    var deleteTodos by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.bgSurface,
        titleContentColor = colors.ink1,
        textContentColor = colors.ink2,
        title = { Text("删除事件") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "确定要删除「${eventTitle.ifBlank { "未命名事件" }}」吗？删除后关联图片与音频将被永久清理。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.ink2,
                )
                if (todoCount > 0) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(FlyTodoDimens.radiusMd))
                            .background(colors.bgSubtle)
                            .clickable { deleteTodos = !deleteTodos }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = deleteTodos,
                            onCheckedChange = { deleteTodos = it },
                        )
                        Text(
                            text = "同时删除关联的 $todoCount 条待办",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.ink1,
                        )
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", color = colors.ink2)
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(if (todoCount > 0) deleteTodos else true) },
                colors = ButtonDefaults.textButtonColors(contentColor = colors.red),
            ) {
                Text("删除", fontWeight = FontWeight.SemiBold)
            }
        },
    )
}

@Composable
fun ConfirmArchiveEventDialog(
    eventTitle: String,
    uncompletedTodoCount: Int,
    onDismiss: () -> Unit,
    onConfirm: (archiveTodos: Boolean) -> Unit,
) {
    val colors = FlyTodoTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.bgSurface,
        titleContentColor = colors.ink1,
        textContentColor = colors.ink2,
        title = { Text("搞定并归档事件") },
        text = {
            Text(
                text = "「${eventTitle.ifBlank { "该事件" }}」下还有 $uncompletedTodoCount 条未完成待办，是否同时标记为已完成？",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.ink2,
            )
        },
        dismissButton = {
            TextButton(onClick = { onConfirm(false) }) {
                Text("仅归档事件", color = colors.ink2)
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(true) }) {
                Text("归档并完成待办", color = colors.accentBlue, fontWeight = FontWeight.SemiBold)
            }
        },
    )
}

@Composable
fun NoteEntryBadge(modifier: Modifier = Modifier) {
    val colors = FlyTodoTheme.colors
    Surface(
        modifier = modifier,
        color = colors.amberSoft,
        shape = RoundedCornerShape(FlyTodoDimens.radiusPill),
        border = BorderStroke(1.dp, colors.amber.copy(alpha = 0.28f)),
    ) {
        Text(
            text = "笔记",
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.amber,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
        )
    }
}

@Composable
fun ConfirmConvertToNoteDialog(
    eventTitle: String,
    todoCount: Int,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val colors = FlyTodoTheme.colors
    val detailText = if (todoCount > 0) {
        "将「${eventTitle.ifBlank { "该事件" }}」转化为笔记后，关联的 $todoCount 条待办将转为正文中的普通 Markdown 记录并从待办列表中移除（对应本地提醒也会取消）。确定转化吗？"
    } else {
        "将「${eventTitle.ifBlank { "该事件" }}」转化为笔记后，它将移出事件流并归档到「笔记」视图长期沉淀。确定转化吗？"
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.bgSurface,
        titleContentColor = colors.ink1,
        textContentColor = colors.ink2,
        title = { Text("转化为笔记") },
        text = {
            Text(
                text = detailText,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.ink2,
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", color = colors.ink2)
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text("确认转笔记", color = colors.amber, fontWeight = FontWeight.SemiBold)
            }
        },
    )
}

@Composable
fun PresetColorPicker(
    selectedHex: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = FlyTodoTheme.colors
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        PresetPaletteColors.forEach { hex ->
            val swatch = parseHexColor(hex)
            val isSelected = selectedHex.equals(hex, ignoreCase = true)
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(swatch)
                    .border(
                        width = if (isSelected) 2.5.dp else 1.dp,
                        color = if (isSelected) colors.ink1 else Color.Transparent,
                        shape = CircleShape,
                    )
                    .clickable { onSelect(hex) },
            )
        }
    }
}
