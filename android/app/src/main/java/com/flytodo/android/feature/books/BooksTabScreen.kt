package com.flytodo.android.feature.books

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.flytodo.android.AppContainer
import com.flytodo.android.core.designsystem.AiStatusBadge
import com.flytodo.android.core.designsystem.AudioPlayerPill
import com.flytodo.android.core.designsystem.ConfirmArchiveEventDialog
import com.flytodo.android.core.designsystem.ConfirmConvertToNoteDialog
import com.flytodo.android.core.designsystem.ConfirmDeleteEventDialog
import com.flytodo.android.core.designsystem.EmptyStateView
import com.flytodo.android.core.designsystem.FlyCard
import com.flytodo.android.core.designsystem.FlyMarkdownView
import com.flytodo.android.core.designsystem.FlyTodoDimens
import com.flytodo.android.core.designsystem.FlyTodoTheme
import com.flytodo.android.core.designsystem.ImageAdaptiveGrid
import com.flytodo.android.core.designsystem.NoteEntryBadge
import com.flytodo.android.core.designsystem.SkeletonEventCard
import com.flytodo.android.core.designsystem.flymby.MobileTopBarActionButton
import com.flytodo.android.core.designsystem.flymby.flymbyClickable
import com.flytodo.android.core.designsystem.flymby.mobileTitleBarBlurBackdrop
import com.flytodo.android.core.designsystem.flymby.mobileTitleBarBlurSource
import com.flytodo.android.core.designsystem.flymby.rememberMobileTitleBarBlurState
import com.flytodo.android.core.designsystem.flymby.rememberMobileTitleBarScrollFraction
import com.flytodo.android.core.designsystem.parseHexColor
import com.flytodo.android.core.model.BookStreamSegment
import com.flytodo.android.core.model.EventBookItem
import com.flytodo.android.core.model.EventItem
import com.flytodo.android.core.model.EventUpdateRequest
import com.flytodo.android.core.model.PlaybackState
import com.flytodo.android.core.model.TagItem
import com.flytodo.android.core.model.TodoItem
import com.flytodo.android.core.model.TodoUpdateRequest
import com.flytodo.android.core.util.DateTimeUtils
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BooksTabScreen(
    container: AppContainer,
    listState: LazyListState,
    bottomContentPadding: Dp = FlyTodoDimens.bottomListClearance,
    onOpenEventDetail: (eventId: String) -> Unit,
    onOpenImageViewer: (eventId: String, initialIndex: Int) -> Unit,
    onOpenBookWall: () -> Unit,
    onOpenBookTags: (bookId: String) -> Unit,
    onQuickCreate: (bookId: String?, entryType: String) -> Unit,
) {
    val colors = FlyTodoTheme.colors
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val density = LocalDensity.current
    val snackbarHostState = remember { SnackbarHostState() }

    val activeProfile by container.repository.activeProfileState.collectAsState()
    val profileId = activeProfile?.profileId
    val playbackState by container.audioPlaybackController.state.collectAsState()

    val books by remember(profileId) {
        if (profileId != null) container.repository.observeCachedBooks(profileId) else flowOf(emptyList())
    }.collectAsState(initial = emptyList())

    val activeBook: EventBookItem? = remember(books, activeProfile?.lastActiveBookId, activeProfile?.defaultBookId) {
        val targetId = activeProfile?.lastActiveBookId ?: activeProfile?.defaultBookId
        books.firstOrNull { it.id == targetId } ?: books.firstOrNull { it.isDefault } ?: books.firstOrNull()
    }
    val activeBookId = activeBook?.id

    var segment by rememberSaveable { mutableStateOf(BookStreamSegment.ACTIVE) }
    var selectedTagIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var searchVisible by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }

    var bookTags by remember { mutableStateOf<List<TagItem>>(emptyList()) }
    var remoteEvents by remember { mutableStateOf<List<EventItem>?>(null) }
    var loadingInitial by remember { mutableStateOf(true) }
    var refreshing by remember { mutableStateOf(false) }

    var showBookSwitcher by remember { mutableStateOf(false) }
    var showCreateBookSheet by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<EventItem?>(null) }
    var archiveTarget by remember { mutableStateOf<EventItem?>(null) }
    var convertNoteTarget by remember { mutableStateOf<EventItem?>(null) }

    // 复用 Flymby 顶栏三阶渐进模糊：列表卡片可平滑滚入顶栏背后
    val titleBlurState = rememberMobileTitleBarBlurState()
    val titleBlurFraction = rememberMobileTitleBarScrollFraction(listState)
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    var headerHeightPx by remember { mutableIntStateOf(0) }
    val headerHeightDp = if (headerHeightPx > 0) {
        with(density) { headerHeightPx.toDp() }
    } else {
        statusBarTop + 98.dp
    }

    val cachedEvents by remember(profileId, activeBookId, segment) {
        if (profileId == null || activeBookId == null) {
            flowOf(emptyList())
        } else {
            when (segment) {
                BookStreamSegment.ACTIVE -> container.repository.observeCachedBookEvents(profileId, activeBookId, isArchived = false)
                BookStreamSegment.ARCHIVED -> container.repository.observeCachedBookEvents(profileId, activeBookId, isArchived = true)
                BookStreamSegment.NOTES -> container.repository.observeCachedBookNotes(profileId, activeBookId)
            }
        }
    }.collectAsState(initial = emptyList())

    val displayEvents = if (selectedTagIds.isEmpty() && searchQuery.isBlank()) {
        remoteEvents ?: cachedEvents
    } else {
        remoteEvents.orEmpty()
    }

    fun reloadEvents(showPullIndicator: Boolean = false) {
        val bookId = activeBookId ?: return
        scope.launch {
            if (showPullIndicator) refreshing = true
            val reqEntryType = if (segment == BookStreamSegment.NOTES) "note" else "event"
            val reqArchived = when (segment) {
                BookStreamSegment.ACTIVE -> "active"
                BookStreamSegment.ARCHIVED -> "archived"
                BookStreamSegment.NOTES -> "all"
            }
            container.repository.fetchEvents(
                bookId = bookId,
                tagIds = selectedTagIds,
                entryType = reqEntryType,
                archived = reqArchived,
                query = searchQuery,
            ).onSuccess { resp ->
                remoteEvents = resp.items
            }.onFailure { err ->
                if (cachedEvents.isEmpty()) {
                    snackbarHostState.showSnackbar(err.message ?: "加载内容失败")
                }
            }
            loadingInitial = false
            refreshing = false
        }
    }

    fun reloadTags() {
        val bookId = activeBookId ?: return
        scope.launch {
            container.repository.listBookTags(bookId).onSuccess { bookTags = it }
        }
    }

    LaunchedEffect(profileId) {
        container.repository.refreshBooks()
    }

    LaunchedEffect(activeBookId) {
        selectedTagIds = emptySet()
        remoteEvents = null
        if (activeBookId != null) {
            loadingInitial = cachedEvents.isEmpty()
            reloadTags()
            reloadEvents()
        }
    }

    LaunchedEffect(activeBookId, segment, selectedTagIds, searchQuery) {
        if (activeBookId != null) {
            if (searchQuery.isNotBlank()) delay(250L)
            reloadEvents()
        }
    }

    LaunchedEffect(activeBookId) {
        container.repository.eventChanges.collect {
            reloadEvents()
            reloadTags()
        }
    }
    LaunchedEffect(activeBookId) {
        container.repository.bookChanges.collect {
            reloadTags()
        }
    }

    fun performArchive(event: EventItem, archiveTodos: Boolean) {
        scope.launch {
            val nextArchived = !event.isArchived
            container.repository.updateEvent(
                eventId = event.id,
                request = EventUpdateRequest(
                    isArchived = nextArchived,
                    archiveTodos = if (nextArchived) archiveTodos else null,
                ),
            ).onSuccess {
                view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                reloadEvents()
                if (nextArchived) {
                    val res = snackbarHostState.showSnackbar(
                        message = "已归档「${event.title.ifBlank { "事件" }}」",
                        actionLabel = "撤销",
                        duration = SnackbarDuration.Short,
                    )
                    if (res == SnackbarResult.ActionPerformed) {
                        container.repository.updateEvent(
                            eventId = event.id,
                            request = EventUpdateRequest(isArchived = false),
                        )
                        reloadEvents()
                    }
                } else {
                    snackbarHostState.showSnackbar("已恢复进行中")
                }
            }.onFailure { err ->
                snackbarHostState.showSnackbar(err.message ?: "操作失败")
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bgCanvas),
    ) {
        // 全屏沉浸列表层：同时延伸到状态栏背后与底部悬浮底栏背后
        val pullState = rememberPullToRefreshState()
        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = {
                scope.launch { container.repository.refreshBooks() }
                reloadTags()
                reloadEvents(showPullIndicator = true)
            },
            state = pullState,
            indicator = {
                PullToRefreshDefaults.Indicator(
                    state = pullState,
                    isRefreshing = refreshing,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = headerHeightDp),
                )
            },
            modifier = Modifier
                .fillMaxSize()
                .mobileTitleBarBlurSource(titleBlurState),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = FlyTodoDimens.pageHorizontal,
                    end = FlyTodoDimens.pageHorizontal,
                    top = headerHeightDp + 6.dp,
                    bottom = bottomContentPadding,
                ),
                verticalArrangement = Arrangement.spacedBy(FlyTodoDimens.cardSpacing),
            ) {
                if (loadingInitial && displayEvents.isEmpty()) {
                    items(4) { SkeletonEventCard() }
                } else if (displayEvents.isEmpty()) {
                    item {
                        val emptyTitle = when (segment) {
                            BookStreamSegment.ACTIVE -> "这里还没有进行中的事件"
                            BookStreamSegment.ARCHIVED -> "暂无已归档事件"
                            BookStreamSegment.NOTES -> "该事件簿暂无笔记"
                        }
                        val emptySub = when {
                            searchQuery.isNotBlank() || selectedTagIds.isNotEmpty() -> "试试调整搜索词或标签筛选条件"
                            segment == BookStreamSegment.NOTES -> "可直接新建笔记，或将事件卡片右上角一键「转笔记」沉淀于此"
                            else -> "点击底部右侧「+」按钮，3 秒记录图文、语音或 Markdown 笔记"
                        }
                        EmptyStateView(
                            title = emptyTitle,
                            subtitle = emptySub,
                            action = if (segment != BookStreamSegment.ARCHIVED && searchQuery.isBlank()) {
                                {
                                    TextButton(
                                        onClick = {
                                            val entryType = if (segment == BookStreamSegment.NOTES) "note" else "event"
                                            onQuickCreate(activeBookId, entryType)
                                        },
                                    ) {
                                        Icon(Icons.Rounded.Add, contentDescription = null)
                                        Text(if (segment == BookStreamSegment.NOTES) "新建本簿笔记" else "立即记录第一条事件")
                                    }
                                }
                            } else null,
                        )
                    }
                } else {
                    items(displayEvents, key = { it.id }) { event ->
                        EventStreamCard(
                            event = event,
                            playbackState = playbackState,
                            resolveMediaUrl = container.repository::resolveMediaUrl,
                            onCardClick = { onOpenEventDetail(event.id) },
                            onImageClick = { idx -> onOpenImageViewer(event.id, idx) },
                            onToggleAudio = { audioId, url ->
                                container.audioPlaybackController.togglePlay(audioId, url)
                            },
                            onToggleTodo = { todo ->
                                scope.launch {
                                    val nextStatus = if (todo.isDone) "pending" else "done"
                                    container.repository.updateTodo(
                                        todoId = todo.id,
                                        request = TodoUpdateRequest(status = nextStatus),
                                    ).onSuccess {
                                        view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                                        reloadEvents()
                                    }
                                }
                            },
                            onArchiveClick = {
                                val pendingCount = event.todos.count { !it.isDone }
                                if (!event.isArchived && pendingCount > 0) {
                                    archiveTarget = event
                                } else {
                                    performArchive(event, archiveTodos = false)
                                }
                            },
                            onConvertToNoteClick = { convertNoteTarget = event },
                            onDeleteClick = { deleteTarget = event },
                        )
                    }
                }
            }
        }

        // 悬浮沉浸式顶栏（复用 Flymby 三阶渐进模糊 + 圆形液态玻璃操作按钮，1:1 对齐设计图）
        Column(
            modifier = Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth()
                .mobileTitleBarBlurBackdrop(
                    state = titleBlurState,
                    blurFraction = titleBlurFraction,
                )
                .onSizeChanged { headerHeightPx = it.height }
                .statusBarsPadding(),
        ) {
            // 顶栏第 1 行：彩色事件簿首字徽标 + 粗体簿名 + 下拉箭头 | 右侧 3 枚 Flymby 圆形玻璃按钮
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .flymbyClickable { showBookSwitcher = true }
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val bookName = activeBook?.name ?: "事件簿"
                    val badgeChar = bookName.trim().firstOrNull()?.toString() ?: "事"
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(parseHexColor(activeBook?.coverColor, colors.accentBlue)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = badgeChar,
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                    }
                    Text(
                        text = bookName,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.ink1,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "切换事件簿",
                        tint = colors.ink3,
                        modifier = Modifier.size(18.dp),
                    )
                }

                // 3 枚复用自 Flymby 的圆形液态玻璃按钮：# 标签 / 🔍 搜索 / ⊞ 封面墙
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MobileTopBarActionButton(
                        onClick = { activeBookId?.let(onOpenBookTags) },
                        enabled = activeBookId != null,
                        circleSize = 36.dp,
                        touchTargetSize = 38.dp,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tag,
                            contentDescription = "管理标签",
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    MobileTopBarActionButton(
                        onClick = {
                            searchVisible = !searchVisible
                            if (!searchVisible) searchQuery = ""
                        },
                        circleSize = 36.dp,
                        touchTargetSize = 38.dp,
                    ) {
                        Icon(
                            imageVector = if (searchVisible) Icons.Rounded.Close else Icons.Rounded.Search,
                            contentDescription = "搜索",
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    MobileTopBarActionButton(
                        onClick = onOpenBookWall,
                        circleSize = 36.dp,
                        touchTargetSize = 38.dp,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GridView,
                            contentDescription = "全部事件簿封面墙",
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            if (searchVisible) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("搜索标题、正文、AI 摘要…") },
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "清空")
                            }
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }

            // 顶栏第 2 行（与设计图一致的单行紧凑布局）：左侧横向滚动标签胶囊 + 右侧「进行中 | 已归档 | 笔记」紧凑分段胶囊
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                LazyRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    item {
                        val allSelected = selectedTagIds.isEmpty()
                        CompactFilterPill(
                            text = "全部",
                            selected = allSelected,
                            onClick = { selectedTagIds = emptySet() },
                        )
                    }
                    items(bookTags, key = { it.id }) { tag ->
                        val isSelected = tag.id in selectedTagIds
                        CompactFilterPill(
                            text = "# ${tag.name}",
                            selected = isSelected,
                            onClick = {
                                selectedTagIds = if (isSelected) {
                                    selectedTagIds - tag.id
                                } else {
                                    selectedTagIds + tag.id
                                }
                            },
                        )
                    }
                }

                // 右侧紧凑 3 分段胶囊：进行中 / 已归档 / 笔记
                val segTrackColor = if (colors.isDark) Color(0xFF1C202A) else Color(0xFFE9ECF1)
                val segSelectedBg = if (colors.isDark) Color(0xFF2B3140) else Color.White
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(segTrackColor)
                        .padding(2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BookStreamSegment.entries.forEach { tab ->
                        val selected = segment == tab
                        val tabText = if (tab == BookStreamSegment.NOTES && (activeBook?.noteCount ?: 0) > 0) {
                            "笔记(${activeBook!!.noteCount})"
                        } else {
                            tab.label
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (selected) segSelectedBg else Color.Transparent)
                                .flymbyClickable {
                                    remoteEvents = null
                                    segment = tab
                                }
                                .padding(horizontal = 9.dp, vertical = 5.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = tabText,
                                fontSize = 11.5.sp,
                                lineHeight = 14.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (selected) colors.ink1 else colors.ink2,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
            }
        }

        // Snackbar 位于悬浮底栏正上方
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = bottomContentPadding),
        )
    }

    // 事件簿切换 Bottom Sheet
    if (showBookSwitcher) {
        ModalBottomSheet(
            onDismissRequest = { showBookSwitcher = false },
            containerColor = colors.bgSurface,
            shape = RoundedCornerShape(topStart = FlyTodoDimens.radiusSheet, topEnd = FlyTodoDimens.radiusSheet),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("切换事件簿", style = MaterialTheme.typography.headlineSmall, color = colors.ink1)
                    Row {
                        TextButton(onClick = {
                            showBookSwitcher = false
                            showCreateBookSheet = true
                        }) {
                            Text("+ 新建")
                        }
                        TextButton(onClick = {
                            showBookSwitcher = false
                            onOpenBookWall()
                        }) {
                            Text("封面墙管理")
                        }
                    }
                }
                books.forEach { book ->
                    val isCurrent = book.id == activeBookId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(FlyTodoDimens.radiusLg))
                            .background(if (isCurrent) colors.accentBlueSoft else colors.bgSubtle)
                            .clickable {
                                showBookSwitcher = false
                                scope.launch { container.repository.updateLastActiveBook(book.id) }
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(parseHexColor(book.coverColor, colors.accentBlue)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = book.name.trim().firstOrNull()?.toString() ?: "事",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = book.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (isCurrent) colors.accentBlue else colors.ink1,
                                )
                                if (book.isDefault) {
                                    Icon(Icons.Rounded.Lock, contentDescription = "默认", tint = colors.ink3, modifier = Modifier.size(13.dp))
                                }
                            }
                            Text(
                                text = "${book.eventCount} 事件 · ${book.noteCount} 笔记 · ${book.pendingTodoCount} 未完成待办",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.ink3,
                            )
                        }
                        IconButton(onClick = {
                            showBookSwitcher = false
                            onOpenBookTags(book.id)
                        }) {
                            Icon(Icons.Rounded.Tag, contentDescription = "管理标签", tint = colors.ink2)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }

    if (showCreateBookSheet) {
        BookFormSheet(
            container = container,
            editingBook = null,
            onDismiss = { showCreateBookSheet = false },
            onSaved = { created ->
                scope.launch {
                    container.repository.updateLastActiveBook(created.id)
                }
            },
            onDeleted = {},
        )
    }

    archiveTarget?.let { target ->
        val pendingCount = target.todos.count { !it.isDone }
        ConfirmArchiveEventDialog(
            eventTitle = target.title,
            uncompletedTodoCount = pendingCount,
            onDismiss = { archiveTarget = null },
            onConfirm = { archiveTodos ->
                archiveTarget = null
                performArchive(target, archiveTodos = archiveTodos)
            },
        )
    }

    convertNoteTarget?.let { target ->
        ConfirmConvertToNoteDialog(
            eventTitle = target.title,
            todoCount = target.todos.size,
            onDismiss = { convertNoteTarget = null },
            onConfirm = {
                convertNoteTarget = null
                scope.launch {
                    container.repository.convertEventToNote(target.id)
                        .onSuccess {
                            view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                            remoteEvents = remoteEvents?.filterNot { it.id == target.id }
                            snackbarHostState.showSnackbar("已转为笔记，可在「笔记」视图查看")
                            reloadEvents()
                            reloadTags()
                        }
                        .onFailure { err ->
                            snackbarHostState.showSnackbar(err.message ?: "转化笔记失败")
                        }
                }
            },
        )
    }

    deleteTarget?.let { target ->
        ConfirmDeleteEventDialog(
            eventTitle = target.title,
            todoCount = if (target.isNote) 0 else target.todos.size,
            onDismiss = { deleteTarget = null },
            onConfirm = { deleteTodos ->
                deleteTarget = null
                scope.launch {
                    container.repository.deleteEvent(target.id, deleteTodos = deleteTodos)
                        .onSuccess {
                            snackbarHostState.showSnackbar(if (target.isNote) "笔记已删除" else "事件已删除")
                            reloadEvents()
                            reloadTags()
                        }
                        .onFailure { err ->
                            snackbarHostState.showSnackbar(err.message ?: "删除失败")
                        }
                }
            },
        )
    }
}

