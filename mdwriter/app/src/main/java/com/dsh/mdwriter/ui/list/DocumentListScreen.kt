package com.dsh.mdwriter.ui.list

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dsh.mdwriter.data.DocumentEntity
import com.dsh.mdwriter.data.GroupEntity
import com.dsh.mdwriter.ui.components.Fa
import com.dsh.mdwriter.ui.components.FaIcon
import com.dsh.mdwriter.ui.markdownSummary
import com.dsh.mdwriter.ui.i18n.LocalIsEnglish
import com.dsh.mdwriter.ui.i18n.t
import com.dsh.mdwriter.ui.relativeTime

@Composable
fun DocumentListScreen(
    vm: DocumentListViewModel,
    onOpenDocument: (Long) -> Unit,
    onOpenGroups: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val state by vm.uiState.collectAsState()

    var searching by remember { mutableStateOf(false) }
    val untitledText = t("未命名文档", "Untitled note")
    val importedText = t("导入的文档", "Imported note")
    var pinnedExpanded by remember { mutableStateOf(true) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var renameText by remember { mutableStateOf("") }
    var showMove by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }

    androidx.activity.compose.BackHandler(enabled = searching) {
        searching = false
        vm.setQuery("")
    }

    androidx.activity.compose.BackHandler(enabled = state.inSelectionMode) {
        vm.clearSelection()
    }

    val openFileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            vm.importLocal(uri, importedText) { id -> onOpenDocument(id) }
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            // ---------------- 顶部 ----------------
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 16.dp, top = 14.dp),
                verticalAlignment = Alignment.Top
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "Md助手",
                        fontSize = 28.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        t("${state.totalCount} 篇文档", "${state.totalCount} notes"),
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (state.inSelectionMode) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable { vm.selectAll() }
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Checkbox(checked = state.allSelected, onCheckedChange = null)
                        Text(
                            t("全选", "Select all"),
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                } else {
                    CircleButton(Fa.FolderOpen, t("打开本地文件", "Open file")) {
                        openFileLauncher.launch(arrayOf("text/*", "application/octet-stream"))
                    }
                    Spacer(Modifier.width(8.dp))
                    CircleButton(Fa.Search, t("搜索", "Search")) { searching = !searching }
                    Spacer(Modifier.width(8.dp))
                    CircleButton(Fa.Ellipsis, t("更多", "More")) { onOpenSettings() }
                }
            }

            if (searching) {
                Spacer(Modifier.height(12.dp))
                SearchField(
                    value = state.query,
                    onValueChange = vm::setQuery,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }

            Spacer(Modifier.height(14.dp))

            // ---------------- 分组标签 ----------------
            TabsRow(
                groups = state.allGroups,
                selectedGroupId = state.selectedGroupId,
                onOpenGroups = onOpenGroups,
                onSelect = { vm.selectGroup(it) }
            )

            // ---------------- 列表 ----------------
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                contentPadding = PaddingValues(top = 10.dp, bottom = 96.dp)
            ) {
                if (state.pinned.isNotEmpty()) {
                    item {
                        SectionHeader(
                            title = t("置顶", "Pinned"),
                            expandable = true,
                            expanded = pinnedExpanded,
                            onToggle = { pinnedExpanded = !pinnedExpanded }
                        )
                    }
                    if (pinnedExpanded) {
                        items(state.pinned, key = { "pin_${it.id}" }) { doc ->
                            DocumentCard(
                                doc = doc,
                                selectionMode = state.inSelectionMode,
                                selected = doc.id in state.selection,
                                onClick = {
                                    if (state.inSelectionMode) vm.toggleSelection(doc.id)
                                    else onOpenDocument(doc.id)
                                },
                                onLongClick = {
                                    if (!state.inSelectionMode) vm.startSelection(doc.id)
                                    else vm.toggleSelection(doc.id)
                                }
                            )
                            Spacer(Modifier.height(10.dp))
                        }
                    }
                }

                state.sections.forEach { section ->
                    item(key = "header_${section.group.id}") {
                        SectionHeader(
                            title = section.group.name,
                            dotColor = section.group.color
                        )
                    }
                    if (section.docs.isNotEmpty()) {
                        item(key = "card_${section.group.id}") {
                            GroupCard(
                                docs = section.docs,
                                selectionMode = state.inSelectionMode,
                                selection = state.selection,
                                onClick = { doc ->
                                    if (state.inSelectionMode) vm.toggleSelection(doc.id)
                                    else onOpenDocument(doc.id)
                                },
                                onLongClick = { doc ->
                                    if (!state.inSelectionMode) vm.startSelection(doc.id)
                                    else vm.toggleSelection(doc.id)
                                }
                            )
                            Spacer(Modifier.height(10.dp))
                        }
                    }
                }

                if (state.totalCount == 0) {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 90.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            FaIcon(
                                Fa.FileLines,
                                null,
                                size = 30.dp,
                                tint = MaterialTheme.colorScheme.outlineVariant
                            )
                            Spacer(Modifier.height(12.dp))
                            Text(
                                t("还没有文档，点右下角开始写", "No notes yet. Tap + to start."),
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else if (state.query.isNotBlank() && state.pinned.isEmpty() && state.sections.all { it.docs.isEmpty() }) {
                    item {
                        Text(
                            t("没有找到包含「${state.query}」的文档", "No notes match \"${state.query}\""),
                            modifier = Modifier.padding(top = 60.dp),
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // ---------------- 选择模式工具条 ----------------
        if (state.inSelectionMode) {
            SelectionBar(
                allPinned = state.allPinned,
                onMove = { showMove = true },
                onRename = {
                    renameText = vm.titleOfSelection()
                    showRenameDialog = true
                },
                onTogglePin = { vm.setPinnedForSelected(!state.allPinned) },
                onDelete = { showDelete = true },
                onCancel = { vm.clearSelection() },
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        } else {
            // ---------------- 新建 FAB ----------------
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
                shadowElevation = 8.dp,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 20.dp, bottom = 24.dp)
                    .size(58.dp)
                    .clickable { vm.createDocument(untitledText) { id -> onOpenDocument(id) } }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    FaIcon(
                        Fa.Plus,
                        "新建文件",
                        size = 22.dp,
                        tint = MaterialTheme.colorScheme.onPrimary
                    )
                }
            }
        }
    }

    if (showRenameDialog) {
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text(t("重命名", "Rename")) },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                    placeholder = { Text(t("文件名", "File name")) }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.renameSelected(renameText, untitledText)
                    showRenameDialog = false
                }) { Text(t("确定", "OK")) }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) { Text(t("取消", "Cancel")) }
            }
        )
    }

    if (showMove) {
        AlertDialog(
            onDismissRequest = { showMove = false },
            title = { Text(t("移动到分组", "Move to group")) },
            text = {
                Column {
                    state.allGroups.forEach { group ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    vm.moveSelected(group.id)
                                    showMove = false
                                }
                                .padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (group.color != 0) {
                                Box(
                                    Modifier
                                        .size(10.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(Color(group.color))
                                )
                                Spacer(Modifier.width(8.dp))
                            }
                            Text(group.name, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showMove = false }) { Text(t("取消", "Cancel")) }
            }
        )
    }

    if (showDelete) {
        AlertDialog(
            onDismissRequest = { showDelete = false },
            title = { Text(t("删除文件", "Delete note")) },
            text = { Text(t("选中的 ${state.selection.size} 个文件将被删除，无法恢复。", "${state.selection.size} selected notes will be deleted permanently.")) },
            confirmButton = {
                TextButton(onClick = {
                    vm.deleteSelected()
                    showDelete = false
                }) { Text(t("删除", "Delete")) }
            },
            dismissButton = {
                TextButton(onClick = { showDelete = false }) { Text(t("取消", "Cancel")) }
            }
        )
    }
}

