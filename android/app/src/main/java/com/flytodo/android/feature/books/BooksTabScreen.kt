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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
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
import com.flytodo.android.core.designsystem.PriorityDot
import com.flytodo.android.core.designsystem.SkeletonEventCard
import com.flytodo.android.core.designsystem.TagChip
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
    onOpenEventDetail: (eventId: String) -> Unit,
    onOpenImageViewer: (eventId: String, initialIndex: Int) -> Unit,
    onOpenBookWall: () -> Unit,
    onOpenBookTags: (bookId: String) -> Unit,
    onQuickCreate: (bookId: String?, entryType: String) -> Unit,
) {
    val colors = FlyTodoTheme.colors
    val scope = rememberCoroutineScope()
    val view = LocalView.current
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

    // 本地 Room 缓存（Stale-While-Revalidate 无闪烁展示，严格区分 event 与 note）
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

    // 监听 SSE / 详情修改 / 转笔记 / 草稿上传完成实时刷新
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

    Scaffold(
        containerColor = colors.bgCanvas,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            Surface(color = colors.bgSurface) {
                Column(modifier = Modifier.statusBarsPadding()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // 顶部事件簿切换器
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(FlyTodoDimens.radiusMd))
                                .clickable { showBookSwitcher = true }
                                .padding(vertical = 6.dp, horizontal = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(parseHexColor(activeBook?.coverColor, colors.accentBlue)),
                            )
                            Text(
                                text = activeBook?.name ?: "事件簿",
                                style = MaterialTheme.typography.headlineSmall,
                                color = colors.ink1,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = "切换事件簿",
                                tint = colors.ink3,
                                modifier = Modifier.size(20.dp),
                            )
                        }

                        // 显眼的 '#' 管理标签图标按钮
                        IconButton(
                            onClick = { activeBookId?.let(onOpenBookTags) },
                            enabled = activeBookId != null,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Tag,
                                contentDescription = "管理标签",
                                tint = colors.accentBlue,
                            )
                        }

                        // 搜索按钮
                        IconButton(onClick = {
                            searchVisible = !searchVisible
                            if (!searchVisible) searchQuery = ""
                        }) {
                            Icon(
                                imageVector = if (searchVisible) Icons.Rounded.Close else Icons.Rounded.Search,
                                contentDescription = "搜索",
                                tint = colors.ink2,
                            )
                        }

                        // 封面墙管理入口
                        IconButton(onClick = onOpenBookWall) {
                            Icon(
                                imageVector = Icons.Rounded.GridView,
                                contentDescription = "全部事件簿封面墙",
                                tint = colors.ink2,
                            )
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
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp),
                        )
                    }

                    // 3 分段切换：进行中 / 已归档 / 笔记
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                            .clip(RoundedCornerShape(FlyTodoDimens.radiusMd))
                            .background(colors.bgSubtle)
                            .border(1.dp, colors.line, RoundedCornerShape(FlyTodoDimens.radiusMd))
                            .padding(3.dp),
                    ) {
                        BookStreamSegment.entries.forEach { tab ->
                            val selected = segment == tab
                            val labelWithCount = if (tab == BookStreamSegment.NOTES && (activeBook?.noteCount ?: 0) > 0) {
                                "${tab.label} (${activeBook!!.noteCount})"
                            } else {
                                tab.label
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(FlyTodoDimens.radiusSm))
                                    .background(if (selected) colors.bgSurface else colors.bgSubtle)
                                    .clickable {
                                        remoteEvents = null
                                        segment = tab
                                    }
                                    .padding(vertical = 6.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = labelWithCount,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (selected) colors.ink1 else colors.ink3,
                                )
                            }
                        }
                    }

                    // 横向标签多选胶囊
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        item {
                            val allSelected = selectedTagIds.isEmpty()
                            Surface(
                                onClick = { selectedTagIds = emptySet() },
                                shape = RoundedCornerShape(FlyTodoDimens.radiusPill),
                                color = if (allSelected) colors.accentBlueSoft else colors.bgSubtle,
                                border = BorderStroke(
                                    1.dp,
                                    if (allSelected) colors.accentBlueBorder else colors.line,
                                ),
                            ) {
                                Text(
                                    text = "全部",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (allSelected) colors.accentBlue else colors.ink2,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                )
                            }
                        }
                        items(bookTags, key = { it.id }) { tag ->
                            val isSelected = tag.id in selectedTagIds
                            TagChip(
                                name = tag.name,
                                colorHex = tag.color,
                                selected = isSelected,
                                count = if (tag.eventCount > 0) tag.eventCount else null,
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

                    HorizontalDivider(thickness = 1.dp, color = colors.line)
                }
            }
        },
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = {
                scope.launch { container.repository.refreshBooks() }
                reloadTags()
                reloadEvents(showPullIndicator = true)
            },
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = FlyTodoDimens.pageHorizontal,
                    end = FlyTodoDimens.pageHorizontal,
                    top = 12.dp,
                    bottom = FlyTodoDimens.bottomListClearance,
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
                            else -> "点击右下角「+」按钮，3 秒记录图文、语音或 Markdown 笔记"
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
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(parseHexColor(book.coverColor, colors.accentBlue)),
                        )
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
        // 头部：标题 + 右上角操作按钮（事件：转笔记 / ✓ 搞定 / 删除；笔记：删除）
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = displayTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (!event.isNote && event.isArchived) colors.ink2 else colors.ink1,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (event.isNote) {
                        NoteEntryBadge()
                    }
                    Text(
                        text = DateTimeUtils.formatRelative(event.convertedToNoteAt ?: event.createdAt),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.ink3,
                    )
                    AiStatusBadge(aiStatus = event.aiStatus, saveMode = event.saveMode)
                }
            }

            if (!event.isNote) {
                // 「转笔记」按钮（仅事件展示）
                Surface(
                    onClick = onConvertToNoteClick,
                    shape = RoundedCornerShape(FlyTodoDimens.radiusPill),
                    color = colors.amberSoft,
                    border = BorderStroke(1.dp, colors.amber.copy(alpha = 0.25f)),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Description,
                            contentDescription = "转笔记",
                            tint = colors.amber,
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = "转笔记",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.amber,
                        )
                    }
                }

                // 右上角「✓ 搞定 / 恢复」
                Surface(
                    onClick = onArchiveClick,
                    shape = RoundedCornerShape(FlyTodoDimens.radiusPill),
                    color = if (event.isArchived) colors.bgSurface else colors.greenSoft,
                    border = BorderStroke(
                        1.dp,
                        if (event.isArchived) colors.line else colors.green.copy(alpha = 0.25f),
                    ),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Icon(
                            imageVector = if (event.isArchived) Icons.Rounded.Unarchive else Icons.Rounded.Check,
                            contentDescription = if (event.isArchived) "恢复" else "搞定归档",
                            tint = if (event.isArchived) colors.ink2 else colors.green,
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = if (event.isArchived) "恢复" else "搞定",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (event.isArchived) colors.ink2 else colors.green,
                        )
                    }
                }
            }

            // 列表卡片右上角直接「删除」图标按钮
            IconButton(
                onClick = onDeleteClick,
                modifier = Modifier.size(30.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = if (event.isNote) "删除笔记" else "删除事件",
                    tint = colors.ink3,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        // 标签胶囊行
        if (event.tags.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                event.tags.forEach { tag ->
                    TagChip(
                        name = tag.name,
                        colorHex = tag.color,
                        isAi = tag.source == "ai",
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

        // 内联音频条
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

        // 列表分层展示规则：有 AI 总结仅展示 ai_brief，无 AI 总结以 FlyMarkdownView 渲染 note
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
                        .height(IntrinsicSize.Min),
                ) {
                    Box(
                        modifier = Modifier
                            .width(2.5.dp)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(2.dp))
                            .background(colors.summaryBar),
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

        // 独立可操作的关联待办快处区（仅事件展示，笔记不显示待办区）
        if (!event.isNote && event.todos.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(thickness = 1.dp, color = colors.line)
            Spacer(modifier = Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                event.todos.take(3).forEach { todo ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(FlyTodoDimens.radiusSm))
                            .clickable { onToggleTodo(todo) }
                            .padding(vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = if (todo.isDone) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank,
                            contentDescription = "切换待办完成状态",
                            tint = if (todo.isDone) colors.green else colors.chkBorder,
                            modifier = Modifier.size(19.dp),
                        )
                        PriorityDot(priority = todo.priority, size = 7.dp)
                        Text(
                            text = todo.title,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (todo.isDone) colors.ink3 else colors.ink1,
                            textDecoration = if (todo.isDone) TextDecoration.LineThrough else null,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (!todo.dueAt.isNullOrBlank()) {
                            val overdue = DateTimeUtils.isOverdue(todo.dueAt, todo.isDone)
                            Text(
                                text = DateTimeUtils.formatDueDisplay(todo.dueAt),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (overdue) colors.red else colors.ink3,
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
