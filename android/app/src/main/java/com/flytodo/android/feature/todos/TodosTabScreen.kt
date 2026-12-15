package com.flytodo.android.feature.todos

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Article
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.flytodo.android.AppContainer
import com.flytodo.android.core.designsystem.EmptyStateView
import com.flytodo.android.core.designsystem.FlyTodoDimens
import com.flytodo.android.core.designsystem.FlyTodoTheme
import com.flytodo.android.core.designsystem.PriorityDot
import com.flytodo.android.core.designsystem.SkeletonEventCard
import com.flytodo.android.core.designsystem.flymby.MobileGlassButton
import com.flytodo.android.core.designsystem.flymby.MobileGlassButtonDefaults
import com.flytodo.android.core.designsystem.flymby.MobileGlassButtonVariant
import com.flytodo.android.core.designsystem.flymby.MobileTopBarActionButton
import com.flytodo.android.core.designsystem.flymby.mobileTitleBarBlurBackdrop
import com.flytodo.android.core.designsystem.flymby.mobileTitleBarBlurSource
import com.flytodo.android.core.designsystem.flymby.rememberMobileTitleBarBlurState
import com.flytodo.android.core.designsystem.flymby.rememberMobileTitleBarScrollFraction
import com.flytodo.android.core.model.EventBookItem
import com.flytodo.android.core.model.TodoCreateRequest
import com.flytodo.android.core.model.TodoItem
import com.flytodo.android.core.model.TodoUpdateRequest
import com.flytodo.android.core.model.TodoViewFilter
import com.flytodo.android.core.util.DateTimeUtils
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

private object TodosTabSessionCache {
    private var lastProfileId: String? = null
    val booksByProfile = mutableMapOf<String, List<EventBookItem>>()
    val loadedRequestKeys = mutableSetOf<String>()
    val todosByRequestKey = mutableMapOf<String, List<TodoItem>>()
    val overdueCountByBookKey = mutableMapOf<String, Int>()