// ---------------- 组件 ----------------

@Composable
private fun CircleButton(glyph: String, label: String, onClick: () -> Unit) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 1.dp,
        modifier = Modifier
            .size(40.dp)
            .clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            FaIcon(glyph, label, size = 15.dp, tint = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
private fun SearchField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val focusRequester = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FaIcon(
                Fa.Search,
                null,
                size = 13.dp,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.width(10.dp))
            Box(Modifier.weight(1f)) {
                if (value.isEmpty()) {
                    Text(
                        t("搜索标题或内容", "Search title or content"),
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = true,
                    textStyle = TextStyle(
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                )
            }
            if (value.isNotEmpty()) {
                FaIcon(
                    Fa.Xmark,
                    t("清空", "Clear"),
                    size = 12.dp,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable { onValueChange("") }
                )
            }
        }
    }
}

@Composable
private fun TabsRow(
    groups: List<GroupEntity>,
    selectedGroupId: Long?,
    onOpenGroups: () -> Unit,
    onSelect: (Long?) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .size(38.dp)
                .clickable(onClick = onOpenGroups)
        ) {
            Box(contentAlignment = Alignment.Center) {
                FaIcon(Fa.Bars, t("分组管理", "Groups"), size = 14.dp, tint = MaterialTheme.colorScheme.onSurface)
            }
        }

        GroupChip(
            text = t("全部", "All"),
            color = 0,
            selected = selectedGroupId == null,
            onClick = { onSelect(null) }
        )
        groups.forEach { group ->
            GroupChip(
                text = group.name,
                color = group.color,
                selected = selectedGroupId == group.id,
                onClick = { onSelect(group.id) }
            )
        }
    }
}

