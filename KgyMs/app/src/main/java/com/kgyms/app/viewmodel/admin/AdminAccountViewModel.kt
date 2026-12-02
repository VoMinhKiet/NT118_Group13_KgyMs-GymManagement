package com.kgyms.app.viewmodel.admin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kgyms.app.data.repository.UserRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class AdminAccountUiState(
    val name: String = "",
    val email: String = "",
    val phone: String = ""
)

/** Thông tin của chính tài khoản admin đang đăng nhập. */
class AdminAccountViewModel : ViewModel() {

    private val _state = MutableStateFlow(AdminAccountUiState())
    val state: StateFlow<AdminAccountUiState> = _state.asStateFlow()

    fun load() {
        viewModelScope.launch {
            // Preview/test không có Firebase thì để trống.
            val repository = runCatching { UserRepository() }.getOrNull() ?: return@launch
            val email = runCatching { repository.getCurrentAuthEmail() }.getOrNull().orEmpty()
            val user = runCatching { repository.getCurrentUser() }.getOrNull()
            _state.value = AdminAccountUiState(
                name = user?.fullName.orEmpty(),
                email = email.ifBlank { user?.email.orEmpty() },
                phone = user?.phone.orEmpty()
            )
        }
    }
}
