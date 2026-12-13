
package com.kgyms.app.ui.navigation

import com.kgyms.app.ui.components.ScreenMotion
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kgyms.app.ui.admin.navigation.AdminNavHost
import com.kgyms.app.ui.auth.*
import com.kgyms.app.viewmodel.auth.AppNotice
import com.kgyms.app.viewmodel.auth.AppSessionViewModel
import com.kgyms.app.viewmodel.auth.OnboardingError
import com.kgyms.app.viewmodel.auth.OnboardingViewModel
import com.kgyms.app.viewmodel.auth.AuthError
import com.kgyms.app.viewmodel.settings.LanguageViewModel
import com.kgyms.app.ui.localization.AppLanguageController
import com.kgyms.app.ui.localization.LocalAppLanguage
import com.kgyms.app.ui.localization.pickText
import com.kgyms.app.ui.member.MemberDesignAppearance
import com.kgyms.app.ui.member.MemberPressEffect
import androidx.compose.ui.graphics.luminance
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import com.kgyms.app.data.repository.InvalidAccountReason
import com.kgyms.app.data.repository.SessionResolution
import com.kgyms.app.ui.member.MemberAccountHost

@Composable
fun KgyMsApp(
    navController: NavHostController = rememberNavController(),
    debugToolsEnabled: Boolean? = null,
    onboardingViewModel: OnboardingViewModel = viewModel(),
    languageViewModel: LanguageViewModel = viewModel()
) {
    val language by languageViewModel.language.collectAsState()
    val languageController = AppLanguageController(language, languageViewModel::setLanguage)
    CompositionLocalProvider(LocalAppLanguage provides languageController) {
        KgyMsAppContent(navController, onboardingViewModel, language)
    }
}

