package com.kgyms.app.viewmodel.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kgyms.app.data.model.ChatMessage
import com.kgyms.app.data.model.Conversation
import com.kgyms.app.data.repository.ChatRepository
import java.io.InputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Danh sách cuộc trò chuyện của một người (cho nút "Nhắn PT" và chấm chưa đọc). */
class ChatInboxViewModel(uid: String, repository: ChatRepository = ChatRepository()) : ViewModel() {
    private val _state = MutableStateFlow<List<Conversation>>(emptyList())
    val state: StateFlow<List<Conversation>> = _state.asStateFlow()

    init {
        viewModelScope.launch { repository.observeInbox(uid).collect { _state.value = it } }
    }
}

data class ChatUiState(
    val messages: List<ChatMessage> = emptyList(),
    val draft: String = "",
    val isOpening: Boolean = true,
    val canSend: Boolean = false,
    val isSending: Boolean = false,
    /** 0..100 khi đang tải video lên, null nếu không. */
    val uploadPercent: Int? = null,
    val error: String? = null
)

class ChatViewModel(
    private val conversationId: String,
    private val repository: ChatRepository = ChatRepository()
) : ViewModel() {
    private val _state = MutableStateFlow(ChatUiState())
    val state: StateFlow<ChatUiState> = _state.asStateFlow()
    private var messagesJob: Job? = null

    /** Gọi mỗi lần mở màn: hỏi server còn gửi được không rồi mới nghe tin nhắn. */
    fun open() {
        _state.update { it.copy(isOpening = true, error = null) }
        viewModelScope.launch {
            guard {
                val canSend = repository.open(conversationId)
                _state.update { it.copy(canSend = canSend) }
                if (messagesJob?.isActive != true) messagesJob = viewModelScope.launch {
                    repository.observeMessages(conversationId)
                        .catch { _state.update { s -> s.copy(error = "Không đọc được tin nhắn.") } }
                        .collect { list -> _state.update { it.copy(messages = list) } }
                }
            }
            _state.update { it.copy(isOpening = false) }
        }
    }

    fun markRead() {
        viewModelScope.launch { runCatching { repository.markRead(conversationId) } }
    }

    fun onDraft(text: String) = _state.update { it.copy(draft = text.take(2000)) }

    fun onError(message: String?) = _state.update { it.copy(error = message) }

    fun sendText() {
        val text = _state.value.draft.trim()
        if (text.isEmpty()) return
        send {
            repository.sendText(conversationId, text)
            _state.update { it.copy(draft = "") }
        }
    }

    fun sendImage(load: suspend () -> ByteArray) = send { repository.sendImage(conversationId, load()) }

    fun sendVideo(length: Long, open: () -> InputStream) = send {
        _state.update { it.copy(uploadPercent = 0) }
        repository.sendVideo(conversationId, length, open) { percent -> _state.update { it.copy(uploadPercent = percent) } }
    }

    suspend fun download(url: String): ByteArray = repository.download(url)

    private fun send(action: suspend () -> Unit) {
        if (_state.value.isSending || !_state.value.canSend) return
        _state.update { it.copy(isSending = true, error = null) }
        viewModelScope.launch {
            guard { action() }
            _state.update { it.copy(isSending = false, uploadPercent = null) }
        }
    }

    private suspend fun guard(action: suspend () -> Unit) {
        try {
            action()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.update { it.copy(error = e.message ?: "Đã xảy ra lỗi, vui lòng thử lại.") }
        }
    }
}
