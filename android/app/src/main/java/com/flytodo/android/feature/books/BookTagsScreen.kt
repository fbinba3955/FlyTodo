package com.flytodo.android.feature.books

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.flytodo.android.AppContainer
import com.flytodo.android.core.designsystem.EmptyStateView
import com.flytodo.android.core.designsystem.FlyCard
import com.flytodo.android.core.designsystem.FlyTodoDimens
import com.flytodo.android.core.designsystem.FlyTodoTheme
import com.flytodo.android.core.designsystem.PresetColorPicker
import com.flytodo.android.core.designsystem.PresetPaletteColors
import com.flytodo.android.core.designsystem.flymby.MobileGlassButton
import com.flytodo.android.core.designsystem.flymby.MobileGlassButtonDefaults
import com.flytodo.android.core.designsystem.flymby.MobileGlassButtonVariant
import com.flytodo.android.core.designsystem.flymby.MobileStandardTitleBar
import com.flytodo.android.core.designsystem.flymby.flymbyClickable
import com.flytodo.android.core.designsystem.flymby.mobileTitleBarBlurSource
import com.flytodo.android.core.designsystem.flymby.rememberMobileTitleBarBlurState
import com.flytodo.android.core.designsystem.flymby.rememberMobileTitleBarScrollFraction
import com.flytodo.android.core.designsystem.parseHexColor
import com.flytodo.android.core.model.TagItem
import kotlinx.coroutines.launch

/**
 * 事件簿标签管理独立入栈页面（路由：book_tags/{bookId}）：
 * 全屏沉浸式 + Flymby 标准液态玻璃标题栏与玻璃按钮。
 */
