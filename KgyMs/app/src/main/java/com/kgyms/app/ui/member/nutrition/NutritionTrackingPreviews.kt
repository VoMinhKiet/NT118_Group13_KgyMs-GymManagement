package com.kgyms.app.ui.member.nutrition

import android.content.res.Configuration
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.kgyms.app.data.model.MealSlot
import com.kgyms.app.data.model.NutritionFoodCatalog
import com.kgyms.app.data.model.NutritionIntake
import com.kgyms.app.data.model.NutritionIntakeEntry
import com.kgyms.app.data.repository.NutritionIntakeState
import com.kgyms.app.ui.member.MemberFitnessAppearance
import com.kgyms.app.ui.member.profile.MemberShellAppearance
import com.kgyms.app.ui.member.profile.LocalProfilePalette

private const val PREVIEW_DAY = "2026-12-11"

@Preview(name = "Dinh dưỡng sáng · 360dp", widthDp = 360, heightDp = 800)
@Preview(name = "Dinh dưỡng tối · 320dp", widthDp = 320, heightDp = 700, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun NutritionDashboardPreview() {
    val food = checkNotNull(NutritionFoodCatalog.find("meal:lu_chicken"))
    val entry = NutritionIntakeEntry.fromFood("preview-meal", "preview", PREVIEW_DAY, MealSlot.LUNCH, food, 1.0)
    MemberShellAppearance(isSystemInDarkTheme(), "vi") {
        MemberFitnessAppearance {
            Surface(Modifier.fillMaxSize(), color = LocalProfilePalette.current.background) {
                NutritionDashboard(PREVIEW_DAY, PREVIEW_DAY, NutritionIntakeState(NutritionIntake(listOf(entry))),
                    hasAccount = true, planned = emptyMap(), onDate = {}, onLibrary = {}, onFood = { _, _ -> },
                    onEntry = {}, onGoal = {}, onMenu = {}, onRetry = {})
            }
        }
    }
}

@Preview(name = "Chi tiết thực phẩm sáng", widthDp = 360, heightDp = 800)
@Preview(name = "Chi tiết thực phẩm tối", widthDp = 320, heightDp = 700, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun NutritionFoodDetailPreview() {
    val food = checkNotNull(NutritionFoodCatalog.find("fdc:171477"))
    MemberShellAppearance(isSystemInDarkTheme(), "vi") {
        MemberFitnessAppearance {
            Surface(Modifier.fillMaxSize(), color = LocalProfilePalette.current.background) {
                NutritionFoodDetails(food, canLog = true, onBack = {}, onAdd = {})
            }
        }
    }
}
