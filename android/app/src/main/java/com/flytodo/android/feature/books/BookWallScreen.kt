package com.flytodo.android.feature.books

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.flytodo.android.AppContainer
import com.flytodo.android.core.designsystem.FlyTodoDimens
import com.flytodo.android.core.designsystem.FlyTodoTheme
import com.flytodo.android.core.designsystem.parseHexColor
import com.flytodo.android.core.model.EventBookItem
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

/**
 * 事件簿封面墙与管理页（独立入栈路由：books_manage）。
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

    Scaffold(
        containerColor = colors.bgCanvas,
        topBar = {
            Surface(color = colors.bgSurface) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回", tint = colors.ink1)
                    }
                    Text(
                        text = "全部事件簿",
                        style = MaterialTheme.typography.headlineSmall,
                        color = colors.ink1,
                        modifier = Modifier.weight(1f),
                    )
                    Button(
                        onClick = {
                            editingBook = null
                            showFormSheet = true
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = colors.btnBg, contentColor = colors.btnInk),
                        shape = RoundedCornerShape(FlyTodoDimens.radiusMd),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text("新建", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        },
    ) { padding ->
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(books, key = { it.id }) { book ->
                val isSelected = activeProfile?.lastActiveBookId == book.id ||
                    (activeProfile?.lastActiveBookId == null && book.isDefault)
                BookCoverCard(
                    book = book,
                    isSelected = isSelected,
                    coverUrl = book.coverThumbUrl?.let { container.repository.resolveMediaUrl(it) },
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

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(onClick = onClick),
        shape = shape,
        color = colors.bgSurface,
        border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, if (isSelected) colors.accentBlue else colors.line),
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(84.dp)
                    .background(accent.copy(alpha = 0.16f)),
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
                            .height(6.dp)
                            .background(accent),
                    )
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
                    style = MaterialTheme.typography.titleMedium,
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
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    IconButton(onClick = onManageTags, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.Tag, contentDescription = "管理标签", tint = colors.ink2, modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onEdit, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.Edit, contentDescription = "编辑事件簿", tint = colors.ink2, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}