@Composable
fun BookTagsScreen(
    container: AppContainer,
    bookId: String,
    onNavigateBack: () -> Unit,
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
    val snackbarHostState = remember { SnackbarHostState() }

    var bookName by remember { mutableStateOf("事件簿标签管理") }
    var tags by remember { mutableStateOf<List<TagItem>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }

    var newTagName by remember { mutableStateOf("") }
    var newTagColor by remember { mutableStateOf(PresetPaletteColors.first()) }
    var creating by remember { mutableStateOf(false) }

    var editingTag by remember { mutableStateOf<TagItem?>(null) }
    var deletingTag by remember { mutableStateOf<TagItem?>(null) }

    fun load() {
        scope.launch {
            loading = true
            container.repository.getBookDetail(bookId).onSuccess { detail ->
                bookName = "${detail.name} · 标签管理"
                tags = detail.tags
            }.onFailure { err ->
                snackbarHostState.showSnackbar(err.message ?: "加载标签失败")
            }
            loading = false
        }
    }

    LaunchedEffect(bookId) { load() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bgCanvas),
    ) {
        val actionBg = if (colors.isDark) Color(0xFF222733) else Color(0xFFF1F3F6)

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .mobileTitleBarBlurSource(titleBlurState),
            contentPadding = PaddingValues(
                start = FlyTodoDimens.pageHorizontal,
                end = FlyTodoDimens.pageHorizontal,
                top = headerHeightDp + 10.dp,
                bottom = navBarBottom + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                FlyCard {
                    Text(
                        text = "新建标签（AI 分析该事件簿时将优先复用）",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.ink2,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedTextField(
                            value = newTagName,
                            onValueChange = { newTagName = it },
                            placeholder = { Text("输入标签名称（最多 32 字）") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f),
                        )
                        MobileGlassButton(
                            onClick = {
                                if (newTagName.isBlank() || creating) return@MobileGlassButton
                                scope.launch {
                                    creating = true
                                    container.repository.createBookTag(bookId, newTagName, newTagColor)
                                        .onSuccess { created ->
                                            tags = listOf(created) + tags
                                            newTagName = ""
                                            snackbarHostState.showSnackbar("已新建标签「${created.name}」")
                                        }
                                        .onFailure { err ->
                                            snackbarHostState.showSnackbar(err.message ?: "新建失败")
                                        }
                                    creating = false
                                }
                            },
                            enabled = newTagName.isNotBlank() && !creating,
                            variant = MobileGlassButtonVariant.Primary,
                            minHeight = 44.dp,
                            contentPadding = MobileGlassButtonDefaults.CompactContentPadding,
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(2.dp))
                            Text("添加", fontSize = 13.sp, maxLines = 1, softWrap = false)
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    PresetColorPicker(
                        selectedHex = newTagColor,
                        onSelect = { newTagColor = it },
                    )
                }
            }

            if (loading) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(color = colors.accentBlue)
                    }
                }
            } else if (tags.isEmpty()) {
                item {
                    EmptyStateView(
                        title = "暂无标签",
                        subtitle = "提前创建常用标签，AI 分析事件时会自动优先匹配并复用",
                    )
                }
            } else {
                items(tags, key = { it.id }) { tag ->
                    FlyCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(14.dp)
                                    .clip(CircleShape)
                                    .background(parseHexColor(tag.color, colors.accentBlue)),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = tag.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = colors.ink1,
                                    )
                                    if (tag.isAiCreated) {
                                        Surface(
                                            color = colors.accentBlueSoft,
                                            shape = RoundedCornerShape(FlyTodoDimens.radiusPill),
                                        ) {
                                            Text(
                                                text = "AI",
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = colors.accentBlue,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = "关联 ${tag.eventCount} 条事件",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.ink3,
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(actionBg)
                                    .flymbyClickable { editingTag = tag },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Rounded.Edit, contentDescription = "编辑标签", tint = colors.ink2, modifier = Modifier.size(16.dp))
                            }
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(actionBg)
                                    .flymbyClickable { deletingTag = tag },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "删除标签", tint = colors.red, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }

        MobileStandardTitleBar(
            title = bookName,
            onBack = onNavigateBack,
            blurState = titleBlurState,
            blurFraction = titleBlurFraction,
            modifier = Modifier
                .align(Alignment.TopStart)
                .onSizeChanged { headerHeightPx = it.height },
        ) {
            Text(
                text = "${tags.size} 个",
                style = MaterialTheme.typography.labelMedium,
                color = colors.ink3,
            )
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = navBarBottom + 12.dp),
        )
    }

    editingTag?.let { target ->
        var editName by remember(target.id) { mutableStateOf(target.name) }
        var editColor by remember(target.id) { mutableStateOf(target.color) }
        AlertDialog(
            onDismissRequest = { editingTag = null },
            containerColor = colors.bgSurface,
            title = { Text("编辑标签", color = colors.ink1) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = editName,
                        onValueChange = { editName = it },
                        label = { Text("标签名称") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    PresetColorPicker(selectedHex = editColor, onSelect = { editColor = it })
                }
            },
            dismissButton = {
                TextButton(onClick = { editingTag = null }) { Text("取消", color = colors.ink2) }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        scope.launch {
                            container.repository.updateBookTag(bookId, target.id, editName, editColor)
                                .onSuccess { updated ->
                                    tags = tags.map { if (it.id == updated.id) updated else it }
                                    editingTag = null
                                }
                                .onFailure { err ->
                                    snackbarHostState.showSnackbar(err.message ?: "更新失败")
                                }
                        }
                    },
                ) {
                    Text("保存", color = colors.accentBlue, fontWeight = FontWeight.SemiBold)
                }
            },
        )
    }

    deletingTag?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingTag = null },
            containerColor = colors.bgSurface,
            title = { Text("删除标签", color = colors.ink1) },
            text = {
                Text(
                    text = "确定删除标签「${target.name}」吗？已关联的 ${target.eventCount} 条事件将解除该标签关联，不会删除事件本身。",
                    color = colors.ink2,
                )
            },
            dismissButton = {
                TextButton(onClick = { deletingTag = null }) { Text("取消", color = colors.ink2) }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        scope.launch {
                            container.repository.deleteBookTag(bookId, target.id)
                                .onSuccess {
                                    tags = tags.filterNot { it.id == target.id }
                                    deletingTag = null
                                }
                                .onFailure { err ->
                                    snackbarHostState.showSnackbar(err.message ?: "删除失败")
                                }
                        }
                    },
                ) {
                    Text("删除", color = colors.red, fontWeight = FontWeight.SemiBold)
                }
            },
        )
    }
}
