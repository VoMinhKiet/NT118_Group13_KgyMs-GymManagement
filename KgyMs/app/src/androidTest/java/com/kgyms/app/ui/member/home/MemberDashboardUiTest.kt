package com.kgyms.app.ui.member.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.semantics.SemanticsProperties
import com.kgyms.app.data.mock.createMockMemberHome
import com.kgyms.app.data.model.MealSlot
import com.kgyms.app.data.model.NutritionMealCatalog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.kgyms.app.BuildConfig
import com.kgyms.app.ui.member.DashboardDarkPalette
import com.kgyms.app.ui.member.DashboardLightPalette
import com.kgyms.app.ui.member.MemberApp
import com.kgyms.app.ui.member.MemberDashboardAppearance
import com.kgyms.app.ui.member.PreserveMemberServiceAppearance
import com.kgyms.app.ui.member.memberDesignColors
import com.kgyms.app.ui.member.nutrition.NutritionAppearance
import com.kgyms.app.ui.member.profile.DarkProfilePalette
import com.kgyms.app.ui.member.profile.LightProfilePalette
import com.kgyms.app.ui.member.profile.LocalProfilePalette
import com.kgyms.app.ui.member.profile.MemberShellAppearance
import com.kgyms.app.ui.member.profile.ProfileAppearance
import com.kgyms.app.ui.member.recommendation.HomeRecommendationBinding
import com.kgyms.app.ui.member.recommendation.HomeRecommendations
import com.kgyms.app.ui.member.recommendation.Recommendation
import com.kgyms.app.ui.member.recommendation.RecommendationReason
import com.kgyms.app.ui.member.recommendation.WorkoutMoment
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

/** Constrained layouts and behavior assertions, not a frame-time benchmark. */
class MemberDashboardUiTest {
    @get:Rule val compose = createComposeRule()

    private fun item(tag: String) {
        compose.onNodeWithTag("member_screen_home").performScrollToNode(hasTestTag(tag))
    }

