package com.dsh.mdwriter.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface DocumentDao {

    @Query("SELECT * FROM documents ORDER BY pinned DESC, updatedAt DESC")
    fun observeAll(): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM documents WHERE groupId = :groupId ORDER BY pinned DESC, updatedAt DESC")
    fun observeByGroup(groupId: Long): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM documents WHERE id = :id")
    fun observe(id: Long): Flow<DocumentEntity?>

    @Query("SELECT * FROM documents WHERE id = :id")
    suspend fun get(id: Long): DocumentEntity?

    @Query("SELECT COUNT(*) FROM documents")
    fun observeTotal(): Flow<Int>

    @Query("SELECT COUNT(*) FROM documents WHERE groupId = :groupId")
    fun observeCount(groupId: Long): Flow<Int>

    @Insert
    suspend fun insert(doc: DocumentEntity): Long

    @Update
    suspend fun update(doc: DocumentEntity)

    @Delete
    suspend fun delete(doc: DocumentEntity)

    @Query("DELETE FROM documents WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    @Query("UPDATE documents SET groupId = :groupId WHERE id IN (:ids)")
    suspend fun moveToGroup(ids: List<Long>, groupId: Long)

    @Query("UPDATE documents SET pinned = :pinned WHERE id IN (:ids)")
    suspend fun setPinned(ids: List<Long>, pinned: Boolean)

    @Query("UPDATE documents SET title = :title, updatedAt = :now WHERE id = :id")
    suspend fun rename(id: Long, title: String, now: Long)

    @Query("UPDATE documents SET content = :content, updatedAt = :now WHERE id = :id")
    suspend fun saveContent(id: Long, content: String, now: Long)
}

@Dao
interface GroupDao {

    @Query("SELECT * FROM groups ORDER BY isDefault DESC, createdAt ASC")
    fun observeAll(): Flow<List<GroupEntity>>

    @Query("SELECT * FROM groups ORDER BY isDefault DESC, createdAt ASC")
    suspend fun getAll(): List<GroupEntity>

    @Query("SELECT * FROM groups WHERE id = :id")
    suspend fun get(id: Long): GroupEntity?

    @Query("SELECT * FROM groups WHERE isDefault = 1 LIMIT 1")
    suspend fun defaultGroup(): GroupEntity?

    @Insert
    suspend fun insert(group: GroupEntity): Long

    @Query("UPDATE groups SET name = :name WHERE id = :id")
    suspend fun rename(id: Long, name: String)

    @Query("UPDATE groups SET name = :name, color = :color WHERE id = :id")
    suspend fun update(id: Long, name: String, color: Int)

    @Query("DELETE FROM groups WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("UPDATE documents SET groupId = :target WHERE groupId = :from")
    suspend fun moveDocuments(from: Long, target: Long)
}

@Dao
interface ChatDao {

    @Query("SELECT * FROM chat_messages WHERE documentId = :docId ORDER BY createdAt ASC, id ASC")
    fun observe(docId: Long): Flow<List<ChatMessageEntity>>

    @Insert
    suspend fun insert(message: ChatMessageEntity): Long

    @Query("DELETE FROM chat_messages WHERE documentId = :docId")
    suspend fun clear(docId: Long)

    @Query("SELECT * FROM chat_messages")
    suspend fun allMessages(): List<ChatMessageEntity>

    @Query("UPDATE chat_messages SET content = :content WHERE id = :id")
    suspend fun updateContent(id: Long, content: String)
}

@Dao
interface ReasoningDao {

    @Query("SELECT * FROM message_reasoning WHERE messageId IN (SELECT id FROM chat_messages WHERE documentId = :docId)")
    fun observeForDocument(docId: Long): Flow<List<ReasoningEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: ReasoningEntity)

    @Query("DELETE FROM message_reasoning WHERE messageId NOT IN (SELECT id FROM chat_messages)")
    suspend fun cleanupOrphans()

    @Query("DELETE FROM message_reasoning WHERE messageId IN (SELECT id FROM chat_messages WHERE documentId = :docId)")
    suspend fun deleteForDocument(docId: Long)
}

@Dao
interface VersionDao {

    @Query("SELECT * FROM document_versions WHERE documentId = :docId ORDER BY createdAt DESC LIMIT 30")
    fun observe(docId: Long): Flow<List<VersionEntity>>

    @Insert
    suspend fun insert(version: VersionEntity): Long

    @Query("DELETE FROM document_versions WHERE documentId = :docId")
    suspend fun deleteForDocument(docId: Long)

    @Query("DELETE FROM document_versions WHERE documentId = :docId AND id NOT IN (SELECT id FROM document_versions WHERE documentId = :docId ORDER BY createdAt DESC LIMIT :keep)")
    suspend fun trim(docId: Long, keep: Int)

    @Query("DELETE FROM document_versions WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT * FROM document_versions WHERE documentId = :docId ORDER BY createdAt DESC, id DESC LIMIT 1")
    suspend fun latest(docId: Long): VersionEntity?
}
