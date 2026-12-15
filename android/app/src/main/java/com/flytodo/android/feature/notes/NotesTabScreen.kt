package com.flytodo.android.feature.notes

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.flytodo.android.AppContainer
import com.flytodo.android.core.designsystem.AiStatusBadge
import com.flytodo.android.core.designsystem.AudioPlayerPill
import com.flytodo.android.core.designsystem.BookAvatarIcon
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
import com.flytodo.android.core.designsystem.flymby.MobileTopBarActionButton
import com.flytodo.android.core.designsystem.flymby.flymbyClickable
import com.flytodo.android.core.designsystem.flymby.mobileTitleBarBlurBackdrop
import com.flytodo.android.core.designsystem.flymby.mobileTitleBarBlurSource
import com.flytodo.android.core.designsystem.flymby.rememberMobileTitleBarBlurState
import com.flytodo.android.core.designsystem.flymby.rememberMobileTitleBarScrollFraction
import com.flytodo.android.core.designsystem.parseHexColor
import com.flytodo.android.core.model.EventBookItem
import com.flytodo.android.core.model.EventItem
import com.flytodo.android.core.model.PlaybackState
import com.flytodo.android.core.model.TagItem
import com.flytodo.android.core.util.DateTimeUtils
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

private object NotesTabSessionCache {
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

/**
 * 全局「笔记」汇总 Tab（第 2 个 Tab）：
 * - 汇总全部事件簿下的笔记（GET /api/v1/events?entry_type=note）
 * - 支持按事件簿筛选胶囊（含 note_count）、标签多选筛选、关键词搜索
 * - 支持直接点击「+ 新建笔记」（入栈 composer?entryType=note），点击卡片入栈 event_detail/{eventId}
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotesTabScreen(
    container: AppContainer,
    listState: LazyListState,
    bottomContentPadding: Dp = FlyTodoDimens.bottomListClearance,
    onOpenNoteDetail: (eventId: String) -> Unit,
    onOpenImageViewer: (eventId: String, initialIndex: Int) -> Unit,
    onCreateNewNote: (bookId: String?) -> Unit,
) {
    val colors = FlyTodoTheme.colors
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val snackbarHostState = remember { SnackbarHostState() }
    val titleBlurState = rememberMobileTitleBarBlurState()
    val titleBlurFraction = rememberMobileTitleBarScrollFraction(listState)
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    var headerHeightPx by remember { mutableIntStateOf(0) }
    val headerHeightDp = if (headerHeightPx > 0) with(density) { headerHeightPx.toDp() } else statusBarTop + 104.dp

    val activeProfile by container.repository.activeProfileState.collectAsState()
    val profileId = activeProfile?.profileId
    NotesTabSessionCache.ensureProfile(profileId)
    val playbackState by container.audioPlaybackController.state.collectAsState()

    val books by remember(profileId) {
        if (profileId != null) {
            container.repository.observeCachedBooks(profileId).onEach { list ->
                NotesTabSessionCache.booksByProfile[profileId] = list
            }
        } else {
            flowOf(emptyList())
        }
    }.collectAsState(initial = profileId?.let { NotesTabSessionCache.booksByProfile[it] }.orEmpty())

    var selectedBookId by rememberSaveable { mutableStateOf<String?>(null) }
    var lastSelectedBookId by rememberSaveable { mutableStateOf<String?>(selectedBookId) }
    val stringSetSaver = remember {
        listSaver<Set<String>, String>(
            save = { it.toList() },
            restore = { it.toSet() },
        )
    }
    var selectedTagIds by rememberSaveable(stateSaver = stringSetSaver) { mutableStateOf(emptySet()) }
    var searchVisible by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }

    val isFiltered = selectedTagIds.isNotEmpty() || searchQuery.isNotBlank()
    val tagsKey = if (profileId != null && selectedBookId != null) "$profileId|$selectedBookId" else null
    val unfilteredKey = if (profileId != null) "$profileId|${selectedBookId.orEmpty()}" else null
    val requestKey = if (profileId != null) {
        "$profileId|${selectedBookId.orEmpty()}|${selectedTagIds.sorted().joinToString(",")}|${searchQuery.trim()}"
    } else {
        null
    }

    var bookTags by remember {
        mutableStateOf(tagsKey?.let { NotesTabSessionCache.tagsByBookKey[it] }.orEmpty())
    }
    var remoteNotes by remember {
        mutableStateOf<List<EventItem>?>(requestKey?.let { NotesTabSessionCache.filteredByKey[it] })
    }
    var loadingInitial by remember {
        mutableStateOf(requestKey == null || requestKey !in NotesTabSessionCache.loadedRequestKeys)
    }
    var refreshing by remember { mutableStateOf(false) }
    var notesLoadJob by remember { mutableStateOf<Job?>(null) }
    var deleteTarget by remember { mutableStateOf<EventItem?>(null) }

    val cachedNotes by remember(unfilteredKey) {
        if (profileId == null || unfilteredKey == null) {
            flowOf(emptyList())
        } else {
            val source = if (selectedBookId != null) {
                container.repository.observeCachedBookNotes(profileId, selectedBookId!!)
            } else {
                container.repository.observeCachedAllNotes(profileId)
            }
            source.onEach { list ->
                NotesTabSessionCache.unfilteredByKey[unfilteredKey] = list
            }
        }
    }.collectAsState(initial = unfilteredKey?.let { NotesTabSessionCache.unfilteredByKey[it] }.orEmpty())

    val displayNotes = if (!isFiltered) {
        cachedNotes
    } else {
        remoteNotes.orEmpty()
    }

    // 若未限定事件簿，从已加载笔记中聚合可用标签供快速筛选
    val availableTagPills = remember(selectedBookId, bookTags, displayNotes) {
        if (selectedBookId != null) {
            bookTags.map { Triple(it.id, it.name, it.color) }
        } else {
            displayNotes
                .flatMap { it.tags }
                .distinctBy { it.id }
                .map { Triple(it.id, it.name, it.color) }
        }
    }

    fun reloadNotes(showPull: Boolean = false) {
        val targetRequestKey = requestKey
        val targetFiltered = isFiltered
        val targetBookId = selectedBookId
        val targetTagIds = selectedTagIds
        val targetQuery = searchQuery
        notesLoadJob?.cancel()
        notesLoadJob = scope.launch {
            if (showPull) refreshing = true
            container.repository.fetchEvents(
                bookId = targetBookId,
                tagIds = targetTagIds,
                entryType = "note",
                archived = "all",
                query = targetQuery,
            ).onSuccess { resp ->
                if (targetRequestKey != null) {
                    NotesTabSessionCache.loadedRequestKeys.add(targetRequestKey)
                    if (targetFiltered) {
                        NotesTabSessionCache.filteredByKey[targetRequestKey] = resp.items
                    }
                }
                if (targetFiltered) {
                    remoteNotes = resp.items
                }
            }.onFailure { err ->
                if (displayNotes.isEmpty()) {
                    snackbarHostState.showSnackbar(err.message ?: "加载笔记失败")
                }
            }
            loadingInitial = false
            refreshing = false
        }
    }

    fun reloadSelectedBookTags() {
        val bookId = selectedBookId ?: return
        val targetTagsKey = tagsKey ?: return
        scope.launch {
            container.repository.listBookTags(bookId).onSuccess { tags ->
                NotesTabSessionCache.tagsByBookKey[targetTagsKey] = tags
                bookTags = tags
            }
        }
    }

    LaunchedEffect(profileId) {
        if (profileId != null && NotesTabSessionCache.refreshedBooksProfileId != profileId) {
            NotesTabSessionCache.refreshedBooksProfileId = profileId
            container.repository.refreshBooks()
        }
    }

    LaunchedEffect(profileId, selectedBookId) {
        if (lastSelectedBookId != selectedBookId) {
            selectedTagIds = emptySet()
            lastSelectedBookId = selectedBookId
        }
        val bookId = selectedBookId
        if (bookId == null || tagsKey == null) {
            bookTags = emptyList()
            return@LaunchedEffect
        }
        val cachedTags = NotesTabSessionCache.tagsByBookKey[tagsKey]
        if (cachedTags != null) {
            bookTags = cachedTags
        } else {
            reloadSelectedBookTags()
        }
    }

    LaunchedEffect(requestKey) {
        if (requestKey == null) return@LaunchedEffect
        if (isFiltered) {
            NotesTabSessionCache.filteredByKey[requestKey]?.let { remoteNotes = it }
        }
        if (requestKey in NotesTabSessionCache.loadedRequestKeys) {
            loadingInitial = false
            return@LaunchedEffect
        }
        if (displayNotes.isEmpty()) {
            loadingInitial = true
        }
        if (searchQuery.isNotBlank()) delay(220L)
        reloadNotes()
    }

    LaunchedEffect(profileId) {
        if (profileId == null) return@LaunchedEffect
        container.repository.eventChanges.collect {
            NotesTabSessionCache.loadedRequestKeys.clear()
            NotesTabSessionCache.filteredByKey.clear()
            reloadNotes()
        }
    }

    val totalNoteCount = remember(books) { books.sumOf { it.noteCount } }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bgCanvas),
    ) {
        val pullState = rememberPullToRefreshState()
        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = {
                scope.launch { container.repository.refreshBooks() }
                reloadSelectedBookTags()
                reloadNotes(showPull = true)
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
                if (loadingInitial && displayNotes.isEmpty()) {
                    items(4) { SkeletonEventCard() }
                } else if (displayNotes.isEmpty()) {
                    item {
                        EmptyStateView(
                            title = "暂无笔记",
                            subtitle = "点击右上角「+」，或在事件流中将有价值的事件一键「转笔记」沉淀",
                            action = {
                                TextButton(
                                    onClick = {
                                        onCreateNewNote(selectedBookId ?: activeProfile?.lastActiveBookId ?: activeProfile?.defaultBookId)
                                    },
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null)
                                    Text("立即写下第一篇笔记")
                                }
                            },
                        )
                    }
                } else {
                    items(displayNotes, key = { it.id }) { noteItem ->
                        NoteStreamCard(
                            noteItem = noteItem,
                            playbackState = playbackState,
                            resolveMediaUrl = container.repository::resolveMediaUrl,
                            onCardClick = { onOpenNoteDetail(noteItem.id) },
                            onImageClick = { idx -> onOpenImageViewer(noteItem.id, idx) },
                            onToggleAudio = { audioId, url ->
                                container.audioPlaybackController.togglePlay(audioId, url)
                            },
                            onDeleteClick = { deleteTarget = noteItem },
                        )
                    }
                }
            }
        }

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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 14.dp, top = 8.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "笔记",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.ink1,
                    )
                    Text(
                        text = "长期沉淀的资料、纪要与知识卡片",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.ink3,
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
                        contentDescription = "搜索笔记",
                        modifier = Modifier.size(18.dp),
                    )
                }

                MobileTopBarActionButton(
                    onClick = { onCreateNewNote(selectedBookId ?: activeProfile?.lastActiveBookId ?: activeProfile?.defaultBookId) },
                    circleSize = 36.dp,
                    touchTargetSize = 38.dp,
                    contentColor = colors.accentBlue,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "新建笔记",
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            if (searchVisible) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("搜索笔记标题、正文、AI 摘要…") },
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

            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                item {
                    val allSelected = selectedBookId == null
                    Surface(
                        onClick = { selectedBookId = null },
                        shape = RoundedCornerShape(FlyTodoDimens.radiusPill),
                        color = if (allSelected) colors.accentBlueSoft else if (colors.isDark) Color(0xFF1C202A) else Color(0xFFEAECEF),
                        border = BorderStroke(1.dp, if (allSelected) colors.accentBlueBorder else Color.Transparent),
                    ) {
                        Text(
                            text = if (totalNoteCount > 0) "全部事件簿 ($totalNoteCount)" else "全部事件簿",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (allSelected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (allSelected) colors.accentBlue else colors.ink2,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }

                items(books, key = { it.id }) { book ->
                    val selected = selectedBookId == book.id
                    Surface(
                        onClick = { selectedBookId = book.id },
                        shape = RoundedCornerShape(FlyTodoDimens.radiusPill),
                        color = if (selected) colors.accentBlueSoft else if (colors.isDark) Color(0xFF1C202A) else Color(0xFFEAECEF),
                        border = BorderStroke(1.dp, if (selected) colors.accentBlueBorder else Color.Transparent),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            val hasCover = !book.coverThumbUrl.isNullOrBlank() || !book.coverUrl.isNullOrBlank()
                            if (hasCover) {
                                BookAvatarIcon(
                                    book = book,
                                    resolveBookCoverUrl = container.repository::resolveBookCoverUrl,
                                    size = 16.dp,
                                    cornerRadius = 5.dp,
                                    showCharFallback = false,
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(parseHexColor(book.coverColor, colors.accentBlue)),
                                )
                            }
                            Text(
                                text = if (book.noteCount > 0) "${book.name} (${book.noteCount})" else book.name,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) colors.accentBlue else colors.ink2,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
            }

            if (availableTagPills.isNotEmpty()) {
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    item {
                        val allTags = selectedTagIds.isEmpty()
                        val chipShape = RoundedCornerShape(FlyTodoDimens.radiusPill)
                        Box(
                            modifier = Modifier
                                .clip(chipShape)
                                .background(if (allTags) colors.accentBlueSoft else colors.bgSubtle)
                                .border(
                                    width = 1.dp,
                                    color = if (allTags) colors.accentBlueBorder else colors.line,
                                    shape = chipShape,
                                )
                                .clickable { selectedTagIds = emptySet() }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "全部标签",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (allTags) colors.accentBlue else colors.ink2,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                    items(availableTagPills, key = { it.first }) { (tagId, name, colorHex) ->
                        val selected = tagId in selectedTagIds
                        TagChip(
                            name = name,
                            colorHex = colorHex,
                            selected = selected,
                            onClick = {
                                selectedTagIds = if (selected) selectedTagIds - tagId else selectedTagIds + tagId
                            },
                        )
                    }
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = bottomContentPadding),
        )
    }

    deleteTarget?.let { target ->
        ConfirmDeleteEventDialog(
            eventTitle = target.title,
            todoCount = 0,
            onDismiss = { deleteTarget = null },
            onConfirm = {
                deleteTarget = null
                scope.launch {
                    container.repository.deleteEvent(target.id, deleteTodos = true)
                        .onSuccess {
                            snackbarHostState.showSnackbar("笔记已删除")
                            reloadNotes()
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
private fun NoteStreamCard(
    noteItem: EventItem,
    playbackState: PlaybackState,
    resolveMediaUrl: (String?) -> String,
    onCardClick: () -> Unit,
    onImageClick: (Int) -> Unit,
    onToggleAudio: (audioId: String, url: String) -> Unit,
    onDeleteClick: () -> Unit,
) {
    val colors = FlyTodoTheme.colors
    val displayTitle = remember(noteItem.title, noteItem.note, noteItem.createdAt) {
        noteItem.title.ifBlank {
            noteItem.note.lineSequence().firstOrNull { it.isNotBlank() }?.take(42)
                ?: DateTimeUtils.formatRelative(noteItem.createdAt)
        }
    }

    FlyCard(onClick = onCardClick) {
        val pillBg = if (colors.isDark) Color(0xFF222733) else Color(0xFFF1F3F6)
        Text(
            text = displayTitle,
            fontSize = 15.sp,
            lineHeight = 21.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.ink1,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth(),
        )

        if (noteItem.tags.isNotEmpty()) {
            Spacer(modifier = Modifier.height(5.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                noteItem.tags.forEach { tag ->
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

        val hasAiSummary = noteItem.aiBrief.isNotBlank() || noteItem.aiSummary.isNotBlank()
        if (hasAiSummary) {
            val briefText = noteItem.aiBrief.ifBlank {
                noteItem.aiSummary.lineSequence().firstOrNull { it.isNotBlank() }?.take(120).orEmpty()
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
        } else if (noteItem.note.isNotBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            FlyMarkdownView(
                markdown = noteItem.note,
                compact = true,
                maxBlocks = 2,
            )
        }

        if (noteItem.images.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            ImageAdaptiveGrid(
                images = noteItem.images,
                resolveUrl = { resolveMediaUrl(it) },
                onImageClick = onImageClick,
            )
        }

        if (noteItem.audios.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                noteItem.audios.forEach { audio ->
                    AudioPlayerPill(
                        audio = audio,
                        resolvedUrl = resolveMediaUrl(audio.audioUrl),
                        playbackState = playbackState,
                        onTogglePlay = onToggleAudio,
                    )
                }
            }
        }

        // 底栏：左侧「笔记 · 簿名 · 已总结标记 · 时间」，右侧纯图标删除按钮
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
                NoteEntryBadge()
                if (noteItem.bookName.isNotBlank()) {
                    Surface(
                        color = colors.bgSubtle,
                        shape = RoundedCornerShape(FlyTodoDimens.radiusPill),
                    ) {
                        Text(
                            text = noteItem.bookName,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.ink2,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                        )
                    }
                }
                if (noteItem.aiStatus != "none") {
                    AiStatusBadge(aiStatus = noteItem.aiStatus, saveMode = noteItem.saveMode)
                }
                Text(
                    text = DateTimeUtils.formatRelative(noteItem.convertedToNoteAt ?: noteItem.createdAt),
                    fontSize = 12.sp,
                    color = colors.ink3,
                    maxLines = 1,
                    softWrap = false,
                )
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
                    contentDescription = "删除笔记",
                    tint = colors.ink3,
                    modifier = Modifier.size(15.dp),
                )
            }
        }
    }
}
