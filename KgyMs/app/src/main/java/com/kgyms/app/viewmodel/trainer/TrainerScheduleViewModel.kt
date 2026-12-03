package com.kgyms.app.viewmodel.trainer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kgyms.app.data.model.PtBooking
import com.kgyms.app.data.model.PtBookingStatus
import com.kgyms.app.data.model.TrainerBooking
import com.kgyms.app.data.model.TrainerOverview
import com.kgyms.app.data.repository.TrainerRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class TrainerScheduleUiState(
    val isTrainer: Boolean = false,
    val overview: TrainerOverview = TrainerOverview(),
    val busySlots: Set<Long> = emptySet(),
    val isLoading: Boolean = false,
    val isSubmitting: Boolean = false,
    val error: String? = null,
    val now: Long = System.currentTimeMillis()
) {
    /** Yêu cầu chờ PT trả lời. */
    val requests: List<TrainerBooking>
        get() = overview.bookings.filter { it.booking.status == PtBookingStatus.PENDING && it.booking.scheduledAt > now }

    /** Lịch sắp tới: đã xác nhận hoặc đang chờ học viên đồng ý giờ mới. */
    val upcoming: List<TrainerBooking>
        get() = overview.bookings.filter {
            it.booking.status != PtBookingStatus.PENDING && it.booking.isUpcoming(now)
        }

    val toRecord: List<TrainerBooking> get() = overview.bookings.filter { it.booking.awaitsRecord(now) }
}

class TrainerScheduleViewModel(
    private val uid: String,
    private val repository: TrainerRepository = TrainerRepository(),
    private val clock: () -> Long = System::currentTimeMillis
) : ViewModel() {

    private val _state = MutableStateFlow(TrainerScheduleUiState(now = clock()))
    val state: StateFlow<TrainerScheduleUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            repository.observeIsTrainer(uid)
                .catch { emit(false) }
                .collect { value -> _state.update { it.copy(isTrainer = value) } }
        }
        viewModelScope.launch {
            repository.observeBusySlots(uid)
                .catch { /* server vẫn chặn trùng giờ */ }
                .collect { busy -> _state.update { it.copy(busySlots = busy) } }
        }
    }

    fun refresh() {
        if (_state.value.isLoading) return
        _state.update { it.copy(isLoading = true) }
        viewModelScope.launch { load() }
    }

    fun confirm(booking: PtBooking) = act(booking, "confirm")
    fun reject(booking: PtBooking, reason: String) = act(booking, "reject", reason)
    fun propose(booking: PtBooking, at: Long, reason: String) = act(booking, "propose", reason, at)
    fun complete(booking: PtBooking) = act(booking, "complete")
    fun absent(booking: PtBooking) = act(booking, "absent")

    fun onErrorShown() = _state.update { it.copy(error = null) }

    private fun act(booking: PtBooking, action: String, reason: String = "", at: Long = 0) {
        if (_state.value.isSubmitting) return
        _state.update { it.copy(isSubmitting = true) }
        viewModelScope.launch {
            try {
                repository.decide(booking, action, reason, at)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(error = e.message ?: "Đã xảy ra lỗi, vui lòng thử lại.") }
            }
            load()
            _state.update { it.copy(isSubmitting = false) }
        }
    }

    private suspend fun load() {
        try {
            val overview = repository.overview()
            _state.update { it.copy(overview = overview, isLoading = false, now = clock()) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.update { it.copy(isLoading = false, error = e.message ?: "Không tải được lịch tập.") }
        }
    }
}
