package com.dsh.mdwriter.ui.list

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dsh.mdwriter.data.DocumentEntity
import com.dsh.mdwriter.data.DocumentRepository
import com.dsh.mdwriter.data.GroupEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class GroupSection(val group: GroupEntity, val docs: List<DocumentEntity>)

data class DocumentListUiState(
    val allGroups: List<GroupEntity> = emptyList(),
    val defaultGroupId: Long = 0L,
    val selectedGroupId: Long? = null,
    val pinned: List<DocumentEntity> = emptyList(),
    val sections: List<GroupSection> = emptyList(),
    val selection: Set<Long> = emptySet(),
    val totalCount: Int = 0,
    val query: String = ""
) {
    val inSelectionMode: Boolean get() = selection.isNotEmpty()

    val visibleIds: Set<Long>
        get() = (pinned + sections.flatMap { it.docs }).map { it.id }.toSet()

    val allSelected: Boolean
        get() = visibleIds.isNotEmpty() && selection.containsAll(visibleIds)
    val allPinned: Boolean
        get() = pinned.isNotEmpty() && pinned.all { it.id in selection }
}

class DocumentListViewModel(
    private val repo: DocumentRepository,
    private val appContext: Context
) : ViewModel() {

    private val selectedGroupId = MutableStateFlow<Long?>(null)
    private val selection = MutableStateFlow<Set<Long>>(emptySet())
    private val query = MutableStateFlow("")

    init {
        // 选中的分组被删除后自动回到「全部」，避免空白页
        viewModelScope.launch {
            repo.groups.collect { groups ->
                val current = selectedGroupId.value
                if (current != null && groups.none { it.id == current }) {
                    selectedGroupId.value = null
                }
            }
        }
    }

    val uiState: StateFlow<DocumentListUiState> = combine(
        repo.documents,
        repo.groups,
        selectedGroupId,
        selection,
        query
    ) { docs, groups, groupId, selected, keyword ->
        val filtered = if (keyword.isBlank()) {
            docs
        } else {
            docs.filter {
                it.title.contains(keyword, ignoreCase = true) ||
                    it.content.contains(keyword, ignoreCase = true)
            }
        }
        val visible = if (groupId == null) filtered else filtered.filter { it.groupId == groupId }
        val pinned = visible.filter { it.pinned }
        val sections = groups.mapNotNull { group ->
            if (groupId != null && group.id != groupId) return@mapNotNull null
            val list = visible.filter { it.groupId == group.id && !it.pinned }
            if (groupId == null && list.isEmpty()) null else GroupSection(group, list)
        }
        DocumentListUiState(
            allGroups = groups,
            defaultGroupId = groups.firstOrNull { it.isDefault }?.id ?: 0L,
            selectedGroupId = groupId,
            pinned = pinned,
            sections = sections,
            selection = selected,
            totalCount = docs.size,
            query = keyword
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        DocumentListUiState()
    )

    fun setQuery(text: String) {
        query.value = text
    }

    fun selectGroup(id: Long?) {
        selectedGroupId.value = id
        selection.value = emptySet()
    }

    fun toggleSelection(id: Long) {
        selection.update { if (id in it) it - id else it + id }
    }

    fun startSelection(id: Long) {
        selection.value = setOf(id)
    }

    fun clearSelection() {
        selection.value = emptySet()
    }

    fun selectAll() {
        val ids = uiState.value.visibleIds
        selection.value = if (ids.isNotEmpty() && selection.value.containsAll(ids)) emptySet() else ids
    }

    fun createDocument(defaultTitle: String = "未命名文档", onCreated: (Long) -> Unit) {
        viewModelScope.launch {
            val groupId = selectedGroupId.value
                ?: repo.defaultGroup()?.id
                ?: 0L
            val id = repo.createDocument(defaultTitle, groupId, "# $defaultTitle\n\n")
            onCreated(id)
        }
    }

    fun importLocal(uri: Uri, fallbackName: String = "导入的文档", onCreated: (Long) -> Unit) {
        viewModelScope.launch {
            runCatching {
                val text = appContext.contentResolver.openInputStream(uri)
                    ?.bufferedReader()
                    ?.use { it.readText() }
                    .orEmpty()
                val name = uri.lastPathSegment
                    ?.substringAfterLast('/')
                    ?.substringAfterLast(':')
                    ?.substringBeforeLast('.')
                    ?.ifBlank { null }
                    ?: fallbackName
                val groupId = selectedGroupId.value ?: repo.defaultGroup()?.id ?: 0L
                repo.createDocument(name, groupId, text)
            }.onSuccess { id -> onCreated(id) }
        }
    }

    fun renameSelected(title: String, defaultTitle: String = "未命名文档") {
        val id = selection.value.firstOrNull() ?: return
        viewModelScope.launch {
            repo.rename(id, title.ifBlank { defaultTitle })
            clearSelection()
        }
    }

    fun moveSelected(groupId: Long) {
        val ids = selection.value.toList()
        viewModelScope.launch {
            repo.moveToGroup(ids, groupId)
            clearSelection()
        }
    }

    fun setPinnedForSelected(pinned: Boolean) {
        val ids = selection.value.toList()
        viewModelScope.launch {
            repo.setPinned(ids, pinned)
            clearSelection()
        }
    }

    fun deleteSelected() {
        val ids = selection.value.toList()
        viewModelScope.launch {
            repo.delete(ids)
            clearSelection()
        }
    }

    fun titleOfSelection(): String {
        val id = selection.value.firstOrNull() ?: return ""
        return uiState.value.let { s ->
            (s.pinned + s.sections.flatMap { it.docs }).firstOrNull { it.id == id }?.title ?: ""
        }
    }
}