@Composable
private fun GroupChip(
    text: String,
    color: Int,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = CircleShape,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (selected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (color != 0) {
                Box(
                    Modifier
                        .size(10.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(Color(color))
                )
                Spacer(Modifier.width(7.dp))
            }
            Text(
                text = text,
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun SectionHeader(
    title: String,
    dotColor: Int = 0,
    expandable: Boolean = false,
    expanded: Boolean = true,
    onToggle: () -> Unit = {}
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (expandable) Modifier.clickable(onClick = onToggle) else Modifier)
            .padding(top = 12.dp, bottom = 10.dp, start = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (dotColor != 0) {
            Box(
                Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(Color(dotColor))
            )
            Spacer(Modifier.width(7.dp))
        }
        Text(
            title,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        if (expandable) {
            FaIcon(
                if (expanded) Fa.ChevronDown else Fa.ChevronRight,
                null,
                size = 12.dp,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DocumentCard(
    doc: DocumentEntity,
    selectionMode: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (selected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
        ),
        shadowElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        DocumentRowContent(doc, selectionMode, selected)
    }
}

@Composable
private fun GroupCard(
    docs: List<DocumentEntity>,
    selectionMode: Boolean,
    selection: Set<Long>,
    onClick: (DocumentEntity) -> Unit,
    onLongClick: (DocumentEntity) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        shadowElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            docs.forEachIndexed { index, doc ->
                if (index > 0) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                    )
                }
                DocumentRow(
                    doc = doc,
                    selectionMode = selectionMode,
                    selected = doc.id in selection,
                    onClick = { onClick(doc) },
                    onLongClick = { onLongClick(doc) }
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DocumentRow(
    doc: DocumentEntity,
    selectionMode: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    Box(
        Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        DocumentRowContent(doc, selectionMode, selected)
    }
}

@Composable
private fun DocumentRowContent(
    doc: DocumentEntity,
    selectionMode: Boolean,
    selected: Boolean
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = doc.title.ifBlank { t("未命名文档", "Untitled note") },
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = relativeTime(doc.updatedAt, LocalIsEnglish.current),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = markdownSummary(doc.content, 40).ifBlank { t("空白文档", "Empty note") },
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (selectionMode) {
            Spacer(Modifier.width(8.dp))
            Checkbox(checked = selected, onCheckedChange = null)
        }
    }
}

@Composable
private fun SelectionBar(
    allPinned: Boolean,
    onMove: () -> Unit,
    onRename: () -> Unit,
    onTogglePin: () -> Unit,
    onDelete: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 8.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextCompatCancel(onCancel)
            SelectionAction(Fa.FolderOpen, t("移动", "Move"), onMove)
            SelectionAction(Fa.PenToSquare, t("重命名", "Rename"), onRename)
            SelectionAction(
                if (allPinned) Fa.ArrowDown else Fa.ArrowUp,
                if (allPinned) t("取消置顶", "Unpin") else t("置顶", "Pin"),
                onTogglePin
            )
            SelectionAction(Fa.TrashCan, t("删除", "Delete"), onDelete, isDestructive = true)
        }
    }
}

@Composable
private fun TextCompatCancel(onCancel: () -> Unit) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .clickable(onClick = onCancel),
        contentAlignment = Alignment.Center
    ) {
        FaIcon(
            Fa.Xmark,
            "取消选择",
            size = 14.dp,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun RowScope.SelectionAction(
    glyph: String,
    label: String,
    onClick: () -> Unit,
    isDestructive: Boolean = false
) {
    val tint = if (isDestructive) MaterialTheme.colorScheme.error
    else MaterialTheme.colorScheme.onSurface
    Column(
        modifier = Modifier
            .weight(1f)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        FaIcon(glyph, label, size = 14.dp, tint = tint)
        Spacer(Modifier.height(3.dp))
        Text(label, fontSize = 10.sp, color = tint)
    }
}