    fun ensureProfile(profileId: String?) {
        if (profileId == null) return
        if (lastProfileId != null && lastProfileId != profileId) {
            booksByProfile.clear()
            loadedRequestKeys.clear()
            todosByRequestKey.clear()
            overdueCountByBookKey.clear()
        }
        lastProfileId = profileId
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodosTabScreen(
    container: AppContainer,
    listState: LazyListState,
    highlightTodoId: String?,
    bottomContentPadding: Dp = FlyTodoDimens.bottomListClearance,
    onOpenEventDetail: (eventId: String) -> Unit,
) {
    val colors = FlyTodoTheme.colors
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val density = LocalDensity.current
    val snackbarHostState = remember { SnackbarHostState() }
    val titleBlurState = rememberMobileTitleBarBlurState()
    val titleBlurFraction = rememberMobileTitleBarScrollFraction(listState)
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    var headerHeightPx by remember { mutableIntStateOf(0) }
    val headerHeightDp = if (headerHeightPx > 0) with(density) { headerHeightPx.toDp() } else statusBarTop + 98.dp

    val activeProfile by container.repository.activeProfileState.collectAsState()
    val profileId = activeProfile?.profileId
    TodosTabSessionCache.ensureProfile(profileId)
    val books by remember(profileId) {
        if (profileId != null) {
            container.repository.observeCachedBooks(profileId).onEach { list ->
                TodosTabSessionCache.booksByProfile[profileId] = list
            }
        } else {
            flowOf(emptyList())
        }
    }.collectAsState(initial = profileId?.let { TodosTabSessionCache.booksByProfile[it] }.orEmpty())

    var selectedView by rememberSaveable { mutableStateOf(TodoViewFilter.ALL) }
    var filterBookId by rememberSaveable { mutableStateOf<String?>(null) }
    var searchVisible by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }

    val requestKey = if (profileId != null) {
        "$profileId|${selectedView.apiValue}|${filterBookId.orEmpty()}|${searchQuery.trim()}"
    } else {
        null
    }
    val overdueKey = if (profileId != null) "$profileId|${filterBookId.orEmpty()}" else null

    var quickAddText by remember { mutableStateOf("") }
    var quickAdding by remember { mutableStateOf(false) }

    var todos by remember {
        mutableStateOf(requestKey?.let { TodosTabSessionCache.todosByRequestKey[it] }.orEmpty())
    }
    var overdueCount by remember {
        mutableStateOf(overdueKey?.let { TodosTabSessionCache.overdueCountByBookKey[it] } ?: 0)
    }
    var loading by remember {
        mutableStateOf(requestKey == null || requestKey !in TodosTabSessionCache.loadedRequestKeys)
    }
    var refreshing by remember { mutableStateOf(false) }
    var todosLoadJob by remember { mutableStateOf<Job?>(null) }

    var editingTodo by remember { mutableStateOf<TodoItem?>(null) }
    var showCreateSheet by remember { mutableStateOf(false) }
    var showBookFilterSheet by remember { mutableStateOf(false) }

    fun loadTodos(showPull: Boolean = false) {
        val targetRequestKey = requestKey
        val targetOverdueKey = overdueKey
        val targetView = selectedView
        val targetBookId = filterBookId
        val targetQuery = searchQuery
        todosLoadJob?.cancel()
        todosLoadJob = scope.launch {
            if (showPull) refreshing = true
            container.repository.fetchTodos(
                view = targetView.apiValue,
                bookId = targetBookId,
                query = targetQuery,
            ).onSuccess { resp ->
                todos = resp.items
                if (targetRequestKey != null) {
                    TodosTabSessionCache.todosByRequestKey[targetRequestKey] = resp.items
                    TodosTabSessionCache.loadedRequestKeys.add(targetRequestKey)
                }
            }.onFailure { err ->
                if (todos.isEmpty()) snackbarHostState.showSnackbar(err.message ?: "加载待办失败")
            }
            // 同步统计已逾期数量用于红点角标
            container.repository.fetchTodos(view = TodoViewFilter.OVERDUE.apiValue, bookId = targetBookId)
                .onSuccess {
                    overdueCount = it.total
                    if (targetOverdueKey != null) {
                        TodosTabSessionCache.overdueCountByBookKey[targetOverdueKey] = it.total
                    }
                }
            loading = false
            refreshing = false
        }
    }

    LaunchedEffect(requestKey) {
        if (requestKey == null) return@LaunchedEffect
        TodosTabSessionCache.todosByRequestKey[requestKey]?.let { todos = it }
        overdueKey?.let { TodosTabSessionCache.overdueCountByBookKey[it] }?.let { overdueCount = it }
        if (requestKey in TodosTabSessionCache.loadedRequestKeys) {
            loading = false
            return@LaunchedEffect
        }
        if (todos.isEmpty()) {
            loading = true
        }
        if (searchQuery.isNotBlank()) delay(220L)
        loadTodos()
    }

    LaunchedEffect(profileId) {
        if (profileId == null) return@LaunchedEffect
        container.repository.todoChanges.collect {
            TodosTabSessionCache.loadedRequestKeys.clear()
            loadTodos()
        }
    }

    // 处理通知 DeepLink flytodo://todo/{todoId}
    LaunchedEffect(highlightTodoId, todos) {
        if (!highlightTodoId.isNullOrBlank()) {
            val matched = todos.firstOrNull { it.id == highlightTodoId }
            if (matched != null) {
                editingTodo = matched
            }
        }
    }

    fun quickAdd() {
        val cleaned = quickAddText.trim()
        if (cleaned.isEmpty() || quickAdding) return
        scope.launch {
            quickAdding = true
            container.repository.createTodo(
                TodoCreateRequest(
                    bookId = filterBookId ?: activeProfile?.defaultBookId,
                    title = cleaned,
                    dueAt = null,
                )
            ).onSuccess {
                quickAddText = ""
                view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                loadTodos()
            }.onFailure { err ->
                snackbarHostState.showSnackbar(err.message ?: "创建待办失败")
            }
            quickAdding = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bgCanvas),
    ) {
        val pullState = rememberPullToRefreshState()
        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = {
                scope.launch { runCatching { container.repository.syncTodosIncrementalAndReminders() } }
                loadTodos(showPull = true)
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
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // 顶部一行快速添加栏
                item {
                    Surface(
                        shape = RoundedCornerShape(FlyTodoDimens.radiusCard),
                        color = colors.bgSurface,
                        border = BorderStroke(0.6.dp, colors.line),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            OutlinedTextField(
                                value = quickAddText,
                                onValueChange = { quickAddText = it },
                                placeholder = { Text("快速添加一条待办，回车提交…", style = MaterialTheme.typography.bodyMedium) },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = { quickAdd() }),
                                colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = Color.Transparent,
                                    unfocusedBorderColor = Color.Transparent,
                                ),
                            )
                            IconButton(
                                onClick = { quickAdd() },
                                enabled = quickAddText.isNotBlank() && !quickAdding,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = "快速添加",
                                    tint = if (quickAddText.isNotBlank()) colors.accentBlue else colors.ink3,
                                )
                            }
                        }
                    }
                }

                if (loading && todos.isEmpty()) {
                    items(4) { SkeletonEventCard() }
                } else if (todos.isEmpty()) {
                    item {
                        EmptyStateView(
                            title = "暂无${selectedView.label}待办",
                            subtitle = "上方快速添加，或通过底部右侧「+」记录事件由 AI 自动拆解待办",
                        )
                    }
                } else {
                    items(todos, key = { it.id }) { todo ->
                        TodoRowCard(
                            todo = todo,
                            highlighted = todo.id == highlightTodoId,
                            resolveMediaUrl = container.repository::resolveMediaUrl,
                            onToggleDone = {
                                scope.launch {
                                    val next = if (todo.isDone) "pending" else "done"
                                    container.repository.updateTodo(todo.id, TodoUpdateRequest(status = next))
                                        .onSuccess {
                                            view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                                            loadTodos()
                                        }
                                        .onFailure { err ->
                                            snackbarHostState.showSnackbar(err.message ?: "更新失败")
                                        }
                                }
                            },
                            onClick = { editingTodo = todo },
                            onSourceEventClick = { eventId -> onOpenEventDetail(eventId) },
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
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "待办中心",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.ink1,
                    )
                    val filterBookName = books.firstOrNull { it.id == filterBookId }?.name
                    if (filterBookName != null) {
                        Text(
                            text = "事件簿：$filterBookName",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.accentBlue,
                        )
                    }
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
                        contentDescription = "搜索待办",
                        modifier = Modifier.size(18.dp),
                    )
                }
                MobileTopBarActionButton(
                    onClick = { showBookFilterSheet = true },
                    circleSize = 36.dp,
                    touchTargetSize = 38.dp,
                    contentColor = if (filterBookId != null) colors.accentBlue else null,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FilterList,
                        contentDescription = "按事件簿筛选",
                        modifier = Modifier.size(18.dp),
                    )
                }
                MobileTopBarActionButton(
                    onClick = { showCreateSheet = true },
                    circleSize = 36.dp,
                    touchTargetSize = 38.dp,
                    contentColor = colors.accentBlue,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "新建独立待办",
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            if (searchVisible) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("搜索待办标题或描述…") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }

            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items(TodoViewFilter.entries) { filter ->
                    val selected = selectedView == filter
                    val showOverdueBadge = filter == TodoViewFilter.OVERDUE && overdueCount > 0
                    Surface(
                        onClick = { selectedView = filter },
                        shape = RoundedCornerShape(FlyTodoDimens.radiusPill),
                        color = if (selected) colors.accentBlueSoft else if (colors.isDark) Color(0xFF1C202A) else Color(0xFFEAECEF),
                        border = BorderStroke(
                            1.dp,
                            if (selected) colors.accentBlueBorder else Color.Transparent,
                        ),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Text(
                                text = filter.label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (selected) colors.accentBlue else colors.ink2,
                                maxLines = 1,
                                softWrap = false,
                            )
                            if (showOverdueBadge) {
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(colors.red)
                                        .padding(horizontal = 5.dp, vertical = 1.dp),
                                ) {
                                    Text(
                                        text = overdueCount.toString(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                    )
                                }
                            }
                        }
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

    if (showCreateSheet) {
        TodoEditSheet(
            container = container,
            todo = null,
            books = books,
            defaultBookId = filterBookId ?: activeProfile?.defaultBookId,
            onDismiss = { showCreateSheet = false },
            onSaved = { loadTodos() },
            onDeleted = { loadTodos() },
        )
    }

    editingTodo?.let { target ->
        TodoEditSheet(
            container = container,
            todo = target,
            books = books,
            defaultBookId = target.bookId,
            onDismiss = { editingTodo = null },
            onSaved = { loadTodos() },
            onDeleted = { loadTodos() },
            onOpenSourceEvent = target.eventId?.let { evId ->
                {
                    editingTodo = null
                    onOpenEventDetail(evId)
                }
            },
        )
    }

    if (showBookFilterSheet) {
        ModalBottomSheet(
            onDismissRequest = { showBookFilterSheet = false },
            containerColor = colors.bgSurface,
            shape = RoundedCornerShape(topStart = FlyTodoDimens.radiusSheet, topEnd = FlyTodoDimens.radiusSheet),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("按事件簿筛选", style = MaterialTheme.typography.headlineSmall, color = colors.ink1)
                FilterBookOption(
                    title = "全部事件簿",
                    selected = filterBookId == null,
                    onClick = {
                        filterBookId = null
                        showBookFilterSheet = false
                    },
                )
                books.forEach { book ->
                    FilterBookOption(
                        title = "${book.name}（${book.pendingTodoCount} 条未完成）",
                        selected = filterBookId == book.id,
                        onClick = {
                            filterBookId = book.id
                            showBookFilterSheet = false
                        },
                    )
                }
                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }
}

@Composable
private fun FilterBookOption(title: String, selected: Boolean, onClick: () -> Unit) {
    val colors = FlyTodoTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(FlyTodoDimens.radiusMd))
            .background(if (selected) colors.accentBlueSoft else colors.bgSubtle)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            color = if (selected) colors.accentBlue else colors.ink1,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        )
    }
}

