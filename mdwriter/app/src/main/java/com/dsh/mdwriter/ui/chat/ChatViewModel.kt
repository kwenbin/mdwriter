package com.dsh.mdwriter.ui.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dsh.mdwriter.data.AiRepository
import com.dsh.mdwriter.data.ChatMessageEntity
import com.dsh.mdwriter.data.DocumentEntity
import com.dsh.mdwriter.data.DocumentRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ChatViewModel(
    private val repo: DocumentRepository,
    private val ai: AiRepository,
    private val docId: Long
) : ViewModel() {

    private val _input = MutableStateFlow("")
    val input: StateFlow<String> = _input.asStateFlow()

    private val _thinking = MutableStateFlow(false)
    val thinking: StateFlow<Boolean> = _thinking.asStateFlow()

    val messages: StateFlow<List<ChatMessageEntity>> = repo.observeMessages(docId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val document: StateFlow<DocumentEntity?> = repo.observeDocument(docId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun onInputChange(value: String) {
        _input.value = value
    }

    fun send() {
        val text = _input.value.trim()
        if (text.isEmpty() || _thinking.value) return
        _input.value = ""
        viewModelScope.launch {
            val history = messages.value
            repo.addMessage(docId, "user", text)
            _thinking.value = true
            val reply = runCatching {
                ai.plainReply(history, text)
            }.getOrElse { "AI 暂时不可用：${it.message}" }
            _thinking.value = false
            repo.addMessage(docId, "assistant", reply)
        }
    }

    fun clear() {
        viewModelScope.launch { repo.clearMessages(docId) }
    }
}
