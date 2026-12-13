package com.kgyms.app.viewmodel.auth

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.kgyms.app.data.model.User
import com.kgyms.app.data.push.PushTokenRepository
import com.kgyms.app.data.repository.AuthRepository
import com.kgyms.app.data.repository.InvalidAccountReason
import com.kgyms.app.data.repository.SessionResolution
import com.kgyms.app.data.repository.SessionRestorationRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch

/** Thông số onboarding đang nhập dở (giữ qua xoay màn hình và khi hệ thống thu hồi tiến trình). */
data class OnboardingDraft(
    val gender: String? = null,
    val age: Int = 28,
    val weight: Int = 75,
    val weightUnit: String = "KG",
    val height: Int = 165,
)

/** Thông báo một lần ở cấp app; màn hình tự dịch theo ngôn ngữ đang chọn. */
enum class AppNotice { AccountInactive, OnboardingSaveFailed }

internal data class AppSessionUiState(
    val resolvingSession: Boolean = false,
    val savingOnboarding: Boolean = false,
    val restoredUser: User? = null,
    val offlineAccess: Boolean = false,
    val accessIssue: SessionResolution? = null,
    val notice: AppNotice? = null,
    /** Tài khoản email đang chờ xác nhận (màn "verify-email"). */
    val pendingVerificationEmail: String = "",
    val pendingVerificationSent: Boolean? = null,
)

/**
 * Quản lý phiên đăng nhập cấp app: khôi phục phiên, kiểm tra lại quyền khi dữ liệu đổi,
 * onboarding, đăng xuất. Màn hình chỉ đọc [state], [draft] và đi tới route trong [navigation].
 */
