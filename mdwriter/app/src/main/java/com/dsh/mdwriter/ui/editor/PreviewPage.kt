package com.dsh.mdwriter.ui.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dsh.mdwriter.ui.components.Fa
import com.dsh.mdwriter.ui.components.FaIcon
import com.dsh.mdwriter.ui.i18n.t
import com.dsh.mdwriter.ui.components.MarkdownBlocks
import com.dsh.mdwriter.ui.formatDate
import com.dsh.mdwriter.ui.formatTime

/**
 * 纯预览页：圆形返回 + 分享 + 更多，元信息一行，大标题 + 正文。
 */
@Composable
fun PreviewPage(
    title: String,
    content: String,
    createdAt: Long,
    groupName: String,
    onBack: () -> Unit,
    onShare: () -> Unit,
    onEdit: () -> Unit,
    onNew: () -> Unit,
    onOpen: () -> Unit,
    onVersions: () -> Unit,
    onSettings: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
    val body = content
    val chars = remember(body) { body.count { !it.isWhitespace() } }
    val lines = remember(body) { body.count { it == '\n' } + 1 }
    val metaTime = if (createdAt > 0L) "${formatDate(createdAt)} ${formatTime(createdAt)}" else ""

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CircleAction(Fa.ArrowLeft, t("返回", "Back"), onBack)
            Text(
                text = title.ifBlank { t("未命名文档", "Untitled note") },
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 10.dp),
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
            CircleAction(Fa.Share, t("分享", "Share"), onShare)
            Spacer(Modifier.width(10.dp))
            Box {
                CircleAction(Fa.Ellipsis, t("更多", "More")) { menuOpen = true }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text(t("编辑", "Edit")) },
                        onClick = { menuOpen = false; onEdit() }
                    )
                    DropdownMenuItem(
                        text = { Text(t("新建", "New")) },
                        onClick = { menuOpen = false; onNew() }
                    )
                    DropdownMenuItem(
                        text = { Text(t("打开", "Open")) },
                        onClick = { menuOpen = false; onOpen() }
                    )
                    DropdownMenuItem(
                        text = { Text(t("历史版本", "History")) },
                        onClick = { menuOpen = false; onVersions() }
                    )
                    DropdownMenuItem(
                        text = { Text(t("设置", "Settings")) },
                        onClick = { menuOpen = false; onSettings() }
                    )
                }
            }
        }

        Text(
            text = listOfNotNull(
                metaTime.ifBlank { null },
                t("$chars 字", "$chars chars"),
                t("$lines 行", "$lines lines"),
                groupName.ifBlank { null }
            ).joinToString("　｜　"),
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp),
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 6.dp)
        ) {
            if (body.isBlank()) {
                Text(
                    t("（空文档）", "(empty)"),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                MarkdownBlocks(body)
            }
            Spacer(Modifier.height(56.dp))
        }
    }
}

@Composable
private fun CircleAction(glyph: String, label: String, onClick: () -> Unit) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 2.dp,
        modifier = Modifier
            .size(44.dp)
            .clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            FaIcon(glyph, label, size = 16.dp, tint = MaterialTheme.colorScheme.onSurface)
        }
    }
}

