package com.kgyms.app.viewmodel.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kgyms.app.data.model.Complaint
import com.kgyms.app.data.model.ComplaintCategory
import com.kgyms.app.data.repository.ComplaintRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

enum class ComplaintNotice { Sent, Queued, Failed, Incomplete }

data class MemberComplaintUiState(
    val signedIn: Boolean = true,
    val isLoading: Boolean = true,
    val loadFailed: Boolean = false,
    val category: String = ComplaintCategory.SERVICE,
    val title: String = "",
    val description: String = "",
    val isSending: Boolean = false,
    val notice: ComplaintNotice? = null,
    val history: List<Complaint> = emptyList()
)

/** Hội viên gửi khiếu nại và theo dõi phản hồi. */
class MemberComplaintViewModel(
    private val repository: ComplaintRepository = ComplaintRepository()
) : ViewModel() {

    private val uid = repository.currentUid
    private val _state = MutableStateFlow(MemberComplaintUiState(signedIn = uid != null, isLoading = uid != null))
    val state: StateFlow<MemberComplaintUiState> = _state.asStateFlow()

    init {
        if (uid != null) viewModelScope.launch {
            repository.observeMine(uid)
                .catch { _state.update { it.copy(isLoading = false, loadFailed = true) } }
                .collect { list -> _state.update { it.copy(isLoading = false, loadFailed = false, history = list) } }
        }
    }

    fun onCategory(value: String) = _state.update { it.copy(category = value) }
    fun onTitle(value: String) = _state.update { it.copy(title = value.take(100), notice = null) }
    fun onDescription(value: String) = _state.update { it.copy(description = value.take(1000), notice = null) }

    fun send() {
        val current = _state.value
        val owner = uid ?: return
        if (current.isSending) return
        val title = current.title.trim()
        val description = current.description.trim()
        if (title.isEmpty() || description.isEmpty()) {
            _state.update { it.copy(notice = ComplaintNotice.Incomplete) }
            return
        }
        _state.update { it.copy(isSending = true, notice = null) }
        viewModelScope.launch {
            val result = runCatching {
                // Mất mạng thì Firebase giữ lệnh ghi và tự gửi sau, nên không chờ mãi.
                withTimeoutOrNull(10_000) { repository.send(owner, current.category, title, description) } != null
            }
            _state.update {
                val delivered = result.getOrNull()
                if (delivered == null) it.copy(isSending = false, notice = ComplaintNotice.Failed)
                else it.copy(
                    isSending = false,
                    title = "",
                    description = "",
                    notice = if (delivered) ComplaintNotice.Sent else ComplaintNotice.Queued
                )
            }
        }
    }
}
