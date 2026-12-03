
package com.kgyms.app

import com.kgyms.app.viewmodel.push.PaymentDeepLink
import android.content.Intent
import com.kgyms.app.viewmodel.settings.ThemeViewModel
import com.kgyms.app.ui.theme.LocalSetDarkTheme
import com.kgyms.app.ui.admin.components.AdminColors
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.isSystemInDarkTheme
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.kgyms.app.ui.navigation.KgyMsApp
import com.kgyms.app.ui.theme.KgyMsTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()

        super.onCreate(savedInstanceState)

        enableEdgeToEdge()

        // Chỉ khi app được bật mới từ thông báo (không phải dựng lại hay mở từ danh sách gần đây).
        if (savedInstanceState == null && intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0) {
            intent.getStringExtra(PaymentDeepLink.EXTRA_PAYMENT_ID)?.let(PaymentDeepLink::open)
        }

        setContent {
            val themeViewModel: ThemeViewModel = viewModel()
            val chosenDark by themeViewModel.chosenDark.collectAsState()
            val dark = chosenDark ?: isSystemInDarkTheme()
            // Admin giữ trạng thái màu riêng, đồng bộ theo lựa chọn chung.
            SideEffect { if (dark) AdminColors.setDarkTheme() else AdminColors.setLightTheme() }
            CompositionLocalProvider(LocalSetDarkTheme provides themeViewModel::setDark) {
                KgyMsTheme(dark) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        KgyMsApp()
                    }
                }
            }
        }
    }
}
