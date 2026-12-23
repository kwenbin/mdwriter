package com.dsh.mdwriter.ui.groups

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dsh.mdwriter.data.DocumentRepository
import com.dsh.mdwriter.data.GroupWithCount
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class GroupUiState(
    val groups: List<GroupWithCount> = emptyList(),
    val total: Int = 0,
    val selection: Set<Long> = emptySet()
) {
    val inSelectionMode: Boolean get() = selection.isNotEmpty()

    val allSelected: Boolean
        get() = groups.isNotEmpty() && selection.containsAll(groups.map { it.id }.toSet())
}

class GroupViewModel(
    private val repo: DocumentRepository
) : ViewModel() {

    private val selection = MutableStateFlow<Set<Long>>(emptySet())

    val uiState: StateFlow<GroupUiState> = combine(
        repo.groupsWithCount,
        repo.documents,
        selection
    ) { groups, docs, selected ->
        GroupUiState(groups = groups, total = docs.size, selection = selected)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), GroupUiState())

    fun startSelection(id: Long) {
        selection.value = setOf(id)
    }

    fun toggleSelection(id: Long) {
        selection.updateSelection(id)
    }

    private fun MutableStateFlow<Set<Long>>.updateSelection(id: Long) {
        value = if (id in value) value - id else value + id
    }

    fun clearSelection() {
        selection.value = emptySet()
    }

    fun selectAll() {
        val ids = uiState.value.groups.map { it.id }.toSet()
        selection.value = if (ids.isNotEmpty() && selection.value.containsAll(ids)) emptySet() else ids
    }

    fun selectedColor(): Int {
        val id = selection.value.firstOrNull() ?: return 0
        return uiState.value.groups.firstOrNull { it.id == id }?.color ?: 0
    }

    fun updateSelected(name: String, color: Int, fallbackName: String = "新分组") {
        val id = selection.value.firstOrNull() ?: return
        viewModelScope.launch {
            repo.updateGroup(id, name.ifBlank { fallbackName }, color)
            clearSelection()
        }
    }

    fun selectedName(): String {
        val id = selection.value.firstOrNull() ?: return ""
        return uiState.value.groups.firstOrNull { it.id == id }?.name ?: ""
    }

    fun createGroup(name: String, fallbackName: String = "新分组") {
        viewModelScope.launch { repo.createGroup(name.ifBlank { fallbackName }) }
    }

    fun renameSelected(name: String, fallbackName: String = "新分组") {
        val id = selection.value.firstOrNull() ?: return
        viewModelScope.launch {
            repo.renameGroup(id, name.ifBlank { fallbackName })
            clearSelection()
        }
    }

    fun deleteSelected() {
        val id = selection.value.firstOrNull() ?: return
        viewModelScope.launch {
            repo.deleteGroup(id)
            clearSelection()
        }
    }
}