@Composable
private fun KgyMsAppContent(
    navController: NavHostController,
    onboardingViewModel: OnboardingViewModel,
    language: String
) {
    // Logic phiên đăng nhập nằm trong AppSessionViewModel; ở đây chỉ hiển thị và điều hướng.
    val session: AppSessionViewModel = viewModel()
    val state by session.state.collectAsState()
    val draft by session.draft.collectAsState()
    var confirmQuitOnboarding by rememberSaveable { mutableStateOf(false) }

    fun replaceStack(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.id) {
                inclusive = true
            }
            launchSingleTop = true
        }
    }

    LaunchedEffect(session, navController) {
        session.navigation.collect(::replaceStack)
    }
    LaunchedEffect(session, navController) {
        navController.currentBackStackEntryFlow.collect { session.onRouteChanged(it.destination.route) }
    }

    fun startSignUp() {
        session.resetDraft()
        navController.navigate("signup") {
            launchSingleTop = true
        }
    }

    fun backToAuth() {
        if (!navController.popBackStack()) {
            replaceStack("welcome")
        }
    }

    NavHost(
        navController = navController,
        startDestination = "splash",
        // Cùng kiểu trượt nhẹ + mờ như trong app, thay cho hiệu ứng mặc định.
        enterTransition = { ScreenMotion.pushEnter },
        exitTransition = { ScreenMotion.pushExit },
        popEnterTransition = { ScreenMotion.popEnter },
        popExitTransition = { ScreenMotion.popExit },
    ) {

        composable("splash") {
            RoutePage("splash") {
                if (state.resolvingSession) SessionResolvingScreen(language)
                else SplashScreen(onSplashFinished = session::resolveSession)
            }
        }

        composable("session-access") {
            RoutePage("session-access", authInsets = true) {
                SessionAccessScreen(
                    issue = state.accessIssue,
                    loading = state.resolvingSession,
                    language = language,
                    onRetry = session::resolveSession,
                    onUseAnotherAccount = session::logout,
                )
            }
        }

        composable("welcome") {
            RoutePage("welcome", authInsets = true) {
                WelcomeScreen(
                    onNavigateToLogin = {
                        navController.navigate("login") {
                            launchSingleTop = true
                        }
                    },
                    onNavigateToSignUp = ::startSignUp
                )
            }
        }

        composable("login") {
            RoutePage("login", authInsets = true) {
                LoginScreen(
                    onNavigateBack = ::backToAuth,
                    onLoginSuccess = session::handleLoginSuccess,
                    onNavigateToSignUp = ::startSignUp,
                    onVerificationRequired = session::openEmailVerification,
                    onNavigateToForgotPassword = {
                        navController.navigate("forgot-password") {
                            launchSingleTop = true
                        }
                    }
                )
            }
        }

        // Màn hình quên mật khẩu mới
        composable("forgot-password") {
            RoutePage("forgot-password", authInsets = true) {
                ForgotPasswordScreen(
                    onNavigateBack = {
                        navController.popBackStack()
                    }
                )
            }
        }

        composable("signup") {
            RoutePage("signup", authInsets = true) {
                SignUpScreen(
                    onNavigateBack = ::backToAuth,
                    onNavigateToGenderSelection = {
                        navController.navigate("gender") {
                            launchSingleTop = true
                        }
                    },
                    onNavigateToLogin = session::logout,
                    onProfileDraft = { _, _ -> },
                    onAuthSuccess = session::handleLoginSuccess,
                    onVerificationRequired = session::openEmailVerification
                )
            }
        }

        composable("verify-email") {
            RoutePage("verify-email", authInsets = true) {
                VerifyEmailScreen(
                    email = state.pendingVerificationEmail,
                    emailSent = state.pendingVerificationSent,
                    onVerified = session::onEmailVerified,
                    onBackToLogin = {
                        session.resetDraft()
                        replaceStack("login")
                    },
                    onUseAnotherEmail = {
                        session.resetDraft()
                        replaceStack("welcome")
                        startSignUp()
                    }
                )
            }
        }

        composable("gender") {
            RoutePage("gender", authInsets = true) {
                GenderSelectionScreen(
                    // Gender là bước đầu của onboarding: quay lại nghĩa là bỏ dở và đăng xuất,
                    // nên hỏi lại trước để người mới đăng ký không lỡ tay thoát ra.
                    onNavigateBack = { confirmQuitOnboarding = true },
                    initialGender = draft.gender,
                    onGenderChanged = session::setGender,
                    onContinue = {
                        session.setGender(it)
                        navController.navigate("age") {
                            launchSingleTop = true
                        }
                    }
                )
            }
        }

        composable("age") {
            RoutePage("age", authInsets = true) {
                AgeScreen(
                    onNavigateBack = {
                        navController.popBackStack()
                    },
                    initialAge = draft.age,
                    onAgeChanged = session::setAge,
                    onContinue = {
                        session.setAge(it)
                        navController.navigate("weight") {
                            launchSingleTop = true
                        }
                    }
                )
            }
        }

        composable("weight") {
            RoutePage("weight", authInsets = true) {
                WeightScreen(
                    onNavigateBack = {
                        navController.popBackStack()
                    },
                    initialWeight = draft.weight,
                    initialUnit = draft.weightUnit,
                    onWeightChanged = session::setWeight,
                    onContinue = { value, unit ->
                        session.setWeight(value, unit)
                        navController.navigate("height") {
                            launchSingleTop = true
                        }
                    }
                )
            }
        }

        composable("height") {
            RoutePage("height", authInsets = true) {
                HeightScreen(
                    onNavigateBack = {
                        navController.popBackStack()
                    },
                    initialHeight = draft.height,
                    onHeightChanged = session::setHeight,
                    onContinue = { value ->
                        session.setHeight(value)
                        session.completeOnboarding()
                    }
                )
            }
        }

        composable("admin") {
            RoutePage("admin") {
                AdminNavHost(
                    accountUid = state.restoredUser?.uid,
                    onLogout = session::logout
                )
            }
        }

        composable("member") {
            RoutePage("member") {
                MemberAccountHost(
                    onLogout = session::logout,
                    initialUser = state.restoredUser,
                    initialOffline = state.offlineAccess,
                )
            }
        }
    }

    if (confirmQuitOnboarding) {
        AlertDialog(
            onDismissRequest = { confirmQuitOnboarding = false },
            title = { Text(pickText(language, "Thoát hoàn tất hồ sơ?", "Leave profile setup?")) },
            text = {
                Text(pickText(language,
                    "Bạn sẽ được đăng xuất. Lần đăng nhập sau sẽ tiếp tục từ bước này.",
                    "You will be signed out. Next time you sign in, you'll continue from this step."))
            },
            confirmButton = {
                TextButton(
                    onClick = { confirmQuitOnboarding = false; session.logout() },
                    modifier = Modifier.testTag("onboarding_quit_confirm")
                ) { Text(pickText(language, "Đăng xuất", "Sign out")) }
            },
            dismissButton = {
                TextButton(onClick = { confirmQuitOnboarding = false }) {
                    Text(pickText(language, "Tiếp tục", "Keep going"))
                }
            }
        )
    }

    state.notice?.let { notice ->
        val message = when (notice) {
            AppNotice.AccountInactive -> AuthError.AccountInactive.message(language)
            AppNotice.OnboardingSaveFailed -> OnboardingError.SaveFailed.message(language)
        }
        AlertDialog(
            onDismissRequest = session::onNoticeShown,
            title = {
                Text("KgyMs")
            },
            text = {
                Text(message)
            },
            confirmButton = {
                TextButton(
                    onClick = session::onNoticeShown,
                    modifier = Modifier.testTag("app_notice_ok")
                ) {
                    Text("OK")
                }
            }
        )
    }
}

