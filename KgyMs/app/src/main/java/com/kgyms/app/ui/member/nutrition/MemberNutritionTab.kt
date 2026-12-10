package com.kgyms.app.ui.member.nutrition

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key

@Composable
internal fun MemberNutritionTab(uid: String?, menuRequest: Int, onBack: () -> Unit, onHome: () -> Unit) {
    key(uid, menuRequest) {
        NutritionScreen(uid = uid, onBack = onBack, onHome = onHome)
    }
}