@Composable
private fun TodoRowCard(
    todo: TodoItem,
    highlighted: Boolean,
    resolveMediaUrl: (String?) -> String,
    onToggleDone: () -> Unit,
    onClick: () -> Unit,
    onSourceEventClick: (String) -> Unit,
) {
    val colors = FlyTodoTheme.colors
    val overdue = DateTimeUtils.isOverdue(todo.dueAt, todo.isDone)
    val shape = RoundedCornerShape(FlyTodoDimens.radiusCard)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(onClick = onClick),
        shape = shape,
        color = colors.bgSurface,
        border = BorderStroke(
            width = if (highlighted) 1.5.dp else 1.dp,
            color = if (highlighted) colors.accentBlue else colors.line,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // 44dp 触控热区勾选框
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onToggleDone),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (todo.isDone) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank,
                    contentDescription = "完成待办",
                    tint = if (todo.isDone) colors.green else colors.chkBorder,
                    modifier = Modifier.size(22.dp),
                )
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    PriorityDot(priority = todo.priority, size = 8.dp)
                    Text(
                        text = todo.title,
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (todo.isDone) colors.ink3 else colors.ink1,
                        textDecoration = if (todo.isDone) TextDecoration.LineThrough else null,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (!todo.dueAt.isNullOrBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(FlyTodoDimens.radiusSm))
                                .background(if (overdue) colors.redSoft else colors.bgSubtle)
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Schedule,
                                contentDescription = null,
                                tint = if (overdue) colors.red else colors.ink3,
                                modifier = Modifier.size(12.dp),
                            )
                            Text(
                                text = (if (overdue) "已逾期 · " else "") + DateTimeUtils.formatDueDisplay(todo.dueAt),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (overdue) colors.red else colors.ink2,
                            )
                        }
                    }

                    if (!todo.remindAt.isNullOrBlank() && !todo.isDone) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Alarm,
                                contentDescription = "已设提醒",
                                tint = colors.accentBlue,
                                modifier = Modifier.size(12.dp),
                            )
                            Text(
                                text = DateTimeUtils.formatDueDisplay(todo.remindAt),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.accentBlue,
                            )
                        }
                    }

                    if (todo.bookName.isNotBlank()) {
                        Text(
                            text = todo.bookName,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.ink3,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            // 右侧来源事件微缩图（32×32dp）或溯源徽章 -> 直达事件详情页
            val sourceEventId = todo.eventId
            if (!sourceEventId.isNullOrBlank()) {
                val thumbUrl = todo.eventThumbUrl?.let { resolveMediaUrl(it) }
                if (!thumbUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = thumbUrl,
                        contentDescription = "查看来源事件",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(FlyTodoDimens.radiusMd))
                            .border(1.dp, colors.line, RoundedCornerShape(FlyTodoDimens.radiusMd))
                            .clickable { onSourceEventClick(sourceEventId) },
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(FlyTodoDimens.radiusMd))
                            .background(colors.accentBlueSoft)
                            .clickable { onSourceEventClick(sourceEventId) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Article,
                            contentDescription = "来源事件",
                            tint = colors.accentBlue,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodoEditSheet(
    container: AppContainer,
    todo: TodoItem?,
    books: List<EventBookItem>,
    defaultBookId: String?,
    onDismiss: () -> Unit,
    onSaved: () -> Unit,
    onDeleted: () -> Unit,
    onOpenSourceEvent: (() -> Unit)? = null,
) {
    val colors = FlyTodoTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var title by remember(todo?.id) { mutableStateOf(todo?.title.orEmpty()) }
    var description by remember(todo?.id) { mutableStateOf(todo?.description.orEmpty()) }
    var priority by remember(todo?.id) { mutableStateOf(todo?.priority ?: "medium") }
    var selectedBookId by remember(todo?.id) { mutableStateOf(todo?.bookId ?: defaultBookId) }
    var dueInstant by remember(todo?.id) { mutableStateOf(DateTimeUtils.parseInstant(todo?.dueAt)) }
    var remindInstant by remember(todo?.id) { mutableStateOf(DateTimeUtils.parseInstant(todo?.remindAt)) }
    var autoRemindWithDue by remember(todo?.id) { mutableStateOf(todo?.remindAt != null) }
    var saving by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    fun openDateTimePicker(initial: Instant?, onPicked: (Instant) -> Unit) {
        val zone = ZoneId.systemDefault()
        val base = (initial ?: Instant.now().plusSeconds(3600)).atZone(zone)
        DatePickerDialog(
            context,
            { _, year, month, day ->
                TimePickerDialog(
                    context,
                    { _, hour, minute ->
                        val picked = LocalDateTime.of(year, month + 1, day, hour, minute)
                            .atZone(zone)
                            .toInstant()
                        onPicked(picked)
                    },
                    base.hour,
                    base.minute,
                    true,
                ).show()
            },
            base.year,
            base.monthValue - 1,
            base.dayOfMonth,
        ).show()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.bgSurface,
        shape = RoundedCornerShape(topStart = FlyTodoDimens.radiusSheet, topEnd = FlyTodoDimens.radiusSheet),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (todo == null) "新建待办" else "编辑待办",
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.ink1,
                )
                if (onOpenSourceEvent != null) {
                    TextButton(onClick = onOpenSourceEvent) {
                        Text("查看来源事件 →", color = colors.accentBlue)
                    }
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = { title = it; errorMsg = null },
                label = { Text("待办标题") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("补充描述（可选）") },
                maxLines = 4,
                modifier = Modifier.fillMaxWidth(),
            )

            // 优先级
            Text("优先级", style = MaterialTheme.typography.labelMedium, color = colors.ink2)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("high" to "高优先级", "medium" to "中优先级", "low" to "低优先级").forEach { (key, label) ->
                    val selected = priority == key
                    Surface(
                        onClick = { priority = key },
                        shape = RoundedCornerShape(FlyTodoDimens.radiusPill),
                        color = if (selected) colors.accentBlueSoft else colors.bgSubtle,
                        border = BorderStroke(1.dp, if (selected) colors.accentBlueBorder else colors.line),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            PriorityDot(priority = key, size = 8.dp)
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) colors.accentBlue else colors.ink2,
                            )
                        }
                    }
                }
            }

            // 截止时间快捷芯片
            Text("截止时间", style = MaterialTheme.typography.labelMedium, color = colors.ink2)
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MobileGlassButton(
                    text = "今天 18:00",
                    onClick = {
                        val t = DateTimeUtils.todayAt(18, 0)
                        dueInstant = t
                        if (autoRemindWithDue) remindInstant = t.minusSeconds(15 * 60)
                    },
                    variant = MobileGlassButtonVariant.Normal,
                    fontSize = 12.sp,
                    contentPadding = MobileGlassButtonDefaults.CompactContentPadding,
                    minHeight = 34.dp,
                )
                MobileGlassButton(
                    text = "明天 09:00",
                    onClick = {
                        val t = DateTimeUtils.tomorrowAt(9, 0)
                        dueInstant = t
                        if (autoRemindWithDue) remindInstant = t.minusSeconds(15 * 60)
                    },
                    variant = MobileGlassButtonVariant.Normal,
                    fontSize = 12.sp,
                    contentPadding = MobileGlassButtonDefaults.CompactContentPadding,
                    minHeight = 34.dp,
                )
                MobileGlassButton(
                    text = "自定义",
                    onClick = {
                        openDateTimePicker(dueInstant) { picked ->
                            dueInstant = picked
                            if (autoRemindWithDue) remindInstant = picked.minusSeconds(15 * 60)
                        }
                    },
                    variant = MobileGlassButtonVariant.Normal,
                    fontSize = 12.sp,
                    contentPadding = MobileGlassButtonDefaults.CompactContentPadding,
                    minHeight = 34.dp,
                )
            }

            if (dueInstant != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(FlyTodoDimens.radiusMd))
                        .background(colors.bgSubtle)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "截止：${DateTimeUtils.formatDueDisplay(DateTimeUtils.toIsoUtc(dueInstant!!))}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.ink1,
                    )
                    TextButton(onClick = { dueInstant = null }) { Text("清除", color = colors.red) }
                }
            }

            // 提醒时间
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        autoRemindWithDue = !autoRemindWithDue
                        if (autoRemindWithDue && remindInstant == null) {
                            remindInstant = (dueInstant ?: Instant.now().plusSeconds(3600)).minusSeconds(15 * 60)
                        } else if (!autoRemindWithDue) {
                            remindInstant = null
                        }
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(
                    checked = autoRemindWithDue,
                    onCheckedChange = { checked ->
                        autoRemindWithDue = checked
                        if (checked && remindInstant == null) {
                            remindInstant = (dueInstant ?: Instant.now().plusSeconds(3600)).minusSeconds(15 * 60)
                        } else if (!checked) {
                            remindInstant = null
                        }
                    },
                )
                Text("设置本地到期提醒", style = MaterialTheme.typography.bodyMedium, color = colors.ink1)
                Spacer(modifier = Modifier.weight(1f))
                if (autoRemindWithDue) {
                    TextButton(onClick = {
                        openDateTimePicker(remindInstant ?: dueInstant) { remindInstant = it }
                    }) {
                        Text(
                            text = remindInstant?.let { DateTimeUtils.formatDueDisplay(DateTimeUtils.toIsoUtc(it)) } ?: "选择时间",
                            color = colors.accentBlue,
                        )
                    }
                }
            }

            if (todo == null && books.isNotEmpty()) {
                Text("归属事件簿", style = MaterialTheme.typography.labelMedium, color = colors.ink2)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(books, key = { it.id }) { book ->
                        val selected = selectedBookId == book.id
                        Surface(
                            onClick = { selectedBookId = book.id },
                            shape = RoundedCornerShape(FlyTodoDimens.radiusPill),
                            color = if (selected) colors.accentBlueSoft else colors.bgSubtle,
                            border = BorderStroke(1.dp, if (selected) colors.accentBlueBorder else colors.line),
                        ) {
                            Text(
                                text = book.name,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) colors.accentBlue else colors.ink2,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
            }

            if (!errorMsg.isNullOrBlank()) {
                Text(errorMsg!!, color = colors.red, style = MaterialTheme.typography.bodyMedium)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (todo != null) {
                    MobileGlassButton(
                        onClick = {
                            scope.launch {
                                container.repository.deleteTodo(todo.id, todo.eventId)
                                    .onSuccess {
                                        onDeleted()
                                        onDismiss()
                                    }
                                    .onFailure { errorMsg = it.message }
                            }
                        },
                        variant = MobileGlassButtonVariant.Danger,
                        contentPadding = MobileGlassButtonDefaults.CompactContentPadding,
                        modifier = Modifier.height(46.dp),
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("删除")
                    }
                }
                MobileGlassButton(
                    text = if (saving) "保存中…" else "保存待办",
                    onClick = {
                        if (!saving && title.isNotBlank()) {
                            scope.launch {
                                saving = true
                                val dueIso = dueInstant?.let { DateTimeUtils.toIsoUtc(it) }
                                val remindIso = if (autoRemindWithDue) remindInstant?.let { DateTimeUtils.toIsoUtc(it) } else null
                                val res = if (todo == null) {
                                    container.repository.createTodo(
                                        TodoCreateRequest(
                                            bookId = selectedBookId,
                                            title = title.trim(),
                                            description = description.trim(),
                                            priority = priority,
                                            dueAt = dueIso,
                                            remindAt = remindIso,
                                        )
                                    )
                                } else {
                                    container.repository.updateTodo(
                                        todoId = todo.id,
                                        request = TodoUpdateRequest(
                                            title = title.trim(),
                                            description = description.trim(),
                                            priority = priority,
                                            dueAt = dueIso,
                                            remindAt = remindIso,
                                            clearDueAt = dueIso == null && todo.dueAt != null,
                                            clearRemindAt = remindIso == null && todo.remindAt != null,
                                        ),
                                    )
                                }
                                saving = false
                                res.onSuccess {
                                    onSaved()
                                    onDismiss()
                                }.onFailure { errorMsg = it.message ?: "保存失败" }
                            }
                        }
                    },
                    enabled = !saving && title.isNotBlank(),
                    variant = MobileGlassButtonVariant.Primary,
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp),
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}
