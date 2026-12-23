package com.dsh.mdwriter.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

/**
 * Repository：文档元数据（Room）+ Markdown 正文（内部存储文件）的统一入口。
 */
class DocumentRepository(
    private val db: AppDatabase,
    private val fileStore: FileStore
) {

    private val documentDao = db.documentDao()
    private val groupDao = db.groupDao()
    private val chatDao = db.chatDao()
    private val versionDao = db.versionDao()
    private val reasoningDao = db.reasoningDao()

    val documents: Flow<List<DocumentEntity>> = documentDao.observeAll()
    val groups: Flow<List<GroupEntity>> = groupDao.observeAll()

    val groupsWithCount: Flow<List<GroupWithCount>> =
        combine(groupDao.observeAll(), documentDao.observeAll()) { gs, docs ->
            gs.map { g ->
                GroupWithCount(
                    id = g.id,
                    name = g.name,
                    isDefault = g.isDefault,
                    count = docs.count { it.groupId == g.id },
                    color = g.color
                )
            }
        }

    fun observeDocument(id: Long): Flow<DocumentEntity?> = documentDao.observe(id)

    fun observeMessages(docId: Long): Flow<List<ChatMessageEntity>> = chatDao.observe(docId)

    fun observeVersions(docId: Long): Flow<List<VersionEntity>> = versionDao.observe(docId)

    fun observeReasoning(docId: Long): Flow<List<ReasoningEntity>> =
        reasoningDao.observeForDocument(docId)

    suspend fun saveReasoning(messageId: Long, reasoning: String, seconds: Int) {
        reasoningDao.insert(ReasoningEntity(messageId = messageId, reasoning = reasoning, seconds = seconds))
        reasoningDao.cleanupOrphans()
    }

    suspend fun getDocument(id: Long): DocumentEntity? = documentDao.get(id)

    suspend fun defaultGroup(): GroupEntity? = groupDao.defaultGroup()

    suspend fun allGroups(): List<GroupEntity> = groupDao.getAll()

    suspend fun createDocument(
        title: String,
        groupId: Long,
        content: String = ""
    ): Long {
        val now = System.currentTimeMillis()
        val doc = DocumentEntity(
            title = title.ifBlank { "未命名文档" },
            content = content,
            groupId = groupId,
            pinned = false,
            createdAt = now,
            updatedAt = now
        )
        val id = documentDao.insert(doc)
        fileStore.write(id, content)
        return id
    }

    suspend fun saveContent(id: Long, title: String, content: String) {
        val current = documentDao.get(id) ?: return
        // 没有实际改动就不刷新 updatedAt，列表里的时间才可信
        if (current.title == title && current.content == content) return
        val now = System.currentTimeMillis()
        if (current.title != title) documentDao.rename(id, title, now)
        if (current.content != content) documentDao.saveContent(id, content, now)
        fileStore.write(id, content)
    }

    /** 保存并留一个历史版本（编辑器定时/退出时调用），keep = 最多保留几个版本 */
    suspend fun saveWithVersion(id: Long, title: String, content: String, keep: Int = 5) {
        val last = versionDao.latest(id)
        // 内容没有变化就不重复存；比较对象是「上一个版本」，不是数据库当前内容
        if (last == null || last.content != content) {
            versionDao.insert(VersionEntity(documentId = id, title = title, content = content))
            versionDao.trim(id, keep.coerceAtLeast(1))
        }
        saveContent(id, title, content)
    }

    suspend fun deleteVersion(versionId: Long) = versionDao.deleteById(versionId)

    /** 把当前内容存成一个版本（AI 修改前留个回退点） */
    suspend fun snapshotVersion(id: Long, title: String, content: String, keep: Int = 5) {
        versionDao.insert(VersionEntity(documentId = id, title = title, content = content))
        versionDao.trim(id, keep.coerceAtLeast(1))
    }

    /** 把文档恢复到某个历史版本（当前内容先存成一个版本，避免丢失） */
    suspend fun restoreVersion(docId: Long, version: VersionEntity) {
        val current = documentDao.get(docId) ?: return
        versionDao.insert(
            VersionEntity(documentId = docId, title = current.title, content = current.content)
        )
        val now = System.currentTimeMillis()
        documentDao.rename(docId, version.title, now)
        documentDao.saveContent(docId, version.content, now)
        fileStore.write(docId, version.content)
    }

    suspend fun rename(id: Long, title: String) = documentDao.rename(id, title, System.currentTimeMillis())

    suspend fun setPinned(ids: List<Long>, pinned: Boolean) = documentDao.setPinned(ids, pinned)

    suspend fun moveToGroup(ids: List<Long>, groupId: Long) = documentDao.moveToGroup(ids, groupId)

    /** 删除文档：正文、历史版本、AI 会话、思考内容、聊天图片一起清掉 */
    suspend fun delete(ids: List<Long>) {
        ids.forEach { id ->
            reasoningDao.deleteForDocument(id)
            versionDao.deleteForDocument(id)
            chatDao.clear(id)
            fileStore.deleteChatImages(id)
            documentDao.deleteByIds(listOf(id))
            fileStore.delete(id)
        }
    }

    suspend fun saveChatImage(docId: Long, bytes: ByteArray): String? =
        fileStore.saveChatImage(docId, bytes)

    suspend fun createGroup(name: String): Long =
        groupDao.insert(GroupEntity(name = name.ifBlank { "新分组" }))

    suspend fun renameGroup(id: Long, name: String) = groupDao.rename(id, name)

    suspend fun updateGroup(id: Long, name: String, color: Int) = groupDao.update(id, name, color)

    suspend fun deleteGroup(id: Long) {
        val default = groupDao.defaultGroup() ?: return
        if (default.id == id) return
        groupDao.moveDocuments(id, default.id)
        groupDao.delete(id)
    }

    suspend fun addMessage(
        docId: Long,
        role: String,
        content: String,
        imagePath: String? = null,
        attachmentInfo: String? = null,
        usageInfo: String? = null,
        attachmentsJson: String? = null,
        webJson: String? = null,
        toolEventsJson: String? = null
    ): Long = chatDao.insert(
        ChatMessageEntity(
            documentId = docId,
            role = role,
            content = content,
            imagePath = imagePath,
            attachmentInfo = attachmentInfo,
            usageInfo = usageInfo,
            attachmentsJson = attachmentsJson,
            webJson = webJson,
            toolEventsJson = toolEventsJson
        )
    )

    suspend fun clearMessages(docId: Long) = chatDao.clear(docId)

    /**
     * 老版本把流式里的 JSON null 拼进了正文，这里把连续 8 个以上的 "null" 清掉。
     * 只处理明显是故障的连续片段，不动正常文字。
     */
    suspend fun cleanupNullArtifacts(): Int {
        val artifact = Regex("(null){8,}")
        var cleaned = 0
        chatDao.allMessages().forEach { message ->
            if (message.content.contains("nullnullnull")) {
                val fixed = message.content.replace(artifact, "").trim()
                if (fixed != message.content) {
                    chatDao.updateContent(message.id, fixed)
                    cleaned++
                }
            }
        }
        return cleaned
    }

    /** 首次启动：建默认分组 + 示例文档 */
    suspend fun ensureSeeded() {
        if (groupDao.getAll().isNotEmpty()) return
        val defaultId = groupDao.insert(
            GroupEntity(name = "默认分组", isDefault = true, color = 0xFF2196F3.toInt())
        )
        val g1 = groupDao.insert(GroupEntity(name = "分组1", color = 0xFF4CAF50.toInt()))
        val g2 = groupDao.insert(GroupEntity(name = "分组2", color = 0xFFFF9800.toInt()))

        val welcome = """# 开始写作吧！

## 这是一个编辑器

正文内容……

- 支持 Markdown 语法高亮渲染
- 支持行号编辑与语法工具栏
- 支持 AI 一起写作

> 选中文字后点工具栏按钮，可以直接给选中内容加语法。
"""
        val id1 = documentDao.insert(
            DocumentEntity(
                title = "开始写作吧！",
                content = welcome,
                groupId = defaultId,
                pinned = true
            )
        )
        fileStore.write(id1, welcome)

        val notes = """# 读书笔记

今天读到的三个有意思的观点：

1. 写作是把网状思考变成线性的过程
2. 好的标题是承诺，不是概括
3. 修改比初稿更重要
"""
        val id2 = documentDao.insert(DocumentEntity(title = "读书笔记", content = notes, groupId = defaultId))
        fileStore.write(id2, notes)

        val weekly = "# 周记\n\n这周开始用 Markdown 记录生活。\n"
        val id3 = documentDao.insert(DocumentEntity(title = "周记", content = weekly, groupId = g1))
        fileStore.write(id3, weekly)

        val idea = "# 灵感清单\n\n- [ ] 一个只写不发布的博客\n- [ ] 用 AI 帮我校对\n"
        val id4 = documentDao.insert(DocumentEntity(title = "灵感清单", content = idea, groupId = g2))
        fileStore.write(id4, idea)
    }
}
