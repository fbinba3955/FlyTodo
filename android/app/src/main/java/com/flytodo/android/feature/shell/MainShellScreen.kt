package com.flytodo.android.feature.shell

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.automirrored.rounded.Article
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.flytodo.android.AppContainer
import com.flytodo.android.core.designsystem.FlyTodoTheme
import com.flytodo.android.core.designsystem.flymby.MobileLiquidGlassDefaults
import com.flytodo.android.core.designsystem.flymby.MobileNavigationGlassCapsule
import com.flytodo.android.core.designsystem.flymby.flymbyClickable
import com.flytodo.android.core.designsystem.flymby.mobileLiquidGlassSurface
import com.flytodo.android.core.designsystem.flymby.mobileNavigationSelection
import com.flytodo.android.core.designsystem.flymby.rememberMobileNavigationBackdrop
import com.flytodo.android.core.model.QuickCaptureAction
import com.flytodo.android.feature.books.BooksTabScreen
import com.flytodo.android.feature.notes.NotesTabScreen
import com.flytodo.android.feature.settings.MeTabScreen
import com.flytodo.android.feature.todos.TodosTabScreen
import kotlinx.coroutines.flow.flowOf

private val FLOATING_NAV_HEIGHT = 60.dp
private val FLOATING_NAV_MARGIN_BOTTOM = 10.dp

/**
 * 复用 Flymby Android 悬浮液态玻璃底栏架构 + 同行独立圆形「+」快记按钮：
 * - 正文全屏沉浸式延伸至状态栏与底部手势区，彻底消除双重 Insets 空隙；
 * - 底部左侧为 4-Tab 实时模糊液态玻璃胶囊（事件簿 / 笔记 / 待办 / 我的），右侧同行独立 60dp 液态玻璃圆形「+」；
 * - 点击「+」平滑旋转为「×」并向上展开 3 项快记（新建完整事件 / 拍照或上传多图 / 录制一段音频）；
 * - 「我的」Tab（index = 3）收起「+」按钮，4-Tab 胶囊自然居中。
 */
