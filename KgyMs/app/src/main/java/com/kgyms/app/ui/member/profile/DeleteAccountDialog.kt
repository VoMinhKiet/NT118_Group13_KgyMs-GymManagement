package com.kgyms.app.ui.member.profile

import android.app.Activity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.kgyms.app.R
import com.kgyms.app.data.repository.AccountType
import com.kgyms.app.viewmodel.profile.DeleteAccountError
import com.kgyms.app.viewmodel.profile.DeleteAccountViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import com.kgyms.app.ui.member.MemberTextButton as TextButton

/** Xác nhận xóa tài khoản: nhập lại mật khẩu (hoặc chọn lại Google) và chờ hết đếm ngược. */
@Composable
internal fun DeleteAccountDialog(
    hasActivePackage: Boolean,
    onDismiss: () -> Unit,
    onDeleted: () -> Unit,
    viewModel: DeleteAccountViewModel,
) {
    val state by viewModel.uiState.collectAsState()
    // Không dùng rememberSaveable: mật khẩu không được lưu vào instance state.
    var password by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    val activity = LocalContext.current.findActivity()
    val scope = rememberCoroutineScope()
    val google = state.accountType == AccountType.Google

    LaunchedEffect(viewModel) { viewModel.open() }
    LaunchedEffect(state.deleted) { if (state.deleted) onDeleted() }

    val canConfirm = state.secondsLeft == 0 && !state.isDeleting &&
        (google || (state.accountType == AccountType.EmailPassword && password.isNotBlank()))

    fun confirm() {
        if (!google) {
            viewModel.deleteWithPassword(password)
            return
        }
        val host = activity ?: return viewModel.onGoogleFailed()
        scope.launch {
            try {
                val option = GetGoogleIdOption.Builder()
                    .setFilterByAuthorizedAccounts(false)
                    .setServerClientId(host.getString(R.string.default_web_client_id))
                    .setAutoSelectEnabled(false)
                    .build()
                val credential = CredentialManager.create(host).getCredential(
                    context = host,
                    request = GetCredentialRequest.Builder().addCredentialOption(option).build(),
                ).credential
                if (credential is CustomCredential && credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    viewModel.deleteWithGoogle(GoogleIdTokenCredential.createFrom(credential.data).idToken)
                } else viewModel.onGoogleFailed()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                viewModel.onGoogleFailed()
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!state.isDeleting) onDismiss() },
        title = { Text(profileText("Xóa tài khoản?", "Delete account?")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(profileText(
                    "Hồ sơ, thông báo, lịch tập, dinh dưỡng và lịch sử điểm danh sẽ bị xóa vĩnh viễn, không khôi phục được. Hóa đơn đã thanh toán vẫn được phòng tập lưu lại.",
                    "Your profile, notifications, workouts, nutrition and check-in history are permanently deleted. The gym keeps your paid invoices.",
                ))
                if (hasActivePackage) Text(
                    profileText(
                        "Bạn đang còn gói tập. Xóa tài khoản sẽ mất quyền lợi còn lại và không được hoàn tiền.",
                        "You still have a membership. Deleting your account forfeits it without a refund.",
                    ),
                    color = LocalProfilePalette.current.danger,
                )
                when (state.accountType) {
                    AccountType.EmailPassword -> ProfileField(
                        profileText("Nhập mật khẩu để xác nhận", "Enter your password to confirm"),
                        password, { password = it }, "delete_account_password", KeyboardType.Password,
                        password = true, visible = visible, onVisibility = { visible = !visible },
                    )
                    AccountType.Google -> Text(profileText(
                        "Khi bấm xác nhận, hãy chọn đúng tài khoản Google bạn đang đăng nhập.",
                        "After confirming, choose the Google account you are signed in with.",
                    ))
                    else -> Text(profileText("Bạn cần đăng nhập để xóa tài khoản.", "Sign in to delete your account."))
                }
                state.error?.let { error ->
                    Text(state.serverMessage ?: deleteErrorText(error), color = LocalProfilePalette.current.danger,
                        modifier = Modifier.testTag("delete_account_error"))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = ::confirm, enabled = canConfirm, modifier = Modifier.testTag("delete_account_confirm")) {
                Text(
                    when {
                        state.isDeleting -> profileText("Đang xóa…", "Deleting…")
                        state.secondsLeft > 0 -> profileText("Xóa tài khoản (${state.secondsLeft}s)", "Delete account (${state.secondsLeft}s)")
                        else -> profileText("Xóa tài khoản", "Delete account")
                    },
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !state.isDeleting, modifier = Modifier.testTag("delete_account_cancel")) {
                Text(profileText("Hủy", "Cancel"))
            }
        },
    )
}

@Composable
private fun deleteErrorText(error: DeleteAccountError): String = when (error) {
    DeleteAccountError.WrongPassword -> profileText("Mật khẩu không đúng.", "Incorrect password.")
    DeleteAccountError.WrongGoogleAccount -> profileText("Tài khoản Google không khớp với tài khoản đang đăng nhập.", "That Google account does not match the signed-in one.")
    DeleteAccountError.GoogleFailed -> profileText("Chưa xác thực được với Google. Hãy thử lại.", "Google verification failed. Please retry.")
    DeleteAccountError.Network -> profileText("Không có kết nối mạng.", "No network connection.")
    DeleteAccountError.TooManyRequests -> profileText("Bạn thử quá nhiều lần. Hãy đợi một lúc.", "Too many attempts. Please wait.")
    DeleteAccountError.SessionExpired -> profileText("Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.", "Your session expired. Please sign in again.")
    DeleteAccountError.Failed -> profileText("Chưa xóa được tài khoản. Hãy thử lại.", "Could not delete the account. Please retry.")
}

private tailrec fun android.content.Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is android.content.ContextWrapper -> baseContext.findActivity()
    else -> null
}
