package com.flytodo.android.feature.books

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.flytodo.android.AppContainer
import com.flytodo.android.core.designsystem.FlyTodoDimens
import com.flytodo.android.core.designsystem.FlyTodoTheme
import com.flytodo.android.core.designsystem.PresetColorPicker
import com.flytodo.android.core.designsystem.PresetPaletteColors
import com.flytodo.android.core.designsystem.TagChip
import com.flytodo.android.core.designsystem.flymby.MobileGlassButton
import com.flytodo.android.core.designsystem.flymby.MobileGlassButtonVariant
import com.flytodo.android.core.model.AttachmentType
import com.flytodo.android.core.model.EventBookItem
import com.flytodo.android.core.model.TagItem
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

/**
 * 新建 / 编辑事件簿 Bottom Sheet：
 * - 新建模式：支持预置初始标签列表（创建事件簿后批量调用 POST /books/{id}/tags 入库）+ 封面上传；
 * - 编辑模式：支持修改名称/简介/主题色、上传或移除封面、行内增删标签，以及非默认事件簿删除（move_to_default / cascade_delete）。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BookFormSheet(
    container: AppContainer,
    editingBook: EventBookItem?,
    onDismiss: () -> Unit,
    onSaved: (EventBookItem) -> Unit,
    onDeleted: () -> Unit,
) {
    val colors = FlyTodoTheme.colors
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var name by remember(editingBook?.id) { mutableStateOf(editingBook?.name.orEmpty()) }
    var description by remember(editingBook?.id) { mutableStateOf(editingBook?.description.orEmpty()) }
    var coverColor by remember(editingBook?.id) { mutableStateOf(editingBook?.coverColor ?: PresetPaletteColors.first()) }

    // 预置标签（新建模式）与实时标签（编辑模式）
    var presetTags by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var existingTags by remember(editingBook?.id) { mutableStateOf<List<TagItem>>(emptyList()) }
    var tagInput by remember { mutableStateOf("") }
    var tagColor by remember { mutableStateOf(PresetPaletteColors.first()) }

    var pendingCoverFile by remember { mutableStateOf<File?>(null) }
    var saving by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var showDeleteDialog by remember { mutableStateOf(false) }

    LaunchedEffect(editingBook?.id) {
        if (editingBook != null) {
            container.repository.listBookTags(editingBook.id).onSuccess { existingTags = it }
        }
    }

    val coverPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val tempId = "cover_${UUID.randomUUID().toString().take(8)}"
                container.sandboxFileManager.copyUriToDraftSandbox(
                    uri = uri,
                    draftId = tempId,
                    type = AttachmentType.IMAGE,
                    sortOrder = 0,
                    maxSizeMb = 10,
                ).onSuccess { att ->
                    val file = File(att.localPath)
                    if (editingBook != null) {
                        container.repository.uploadBookCover(editingBook.id, file)
                            .onSuccess { updated ->
                                pendingCoverFile = file
                                onSaved(updated)
                            }
                            .onFailure { errorMsg = it.message }
                    } else {
                        pendingCoverFile = file
                    }
                }.onFailure { errorMsg = it.message }
            }
        }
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
            Text(
                text = if (editingBook == null) "新建事件簿" else "编辑事件簿",
                style = MaterialTheme.typography.headlineSmall,
                color = colors.ink1,
            )

            OutlinedTextField(
                value = name,
                onValueChange = {
                    name = it
                    errorMsg = null
                },
                label = { Text("事件簿名称") },
                placeholder = { Text("例如：工作项目 / 家庭账单 / 读书笔记") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("简介（可选）") },
                maxLines = 3,
                modifier = Modifier.fillMaxWidth(),
            )

            Text("主题色", style = MaterialTheme.typography.labelMedium, color = colors.ink2)
            PresetColorPicker(selectedHex = coverColor, onSelect = { coverColor = it })

            // 封面图
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val previewModel: Any? = pendingCoverFile
                    ?: container.repository.resolveBookCoverUrl(editingBook).takeIf { it.isNotBlank() }
                if (previewModel != null) {
                    AsyncImage(
                        model = previewModel,
                        contentDescription = "封面预览",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(FlyTodoDimens.radiusMd))
                            .border(1.dp, colors.line, RoundedCornerShape(FlyTodoDimens.radiusMd)),
                    )
                }
                MobileGlassButton(
                    onClick = {
                        coverPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    variant = MobileGlassButtonVariant.Normal,
                ) {
                    Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (previewModel == null) "上传封面图" else "更换封面")
                }
                if (editingBook?.coverUrl != null) {
                    TextButton(
                        onClick = {
                            scope.launch {
                                container.repository.deleteBookCover(editingBook.id).onSuccess {
                                    pendingCoverFile = null
                                    onSaved(it)
                                }
                            }
                        },
                    ) {
                        Text("移除封面", color = colors.red)
                    }
                }
            }

            HorizontalDivider(thickness = 1.dp, color = colors.line)

            // 预置标签 / 行内标签管理
            Text(
                text = if (editingBook == null) "预置初始标签（AI 分析时优先复用）" else "事件簿标签",
                style = MaterialTheme.typography.labelMedium,
                color = colors.ink2,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = tagInput,
                    onValueChange = { tagInput = it },
                    placeholder = { Text("输入标签名") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                MobileGlassButton(
                    onClick = {
                        val cleaned = tagInput.trim()
                        if (cleaned.isEmpty()) return@MobileGlassButton
                        if (editingBook == null) {
                            if (presetTags.none { it.first.equals(cleaned, ignoreCase = true) }) {
                                presetTags = presetTags + (cleaned to tagColor)
                            }
                            tagInput = ""
                        } else {
                            scope.launch {
                                container.repository.createBookTag(editingBook.id, cleaned, tagColor)
                                    .onSuccess { created ->
                                        existingTags = existingTags + created
                                        tagInput = ""
                                    }
                                    .onFailure { errorMsg = it.message }
                            }
                        }
                    },
                    enabled = tagInput.isNotBlank(),
                    variant = MobileGlassButtonVariant.Primary,
                    minWidth = 46.dp,
                    minHeight = 44.dp,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                }
            }

            PresetColorPicker(selectedHex = tagColor, onSelect = { tagColor = it })

            if (editingBook == null && presetTags.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    presetTags.forEach { (tName, tColor) ->
                        TagChip(
                            name = tName,
                            colorHex = tColor,
                            onRemove = { presetTags = presetTags.filterNot { it.first == tName } },
                        )
                    }
                }
            } else if (editingBook != null && existingTags.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    existingTags.forEach { tag ->
                        TagChip(
                            name = tag.name,
                            colorHex = tag.color,
                            isAi = tag.isAiCreated,
                            count = tag.eventCount,
                            onRemove = {
                                scope.launch {
                                    container.repository.deleteBookTag(editingBook.id, tag.id)
                                        .onSuccess {
                                            existingTags = existingTags.filterNot { it.id == tag.id }
                                        }
                                        .onFailure { errorMsg = it.message }
                                }
                            },
                        )
                    }
                }
            }

            if (!errorMsg.isNullOrBlank()) {
                Text(errorMsg!!, style = MaterialTheme.typography.bodyMedium, color = colors.red)
            }

            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (editingBook != null && !editingBook.isDefault) {
                    MobileGlassButton(
                        onClick = { showDeleteDialog = true },
                        variant = MobileGlassButtonVariant.Danger,
                        modifier = Modifier.height(46.dp),
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("删除")
                    }
                }
                MobileGlassButton(
                    onClick = {
                        if (saving || name.isBlank()) return@MobileGlassButton
                        scope.launch {
                            saving = true
                            errorMsg = null
                            val res = if (editingBook == null) {
                                container.repository.createBookWithInitialTags(
                                    name = name,
                                    description = description,
                                    coverColor = coverColor,
                                    initialTags = presetTags,
                                    coverFile = pendingCoverFile,
                                )
                            } else {
                                container.repository.updateBook(
                                    bookId = editingBook.id,
                                    name = name,
                                    description = description,
                                    coverColor = coverColor,
                                )
                            }
                            saving = false
                            res.onSuccess { saved ->
                                onSaved(saved)
                                onDismiss()
                            }.onFailure { err ->
                                errorMsg = err.message ?: "保存失败"
                            }
                        }
                    },
                    enabled = !saving && name.isNotBlank(),
                    variant = MobileGlassButtonVariant.Primary,
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp),
                ) {
                    Text(if (saving) "保存中…" else "保存", fontWeight = FontWeight.SemiBold)
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    if (showDeleteDialog && editingBook != null) {
        var strategy by remember { mutableStateOf("move_to_default") }
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            containerColor = colors.bgSurface,
            title = { Text("删除事件簿「${editingBook.name}」", color = colors.ink1) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("请选择该事件簿内已有事件与待办的处理方式：", color = colors.ink2)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(FlyTodoDimens.radiusMd))
                            .background(colors.bgSubtle)
                            .clickable { strategy = "move_to_default" }
                            .padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = strategy == "move_to_default", onClick = { strategy = "move_to_default" })
                        Column {
                            Text("迁移至默认事件簿（推荐）", fontWeight = FontWeight.SemiBold, color = colors.ink1)
                            Text("安全保留全部事件、待办与标签", style = MaterialTheme.typography.labelMedium, color = colors.ink3)
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(FlyTodoDimens.radiusMd))
                            .background(colors.redSoft)
                            .clickable { strategy = "cascade_delete" }
                            .padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = strategy == "cascade_delete", onClick = { strategy = "cascade_delete" })
                        Column {
                            Text("彻底删除全部内容", fontWeight = FontWeight.SemiBold, color = colors.red)
                            Text("永久清除所有事件、待办、图片与音频，不可恢复", style = MaterialTheme.typography.labelMedium, color = colors.red)
                        }
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) { Text("取消", color = colors.ink2) }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        scope.launch {
                            container.repository.deleteBook(editingBook.id, strategy)
                                .onSuccess {
                                    showDeleteDialog = false
                                    onDeleted()
                                    onDismiss()
                                }
                                .onFailure { errorMsg = it.message }
                        }
                    },
                ) {
                    Text("确认删除", color = colors.red, fontWeight = FontWeight.SemiBold)
                }
            },
        )
    }
}
