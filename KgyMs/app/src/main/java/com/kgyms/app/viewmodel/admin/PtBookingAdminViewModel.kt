package com.kgyms.app.viewmodel.admin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kgyms.app.data.model.PtBookingStatus
import com.kgyms.app.data.repository.PtBookingRecord
import com.kgyms.app.data.repository.PtBookingRepository
import com.kgyms.app.data.util.BookingSlots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PtBookingRowUi(
    val id: String,
    val uid: String,
    val title: String,
    val detail: String,
    val note: String,
    val statusLabel: String,
    val tone: AdminTone,
    val canConfirm: Boolean,
    val canReject: Boolean
)

data class PtBookingAdminUiState(
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val filter: String = PtBookingAdminViewModel.FILTER_PENDING,
    val filters: List<OptionUi> = emptyList(),
    val rows: List<PtBookingRowUi> = emptyList(),
    val busyId: String = "",
    val message: String? = null
)

/** Admin duyệt lịch hẹn PT. */
class PtBookingAdminViewModel(
    private val repository: PtBookingRepository = PtBookingRepository()
) : ViewModel() {

    private val _state = MutableStateFlow(PtBookingAdminUiState())
    val state: StateFlow<PtBookingAdminUiState> = _state.asStateFlow()

    private var records: List<PtBookingRecord> = emptyList()

    init {
        viewModelScope.launch {
            repository.observeRecords()
                .catch { e -> _state.update { it.copy(isLoading = false, errorMessage = e.message ?: "Không đọc được lịch hẹn.") } }
                .collect { list ->
                    records = list
                    _state.update { it.copy(isLoading = false, errorMessage = null).recompute() }
                }
        }
    }

    fun onFilterSelected(filter: String) = _state.update { it.copy(filter = filter).recompute() }

    fun onMessageShown() = _state.update { it.copy(message = null) }

    fun decide(row: PtBookingRowUi, confirm: Boolean, reason: String = "") {
        if (_state.value.busyId.isNotBlank()) return
        _state.update { it.copy(busyId = row.id) }
        viewModelScope.launch {
            val message = try {
                repository.decide(row.uid, row.id, confirm, reason)
                if (confirm) "Đã xác nhận lịch hẹn. Hội viên đã nhận thông báo." else "Đã từ chối lịch hẹn."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                e.message ?: "Đã xảy ra lỗi, vui lòng thử lại."
            }
            _state.update { it.copy(busyId = "", message = message) }
        }
    }

    private fun PtBookingAdminUiState.recompute(): PtBookingAdminUiState {
        val now = System.currentTimeMillis()
        val pending = records.filter { it.booking.status == PtBookingStatus.PENDING && it.booking.scheduledAt > now }
        val confirmed = records.filter { it.booking.status == PtBookingStatus.CONFIRMED && it.booking.scheduledAt > now }
        val visible = when (filter) {
            FILTER_PENDING -> pending.sortedBy { it.booking.scheduledAt }
            FILTER_CONFIRMED -> confirmed.sortedBy { it.booking.scheduledAt }
            else -> records.sortedByDescending { it.booking.scheduledAt }
        }
        return copy(
            filters = listOf(
                OptionUi(FILTER_PENDING, "Chờ duyệt (${pending.size})"),
                OptionUi(FILTER_CONFIRMED, "Sắp tới (${confirmed.size})"),
                OptionUi(FILTER_ALL, "Tất cả (${records.size})")
            ),
            rows = visible.map { it.toRow(now) }
        )
    }

    private fun PtBookingRecord.toRow(now: Long): PtBookingRowUi {
        val future = booking.scheduledAt > now
        val (label, tone) = when (booking.status) {
            PtBookingStatus.CONFIRMED -> "Đã xác nhận" to AdminTone.Positive
            PtBookingStatus.REJECTED -> "Đã từ chối" to AdminTone.Neutral
            PtBookingStatus.CANCELLED -> "Đã huỷ" to AdminTone.Neutral
            else -> if (future) "Chờ duyệt" to AdminTone.Warning else "Quá giờ" to AdminTone.Neutral
        }
        return PtBookingRowUi(
            id = booking.id,
            uid = booking.uid,
            title = "${BookingSlots.label(booking.scheduledAt)} • $memberName",
            detail = "PT: $trainerName",
            note = listOf(booking.note, booking.reason).filter { it.isNotBlank() }.joinToString(" • "),
            statusLabel = label,
            tone = tone,
            canConfirm = future && booking.status == PtBookingStatus.PENDING,
            canReject = future && (booking.status == PtBookingStatus.PENDING || booking.status == PtBookingStatus.CONFIRMED)
        )
    }

    companion object {
        const val FILTER_PENDING = "pending"
        const val FILTER_CONFIRMED = "confirmed"
        const val FILTER_ALL = "all"
    }
}