    @Test fun compactDashboardRetainsEveryActionWithoutHeaderSampleLabel() {
        val actions = mutableListOf<MemberHomeAction>()
        compose.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, 1.5f)) {
                ProfileAppearance(false, "en") {
                    Box(Modifier.requiredWidth(320.dp).fillMaxHeight()) {
                        MemberHomeScreen(onAction = { actions.add(it) }, data = createMockMemberHome("en"))
                    }
                }
            }
        }
        compose.onNodeWithTag("home_sample_label").assertDoesNotExist()
        item("home_weekly_activity")
        compose.onNodeWithTag("home_weekly_activity").assertIsDisplayed()
        val routes = listOf(
            "home_action_workouts" to MemberHomeAction.Workouts,
            "home_action_nutrition" to MemberHomeAction.Nutrition,
            "home_action_progress" to MemberHomeAction.Progress,
            "home_action_pt" to MemberHomeAction.AssignedWorkout,
            "home_workouts_all" to MemberHomeAction.WorkoutLibrary,
            "home_meals_all" to MemberHomeAction.Nutrition,
            "home_membership" to MemberHomeAction.Membership(false),
            "home_card_request" to MemberHomeAction.Membership(true),
            "home_booking" to MemberHomeAction.Booking,
        )
        routes.forEach { (tag, action) ->
            item(tag)
            compose.onNodeWithTag(tag).performClick()
            compose.runOnIdle { assertEquals(action, actions.last()) }
        }
        listOf("home_recommendation_exercise_", "home_recommendation_meal_").forEach { prefix ->
            item(if (prefix.contains("exercise")) "home_recommendation_exercises" else "home_meal_recommendations")
            val card = compose.onAllNodes(SemanticsMatcher("recommendation card") {
                it.config.contains(SemanticsProperties.TestTag) && it.config[SemanticsProperties.TestTag].startsWith(prefix)
            }).onFirst()
            val tag = card.fetchSemanticsNode().config[SemanticsProperties.TestTag]
            card.performScrollTo().performClick()
            val id = tag.removePrefix(prefix)
            val expected = if (prefix.contains("exercise")) MemberHomeAction.OpenExerciseGuide(id) else MemberHomeAction.OpenMealRecipe(id)
            compose.runOnIdle { assertEquals(expected, actions.last()) }
        }
    }

    @Test fun mealCardsOpenTheirRecipesAndShuffleOnlyTheDiscoveryCard() {
        val planned = checkNotNull(NutritionMealCatalog.byId("lu_tofu"))
        val initial = checkNotNull(NutritionMealCatalog.byId("lu_fish"))
        val unverified = checkNotNull(NutritionMealCatalog.byId("lu_bun_ga_tron"))
        val actions = mutableListOf<MemberHomeAction>()
        var alternative by mutableStateOf(initial)
        var inPlan by mutableStateOf(true)
        compose.setContent {
            MemberShellAppearance(dark = false, language = "vi") {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    HomeMealRecommendations(
                        HomeRecommendationBinding(
                            slot = MealSlot.LUNCH,
                            result = HomeRecommendations(
                                WorkoutMoment.Explore, emptyList(), false, MealSlot.LUNCH,
                                planned.takeIf { inPlan },
                                Recommendation(alternative.id, alternative, RecommendationReason.MealSlot, score = 0),
                                true
                            ),
                            onSlot = {}, refreshWorkout = {}, refreshMeal = { alternative = unverified }
                        ),
                        onAction = { actions.add(it) }
                    )
                }
            }
        }

        compose.onNodeWithTag("home_recommendation_slot_LUNCH").assertIsSelected()
        compose.onNodeWithTag("home_recommendation_planned", useUnmergedTree = true).assertExists()
        listOf("Calo", "Protein", "Carb", "Fat").forEach { label ->
            compose.onNodeWithText(label, useUnmergedTree = true).assertExists()
        }
        compose.onNodeWithTag("home_recommendation_meal_lu_tofu").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(MemberHomeAction.OpenMealRecipe(planned.id), actions.single()) }

        compose.onNodeWithTag("home_refresh_meal").performScrollTo().performClick()
        compose.onNodeWithTag("home_recommendation_meal_lu_tofu").assertExists()
        compose.onNodeWithTag("home_recommendation_meal_lu_fish").assertDoesNotExist()
        compose.onNodeWithTag("home_recommendation_meal_lu_bun_ga_tron").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(MemberHomeAction.OpenMealRecipe(unverified.id), actions.last()) }

        compose.runOnIdle { inPlan = false }
        compose.onNodeWithTag("home_recommendation_meal_lu_bun_ga_tron").assertExists()
        compose.onNodeWithTag("home_recommendation_meal_stats", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test fun dashboardAppearanceIsScopedAndSupportsBothLanguagesAndModes() {
        var dark by mutableStateOf(true)
        var language by mutableStateOf("vi")
        var dashboardPalette = DashboardDarkPalette
        var surroundingPalette = DarkProfilePalette
        var bodySize = 0f
        compose.setContent {
            ProfileAppearance(dark, language) {
                MemberDashboardAppearance {
                    dashboardPalette = LocalProfilePalette.current
                    bodySize = MaterialTheme.typography.bodyMedium.fontSize.value
                }
                surroundingPalette = LocalProfilePalette.current
                MemberHomeScreen(onAction = {})
            }
        }
        listOf(true to "vi", false to "vi", false to "en", true to "en").forEach { (d, l) ->
            compose.runOnIdle { dark = d; language = l }
            compose.onNodeWithTag("home_sample_label").assertDoesNotExist()
            compose.runOnIdle {
                assertEquals(if (d) DashboardDarkPalette else DashboardLightPalette, dashboardPalette)
                assertEquals(if (d) DarkProfilePalette else LightProfilePalette, surroundingPalette)
                assertEquals(14f, bodySize, 0f)
            }
        }
    }

    @Test fun memberDesignPreservesNutritionAndServicePalettesInBothModes() {
        var dark by mutableStateOf(false)
        var member = LightProfilePalette
        var previousNutrition = member
        var nutrition = member
        var previousService = member
        var service = member
        compose.setContent {
            MemberDashboardAppearance(dark) {
                NutritionAppearance { previousNutrition = LocalProfilePalette.current }
                PreserveMemberServiceAppearance { previousService = LocalProfilePalette.current }
            }
            MemberShellAppearance(dark, "vi") {
                member = LocalProfilePalette.current
                NutritionAppearance { nutrition = LocalProfilePalette.current }
                PreserveMemberServiceAppearance { service = LocalProfilePalette.current }
            }
        }
        for (mode in listOf(false, true)) {
            compose.runOnIdle { dark = mode }
            compose.runOnIdle {
                assertEquals(memberDesignColors(mode).palette, member)
                assertEquals(previousNutrition, nutrition)
                assertEquals(previousService, service)
            }
        }
    }

    @Test fun bobBubbleUsesDashboardSpaceAboveNavigationAndStaysOutOfOtherScreens() {
        compose.setContent { MemberApp() }
        val bubble = compose.onNodeWithTag("bob_chat_bubble")
        val nav = compose.onNodeWithTag("member_tab_qr")
        if (BuildConfig.BOB_CHAT_ENABLED) {
            val bubbleBottom = bubble.assertIsDisplayed().fetchSemanticsNode().boundsInRoot.bottom
            assertTrue(bubbleBottom <= nav.fetchSemanticsNode().boundsInRoot.top)
        } else {
            bubble.assertDoesNotExist()
        }

        listOf("plan", "qr", "nutrition", "profile").forEach { tab ->
            compose.onNodeWithTag("member_tab_$tab").performClick().assertIsSelected()
            bubble.assertDoesNotExist()
        }
        compose.onNodeWithTag("member_tab_home").performClick()
        item("home_booking")
        compose.onNodeWithTag("home_booking").performClick()
        compose.onNodeWithTag("booking_signed_out").assertIsDisplayed()
        bubble.assertDoesNotExist()
    }

    @Test fun compactShellKeepsFiveDistinctTapTargetsAndSelectedTabs() {
        var density = 1f
        compose.setContent {
            density = LocalDensity.current.density
            Box(Modifier.requiredWidth(320.dp).fillMaxHeight()) { MemberApp() }
        }
        val tabs = listOf("home", "plan", "qr", "nutrition", "profile")
        var previousRight = Float.NEGATIVE_INFINITY
        tabs.forEach { tab ->
            val bounds = compose.onNodeWithTag("member_tab_$tab").fetchSemanticsNode().boundsInRoot
            assertTrue("Tab width must be at least 48dp", bounds.width / density >= 48f)
            assertTrue("Tab height must be at least 48dp", bounds.height / density >= 48f)
            assertTrue("Tabs must not overlap", bounds.left >= previousRight - 0.5f)
            previousRight = bounds.right
        }
        tabs.forEach { tab ->
            compose.onNodeWithTag("member_tab_$tab").performClick().assertIsSelected()
        }
        compose.onNodeWithTag("member_tab_home").performClick()
        compose.onNodeWithTag("member_screen_home").assertIsDisplayed()
    }
}
