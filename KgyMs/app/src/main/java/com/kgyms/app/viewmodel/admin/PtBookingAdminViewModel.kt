package com.kgyms.app.viewmodel.admin

import kotlinx.coroutines.Dispatchers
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
    val canReject: Boolean,
    val canRecord: Boolean = false,
    val canRevert: Boolean = false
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

/** Admin theo dõi lịch PT; chỉ can thiệp khi PT không trả lời, ghi nhận thay hoặc sửa nhầm. */
class PtBookingAdminViewModel(
    private val repository: PtBookingRepository = PtBookingRepository()
) : ViewModel() {

    private val _state = MutableStateFlow(PtBookingAdminUiState())
    val state: StateFlow<PtBookingAdminUiState> = _state.asStateFlow()

    private var records: List<PtBookingRecord> = emptyList()

    init {
        viewModelScope.launch(Dispatchers.Default) { // tính toán ở luồng nền, không chặn giao diện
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

    /** [action]: confirm | reject | complete | absent | revert. */
    fun decide(row: PtBookingRowUi, action: String, reason: String = "") {
        if (_state.value.busyId.isNotBlank()) return
        _state.update { it.copy(busyId = row.id) }
        viewModelScope.launch {
            val message = try {
                repository.decide(row.uid, row.id, action, reason)
                when (action) {
                    "confirm" -> "Đã xác nhận lịch hẹn. Hội viên đã nhận thông báo."
                    "reject" -> "Đã từ chối lịch hẹn."
                    "complete" -> "Đã ghi hoàn thành và trừ 1 buổi."
                    "absent" -> "Đã ghi vắng và trừ 1 buổi."
                    else -> "Đã trả lại 1 buổi cho hội viên."
                }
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
        val toRecord = records.filter { it.booking.awaitsRecord(now) }
        val visible = when (filter) {
            FILTER_RECORD -> toRecord.sortedBy { it.booking.scheduledAt }
            FILTER_PENDING -> pending.sortedBy { it.booking.scheduledAt }
            FILTER_CONFIRMED -> confirmed.sortedBy { it.booking.scheduledAt }
            else -> records.sortedByDescending { it.booking.scheduledAt }
        }
        return copy(
            filters = listOf(
                OptionUi(FILTER_PENDING, "Chờ PT (${pending.size})"),
                OptionUi(FILTER_RECORD, "Chờ ghi nhận (${toRecord.size})"),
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
            PtBookingStatus.PROPOSED -> "Chờ hội viên" to AdminTone.Warning
            PtBookingStatus.COMPLETED -> "Hoàn thành" to AdminTone.Positive
            PtBookingStatus.ABSENT -> "Vắng" to AdminTone.Neutral
            PtBookingStatus.EXPIRED -> "Hết hạn" to AdminTone.Neutral
            else -> when {
                !future -> "Quá giờ" to AdminTone.Neutral
                booking.adminCanDecide(now) -> "Cần admin" to AdminTone.Critical
                else -> "Chờ PT" to AdminTone.Warning
            }
        }
        return PtBookingRowUi(
            id = booking.id,
            uid = booking.uid,
            title = "${BookingSlots.label(booking.scheduledAt)} • $memberName",
            detail = "PT: $trainerName",
            note = listOf(booking.note, booking.reason).filter { it.isNotBlank() }.joinToString(" • "),
            statusLabel = label,
            tone = tone,
            canConfirm = booking.adminCanDecide(now),
            canReject = booking.adminCanDecide(now),
            canRecord = booking.awaitsRecord(now),
            canRevert = booking.charged
        )
    }

    companion object {
        const val FILTER_PENDING = "pending"
        const val FILTER_CONFIRMED = "confirmed"
        const val FILTER_RECORD = "record"
        const val FILTER_ALL = "all"
    }
}
