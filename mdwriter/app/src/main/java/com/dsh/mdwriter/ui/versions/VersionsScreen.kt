package com.dsh.mdwriter.ui.versions

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dsh.mdwriter.data.VersionEntity
import com.dsh.mdwriter.ui.components.Fa
import com.dsh.mdwriter.ui.components.FaIcon
import com.dsh.mdwriter.ui.i18n.t
import com.dsh.mdwriter.ui.formatDateTime

@Composable
fun VersionsScreen(
    vm: VersionsViewModel,
    onBack: () -> Unit
) {
    val versions by vm.versions.collectAsState()
    var viewing by remember { mutableStateOf<VersionEntity?>(null) }
    var restoring by remember { mutableStateOf<VersionEntity?>(null) }
    var deleting by remember { mutableStateOf<VersionEntity?>(null) }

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
                t("历史版本", "History"),
                modifier = Modifier.weight(1f),
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.width(48.dp))
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        if (versions.isEmpty()) {
            Text(
                t("还没有历史版本。编辑过程中会按设置里的间隔自动保存版本。", "No versions yet. Versions are saved automatically at the interval set in Settings."),
                modifier = Modifier.padding(24.dp),
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 8.dp)
            ) {
                items(versions, key = { it.id }) { version ->
                    VersionRow(
                        version = version,
                        onView = { viewing = version },
                        onRestore = { restoring = version },
                        onDelete = { deleting = version }
                    )
                }
            }
        }
    }

    viewing?.let { version ->
        AlertDialog(
            onDismissRequest = { viewing = null },
            title = { Text(version.title.ifBlank { t("历史版本", "History") }) },
            text = {
                Column(
                    Modifier
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(version.content.ifBlank { t("（空）", "(empty)") }, fontSize = 12.sp)
                }
            },
            confirmButton = {
                TextButton(onClick = { viewing = null }) { Text("关闭") }
            }
        )
    }

    restoring?.let { version ->
        AlertDialog(
            onDismissRequest = { restoring = null },
            title = { Text(t("恢复这一版？", "Restore this version?")) },
            text = { Text("当前内容会先存成一个版本，然后覆盖为 ${formatDateTime(version.createdAt)} 的内容。") },
            confirmButton = {
                TextButton(onClick = {
                    vm.restore(version)
                    restoring = null
                    onBack()
                }) { Text(t("恢复", "Restore")) }
            },
            dismissButton = {
                TextButton(onClick = { restoring = null }) { Text(t("取消", "Cancel")) }
            }
        )
    }

    deleting?.let { version ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(t("删除版本", "Delete version")) },
            text = { Text(t("删除 ${formatDateTime(version.createdAt)} 这一版？不可恢复。", "Delete the version from ${formatDateTime(version.createdAt)}? This cannot be undone.")) },
            confirmButton = {
                TextButton(onClick = {
                    vm.delete(version)
                    deleting = null
                }) { Text(t("删除", "Delete")) }
            },
            dismissButton = {
                TextButton(onClick = { deleting = null }) { Text(t("取消", "Cancel")) }
            }
        )
    }
}

@Composable
private fun VersionRow(
    version: VersionEntity,
    onView: () -> Unit,
    onRestore: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clickable(onClick = onView)
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Text(
                version.title.ifBlank { t("未命名", "Untitled") },
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                formatDateTime(version.createdAt),
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    t("${version.content.length} 字", "${version.content.length} chars"),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = onRestore) {
                    FaIcon(Fa.RotateLeft, null, size = 12.dp, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(6.dp))
                    Text(t("恢复", "Restore"), fontSize = 12.sp)
                }
                TextButton(onClick = onDelete) {
                    FaIcon(Fa.TrashCan, null, size = 12.dp, tint = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.width(6.dp))
                    Text(t("删除", "Delete"), fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}