internal class AppSessionViewModel(
    application: Application,
    private val savedState: SavedStateHandle,
) : AndroidViewModel(application) {

    private val authRepository = AuthRepository()
    private val pushTokens = PushTokenRepository()
    private val sessionRestoration = SessionRestorationRepository.production(application)

    private val _state = MutableStateFlow(
        AppSessionUiState(
            pendingVerificationEmail = savedState[KEY_PENDING_EMAIL] ?: "",
            pendingVerificationSent = savedState[KEY_PENDING_SENT],
        )
    )
    val state: StateFlow<AppSessionUiState> = _state.asStateFlow()

    private val _draft = MutableStateFlow(
        OnboardingDraft(
            gender = savedState[KEY_GENDER],
            age = savedState[KEY_AGE] ?: 28,
            weight = savedState[KEY_WEIGHT] ?: 75,
            weightUnit = savedState[KEY_UNIT] ?: "KG",
            height = savedState[KEY_HEIGHT] ?: 165,
        )
    )
    val draft: StateFlow<OnboardingDraft> = _draft.asStateFlow()

    /** Route cần thay toàn bộ back stack (đăng nhập xong, đăng xuất, bị chặn quyền...). */
    private val _navigation = Channel<String>(Channel.BUFFERED)
    val navigation: Flow<String> = _navigation.receiveAsFlow()

    private var currentRoute: String? = null
    private var isLoggingOut = false
    private var revalidationJob: Job? = null
    private var ownerUid: String? = null
    private var ownerObservation: AutoCloseable? = null
    private var retryUid: String? = null
    private var retryObservation: AutoCloseable? = null

    /* ============================ ONBOARDING DRAFT ============================ */

    fun setGender(value: String?) = updateDraft { it.copy(gender = value) }
    fun setAge(value: Int) = updateDraft { it.copy(age = value) }
    fun setWeight(value: Int, unit: String) = updateDraft { it.copy(weight = value, weightUnit = unit) }
    fun setHeight(value: Int) = updateDraft { it.copy(height = value) }
    fun resetDraft() = updateDraft { OnboardingDraft() }

    private fun updateDraft(change: (OnboardingDraft) -> OnboardingDraft) {
        val next = _draft.updateAndGet(change)
        savedState[KEY_GENDER] = next.gender
        savedState[KEY_AGE] = next.age
        savedState[KEY_WEIGHT] = next.weight
        savedState[KEY_UNIT] = next.weightUnit
        savedState[KEY_HEIGHT] = next.height
    }

    /* ============================ NAVIGATION ============================ */

    fun onRouteChanged(route: String?) {
        currentRoute = route
    }

    fun onNoticeShown() = _state.update { it.copy(notice = null) }

    private fun go(route: String) {
        _navigation.trySend(route)
    }

    /* ============================ SESSION ============================ */

    fun resolveSession() {
        if (_state.value.resolvingSession) return
        setState { it.copy(resolvingSession = true) }
        viewModelScope.launch {
            try {
                applySessionResolution(sessionRestoration.resolve())
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                applySessionResolution(SessionResolution.Failed(exception))
            } finally {
                setState { it.copy(resolvingSession = false) }
            }
        }
    }

    fun handleLoginSuccess(user: User) {
        // Admin authority must come from a live server read, including after login.
        if (user.isAdmin) resolveSession()
        else if (authRepository.getCurrentUid() == user.uid) acceptResolvedUser(user, offline = false)
    }

    fun openEmailVerification(email: String, emailSent: Boolean?) {
        savedState[KEY_PENDING_EMAIL] = email
        savedState[KEY_PENDING_SENT] = emailSent
        setState { it.copy(pendingVerificationEmail = email, pendingVerificationSent = emailSent) }
        // Không giữ màn đăng nhập/đăng ký phía sau: thoát màn xác nhận = đăng xuất.
        go("verify-email")
    }

    fun onEmailVerified(user: User) {
        savedState[KEY_PENDING_EMAIL] = ""
        savedState[KEY_PENDING_SENT] = null
        setState { it.copy(pendingVerificationEmail = "", pendingVerificationSent = null) }
        handleLoginSuccess(user)
    }

    fun logout() {
        if (isLoggingOut) return
        isLoggingOut = true
        revalidationJob?.cancel()
        setState { it.copy(restoredUser = null, offlineAccess = false, accessIssue = null) }

        // Ghi log đăng xuất (admin) xong mới thoát phiên, rồi về màn đăng nhập.
        viewModelScope.launch {
            try {
                authRepository.logoutWithActivityLog()
            } finally {
                authRepository.logout()
                isLoggingOut = false
                resetDraft()
                go("login")
            }
        }
    }

    private fun acceptResolvedUser(user: User, offline: Boolean) {
        resetDraft()
        if (!user.isActive) {
            authRepository.logout()
            setState { it.copy(restoredUser = null, offlineAccess = offline, accessIssue = null, notice = AppNotice.AccountInactive) }
            go("login")
            return
        }
        setState { it.copy(restoredUser = user, offlineAccess = offline, accessIssue = null) }

        if (!offline) {
            sessionRestoration.rememberVerifiedMember(user)
            // Đăng ký máy này nhận push (thanh toán thành công, nhắc hết hạn...). Lỗi mạng không ảnh hưởng đăng nhập.
            if (!user.isAdmin) viewModelScope.launch { pushTokens.register() }
        }

        when {
            user.isAdmin -> go("admin")
            // Áp dụng cho mọi kiểu đăng nhập/đăng ký (email/password và Google):
            // hồ sơ chưa có giới tính/tuổi thì phải hoàn tất trước.
            !user.hasCompletedOnboarding -> {
                updateDraft { draft ->
                    draft.copy(gender = user.gender.ifBlank { null }, age = if (user.age > 0) user.age else draft.age)
                }
                go("gender")
            }
            else -> go("member")
        }
    }

    private fun applySessionResolution(result: SessionResolution) {
        when (result) {
            SessionResolution.SignedOut -> {
                setState { it.copy(restoredUser = null, offlineAccess = false) }
                go("welcome")
            }
            is SessionResolution.Verified -> acceptResolvedUser(result.user, offline = false)
            is SessionResolution.OfflineMember -> acceptResolvedUser(result.user, offline = true)
            // Tài khoản email chưa có hồ sơ = đăng ký dở, chưa xác nhận email: quay lại màn xác nhận.
            is SessionResolution.InvalidAccount
                if result.reason == InvalidAccountReason.MissingProfile &&
                    authRepository.isPendingEmailRegistration() ->
                openEmailVerification(authRepository.getCurrentEmail().orEmpty(), emailSent = null)
            else -> {
                setState { it.copy(accessIssue = result) }
                go("session-access")
            }
        }
    }

    private fun blockAccess(issue: SessionResolution) {
        setState { it.copy(accessIssue = issue, restoredUser = null, offlineAccess = false) }
        go("session-access")
    }

    /** Kiểm tra lại phiên khi hồ sơ trên server đổi (bị khoá, đổi quyền, xong onboarding...). */
    private fun revalidate(owner: String) {
        if (isLoggingOut) return
        if (revalidationJob?.isActive == true) return
        revalidationJob = viewModelScope.launch {
            when (val result = sessionRestoration.revalidate(owner)) {
                is SessionResolution.Verified -> {
                    val user = result.user
                    val route = currentRoute
                    val correctRoute = when {
                        user.isAdmin -> route == "admin"
                        !user.hasCompletedOnboarding -> route in ONBOARDING_ROUTES
                        else -> route == "member"
                    }
                    if (correctRoute) {
                        setState { it.copy(restoredUser = user, offlineAccess = false) }
                        sessionRestoration.rememberVerifiedMember(user)
                    } else acceptResolvedUser(user, offline = false)
                }
                SessionResolution.OfflineWithoutCache,
                is SessionResolution.OfflineMember,
                is SessionResolution.Failed -> setState { it.copy(offlineAccess = true) }
                SessionResolution.AccessDenied,
                is SessionResolution.InvalidAccount -> blockAccess(result)
                SessionResolution.SessionChanged,
                SessionResolution.SignedOut -> logout()
            }
        }
    }

    /** Mọi thay đổi state đi qua đây để bật/tắt các listener đúng theo tài khoản đang mở. */
    private fun setState(change: (AppSessionUiState) -> AppSessionUiState) {
        _state.update(change)
        syncObservers()
    }

    private fun syncObservers() {
        val current = _state.value
        val owner = current.restoredUser?.uid
        if (owner != ownerUid) {
            revalidationJob?.cancel()
            revalidationJob = null
            ownerObservation?.close()
            ownerUid = owner
            ownerObservation = owner?.let { uid ->
                sessionRestoration.observe(
                    uid,
                    onConnectivity = { connected ->
                        if (!connected) viewModelScope.launch { setState { it.copy(offlineAccess = true) } }
                    },
                    onRefresh = { viewModelScope.launch { revalidate(uid) } },
                    onDenied = { viewModelScope.launch { denyAccess(uid) } },
                )
            }
        }

        // Đang ngoại tuyến/lỗi khi mở app: có mạng hoặc hồ sơ đổi thì tự thử lại.
        val retry = if (current.accessIssue == SessionResolution.OfflineWithoutCache ||
            current.accessIssue is SessionResolution.Failed
        ) sessionRestoration.currentUid() else null
        if (retry != retryUid) {
            retryObservation?.close()
            retryUid = retry
            retryObservation = retry?.let { uid ->
                sessionRestoration.observe(
                    uid,
                    onConnectivity = { connected -> if (connected) viewModelScope.launch { resolveSession() } },
                    onRefresh = { viewModelScope.launch { resolveSession() } },
                    onDenied = { viewModelScope.launch { denyAccess(uid) } },
                )
            }
        }
    }

    private fun denyAccess(uid: String) {
        sessionRestoration.revokeOfflineAccess(uid)
        blockAccess(SessionResolution.AccessDenied)
    }

    /* ============================ ONBOARDING ============================ */

    fun completeOnboarding() {
        if (_state.value.savingOnboarding) return
        val draft = _draft.value
        val selectedGender = draft.gender ?: return
        val owner = authRepository.getCurrentUid() ?: return
        setState { it.copy(savingOnboarding = true) }

        viewModelScope.launch {
            try {
                authRepository.completeOnboarding(
                    gender = selectedGender,
                    age = draft.age,
                    weight = draft.weight,
                    weightUnit = draft.weightUnit,
                    height = draft.height,
                    expectedUid = owner
                )
                if (authRepository.getCurrentUid() == owner) {
                    val saved = authRepository.getCurrentProfile() ?: error("Missing profile")
                    if (authRepository.getCurrentUid() == owner) handleLoginSuccess(saved)
                }
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                if (authRepository.getCurrentUid() == owner) {
                    setState { it.copy(notice = AppNotice.OnboardingSaveFailed) }
                }
            } finally {
                setState { it.copy(savingOnboarding = false) }
            }
        }
    }

    override fun onCleared() {
        revalidationJob?.cancel()
        ownerObservation?.close()
        retryObservation?.close()
        ownerObservation = null
        retryObservation = null
    }

    private companion object {
        val ONBOARDING_ROUTES = setOf("gender", "age", "weight", "height")
        const val KEY_GENDER = "onboarding_gender"
        const val KEY_AGE = "onboarding_age"
        const val KEY_WEIGHT = "onboarding_weight"
        const val KEY_UNIT = "onboarding_unit"
        const val KEY_HEIGHT = "onboarding_height"
        const val KEY_PENDING_EMAIL = "pending_verification_email"
        const val KEY_PENDING_SENT = "pending_verification_sent"
    }
}
