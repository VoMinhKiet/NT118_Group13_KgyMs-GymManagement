package com.kgyms.app.viewmodel.booking

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kgyms.app.data.model.PtBooking
import com.kgyms.app.data.model.PtBookingStatus
import com.kgyms.app.data.repository.PtBookingRepository
import com.kgyms.app.data.util.BookingSlots
import com.kgyms.app.viewmodel.membership.MembershipUiState
import com.kgyms.app.viewmodel.membership.MembershipValidity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Một gói PT đang chạy có thể đặt lịch. */
data class PtOption(
    val membershipId: String,
    val packageName: String,
    val trainerUid: String,
    val trainerName: String,
    /** null = gói không giới hạn buổi hoặc không rõ số buổi đã tập. */
    val remaining: Int?,
    val totalSessions: Int?,
    /** 00:00 ngày cuối gói (millis). */
    val endDay: Long
)

fun MembershipUiState.ptOptions(parseDay: (String) -> Long?): List<PtOption> = owned
    .filter { it.validity == MembershipValidity.Active && it.pkg?.includesPt == true && it.membership.trainerUid.isNotBlank() }
    .map {
        PtOption(
            membershipId = it.membership.id,
            packageName = it.pkg?.name.orEmpty(),
            trainerUid = it.membership.trainerUid,
            trainerName = it.trainerName.orEmpty(),
            remaining = it.remainingSessions,
            totalSessions = it.totalSessions,
            endDay = parseDay(it.membership.endDate) ?: Long.MAX_VALUE
        )
    }

/** Tên các gói PT đã mua, còn hạn nhưng phòng tập chưa phân công huấn luyện viên. */
fun MembershipUiState.ptAwaitingTrainer(): List<String> = owned
    .filter { it.validity == MembershipValidity.Active && it.pkg?.includesPt == true && it.membership.trainerUid.isBlank() }
    .map { it.pkg?.name.orEmpty() }

/** Thông báo một lần; màn hình tự dịch. */
enum class PtBookingMessage { Sent, Cancelled, Accepted }

data class PtBookingUiState(
    val bookings: List<PtBooking> = emptyList(),
    val busySlots: Set<Long> = emptySet(),
    val selectedDay: Long = 0,
    val selectedSlot: Long = 0,
    val note: String = "",
    val isSubmitting: Boolean = false,
    val error: String? = null,
    val message: PtBookingMessage? = null,
    val now: Long = System.currentTimeMillis()
) {
    val upcoming: List<PtBooking> get() = bookings.filter { it.isUpcoming(now) }.sortedBy { it.scheduledAt }
    val history: List<PtBooking> get() = bookings.filter { !it.isUpcoming(now) }.sortedByDescending { it.scheduledAt }.take(5)

    /**
     * Số buổi đang bị giữ chỗ của gói, khớp với server: yêu cầu còn chờ/đề xuất chưa tới giờ,
     * và lịch đã xác nhận nhưng PT chưa ghi nhận hoàn thành/vắng.
     */
    fun reservedFor(membershipId: String): Int = bookings.count {
        it.membershipId == membershipId && (it.status == PtBookingStatus.CONFIRMED || it.isUpcoming(now))
    }

    /** Số buổi còn đặt thêm được; null = gói không giới hạn buổi. */
    fun bookableFor(option: PtOption): Int? = option.remaining?.let { (it - reservedFor(option.membershipId)).coerceAtLeast(0) }
}

class PtBookingViewModel(
    private val uid: String,
    private val repository: PtBookingRepository = PtBookingRepository(),
    private val clock: () -> Long = System::currentTimeMillis
) : ViewModel() {

    private val _state = MutableStateFlow(PtBookingUiState(selectedDay = BookingSlots.days(clock()).first(), now = clock()))
    val state: StateFlow<PtBookingUiState> = _state.asStateFlow()

    private var trainerUid = ""
    private var slotsJob: Job? = null

    init {
        viewModelScope.launch {
            repository.observeMine(uid)
                .catch { e -> _state.update { it.copy(error = e.toUserMessage()) } }
                .collect { list -> _state.update { it.copy(bookings = list, now = clock()) } }
        }
    }

    /** Theo dõi khung giờ đã kín của PT đang chọn. */
    fun onTrainer(id: String) {
        if (id == trainerUid) return
        trainerUid = id
        slotsJob?.cancel()
        _state.update { it.copy(busySlots = emptySet(), selectedSlot = 0) }
        slotsJob = viewModelScope.launch {
            repository.observeBusySlots(id)
                .catch { /* không đọc được thì server vẫn chặn trùng giờ */ }
                .collect { busy -> _state.update { it.copy(busySlots = busy) } }
        }
    }

    fun refreshClock() = _state.update { it.copy(now = clock()) }

    fun selectDay(day: Long) = _state.update { it.copy(selectedDay = day, selectedSlot = 0) }

    fun selectSlot(slot: Long) = _state.update { it.copy(selectedSlot = slot) }

    fun onNote(text: String) = _state.update { it.copy(note = text.take(300)) }

    fun onMessageShown() = _state.update { it.copy(message = null) }

    fun onErrorShown() = _state.update { it.copy(error = null) }

    fun submit(membershipId: String) {
        val current = _state.value
        if (current.isSubmitting || current.selectedSlot == 0L) return
        run(PtBookingMessage.Sent) { repository.create(membershipId, current.selectedSlot, current.note) }
    }

    fun cancel(bookingId: String) {
        if (!_state.value.isSubmitting) run(PtBookingMessage.Cancelled) { repository.cancel(bookingId) }
    }

    /** Trả lời giờ PT đề xuất. */
    fun respond(bookingId: String, accept: Boolean) {
        if (!_state.value.isSubmitting) {
            run(if (accept) PtBookingMessage.Accepted else PtBookingMessage.Cancelled) { repository.respond(bookingId, accept) }
        }
    }

    private fun run(success: PtBookingMessage, action: suspend () -> Unit) {
        _state.update { it.copy(isSubmitting = true) }
        viewModelScope.launch {
            try {
                action()
                _state.update {
                    val sent = success == PtBookingMessage.Sent
                    it.copy(isSubmitting = false, message = success, now = clock(),
                        selectedSlot = if (sent) 0 else it.selectedSlot, note = if (sent) "" else it.note)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(isSubmitting = false, error = e.toUserMessage()) }
            }
        }
    }

    private fun Throwable.toUserMessage(): String {
        val raw = message.orEmpty()
        return when {
            raw.contains("permission", ignoreCase = true) -> "Không có quyền xem lịch hẹn."
            raw.isNotBlank() -> raw
            else -> "Đã xảy ra lỗi, vui lòng thử lại."
        }
    }
}
