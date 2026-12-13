package com.kgyms.app.viewmodel.profile

import androidx.lifecycle.ViewModel
import com.kgyms.app.data.repository.UserRepository

/** Gửi yêu cầu đổi email đăng nhập; màn Hồ sơ không gọi Repository trực tiếp. */
class EmailChangeViewModel(
    private val repository: UserRepository = UserRepository(),
) : ViewModel() {
    suspend fun requestEmailChange(newEmail: String, expectedUid: String) =
        repository.requestEmailChange(newEmail, expectedUid)
}
