package com.dsh.mdwriter.ui.groups

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dsh.mdwriter.ui.components.Fa
import com.dsh.mdwriter.ui.components.FaIcon
import com.dsh.mdwriter.ui.i18n.t
import com.dsh.mdwriter.ui.components.GroupPalette
import com.dsh.mdwriter.ui.components.groupColor

@Composable
fun GroupScreen(
    vm: GroupViewModel,
    onBack: () -> Unit,
    onOpenGroup: (Long?) -> Unit
) {
    val state by vm.uiState.collectAsState()

    var showCreate by remember { mutableStateOf(false) }
    var showEdit by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }
    var inputText by remember { mutableStateOf("") }
    val defaultGroupName = t("新分组", "New group")
    var editColor by remember { mutableStateOf(0) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                FaIcon(Fa.ArrowLeft, t("返回", "Back"), size = 18.dp)
            }
            Text(
                t("分组", "Groups"),
                modifier = Modifier.weight(1f),
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )
            if (state.inSelectionMode) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clickable { vm.selectAll() }
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Checkbox(checked = state.allSelected, onCheckedChange = null)
                    Text(t("全选", "Select all"), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface)
                }
            } else {
                TextButton(onClick = {
                    inputText = ""
                    showCreate = true
                }) { Text(t("新建", "New")) }
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
        ) {
            item {
                GroupRow(
                    name = t("全部", "All"),
                    count = state.total,
                    color = 0,
                    selectionMode = false,
                    selected = false,
                    onClick = { onOpenGroup(null) },
                    onLongClick = {}
                )
            }
            items(state.groups, key = { it.id }) { group ->
                GroupRow(
                    name = group.name,
                    count = group.count,
                    color = group.color,
                    selectionMode = state.inSelectionMode,
                    selected = group.id in state.selection,
                    onClick = {
                        if (state.inSelectionMode) vm.toggleSelection(group.id)
                        else onOpenGroup(group.id)
                    },
                    onLongClick = {
                        if (!state.inSelectionMode) vm.startSelection(group.id)
                        else vm.toggleSelection(group.id)
                    }
                )
            }
        }

        Spacer(Modifier.weight(1f))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        if (state.inSelectionMode) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { vm.clearSelection() }) {
                    FaIcon(
                        Fa.Xmark,
                        t("取消选择", "Cancel selection"),
                        size = 14.dp,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                GroupAction(
                    glyph = Fa.PenToSquare,
                    label = t("编辑", "Edit"),
                    enabled = state.selection.size == 1
                ) {
                    inputText = vm.selectedName()
                    editColor = vm.selectedColor()
                    showEdit = true
                }
                GroupAction(Fa.TrashCan, t("删除", "Delete"), destructive = true) { showDelete = true }
                Spacer(Modifier.weight(1f))
            }
        }
    }

    if (showCreate) {
        AlertDialog(
            onDismissRequest = { showCreate = false },
            title = { Text(t("新建分组", "New group")) },
            text = {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    singleLine = true,
                    placeholder = { Text(t("分组名称", "Group name")) }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.createGroup(inputText, defaultGroupName)
                    showCreate = false
                }) { Text(t("创建", "Create")) }
            },
            dismissButton = {
                TextButton(onClick = { showCreate = false }) { Text(t("取消", "Cancel")) }
            }
        )
    }

    if (showEdit) {
        AlertDialog(
            onDismissRequest = { showEdit = false },
            title = { Text(t("编辑分组", "Edit group")) },
            text = {
                Column {
                    OutlinedTextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        singleLine = true,
                        label = { Text(t("分组名称", "Group name")) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(14.dp))
                    Text(
                        t("颜色", "Color"),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    for (row in 0 until 4) {
                        Row(
                            modifier = Modifier.padding(vertical = 3.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            for (col in 0 until 5) {
                                val argb = GroupPalette[row * 5 + col]
                                ColorSwatch(
                                    color = groupColor(argb),
                                    selected = argb == editColor
                                ) { editColor = argb }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.updateSelected(inputText, editColor, defaultGroupName)
                    showEdit = false
                }) { Text(t("保存", "Save")) }
            },
            dismissButton = {
                TextButton(onClick = { showEdit = false }) { Text(t("取消", "Cancel")) }
            }
        )
    }

    if (showDelete) {
        AlertDialog(
            onDismissRequest = { showDelete = false },
            title = { Text(t("删除分组", "Delete group")) },
            text = { Text(t("分组内的文件会移动到默认分组。", "Notes inside will move to the default group.")) },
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GroupRow(
    name: String,
    count: Int,
    color: Int,
    selectionMode: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp)
    ) {
        Row(
            modifier = Modifier
                .combinedClickable(onClick = onClick, onLongClick = onLongClick)
                .padding(horizontal = 14.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (color != 0) {
                Box(
                    Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(Color(color))
                )
                Spacer(Modifier.width(8.dp))
            }
            Text(name, fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.weight(1f))
            Text(
                "$count",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (selectionMode) {
                Spacer(Modifier.width(8.dp))
                Checkbox(checked = selected, onCheckedChange = null)
            } else {
                Spacer(Modifier.width(6.dp))
                FaIcon(
                    Fa.ChevronRight,
                    null,
                    size = 11.dp,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun RowScope.GroupAction(
    glyph: String,
    label: String,
    destructive: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val tint = when {
        !enabled -> MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
        destructive -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurface
    }
    Column(
        modifier = Modifier
            .weight(1f)
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        FaIcon(glyph, label, size = 14.dp, tint = tint)
        Spacer(Modifier.height(3.dp))
        Text(label, fontSize = 10.sp, color = tint)
    }
}

@Composable
private fun ColorSwatch(color: Color, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(30.dp)
            .clip(CircleShape)
            .background(color)
            .then(
                if (selected) {
                    Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                } else {
                    Modifier
                }
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (selected) {
            FaIcon(Fa.Check, t("已选", "Selected"), size = 11.dp, tint = Color.White)
        }
    }
}
