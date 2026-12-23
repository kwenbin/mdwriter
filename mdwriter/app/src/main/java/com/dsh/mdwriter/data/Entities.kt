package com.dsh.mdwriter.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/** 分组 */
@Entity(tableName = "groups")
data class GroupEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val isDefault: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    @ColumnInfo(defaultValue = "0") val color: Int = 0
)

/** 文档 */
@Entity(tableName = "documents")
data class DocumentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val content: String = "",
    val groupId: Long = 0L,
    val pinned: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

/** AI 对话消息 */
@Entity(tableName = "chat_messages")
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val documentId: Long,
    val role: String,          // user / assistant
    val content: String,
    val createdAt: Long = System.currentTimeMillis(),
    /** 用户消息附带的图片（内部存储路径） */
    val imagePath: String? = null,
    /** 给模型看的附件描述（不含 base64，前端不显示） */
    val attachmentInfo: String? = null,
    /** 本轮用量说明（上下文 tokens / 缓存命中） */
    val usageInfo: String? = null,
    /** 附件展示信息（图片/文件/PDF 的 JSON 数组） */
    val attachmentsJson: String? = null,
    /** 联网搜索结果（JSON） */
    val webJson: String? = null,
    /** 工具调用痕迹（JSON） */
    val toolEventsJson: String? = null
)

/** AI 思考内容（按消息持久化） */
@Entity(tableName = "message_reasoning")
data class ReasoningEntity(
    @PrimaryKey val messageId: Long,
    val reasoning: String,
    val seconds: Int
)

/** 文档历史版本 */
@Entity(tableName = "document_versions")
data class VersionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val documentId: Long,
    val title: String,
    val content: String,
    val createdAt: Long = System.currentTimeMillis()
)

/** 分组 + 文档数量 */
data class GroupWithCount(
    val id: Long,
    val name: String,
    val isDefault: Boolean,
    val count: Int,
    val color: Int = 0
)
