package com.kgyms.app.viewmodel.admin

import kotlinx.coroutines.Dispatchers
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kgyms.app.data.model.Complaint
import com.kgyms.app.data.model.ComplaintCategory
import com.kgyms.app.data.model.ComplaintStatus
import com.kgyms.app.data.repository.ComplaintRepository
import com.kgyms.app.data.repository.ComplaintWithSender
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

data class ComplaintRowUi(
    val id: String,
    /** "#K3F9 • Máy chạy bộ kêu to" */
    val title: String,
    val subtitle: String,
    val statusLabel: String,
    val tone: AdminTone
)

data class ComplaintDetailUi(
    val id: String,
    val code: String,
    val title: String,
    val reporter: String,
    val categoryLabel: String,
    val status: String,
    val statusLabel: String,
    val tone: AdminTone,
    val description: String,
    val response: String
) {
    /** Đã giải quyết thì đóng, không gửi phản hồi nữa. */
    val canRespond: Boolean get() = status != ComplaintStatus.RESOLVED
}

data class ComplaintUiState(
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val newCount: String = "–",
    val inProgressCount: String = "–",
    val rows: List<ComplaintRowUi> = emptyList(),
    val details: Map<String, ComplaintDetailUi> = emptyMap(),
    /** Nội dung phản hồi và trạng thái đang chọn cho từng khiếu nại. */
    val drafts: Map<String, String> = emptyMap(),
    val chosenStatus: Map<String, String> = emptyMap(),
    val isSaving: Boolean = false,
    val message: String? = null
) {
    val statusOptions: List<OptionUi> = listOf(ComplaintStatus.IN_PROGRESS, ComplaintStatus.RESOLVED)
        .map { OptionUi(it, ComplaintStatus.label(it)) }
}

class ComplaintViewModel(
    private val repository: ComplaintRepository = ComplaintRepository()
) : ViewModel() {

    private val _state = MutableStateFlow(ComplaintUiState())
    val state: StateFlow<ComplaintUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch(Dispatchers.Default) { // tính toán ở luồng nền, không chặn giao diện
            repository.observeAll()
                .catch { _state.update { it.copy(isLoading = false, errorMessage = "Không tải được khiếu nại (cần tài khoản admin).") } }
                .collect { list -> show(list) }
        }
    }

    private fun show(list: List<ComplaintWithSender>) = _state.update { current ->
        current.copy(
            isLoading = false,
            errorMessage = null,
            newCount = list.count { it.complaint.status == ComplaintStatus.OPEN }.toString(),
            inProgressCount = list.count { it.complaint.status == ComplaintStatus.IN_PROGRESS }.toString(),
            rows = list.map { (c, sender) ->
                ComplaintRowUi(
                    id = c.id,
                    title = "${c.code} • ${c.title}",
                    subtitle = "$sender • ${ComplaintCategory.label(c.category)} • ${c.createdAt}",
                    statusLabel = ComplaintStatus.label(c.status),
                    tone = tone(c)
                )
            },
            details = list.associate { (c, sender) ->
                c.id to ComplaintDetailUi(
                    id = c.id,
                    code = c.code,
                    title = c.title,
                    reporter = "$sender • ${c.createdAt}",
                    categoryLabel = ComplaintCategory.label(c.category),
                    status = c.status,
                    statusLabel = ComplaintStatus.label(c.status),
                    tone = tone(c),
                    description = c.description,
                    response = c.response
                )
            }
        )
    }

    fun onDraftChange(id: String, text: String) = _state.update { it.copy(drafts = it.drafts + (id to text)) }

    fun onStatusSelected(id: String, status: String) = _state.update { it.copy(chosenStatus = it.chosenStatus + (id to status)) }

    fun onMessageShown() = _state.update { it.copy(message = null) }

    fun submitResponse(id: String) {
        val current = _state.value
        val detail = current.details[id] ?: return
        if (current.isSaving || !detail.canRespond) return
        val response = (current.drafts[id] ?: detail.response).trim()
        if (response.isEmpty()) {
            _state.update { it.copy(message = "Vui lòng nhập nội dung phản hồi.") }
            return
        }
        val status = current.chosenStatus[id]
            ?: detail.status.takeIf { it != ComplaintStatus.OPEN }
            ?: ComplaintStatus.IN_PROGRESS
        _state.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            val result = runCatching { withTimeoutOrNull(10_000) { repository.respond(id, response, status,
                "${detail.code} \"${detail.title}\" của ${detail.reporter.substringBefore(" • ")}") } != null }
            _state.update {
                it.copy(
                    isSaving = false,
                    message = when (result.getOrNull()) {
                        true -> "Đã gửi phản hồi cho hội viên."
                        false -> "Chưa có mạng, phản hồi sẽ tự gửi khi kết nối lại."
                        null -> "Không lưu được phản hồi. Vui lòng thử lại."
                    }
                )
            }
        }
    }

    private fun tone(c: Complaint) = when (c.status) {
        ComplaintStatus.RESOLVED -> AdminTone.Positive
        ComplaintStatus.IN_PROGRESS -> AdminTone.Warning
        else -> AdminTone.Critical
    }
}
