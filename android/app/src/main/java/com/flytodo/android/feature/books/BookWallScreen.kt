package com.flytodo.android.feature.books

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.flytodo.android.AppContainer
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
import com.flytodo.android.core.designsystem.parseHexColor
import com.flytodo.android.core.model.EventBookItem
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

/**
 * 事件簿封面墙与管理页（独立入栈路由：books_manage）：
 * 全屏沉浸式 + 复用 Flymby 标准液态玻璃标题栏、三阶渐进模糊与液态玻璃胶囊按钮。
 */
@Composable
fun BookWallScreen(
    container: AppContainer,
    onNavigateBack: () -> Unit,
    onSelectBookAndReturn: (bookId: String) -> Unit,
    onOpenBookTags: (bookId: String) -> Unit,
) {
    val colors = FlyTodoTheme.colors
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val gridState = rememberLazyGridState()
    val titleBlurState = rememberMobileTitleBarBlurState()
    val titleBlurFraction = rememberMobileTitleBarScrollFraction(gridState)
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    var headerHeightPx by remember { mutableIntStateOf(0) }
    val headerHeightDp = if (headerHeightPx > 0) with(density) { headerHeightPx.toDp() } else statusBarTop + 56.dp

    val activeProfile by container.repository.activeProfileState.collectAsState()
    val profileId = activeProfile?.profileId
    val books by remember(profileId) {
        if (profileId != null) container.repository.observeCachedBooks(profileId) else flowOf(emptyList())
    }.collectAsState(initial = emptyList())

    var showFormSheet by remember { mutableStateOf(false) }
    var editingBook by remember { mutableStateOf<EventBookItem?>(null) }

    LaunchedEffect(profileId) {
        container.repository.refreshBooks()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bgCanvas),
    ) {
        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Fixed(2),
            modifier = Modifier
                .fillMaxSize()
                .mobileTitleBarBlurSource(titleBlurState),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = headerHeightDp + 10.dp,
                bottom = navBarBottom + 24.dp,
            ),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(books, key = { it.id }) { book ->
                val isSelected = activeProfile?.lastActiveBookId == book.id ||
                    (activeProfile?.lastActiveBookId == null && book.isDefault)
                BookCoverCard(
                    book = book,
                    isSelected = isSelected,
                    coverUrl = container.repository.resolveBookCoverUrl(book).takeIf { it.isNotBlank() },
                    onClick = {
                        scope.launch {
                            container.repository.updateLastActiveBook(book.id)
                            onSelectBookAndReturn(book.id)
                        }
                    },
                    onEdit = {
                        editingBook = book
                        showFormSheet = true
                    },
                    onManageTags = { onOpenBookTags(book.id) },
                )
            }
        }

        // 复用 Flymby 悬浮沉浸式标准标题栏 + 液态玻璃「新建」主按钮
        MobileStandardTitleBar(
            title = "全部事件簿",
            onBack = onNavigateBack,
            blurState = titleBlurState,
            blurFraction = titleBlurFraction,
            modifier = Modifier
                .align(Alignment.TopStart)
                .onSizeChanged { headerHeightPx = it.height },
        ) {
            MobileGlassButton(
                onClick = {
                    editingBook = null
                    showFormSheet = true
                },
                variant = MobileGlassButtonVariant.Primary,
                minHeight = 36.dp,
                contentPadding = MobileGlassButtonDefaults.CompactContentPadding,
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(3.dp))
                Text("新建", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
            }
        }
    }

    if (showFormSheet) {
        BookFormSheet(
            container = container,
            editingBook = editingBook,
            onDismiss = { showFormSheet = false },
            onSaved = { scope.launch { container.repository.refreshBooks() } },
            onDeleted = { scope.launch { container.repository.refreshBooks() } },
        )
    }
}

@Composable
private fun BookCoverCard(
    book: EventBookItem,
    isSelected: Boolean,
    coverUrl: String?,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onManageTags: () -> Unit,
) {
    val colors = FlyTodoTheme.colors
    val accent = parseHexColor(book.coverColor, colors.accentBlue)
    val shape = RoundedCornerShape(FlyTodoDimens.radiusCard)
    val actionBg = if (colors.isDark) Color(0xFF222733) else Color(0xFFF1F3F6)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .flymbyClickable(onClick = onClick),
        shape = shape,
        color = colors.bgSurface,
        border = BorderStroke(if (isSelected) 1.5.dp else 0.7.dp, if (isSelected) colors.accentBlue else colors.line),
        shadowElevation = if (colors.isDark) 0.dp else 1.5.dp,
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(84.dp)
                    .background(accent.copy(alpha = if (colors.isDark) 0.24f else 0.14f)),
            ) {
                if (!coverUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = coverUrl,
                        contentDescription = book.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .background(accent),
                    )
                    // 无封面图时居中呈现彩色首字徽标
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(38.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(accent),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = book.name.trim().firstOrNull()?.toString() ?: "事",
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }

                if (book.isDefault) {
                    Surface(
                        color = Color(0x99111827),
                        shape = RoundedCornerShape(FlyTodoDimens.radiusPill),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Icon(Icons.Rounded.Lock, contentDescription = null, tint = Color.White, modifier = Modifier.size(11.dp))
                            Text("默认", style = MaterialTheme.typography.labelSmall, color = Color.White)
                        }
                    }
                }
            }

            Column(modifier = Modifier.padding(12.dp)) {
                Text(
                    text = book.name,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.ink1,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (book.description.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = book.description,
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.ink3,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "${book.eventCount} 事件 · ${book.noteCount} 笔记 · ${book.pendingTodoCount} 待办",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.ink2,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(actionBg)
                            .flymbyClickable(onClick = onManageTags),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tag,
                            contentDescription = "管理标签",
                            tint = colors.accentBlue,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(actionBg)
                            .flymbyClickable(onClick = onEdit),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = "编辑事件簿",
                            tint = colors.ink2,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
            }
        }
    }
}
