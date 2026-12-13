package com.kgyms.app.viewmodel.member

import androidx.lifecycle.ViewModel
import com.kgyms.app.data.repository.MemberAccountSession
import com.kgyms.app.data.repository.MemberProfileRepository

/** Giữ Repository hồ sơ hội viên và tạo phiên mới cho mỗi lần đăng nhập, phiên cũ bị đóng. */
internal class MemberSessionViewModel(
    private val owner: String,
    private val currentUid: () -> String?,
    private val repository: MemberProfileRepository = MemberProfileRepository(),
) : ViewModel() {
    private var current: MemberAccountSession? = null

    internal fun openSession(): MemberAccountSession {
        current?.close()
        return MemberAccountSession(owner, repository, currentUid).also { current = it }
    }

    override fun onCleared() {
        current?.close()
        current = null
    }
}
