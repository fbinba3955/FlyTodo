package com.flytodo.android.feature.shell

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Book
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.flytodo.android.AppContainer
import com.flytodo.android.core.designsystem.FlyTodoDimens
import com.flytodo.android.core.designsystem.FlyTodoTheme
import com.flytodo.android.core.model.QuickCaptureAction
import com.flytodo.android.feature.books.BooksTabScreen
import com.flytodo.android.feature.notes.NotesTabScreen
import com.flytodo.android.feature.settings.MeTabScreen
import com.flytodo.android.feature.todos.TodosTabScreen
import kotlinx.coroutines.flow.flowOf

/**
 * 对称 4-Tab 主壳（事件簿 / 笔记 / 待办 / 我的）+ 右下角 56dp 圆角方 FAB + 向上展开三项快记 Speed-Dial：
 * - 严格保留每个 Tab 的独立 LazyListState 滚动状态（切 Tab / 二级页入栈返回均不丢失）；
 * - 「我的」Tab（index = 3）隐藏 FAB；在「笔记」Tab（index = 1）点击快记默认携带 entryType="note"。
 */
@Composable
fun MainShellScreen(
    container: AppContainer,
    initialTab: Int = 2, // 默认进入「待办」Tab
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

    // 保留 3 个长列表 Tab 的独立滚动位置
    val booksListState = rememberLazyListState()
    val notesListState = rememberLazyListState()
    val todosListState = rememberLazyListState()

    val fabRotation by animateFloatAsState(
        targetValue = if (speedDialExpanded) 45f else 0f,
        animationSpec = tween(220),
        label = "fab_rotation",
    )

    val activeBookId = activeProfile?.lastActiveBookId ?: activeProfile?.defaultBookId
    val isNoteTab = currentTab == 1
    val defaultFabEntryType = if (isNoteTab) "note" else "event"

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = colors.bgCanvas,
            bottomBar = {
                Column(modifier = Modifier.background(colors.bgSurface)) {
                    HorizontalDivider(thickness = 1.dp, color = colors.line)
                    NavigationBar(
                        containerColor = colors.bgSurface,
                        tonalElevation = 0.dp,
                        modifier = Modifier.navigationBarsPadding(),
                    ) {
                        NavigationBarItem(
                            selected = currentTab == 0,
                            onClick = {
                                speedDialExpanded = false
                                currentTab = 0
                            },
                            icon = {
                                Icon(
                                    imageVector = if (currentTab == 0) Icons.Rounded.Book else Icons.Outlined.Book,
                                    contentDescription = "事件簿",
                                )
                            },
                            label = { Text("事件簿", style = MaterialTheme.typography.labelMedium) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = colors.accentBlue,
                                selectedTextColor = colors.accentBlue,
                                indicatorColor = colors.accentBlueSoft,
                                unselectedIconColor = colors.ink3,
                                unselectedTextColor = colors.ink3,
                            ),
                        )

                        NavigationBarItem(
                            selected = currentTab == 1,
                            onClick = {
                                speedDialExpanded = false
                                currentTab = 1
                            },
                            icon = {
                                Icon(
                                    imageVector = if (currentTab == 1) Icons.Rounded.Description else Icons.Outlined.Description,
                                    contentDescription = "笔记",
                                )
                            },
                            label = { Text("笔记", style = MaterialTheme.typography.labelMedium) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = colors.accentBlue,
                                selectedTextColor = colors.accentBlue,
                                indicatorColor = colors.accentBlueSoft,
                                unselectedIconColor = colors.ink3,
                                unselectedTextColor = colors.ink3,
                            ),
                        )

                        NavigationBarItem(
                            selected = currentTab == 2,
                            onClick = {
                                speedDialExpanded = false
                                currentTab = 2
                            },
                            icon = {
                                Icon(
                                    imageVector = if (currentTab == 2) Icons.Rounded.CheckCircle else Icons.Outlined.CheckCircle,
                                    contentDescription = "待办",
                                )
                            },
                            label = { Text("待办", style = MaterialTheme.typography.labelMedium) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = colors.accentBlue,
                                selectedTextColor = colors.accentBlue,
                                indicatorColor = colors.accentBlueSoft,
                                unselectedIconColor = colors.ink3,
                                unselectedTextColor = colors.ink3,
                            ),
                        )

                        NavigationBarItem(
                            selected = currentTab == 3,
                            onClick = {
                                speedDialExpanded = false
                                currentTab = 3
                            },
                            icon = {
                                BadgedBox(
                                    badge = {
                                        if (pendingDraftCount > 0) {
                                            Badge(containerColor = colors.red) {
                                                Text(
                                                    text = pendingDraftCount.coerceAtMost(99).toString(),
                                                    color = Color.White,
                                                )
                                            }
                                        }
                                    },
                                ) {
                                    Icon(
                                        imageVector = if (currentTab == 3) Icons.Rounded.Person else Icons.Outlined.Person,
                                        contentDescription = "我的",
                                    )
                                }
                            },
                            label = { Text("我的", style = MaterialTheme.typography.labelMedium) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = colors.accentBlue,
                                selectedTextColor = colors.accentBlue,
                                indicatorColor = colors.accentBlueSoft,
                                unselectedIconColor = colors.ink3,
                                unselectedTextColor = colors.ink3,
                            ),
                        )
                    }
                }
            },
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                when (currentTab) {
                    0 -> BooksTabScreen(
                        container = container,
                        listState = booksListState,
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
                        onOpenEventDetail = onOpenEventDetail,
                    )

                    3 -> MeTabScreen(
                        container = container,
                        pendingDraftCount = pendingDraftCount,
                        onOpenDraftBox = onOpenDraftBox,
                        onOpenSettings = onOpenSettings,
                        onOpenServerConnect = onOpenServerConnect,
                    )
                }
            }
        }

        // 轻遮罩（Speed-Dial 展开时）
        AnimatedVisibility(
            visible = speedDialExpanded && currentTab != 3,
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

        // 右下角独立 56dp 圆角方 FAB + 3 项快记 Speed-Dial（在「我的」Tab 自动隐去）
        if (currentTab != 3) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(end = 16.dp, bottom = 96.dp),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AnimatedVisibility(
                    visible = speedDialExpanded,
                    enter = fadeIn(tween(180)) + slideInVertically(tween(200)) { it / 3 },
                    exit = fadeOut(tween(140)) + slideOutVertically(tween(160)) { it / 3 },
                ) {
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        SpeedDialActionItem(
                            label = if (isNoteTab) "录音记录笔记" else "录制一段音频",
                            subtitle = "现场 M4A 语音快记",
                            icon = Icons.Rounded.Mic,
                            iconTint = colors.red,
                            onClick = {
                                speedDialExpanded = false
                                onOpenComposer(activeBookId, QuickCaptureAction.AUDIO, defaultFabEntryType)
                            },
                        )
                        SpeedDialActionItem(
                            label = if (isNoteTab) "拍照 / 传图记笔记" else "拍照 / 上传图片",
                            subtitle = "最多支持 9 张多图",
                            icon = Icons.Rounded.CameraAlt,
                            iconTint = colors.accentBlue,
                            onClick = {
                                speedDialExpanded = false
                                onOpenComposer(activeBookId, QuickCaptureAction.CAMERA, defaultFabEntryType)
                            },
                        )
                        SpeedDialActionItem(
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

                FloatingActionButton(
                    onClick = { speedDialExpanded = !speedDialExpanded },
                    modifier = Modifier.size(56.dp),
                    shape = RoundedCornerShape(FlyTodoDimens.radiusFab),
                    containerColor = colors.btnBg,
                    contentColor = colors.btnInk,
                    elevation = FloatingActionButtonDefaults.elevation(
                        defaultElevation = 3.dp,
                        pressedElevation = 6.dp,
                    ),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = if (speedDialExpanded) "关闭快记菜单" else "展开快记菜单",
                        modifier = Modifier
                            .size(26.dp)
                            .rotate(fabRotation),
                    )
                }
            }
        }
    }
}

@Composable
private fun SpeedDialActionItem(
    label: String,
    subtitle: String,
    icon: ImageVector,
    iconTint: Color,
    onClick: () -> Unit,
) {
    val colors = FlyTodoTheme.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Surface(
            onClick = onClick,
            shape = RoundedCornerShape(FlyTodoDimens.radiusLg),
            color = colors.bgSurface,
            border = BorderStroke(1.dp, colors.line),
            shadowElevation = 2.dp,
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                horizontalAlignment = Alignment.End,
            ) {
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

        Surface(
            onClick = onClick,
            modifier = Modifier.size(44.dp),
            shape = RoundedCornerShape(12.dp),
            color = colors.bgSurface,
            border = BorderStroke(1.dp, colors.line),
            shadowElevation = 2.dp,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = iconTint,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}