@Composable
private fun SessionResolvingScreen(language: String) {
    Column(
        modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        CircularProgressIndicator()
        Spacer(Modifier.height(16.dp))
        Text(pickText(language, "Đang mở tài khoản của bạn…", "Opening your account…"), style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun SessionAccessScreen(
    issue: SessionResolution?,
    loading: Boolean,
    language: String,
    onRetry: () -> Unit,
    onUseAnotherAccount: () -> Unit,
) {
    val message = when (issue) {
        SessionResolution.OfflineWithoutCache ->
            pickText(language, "Chưa thể xác minh tài khoản khi ngoại tuyến. Hãy kết nối mạng và thử lại.", "You're offline, so we can't verify your account. Connect and try again.")
        SessionResolution.AccessDenied ->
            pickText(language, "Không thể xác minh quyền truy cập của tài khoản này.", "We couldn't verify access for this account.")
        is SessionResolution.InvalidAccount -> when (issue.reason) {
            InvalidAccountReason.Inactive ->
                pickText(language, "Tài khoản hiện không hoạt động. Vui lòng liên hệ quản trị viên.", "This account is inactive. Please contact an administrator.")
            InvalidAccountReason.MissingProfile ->
                pickText(language, "Không tìm thấy hồ sơ hợp lệ cho tài khoản này.", "No valid profile was found for this account.")
        }
        SessionResolution.SessionChanged -> pickText(language, "Phiên đăng nhập đã thay đổi. Vui lòng thử lại.", "Your session changed. Please try again.")
        is SessionResolution.Failed -> pickText(language, "Không thể kiểm tra tài khoản lúc này. Vui lòng thử lại.", "We can't check your account right now. Please try again.")
        else -> pickText(language, "Chưa thể mở tài khoản lúc này.", "We can't open your account right now.")
    }
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text("KgyMs", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(12.dp))
        Text(message, style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.height(24.dp))
        Button(
            onClick = onRetry,
            enabled = !loading,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("session_retry"),
        ) {
            if (loading) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            else Text(pickText(language, "Thử lại", "Try again"))
        }
        TextButton(
            onClick = onUseAnotherAccount,
            enabled = !loading,
            modifier = Modifier.heightIn(min = 48.dp).testTag("session_use_another_account"),
        ) {
            Text(pickText(language, "Dùng tài khoản khác", "Use another account"))
        }
    }
}

@Composable
private fun RoutePage(
    route: String,
    authInsets: Boolean = false,
    content: @Composable () -> Unit
) {
    val memberOnboarding = route in setOf("gender", "age", "weight", "height")
    val dark = MaterialTheme.colorScheme.background.luminance() < .5f
    val page: @Composable () -> Unit = {
        val insets = if (authInsets) Modifier.safeDrawingPadding().imePadding() else Modifier
        Box(Modifier.fillMaxSize().then(insets).testTag("route_$route")) { content() }
    }
    if (memberOnboarding) MemberDesignAppearance(dark) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background, content = page)
    } else if (route == "admin" || route == "member") page()
    else MemberPressEffect(page)
}
