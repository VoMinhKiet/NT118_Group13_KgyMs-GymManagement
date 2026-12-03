package com.kgyms.app.viewmodel.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kgyms.app.data.repository.GymInfoRepository
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class ContactSupportUiState(
    /** Rỗng khi chưa đọc được gymInfo/phone. */
    val hotlinePhone: String = "",
    /** Hiển thị popup xác nhận gọi hotline. */
    val showCallConfirm: Boolean = false,
    /** Số điện thoại đang chờ View thực hiện cuộc gọi (sự kiện một lần). */
    val pendingCall: String? = null,
)

class ContactSupportViewModel(
    private val repository: GymInfoRepository = GymInfoRepository()
) : ViewModel() {

    private val _uiState = MutableStateFlow(ContactSupportUiState())
    val uiState: StateFlow<ContactSupportUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.hotline()?.let { phone -> _uiState.update { it.copy(hotlinePhone = phone) } }
        }
    }

    fun onHotlineClick() {
        if (_uiState.value.hotlinePhone.isEmpty()) return
        _uiState.update { it.copy(showCallConfirm = true) }
    }

    fun dismissCallConfirm() {
        _uiState.update { it.copy(showCallConfirm = false) }
    }

    fun confirmCall() {
        _uiState.update { it.copy(showCallConfirm = false, pendingCall = it.hotlinePhone) }
    }

    /** View gọi sau khi đã xử lý xong sự kiện gọi điện. */
    fun onCallHandled() {
        _uiState.update { it.copy(pendingCall = null) }
    }
}
