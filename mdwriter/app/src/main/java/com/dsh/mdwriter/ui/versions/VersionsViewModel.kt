package com.dsh.mdwriter.ui.versions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dsh.mdwriter.data.DocumentRepository
import com.dsh.mdwriter.data.VersionEntity
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class VersionsViewModel(
    private val repo: DocumentRepository,
    private val docId: Long
) : ViewModel() {

    val versions: StateFlow<List<VersionEntity>> = repo.observeVersions(docId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun restore(version: VersionEntity) {
        viewModelScope.launch { repo.restoreVersion(docId, version) }
    }

    fun delete(version: VersionEntity) {
        viewModelScope.launch { repo.deleteVersion(version.id) }
    }
}