@Composable
private fun CompactFilterPill(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = FlyTodoTheme.colors
    val bg = when {
        selected -> colors.accentBlueSoft
        colors.isDark -> Color(0xFF1C202A)
        else -> Color(0xFFEAECEF)
    }
    val border = if (selected) colors.accentBlueBorder else Color.Transparent
    val fg = if (selected) colors.accentBlue else colors.ink2
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(50))
            .flymbyClickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            fontSize = 12.sp,
            lineHeight = 15.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = fg,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EventStreamCard(
    event: EventItem,
    playbackState: PlaybackState,
    resolveMediaUrl: (String?) -> String,
    onCardClick: () -> Unit,
    onImageClick: (Int) -> Unit,
    onToggleAudio: (audioId: String, url: String) -> Unit,
    onToggleTodo: (TodoItem) -> Unit,
    onArchiveClick: () -> Unit,
    onConvertToNoteClick: () -> Unit,
    onDeleteClick: () -> Unit,
) {
    val colors = FlyTodoTheme.colors
    val pillBg = if (colors.isDark) Color(0xFF222733) else Color(0xFFF1F3F6)
    val displayTitle = remember(event.title, event.note, event.createdAt) {
        event.title.ifBlank {
            event.note.lineSequence().firstOrNull { it.isNotBlank() }?.take(42)
                ?: DateTimeUtils.formatRelative(event.createdAt)
        }
    }

    FlyCard(
        archived = !event.isNote && event.isArchived,
        onClick = onCardClick,
    ) {
        // 第 1 行：通栏标题（字号更紧凑利落，占满整行宽度不被右侧按钮挤压）
        Text(
            text = displayTitle,
            fontSize = 15.sp,
            lineHeight = 21.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (!event.isNote && event.isArchived) colors.ink2 else colors.ink1,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth(),
        )

        // 第 2 行：左侧「时间 · AI 状态徽章」，右侧同行紧贴「搞定 / 转笔记 / 删除」三枚纯图标圆形按钮
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                if (event.isNote) {
                    NoteEntryBadge()
                }
                Text(
                    text = DateTimeUtils.formatRelative(event.convertedToNoteAt ?: event.createdAt),
                    fontSize = 12.sp,
                    color = colors.ink3,
                    maxLines = 1,
                    softWrap = false,
                )
                Text(
                    text = "·",
                    fontSize = 12.sp,
                    color = colors.ink3,
                )
                AiStatusBadge(aiStatus = event.aiStatus, saveMode = event.saveMode)
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!event.isNote) {
                    // 纯图标「搞定 / 恢复」
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(pillBg)
                            .flymbyClickable(onClick = onArchiveClick),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (event.isArchived) Icons.Rounded.Unarchive else Icons.Rounded.Check,
                            contentDescription = if (event.isArchived) "恢复" else "搞定归档",
                            tint = if (event.isArchived) colors.ink2 else colors.green,
                            modifier = Modifier.size(16.dp),
                        )
                    }

                    // 纯图标「转笔记」
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(pillBg)
                            .flymbyClickable(onClick = onConvertToNoteClick),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Description,
                            contentDescription = "转笔记",
                            tint = colors.amber,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }

                // 纯图标「删除」
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(pillBg)
                        .flymbyClickable(onClick = onDeleteClick),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = if (event.isNote) "删除笔记" else "删除事件",
                        tint = colors.ink3,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
        }

        // 第 3 行：清爽蓝色 #标签 文字链（对齐设计图，零笨重外框）
        if (event.tags.isNotEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                event.tags.forEach { tag ->
                    Text(
                        text = "#${tag.name}",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = colors.accentBlue,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // 多图自适应网格
        if (event.images.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            ImageAdaptiveGrid(
                images = event.images,
                resolveUrl = { resolveMediaUrl(it) },
                onImageClick = onImageClick,
            )
        }

        // 胶囊语音播放条
        if (event.audios.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                event.audios.forEach { audio ->
                    AudioPlayerPill(
                        audio = audio,
                        resolvedUrl = resolveMediaUrl(audio.audioUrl),
                        playbackState = playbackState,
                        onTogglePlay = onToggleAudio,
                    )
                }
            }
        }

        // AI 摘要卡片（浅灰圆角容器 + 左侧 3dp 亮蓝竖条，对齐设计图）
        val hasAiSummary = event.aiBrief.isNotBlank() || event.aiSummary.isNotBlank()
        if (hasAiSummary) {
            val briefText = event.aiBrief.ifBlank {
                event.aiSummary.lineSequence().firstOrNull { it.isNotBlank() }?.take(120).orEmpty()
            }
            if (briefText.isNotBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.bgSubtle)
                        .padding(horizontal = 11.dp, vertical = 10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(2.dp))
                            .background(colors.accentBlue),
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = briefText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.ink2,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        } else if (event.note.isNotBlank()) {
            Spacer(modifier = Modifier.height(10.dp))
            FlyMarkdownView(
                markdown = event.note,
                compact = true,
                maxBlocks = 4,
            )
        }

        // 独立可操作的关联待办快处区（圆形勾选框 + 右对齐截止时间，对齐设计图）
        if (!event.isNote && event.todos.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                event.todos.take(3).forEach { todo ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(FlyTodoDimens.radiusSm))
                            .clickable { onToggleTodo(todo) }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .clip(CircleShape)
                                .background(if (todo.isDone) colors.accentBlue else Color.Transparent)
                                .border(
                                    width = 1.5.dp,
                                    color = if (todo.isDone) colors.accentBlue else colors.chkBorder,
                                    shape = CircleShape,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (todo.isDone) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "已完成",
                                    tint = Color.White,
                                    modifier = Modifier.size(13.dp),
                                )
                            }
                        }
                        Text(
                            text = todo.title,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (todo.isDone) colors.ink3 else colors.ink1,
                            textDecoration = if (todo.isDone) TextDecoration.LineThrough else null,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        val trailingMeta = when {
                            todo.isDone -> "已完成"
                            !todo.dueAt.isNullOrBlank() -> DateTimeUtils.formatDueDisplay(todo.dueAt)
                            else -> ""
                        }
                        if (trailingMeta.isNotBlank()) {
                            val urgent = !todo.isDone && !todo.dueAt.isNullOrBlank() &&
                                DateTimeUtils.isOverdue(todo.dueAt, false)
                            Text(
                                text = trailingMeta,
                                fontSize = 12.sp,
                                fontWeight = if (urgent) FontWeight.Medium else FontWeight.Normal,
                                color = if (urgent) colors.red else colors.ink3,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
                if (event.todos.size > 3) {
                    Text(
                        text = "还有 ${event.todos.size - 3} 条待办 →",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.accentBlue,
                    )
                }
            }
        }
    }
}
