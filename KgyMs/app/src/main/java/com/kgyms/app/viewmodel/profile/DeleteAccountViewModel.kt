package com.kgyms.app.viewmodel.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.kgyms.app.data.repository.AccountType
import com.kgyms.app.data.repository.AuthRepository
import com.kgyms.app.data.server.ServerException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class DeleteAccountError { WrongPassword, WrongGoogleAccount, GoogleFailed, Network, TooManyRequests, SessionExpired, Failed }

data class DeleteAccountUiState(
    val accountType: AccountType = AccountType.NotSignedIn,
    /** Số giây còn lại trước khi được bấm xác nhận (chống xóa nhầm). */
    val secondsLeft: Int = DeleteAccountViewModel.COUNTDOWN_SECONDS,
    val isDeleting: Boolean = false,
    val deleted: Boolean = false,
    val error: DeleteAccountError? = null,
    /** Câu lỗi server trả về (tiếng Việt), ưu tiên hiển thị. */
    val serverMessage: String? = null,
)

class DeleteAccountViewModel(
    authRepositoryProvider: () -> AuthRepository = { AuthRepository() },
) : ViewModel() {

    private val authRepository: AuthRepository by lazy(authRepositoryProvider)

    private val _uiState = MutableStateFlow(DeleteAccountUiState())
    val uiState: StateFlow<DeleteAccountUiState> = _uiState.asStateFlow()

    private var countdown: Job? = null

    /** Gọi mỗi lần mở hộp thoại: đếm ngược lại từ đầu. */
    fun open() {
        if (_uiState.value.isDeleting) return
        countdown?.cancel()
        _uiState.value = DeleteAccountUiState(accountType = authRepository.getAccountType())
        countdown = viewModelScope.launch {
            while (_uiState.value.secondsLeft > 0) {
                delay(1_000)
                _uiState.update { it.copy(secondsLeft = it.secondsLeft - 1) }
            }
        }
    }

    fun deleteWithPassword(password: String) {
        if (password.isBlank()) return
        delete { authRepository.deleteAccountWithPassword(password) }
    }

    fun deleteWithGoogle(idToken: String) = delete { authRepository.deleteAccountWithGoogle(idToken) }

    /** View không lấy được tài khoản Google (huỷ hộp chọn, thiếu Google Play...). */
    fun onGoogleFailed() = _uiState.update { it.copy(error = DeleteAccountError.GoogleFailed, serverMessage = null) }

    private fun delete(block: suspend () -> Unit) {
        val state = _uiState.value
        if (state.isDeleting || state.secondsLeft > 0) return
        _uiState.update { it.copy(isDeleting = true, error = null, serverMessage = null) }
        viewModelScope.launch {
            try {
                block()
                _uiState.update { it.copy(isDeleting = false, deleted = true) }
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                _uiState.update {
                    it.copy(
                        isDeleting = false,
                        error = errorOf(exception, it.accountType),
                        serverMessage = (exception as? ServerException)?.message,
                    )
                }
            }
        }
    }

    private fun errorOf(exception: Exception, type: AccountType): DeleteAccountError = when (exception) {
        is FirebaseAuthInvalidCredentialsException ->
            if (type == AccountType.Google) DeleteAccountError.WrongGoogleAccount else DeleteAccountError.WrongPassword
        // Firebase báo "user mismatch" khi chọn tài khoản Google khác.
        is FirebaseAuthInvalidUserException ->
            if (type == AccountType.Google) DeleteAccountError.WrongGoogleAccount else DeleteAccountError.SessionExpired
        is FirebaseNetworkException -> DeleteAccountError.Network
        is FirebaseTooManyRequestsException -> DeleteAccountError.TooManyRequests
        is IllegalStateException -> DeleteAccountError.SessionExpired
        else -> DeleteAccountError.Failed
    }

    companion object {
        const val COUNTDOWN_SECONDS = 10
    }
}