@Composable
fun MainShellScreen(
    container: AppContainer,
    initialTab: Int = 0,
    highlightTodoId: String? = null,
    onOpenComposer: (bookId: String?, action: QuickCaptureAction, entryType: String) -> Unit,
    onOpenEventDetail: (eventId: String) -> Unit,
    onOpenImageViewer: (eventId: String, initialIndex: Int) -> Unit,
    onOpenBookWall: () -> Unit,
    onOpenBookTags: (bookId: String) -> Unit,
    onOpenDraftBox: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenServerConnect: () -> Unit,
) {
    val colors = FlyTodoTheme.colors
    var currentTab by rememberSaveable { mutableIntStateOf(initialTab.coerceIn(0, 3)) }
    var speedDialExpanded by remember { mutableStateOf(false) }

    val activeProfile by container.repository.activeProfileState.collectAsState()
    val profileId = activeProfile?.profileId
    val pendingDraftCount by remember(profileId) {
        if (profileId != null) container.repository.observePendingDraftCount(profileId) else flowOf(0)
    }.collectAsState(initial = 0)
    val cachedBooks by remember(profileId) {
        if (profileId != null) container.repository.observeCachedBooks(profileId) else flowOf(emptyList())
    }.collectAsState(initial = emptyList())
    val pendingTodoCount = remember(cachedBooks) { cachedBooks.sumOf { it.pendingTodoCount } }

    // 保留各 Tab 独立滚动位置与存活状态，切换 Tab 不销毁页面、不触发图片闪烁重刷
    val booksListState = rememberLazyListState()
    val notesListState = rememberLazyListState()
    val todosListState = rememberLazyListState()

    val pagerState = rememberPagerState(
        initialPage = currentTab,
        pageCount = { 4 },
    )
    val mountedTabs = remember { mutableStateMapOf(currentTab to true) }
    LaunchedEffect(currentTab) {
        mountedTabs[currentTab] = true
        if (pagerState.currentPage != currentTab) {
            pagerState.scrollToPage(currentTab)
        }
    }

    val navigationBackdrop = rememberMobileNavigationBackdrop()
    val navBarBottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val floatingBottomOffset = navBarBottomInset + FLOATING_NAV_MARGIN_BOTTOM
    // 列表底部留白：让末条卡片可完整滚到悬浮底栏上方，同时保持卡片能自然滑入底栏背后触发实时模糊
    val bottomContentClearance = floatingBottomOffset + FLOATING_NAV_HEIGHT + 18.dp

    val fabRotation by animateFloatAsState(
        targetValue = if (speedDialExpanded) 45f else 0f,
        animationSpec = tween(220, easing = FastOutSlowInEasing),
        label = "fab_rotation",
    )

    val activeBookId = activeProfile?.lastActiveBookId ?: activeProfile?.defaultBookId
    val isNoteTab = currentTab == 1
    val defaultFabEntryType = if (isNoteTab) "note" else "event"
    val showQuickAdd = currentTab != 3

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bgCanvas),
    ) {
        // 正文层：挂接 Flymby 实时模糊采样源，不含底栏自身，避免递归采样
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(navigationBackdrop.captureModifier()),
        ) {
            HorizontalPager(
                state = pagerState,
                userScrollEnabled = false,
                beyondViewportPageCount = 3,
                modifier = Modifier.fillMaxSize(),
            ) { page ->
                if (mountedTabs[page] != true) {
                    Box(modifier = Modifier.fillMaxSize())
                } else {
                    when (page) {
                        0 -> BooksTabScreen(
                            container = container,
                            listState = booksListState,
                            bottomContentPadding = bottomContentClearance,
                            onOpenEventDetail = onOpenEventDetail,
                            onOpenImageViewer = onOpenImageViewer,
                            onOpenBookWall = onOpenBookWall,
                            onOpenBookTags = onOpenBookTags,
                            onQuickCreate = { bookId, entryType ->
                                onOpenComposer(bookId, QuickCaptureAction.NOTE, entryType)
                            },
                        )

                        1 -> NotesTabScreen(
                            container = container,
                            listState = notesListState,
                            bottomContentPadding = bottomContentClearance,
                            onOpenNoteDetail = onOpenEventDetail,
                            onOpenImageViewer = onOpenImageViewer,
                            onCreateNewNote = { bookId ->
                                onOpenComposer(bookId, QuickCaptureAction.NOTE, "note")
                            },
                        )

                        2 -> TodosTabScreen(
                            container = container,
                            listState = todosListState,
                            highlightTodoId = highlightTodoId,
                            bottomContentPadding = bottomContentClearance,
                            onOpenEventDetail = onOpenEventDetail,
                        )

                        3 -> MeTabScreen(
                            container = container,
                            pendingDraftCount = pendingDraftCount,
                            bottomContentPadding = bottomContentClearance,
                            onOpenDraftBox = onOpenDraftBox,
                            onOpenSettings = onOpenSettings,
                            onOpenServerConnect = onOpenServerConnect,
                        )
                    }
                }
            }
        }

        // 复用 Flymby 全宽底部柔和渐隐遮罩，让滚动卡片与手势区平滑融合
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(floatingBottomOffset + FLOATING_NAV_HEIGHT + 16.dp)
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Transparent,
                        0.55f to colors.bgCanvas.copy(alpha = 0.65f),
                        1.0f to colors.bgCanvas.copy(alpha = 0.92f),
                    ),
                ),
        )

        // Speed-Dial 展开时的轻遮罩（点空白关闭）
        AnimatedVisibility(
            visible = speedDialExpanded && showQuickAdd,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(160)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.backdrop)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { speedDialExpanded = false },
                    ),
            )
        }

        // Speed-Dial 向上展开三项快记（锚定在同行右侧「+」正上方）
        AnimatedVisibility(
            visible = speedDialExpanded && showQuickAdd,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = floatingBottomOffset + FLOATING_NAV_HEIGHT + 14.dp),
            enter = fadeIn(tween(180)) + slideInVertically(tween(200)) { it / 3 },
            exit = fadeOut(tween(140)) + slideOutVertically(tween(160)) { it / 3 },
        ) {
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SpeedDialGlassActionItem(
                    label = if (isNoteTab) "录音记录笔记" else "录制一段音频",
                    subtitle = "现场 M4A 语音快记",
                    icon = Icons.Rounded.Mic,
                    iconTint = colors.red,
                    onClick = {
                        speedDialExpanded = false
                        onOpenComposer(activeBookId, QuickCaptureAction.AUDIO, defaultFabEntryType)
                    },
                )
                SpeedDialGlassActionItem(
                    label = if (isNoteTab) "拍照 / 传图记笔记" else "拍照 / 上传图片",
                    subtitle = "最多支持 9 张多图",
                    icon = Icons.Rounded.CameraAlt,
                    iconTint = colors.accentBlue,
                    onClick = {
                        speedDialExpanded = false
                        onOpenComposer(activeBookId, QuickCaptureAction.CAMERA, defaultFabEntryType)
                    },
                )
                SpeedDialGlassActionItem(
                    label = if (isNoteTab) "新建完整笔记" else "新建完整事件",
                    subtitle = "Markdown 正文 + 图文语音",
                    icon = Icons.Rounded.Edit,
                    iconTint = colors.green,
                    onClick = {
                        speedDialExpanded = false
                        onOpenComposer(activeBookId, QuickCaptureAction.NOTE, defaultFabEntryType)
                    },
                )
            }
        }

        // 悬浮液态玻璃底栏行：左侧 4-Tab 玻璃胶囊 + 右侧同行独立 60dp 圆形玻璃「+」
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, bottom = floatingBottomOffset),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MobileNavigationGlassCapsule(
                backdrop = navigationBackdrop,
                modifier = if (showQuickAdd) {
                    Modifier
                        .weight(1f)
                        .height(FLOATING_NAV_HEIGHT)
                } else {
                    Modifier
                        .widthIn(max = 310.dp)
                        .fillMaxWidth()
                        .height(FLOATING_NAV_HEIGHT)
                },
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 5.dp, vertical = 4.dp)
                        .selectableGroup(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FloatingGlassTabItem(
                        label = "事件簿",
                        icon = if (currentTab == 0) Icons.AutoMirrored.Rounded.Article else Icons.AutoMirrored.Outlined.Article,
                        selected = currentTab == 0,
                        badgeCount = 0,
                        onClick = {
                            speedDialExpanded = false
                            currentTab = 0
                        },
                    )
                    FloatingGlassTabItem(
                        label = "笔记",
                        icon = if (currentTab == 1) Icons.Rounded.Description else Icons.Outlined.Description,
                        selected = currentTab == 1,
                        badgeCount = 0,
                        onClick = {
                            speedDialExpanded = false
                            currentTab = 1
                        },
                    )
                    FloatingGlassTabItem(
                        label = "待办",
                        icon = if (currentTab == 2) Icons.Rounded.CheckBox else Icons.Outlined.CheckBox,
                        selected = currentTab == 2,
                        badgeCount = pendingTodoCount,
                        onClick = {
                            speedDialExpanded = false
                            currentTab = 2
                        },
                    )
                    FloatingGlassTabItem(
                        label = "我的",
                        icon = if (currentTab == 3) Icons.Rounded.Person else Icons.Outlined.Person,
                        selected = currentTab == 3,
                        badgeCount = pendingDraftCount,
                        onClick = {
                            speedDialExpanded = false
                            currentTab = 3
                        },
                    )
                }
            }

            AnimatedVisibility(
                visible = showQuickAdd,
                enter = fadeIn(tween(180)) + expandHorizontally(tween(200)),
                exit = fadeOut(tween(150)) + shrinkHorizontally(tween(180)),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Spacer(modifier = Modifier.width(12.dp))
                    MobileNavigationGlassCapsule(
                        backdrop = navigationBackdrop,
                        shape = CircleShape,
                        modifier = Modifier
                            .size(FLOATING_NAV_HEIGHT)
                            .flymbyClickable(
                                role = Role.Button,
                                onClickLabel = if (speedDialExpanded) "关闭快记菜单" else "展开快记菜单",
                                onClick = { speedDialExpanded = !speedDialExpanded },
                            ),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = if (speedDialExpanded) "关闭快记菜单" else "展开快记菜单",
                            tint = colors.accentBlue,
                            modifier = Modifier
                                .size(28.dp)
                                .rotate(fabRotation),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RowScope.FloatingGlassTabItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    badgeCount: Int,
    onClick: () -> Unit,
) {
    val colors = FlyTodoTheme.colors
    val darkGlass = colors.isDark
    val selectedColor = colors.accentBlue
    val restingColor = if (darkGlass) Color(0xFFE5E7EB).copy(alpha = 0.72f) else Color(0xFF4B5563)

    val foreground by animateColorAsState(
        targetValue = if (selected) selectedColor else restingColor,
        animationSpec = tween(180),
        label = "tab_fg",
    )
    val selectionProgress = animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = tween(220, easing = FastOutSlowInEasing),
        label = "tab_selection",
    )

    Column(
        modifier = Modifier
            .fillMaxHeight()
            .weight(1f)
            .mobileNavigationSelection(selectionProgress, darkGlass, accentColor = colors.accentBlue)
            .semantics { this.selected = selected }
            .flymbyClickable(role = Role.Tab, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(contentAlignment = Alignment.TopEnd) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = foreground,
                modifier = Modifier.size(22.dp),
            )
            if (badgeCount > 0) {
                Box(
                    modifier = Modifier
                        .offset(x = 8.dp, y = (-4).dp)
                        .size(width = if (badgeCount >= 10) 20.dp else 16.dp, height = 16.dp)
                        .clip(CircleShape)
                        .background(colors.red),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (badgeCount > 99) "99+" else badgeCount.toString(),
                        color = Color.White,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        style = TextStyle(
                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                            lineHeightStyle = LineHeightStyle(
                                alignment = LineHeightStyle.Alignment.Center,
                                trim = LineHeightStyle.Trim.Both,
                            ),
                        ),
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = label,
            color = foreground,
            fontSize = 11.sp,
            lineHeight = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(
                platformStyle = PlatformTextStyle(includeFontPadding = false),
                lineHeightStyle = LineHeightStyle(
                    alignment = LineHeightStyle.Alignment.Center,
                    trim = LineHeightStyle.Trim.Both,
                ),
            ),
        )
    }
}

@Composable
private fun SpeedDialGlassActionItem(
    label: String,
    subtitle: String,
    icon: ImageVector,
    iconTint: Color,
    onClick: () -> Unit,
) {
    val colors = FlyTodoTheme.colors
    val palette = if (colors.isDark) {
        MobileLiquidGlassDefaults.neutralDark().copy(fillColor = Color(0xEB1A1E28))
    } else {
        MobileLiquidGlassDefaults.neutralLight().copy(fillColor = Color(0xF5FFFFFF))
    }
    val shadowColor = Color.Black.copy(alpha = if (colors.isDark) 0.28f else 0.10f)

    Row(
        modifier = Modifier.flymbyClickable(role = Role.Button, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .shadow(4.dp, RoundedCornerShape(16.dp), ambientColor = shadowColor, spotColor = shadowColor)
                .clip(RoundedCornerShape(16.dp))
                .mobileLiquidGlassSurface(shape = RoundedCornerShape(16.dp), palette = palette)
                .padding(horizontal = 14.dp, vertical = 9.dp),
        ) {
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.ink1,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.ink3,
                )
            }
        }

        Box(
            modifier = Modifier
                .size(46.dp)
                .shadow(4.dp, CircleShape, ambientColor = shadowColor, spotColor = shadowColor)
                .clip(CircleShape)
                .mobileLiquidGlassSurface(shape = CircleShape, palette = palette),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = iconTint,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}
