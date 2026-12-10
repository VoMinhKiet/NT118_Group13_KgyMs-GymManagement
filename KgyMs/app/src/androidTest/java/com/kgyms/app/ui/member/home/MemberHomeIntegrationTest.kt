package com.kgyms.app.ui.member.home

import androidx.compose.ui.test.*
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.espresso.Espresso
import com.kgyms.app.ui.member.MemberApp
import com.kgyms.app.ui.theme.KgyMsTheme
import org.junit.Rule
import org.junit.Test

/** Runs against the real stage-1 shell; no Auth or network is invoked. */
class MemberHomeIntegrationTest {
    @get:Rule val compose = createComposeRule()

    private fun start(): StateRestorationTester {
        val restoration = StateRestorationTester(compose)
        restoration.setContent {
            KgyMsTheme { MemberApp() }
        }
        return restoration
    }

    private fun homeItem(tag: String) {
        compose.onNodeWithTag("member_screen_home").performScrollToNode(hasTestTag(tag))
    }

    private fun homeCard(section: String): SemanticsNodeInteraction {
        homeItem(section)
        return compose.onAllNodes(hasClickAction() and hasAnyAncestor(hasTestTag(section))).onFirst()
    }

    @Test fun homeLinksOpenExactExerciseAndRecipeAndRestoreMealSelection() {
        val restoration = start()
        val exercise = homeCard("home_recommendation_exercises")
        val exerciseTag = exercise.fetchSemanticsNode().config[SemanticsProperties.TestTag]
        val exerciseId = exerciseTag.removePrefix("home_recommendation_exercise_")
        exercise.performClick()
        compose.onNodeWithTag("workout_list").performScrollToNode(hasTestTag("exercise_detail_$exerciseId"))
        compose.onNodeWithTag("exercise_detail_$exerciseId").assertIsDisplayed()
        Espresso.pressBack()
        compose.onNodeWithTag("member_screen_home").assertIsDisplayed()
        compose.onNodeWithTag(exerciseTag).assertExists()

        homeItem("home_meal_recommendations")
        val slot = compose.onNodeWithTag("home_recommendation_slot_LUNCH")
        slot.performScrollTo().performClick().assertIsSelected()
        val tag = compose.onAllNodes(SemanticsMatcher("recipe recommendation") {
            it.config.contains(SemanticsProperties.TestTag) &&
                it.config[SemanticsProperties.TestTag].startsWith("home_recommendation_meal_")
        }).onFirst().fetchSemanticsNode().config[SemanticsProperties.TestTag]
        val mealId = tag.removePrefix("home_recommendation_meal_")
        homeItem(tag)
        compose.onNodeWithTag(tag).performClick()
        compose.onNodeWithTag("nutrition_recipe_screen_$mealId").assertIsDisplayed()
        compose.onNodeWithTag("nutrition_recipe_open_menu").performScrollTo().performClick()
        compose.onNode(hasText("Please sign in to save a personal meal plan.") or
            hasText("Bạn cần đăng nhập để lưu thực đơn cá nhân.")).assertIsDisplayed()
        Espresso.pressBack()
        compose.onNodeWithTag("nutrition_recipe_screen_$mealId").assertIsDisplayed()
        Espresso.pressBack()
        restoration.emulateSavedInstanceStateRestore()
        homeItem("home_meal_recommendations")
        slot.assertIsSelected()
        homeItem(tag)
        compose.onNodeWithTag(tag).assertExists()
    }

    @Test fun homeSectionsAndMemberServicesHaveWorkingDismissal() {
        start()
        compose.onNodeWithTag("member_screen_home").assertIsDisplayed()
        homeItem("home_notifications")
        compose.onNodeWithTag("home_notifications").performClick()
        compose.onNodeWithTag("notification_tab_inbox").assertIsDisplayed()
        compose.onNodeWithTag("member_tab_home").assertDoesNotExist()
        Espresso.pressBack()
        compose.onNodeWithTag("member_screen_home").assertIsDisplayed()
        homeItem("home_booking")
        compose.onNodeWithTag("home_booking").performClick()
        compose.onNodeWithTag("booking_signed_out").assertIsDisplayed()
        Espresso.pressBack()
        homeItem("home_workout_recommendations")
        compose.onNodeWithTag("home_workout_recommendations").assertIsDisplayed()
        compose.onNodeWithTag("member_tab_qr").assertIsDisplayed()
    }

    @Test fun shortcutsAndSeeAllUseExistingTabsAndBackReturnsHome() {
        start()
        listOf("home_action_workouts", "home_action_nutrition", "home_workouts_all", "home_meals_all").forEach { tag ->
            homeItem(tag)
            compose.onNodeWithTag(tag).performClick()
            val expectedTab = when (tag) {
                "home_action_workouts" -> "plan"
                "home_action_nutrition", "home_meals_all" -> "nutrition"
                else -> "home"
            }
            compose.onNodeWithTag("member_tab_$expectedTab").assertIsSelected()
            if (tag.contains("nutrition") || tag.contains("meals")) {
                compose.onNode(hasText("Please sign in to save a personal meal plan.") or
                    hasText("Bạn cần đăng nhập để lưu thực đơn cá nhân.")).assertIsDisplayed()
            } else {
                compose.onNodeWithTag("plan_content_workout").assertIsDisplayed()
            }
            Espresso.pressBack()
            if (tag == "home_action_workouts") {
                compose.onNodeWithTag("workout_plan").assertIsSelected()
                Espresso.pressBack()
            }
            compose.onNodeWithTag("member_tab_home").assertIsSelected()
        }
        homeItem("home_action_progress")
        compose.onNodeWithTag("home_action_progress").performClick()
        compose.onNodeWithTag("member_screen_progress").assertIsDisplayed()
        Espresso.pressBack()
        homeCard("home_recommendation_exercises").performClick()
        compose.onNodeWithTag("plan_content_workout").assertIsDisplayed()
    }

    @Test fun avatarProfileBackAndScrollStateSurviveTabChangesAndRecreation() {
        val restoration = start()
        compose.onNodeWithTag("home_avatar").performClick()
        compose.onNodeWithTag("profile_list").assertIsDisplayed()
        compose.onNodeWithTag("profile_list").performScrollToNode(hasTestTag("action_EditProfile"))
        compose.onNodeWithTag("action_EditProfile").performClick()
        compose.onNodeWithTag("member_tab_profile").assertDoesNotExist()
        Espresso.pressBack()
        compose.onNodeWithTag("profile_list").assertIsDisplayed()
        compose.onNodeWithTag("member_tab_home").performClick()
        homeItem("home_membership")
        compose.onNodeWithTag("member_tab_plan").performClick()
        compose.onNodeWithTag("member_tab_home").performClick()
        compose.onNodeWithTag("home_membership").assertIsDisplayed()
        compose.onNodeWithTag("home_membership").performClick()
        restoration.emulateSavedInstanceStateRestore()
        compose.onNodeWithTag("packages_tab_owned").assertIsSelected()
        Espresso.pressBack()
        compose.onNodeWithTag("home_preview").assertDoesNotExist()
        compose.onNodeWithTag("member_tab_home").assertIsSelected()
        compose.onNodeWithTag("home_membership").assertIsDisplayed()
        homeItem("home_card_request")
        compose.onNodeWithTag("home_card_request").performClick()
        compose.onNodeWithTag("packages_tab_catalog").assertIsSelected()
        compose.onNodeWithTag("packages_back").performClick()
        compose.onNodeWithTag("member_screen_home").assertIsDisplayed()
    }
}
