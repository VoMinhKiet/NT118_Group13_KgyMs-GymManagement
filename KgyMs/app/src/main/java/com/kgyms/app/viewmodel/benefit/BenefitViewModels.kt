package com.kgyms.app.viewmodel.benefit

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kgyms.app.data.model.Coaching
import com.kgyms.app.data.model.InBodyData
import com.kgyms.app.data.repository.BenefitRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class BenefitUiState<T>(
    val data: T,
    val isBusy: Boolean = false,
    val error: String? = null
)

/** Chạy một thao tác rồi tải lại dữ liệu. */
abstract class BenefitViewModel<T>(initial: T) : ViewModel() {
    private val _state = MutableStateFlow(BenefitUiState(initial))
    val state: StateFlow<BenefitUiState<T>> = _state.asStateFlow()

    protected abstract suspend fun load(): T

    fun refresh() = run { }

    protected fun run(action: suspend () -> Unit) {
        if (_state.value.isBusy) return
        _state.update { it.copy(isBusy = true, error = null) }
        viewModelScope.launch {
            val failure = attempt(action)
            val loadFailure = attempt { val data = load(); _state.update { it.copy(data = data) } }
            _state.update { it.copy(isBusy = false, error = failure ?: loadFailure) }
        }
    }

    private suspend fun attempt(block: suspend () -> Unit): String? = try {
        block()
        null
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        e.message ?: "Đã xảy ra lỗi, vui lòng thử lại."
    }
}

class CoachingViewModel(
    private val conversationId: String,
    private val repository: BenefitRepository = BenefitRepository()
) : BenefitViewModel<Coaching>(Coaching()) {
    override suspend fun load() = repository.coaching(conversationId)

    fun savePlan(text: String) = run { repository.savePlan(conversationId, text) }

    fun addProgress(note: String, weight: String) =
        run { repository.addProgress(conversationId, note, weight.replace(',', '.').toDoubleOrNull() ?: 0.0) }
}

/** [memberUid] null = hội viên xem của mình; khác null = admin xem và nhập. */
class InBodyViewModel(
    private val memberUid: String?,
    private val repository: BenefitRepository = BenefitRepository()
) : BenefitViewModel<InBodyData>(InBodyData()) {
    override suspend fun load() = repository.inbody(memberUid)

    fun add(weight: String, fat: String, muscle: String, note: String) {
        val uid = memberUid ?: return
        fun number(text: String) = text.replace(',', '.').toDoubleOrNull() ?: 0.0
        run { repository.addInbody(uid, number(weight), number(fat), number(muscle), note) }
    }
}

/** Admin bảo lưu hoặc mở bảo lưu một gói. */
class FreezeViewModel(private val repository: BenefitRepository = BenefitRepository()) : BenefitViewModel<Unit>(Unit) {
    override suspend fun load() = Unit

    fun set(membershipId: String, freeze: Boolean) = run { repository.setFreeze(membershipId, freeze) }
}
