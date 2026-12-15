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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.runtime.saveable.listSaver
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
import com.flytodo.android.core.designsystem.BookAvatarIcon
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
import com.flytodo.android.core.designsystem.TagChip
import com.flytodo.android.core.designsystem.flymby.MobileGlassButton
import com.flytodo.android.core.designsystem.flymby.MobileGlassButtonDefaults
import com.flytodo.android.core.designsystem.flymby.MobileGlassButtonVariant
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
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

private object BooksTabSessionCache {
    private var lastProfileId: String? = null
    var refreshedBooksProfileId: String? = null
    val booksByProfile = mutableMapOf<String, List<EventBookItem>>()
    val loadedRequestKeys = mutableSetOf<String>()
    val tagsByBookKey = mutableMapOf<String, List<TagItem>>()
    val unfilteredByKey = mutableMapOf<String, List<EventItem>>()
    val filteredByKey = mutableMapOf<String, List<EventItem>>()

    fun ensureProfile(profileId: String?) {
        if (profileId == null) return
        if (lastProfileId != null && lastProfileId != profileId) {
            refreshedBooksProfileId = null
            booksByProfile.clear()
            loadedRequestKeys.clear()
            tagsByBookKey.clear()
            unfilteredByKey.clear()
            filteredByKey.clear()
        }
        lastProfileId = profileId
    }
}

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
    BooksTabSessionCache.ensureProfile(profileId)
    val playbackState by container.audioPlaybackController.state.collectAsState()

    val books by remember(profileId) {
        if (profileId != null) {
            container.repository.observeCachedBooks(profileId).onEach { list ->
                BooksTabSessionCache.booksByProfile[profileId] = list
            }
        } else {
            flowOf(emptyList())
        }
    }.collectAsState(initial = profileId?.let { BooksTabSessionCache.booksByProfile[it] }.orEmpty())

    val activeBook: EventBookItem? = remember(books, activeProfile?.lastActiveBookId, activeProfile?.defaultBookId) {
        val targetId = activeProfile?.lastActiveBookId ?: activeProfile?.defaultBookId
        books.firstOrNull { it.id == targetId } ?: books.firstOrNull { it.isDefault } ?: books.firstOrNull()
    }
    val activeBookId = activeBook?.id

    var segment by rememberSaveable { mutableStateOf(BookStreamSegment.ACTIVE) }
    val stringSetSaver = remember {
        listSaver<Set<String>, String>(
            save = { it.toList() },
            restore = { it.toSet() },
        )
    }
    var selectedTagIds by rememberSaveable(stateSaver = stringSetSaver) { mutableStateOf(emptySet()) }
    var lastBookIdForTags by rememberSaveable { mutableStateOf(activeBookId) }
    var searchVisible by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }

    val isFiltered = selectedTagIds.isNotEmpty() || searchQuery.isNotBlank()
    val tagsKey = if (profileId != null && activeBookId != null) "$profileId|$activeBookId" else null
    val unfilteredKey = if (profileId != null && activeBookId != null) {
        "$profileId|$activeBookId|${segment.name}"
    } else {
        null
    }
    val requestKey = if (profileId != null && activeBookId != null) {
        "$profileId|$activeBookId|${segment.name}|${selectedTagIds.sorted().joinToString(",")}|${searchQuery.trim()}"
    } else {
        null
    }

    var bookTags by remember {
        mutableStateOf(tagsKey?.let { BooksTabSessionCache.tagsByBookKey[it] }.orEmpty())
    }
    var remoteEvents by remember {
        mutableStateOf<List<EventItem>?>(requestKey?.let { BooksTabSessionCache.filteredByKey[it] })
    }
    var loadingInitial by remember {
        mutableStateOf(requestKey == null || requestKey !in BooksTabSessionCache.loadedRequestKeys)
    }
    var refreshing by remember { mutableStateOf(false) }
    var eventsLoadJob by remember { mutableStateOf<Job?>(null) }

    var showBookSwitcher by remember { mutableStateOf(false) }
    var showCreateBookSheet by remember { mutableStateOf(false) }
    var showSegmentMenu by remember { mutableStateOf(false) }
    var showAllTagsDialog by remember { mutableStateOf(false) }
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

    val cachedEvents by remember(unfilteredKey) {
        if (profileId == null || activeBookId == null || unfilteredKey == null) {
            flowOf(emptyList())
        } else {
            val source = when (segment) {
                BookStreamSegment.ACTIVE -> container.repository.observeCachedBookEvents(profileId, activeBookId, isArchived = false)
                BookStreamSegment.ARCHIVED -> container.repository.observeCachedBookEvents(profileId, activeBookId, isArchived = true)
                BookStreamSegment.NOTES -> container.repository.observeCachedBookNotes(profileId, activeBookId)
            }
            source.onEach { list ->
                BooksTabSessionCache.unfilteredByKey[unfilteredKey] = list
            }
        }
    }.collectAsState(initial = unfilteredKey?.let { BooksTabSessionCache.unfilteredByKey[it] }.orEmpty())

    val displayEvents = if (!isFiltered) {
        cachedEvents
    } else {
        remoteEvents.orEmpty()
    }

    fun reloadEvents(showPullIndicator: Boolean = false) {
        val bookId = activeBookId ?: return
        val targetRequestKey = requestKey
        val targetFiltered = isFiltered
        val targetTagIds = selectedTagIds
        val targetSegment = segment
        val targetQuery = searchQuery
        eventsLoadJob?.cancel()
        eventsLoadJob = scope.launch {
            if (showPullIndicator) refreshing = true
            val reqEntryType = if (targetSegment == BookStreamSegment.NOTES) "note" else "event"
            val reqArchived = when (targetSegment) {
                BookStreamSegment.ACTIVE -> "active"
                BookStreamSegment.ARCHIVED -> "archived"
                BookStreamSegment.NOTES -> "all"
            }
            container.repository.fetchEvents(
                bookId = bookId,
                tagIds = targetTagIds,
                entryType = reqEntryType,
                archived = reqArchived,
                query = targetQuery,
            ).onSuccess { resp ->
                if (targetRequestKey != null) {
                    BooksTabSessionCache.loadedRequestKeys.add(targetRequestKey)
                    if (targetFiltered) {
                        BooksTabSessionCache.filteredByKey[targetRequestKey] = resp.items
                    }
                }
                if (targetFiltered) {
                    remoteEvents = resp.items
                }
            }.onFailure { err ->
                if (displayEvents.isEmpty()) {
                    snackbarHostState.showSnackbar(err.message ?: "加载内容失败")
                }
            }
            loadingInitial = false
            refreshing = false
        }
    }

    fun reloadTags() {
        val bookId = activeBookId ?: return
        val targetTagsKey = tagsKey
        scope.launch {
            container.repository.listBookTags(bookId).onSuccess { tags ->
                if (targetTagsKey != null) {
                    BooksTabSessionCache.tagsByBookKey[targetTagsKey] = tags
                }
                bookTags = tags
            }
        }
    }

    LaunchedEffect(profileId) {
        if (profileId != null && BooksTabSessionCache.refreshedBooksProfileId != profileId) {
            BooksTabSessionCache.refreshedBooksProfileId = profileId
            container.repository.refreshBooks()
        }
    }

    LaunchedEffect(tagsKey) {
        if (activeBookId == null || tagsKey == null) return@LaunchedEffect
        if (lastBookIdForTags != null && lastBookIdForTags != activeBookId) {
            selectedTagIds = emptySet()
        }
        lastBookIdForTags = activeBookId
        val cachedTags = BooksTabSessionCache.tagsByBookKey[tagsKey]
        if (cachedTags != null) {
            bookTags = cachedTags
        } else {
            reloadTags()
        }
    }

    LaunchedEffect(requestKey) {
        if (requestKey == null) return@LaunchedEffect
        if (isFiltered) {
            BooksTabSessionCache.filteredByKey[requestKey]?.let { remoteEvents = it }
        }
        if (requestKey in BooksTabSessionCache.loadedRequestKeys) {
            loadingInitial = false
            return@LaunchedEffect
        }
        if (displayEvents.isEmpty()) {
            loadingInitial = true
        }
        if (searchQuery.isNotBlank()) delay(250L)
        reloadEvents()
    }

    LaunchedEffect(profileId) {
        if (profileId == null) return@LaunchedEffect
        container.repository.eventChanges.collect {
            BooksTabSessionCache.loadedRequestKeys.clear()
            BooksTabSessionCache.filteredByKey.clear()
            reloadEvents()
            reloadTags()
        }
    }
    LaunchedEffect(profileId) {
        if (profileId == null) return@LaunchedEffect
        container.repository.bookChanges.collect {
            BooksTabSessionCache.tagsByBookKey.clear()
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
                    BookAvatarIcon(
                        book = activeBook,
                        resolveBookCoverUrl = container.repository::resolveBookCoverUrl,
                        size = 30.dp,
                        cornerRadius = 10.dp,
                    )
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
                        onClick = {
                            activeBookId?.let { id ->
                                tagsKey?.let { BooksTabSessionCache.tagsByBookKey.remove(it) }
                                onOpenBookTags(id)
                            }
                        },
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

            // 顶栏第 2 行：左侧横向滚动标签胶囊（「全部」已选中时再点弹全部标签 Dialog）+ 右侧紧凑下拉选框（进行中 / 已归档 / 笔记）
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
                            showDropdownCue = allSelected && bookTags.isNotEmpty(),
                            onClick = {
                                if (allSelected) {
                                    showAllTagsDialog = true
                                } else {
                                    selectedTagIds = emptySet()
                                }
                            },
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

                // 右侧「进行中 / 已归档 / 笔记」紧凑下拉选框
                Box {
                    val triggerBg = if (colors.isDark) Color(0xFF1C202A) else Color(0xFFEAECEF)
                    val currentSegmentText = if (segment == BookStreamSegment.NOTES && (activeBook?.noteCount ?: 0) > 0) {
                        "笔记(${activeBook!!.noteCount})"
                    } else {
                        segment.label
                    }
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(triggerBg)
                            .border(0.8.dp, colors.line, RoundedCornerShape(50))
                            .flymbyClickable { showSegmentMenu = true }
                            .padding(start = 11.dp, end = 7.dp, top = 5.dp, bottom = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = currentSegmentText,
                            fontSize = 12.sp,
                            lineHeight = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.ink1,
                            maxLines = 1,
                            softWrap = false,
                        )
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "切换视图",
                            tint = colors.ink3,
                            modifier = Modifier.size(15.dp),
                        )
                    }

                    DropdownMenu(
                        expanded = showSegmentMenu,
                        onDismissRequest = { showSegmentMenu = false },
                        containerColor = colors.bgSurface,
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        BookStreamSegment.entries.forEach { tab ->
                            val selected = segment == tab
                            val tabText = if (tab == BookStreamSegment.NOTES && (activeBook?.noteCount ?: 0) > 0) {
                                "${tab.label} (${activeBook!!.noteCount})"
                            } else {
                                tab.label
                            }
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = tabText,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (selected) colors.accentBlue else colors.ink1,
                                    )
                                },
                                trailingIcon = if (selected) {
                                    {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = null,
                                            tint = colors.accentBlue,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                } else null,
                                onClick = {
                                    showSegmentMenu = false
                                    segment = tab
                                },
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

    // 全部标签选择 Dialog（「全部」已选中状态下再次点击弹出）
    if (showAllTagsDialog) {
        AlertDialog(
            onDismissRequest = { showAllTagsDialog = false },
            containerColor = colors.bgSurface,
            shape = RoundedCornerShape(22.dp),
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "全部标签 (${bookTags.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.ink1,
                    )
                    if (activeBookId != null) {
                        TextButton(
                            onClick = {
                                showAllTagsDialog = false
                                tagsKey?.let { BooksTabSessionCache.tagsByBookKey.remove(it) }
                                onOpenBookTags(activeBookId)
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        ) {
                            Text("管理标签", fontSize = 12.5.sp, color = colors.accentBlue)
                        }
                    }
                }
            },
            text = {
                if (bookTags.isEmpty()) {
                    Text(
                        text = "当前事件簿暂无标签，可点击右上角「管理标签」新建。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.ink3,
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "支持多选标签筛选当前列表",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.ink3,
                        )
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            bookTags.forEach { tag ->
                                val isSelected = tag.id in selectedTagIds
                                TagChip(
                                    name = tag.name,
                                    colorHex = tag.color,
                                    selected = isSelected,
                                    isAi = tag.isAiCreated,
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
                    }
                }
            },
            dismissButton = {
                MobileGlassButton(
                    text = "重置全部",
                    onClick = {
                        selectedTagIds = emptySet()
                        showAllTagsDialog = false
                    },
                    variant = MobileGlassButtonVariant.Normal,
                    minHeight = 36.dp,
                    contentPadding = MobileGlassButtonDefaults.CompactContentPadding,
                )
            },
            confirmButton = {
                MobileGlassButton(
                    text = "完成",
                    onClick = { showAllTagsDialog = false },
                    variant = MobileGlassButtonVariant.Primary,
                    minHeight = 36.dp,
                    contentPadding = MobileGlassButtonDefaults.CompactContentPadding,
                )
            },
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
                        BookAvatarIcon(
                            book = book,
                            resolveBookCoverUrl = container.repository::resolveBookCoverUrl,
                            size = 32.dp,
                            cornerRadius = 9.dp,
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
                            if (profileId != null) {
                                BooksTabSessionCache.tagsByBookKey.remove("$profileId|${book.id}")
                            }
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
    showDropdownCue: Boolean = false,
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
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(50))
            .flymbyClickable(onClick = onClick)
            .padding(
                start = 11.dp,
                end = if (showDropdownCue) 7.dp else 11.dp,
                top = 5.dp,
                bottom = 5.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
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
        if (showDropdownCue) {
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = "展开全部标签",
                tint = fg,
                modifier = Modifier.size(14.dp),
            )
        }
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
        // 1. 通栏标题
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

        // 2. 标签文字链
        if (event.tags.isNotEmpty()) {
            Spacer(modifier = Modifier.height(5.dp))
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

        // 3. AI 摘要（单行）
        val hasAiSummary = event.aiBrief.isNotBlank() || event.aiSummary.isNotBlank()
        if (hasAiSummary) {
            val briefText = event.aiBrief.ifBlank {
                event.aiSummary.lineSequence().firstOrNull { it.isNotBlank() }?.take(120).orEmpty()
            }
            if (briefText.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = briefText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.ink2,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        } else if (event.note.isNotBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            FlyMarkdownView(
                markdown = event.note,
                compact = true,
                maxBlocks = 2,
            )
        }

        // 4. 图片小图条 / 音频胶囊
        if (event.images.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            ImageAdaptiveGrid(
                images = event.images,
                resolveUrl = { resolveMediaUrl(it) },
                onImageClick = onImageClick,
            )
        }

        if (event.audios.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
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

        // 5. 待办条目
        if (!event.isNote && event.todos.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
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
                                .size(19.dp)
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
                                    modifier = Modifier.size(12.dp),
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

        // 6. 底栏：左侧「已总结标记 · 时间」，右侧同行「搞定 / 转笔记 / 删除」三枚纯图标圆形按钮
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (event.isNote) {
                    NoteEntryBadge()
                }
                AiStatusBadge(aiStatus = event.aiStatus, saveMode = event.saveMode)
                Text(
                    text = DateTimeUtils.formatRelative(event.convertedToNoteAt ?: event.createdAt),
                    fontSize = 12.sp,
                    color = colors.ink3,
                    maxLines = 1,
                    softWrap = false,
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!event.isNote) {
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
    }
}
