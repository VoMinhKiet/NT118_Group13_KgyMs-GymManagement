package com.kgyms.app.ui.member.workout

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import com.kgyms.app.ui.member.MemberApp
import org.junit.Rule
import org.junit.Test

class MemberWorkoutTest {
    @get:Rule val compose = createComposeRule()
    @Test fun recommendationTrackingSurvivesTabsAndRecreation() {
        val restore = StateRestorationTester(compose)
        restore.setContent { MemberApp() }
        compose.onNodeWithTag("member_screen_home").performScrollToNode(hasTestTag("home_action_workouts"))
        compose.onNodeWithTag("home_action_workouts").performClick()
        compose.onNodeWithTag("workout_list").performScrollToNode(hasTestTag("level_Intermediate"))
        compose.onNodeWithTag("level_Intermediate").performClick()
        compose.onNodeWithTag("workout_list").performScrollToNode(hasTestTag("hero_upper-body"))
        compose.onNodeWithTag("hero_upper-body").performClick()
        compose.onNodeWithTag("workout_list").performScrollToNode(hasTestTag("workout_start"))
        compose.onNodeWithTag("workout_start").performClick()
        compose.onNodeWithTag("workout_list").performScrollToNode(hasTestTag("mark_press"))
        compose.onNodeWithTag("mark_press").performClick().assertIsOn()
        compose.onNodeWithTag("member_tab_profile").performClick()
        compose.onNodeWithTag("member_tab_plan").performClick()
        compose.onNodeWithTag("mark_press").assertIsOn()
        restore.emulateSavedInstanceStateRestore()
        compose.onNodeWithTag("mark_press").assertIsOn()
        compose.onNodeWithTag("workout_list").performScrollToNode(hasTestTag("exercise_press"))
        compose.onNodeWithTag("exercise_press").performClick()
        compose.onNodeWithTag("workout_back").performClick()
        compose.onNodeWithTag("workout_list").performScrollToNode(hasTestTag("mark_press"))
        compose.onNodeWithTag("mark_press").assertIsOn()
    }
    @Test fun librarySearchAndTrainerEntryResolve() {
        compose.setContent { MemberApp() }
        compose.onNodeWithTag("member_screen_home").performScrollToNode(hasTestTag("home_workouts_all"))
        compose.onNodeWithTag("home_workouts_all").performClick()
        compose.onNodeWithTag("workout_search").performTextInput("cable row")
        compose.onNodeWithTag("workout_list").performScrollToNode(hasTestTag("library_row"))
        compose.onNodeWithTag("library_row").performClick()
        compose.onNodeWithTag("workout_back").performClick()
        compose.onNodeWithTag("workout_search").assertExists()
        compose.onNodeWithTag("workout_back").performClick()
        compose.onNodeWithTag("member_tab_home").assertIsSelected()
        compose.onNodeWithTag("member_screen_home").performScrollToNode(hasTestTag("home_action_pt"))
        compose.onNodeWithTag("home_action_pt").performClick()
        val session = com.kgyms.app.data.mock.MockMemberWorkoutDataSource.snapshot(System.currentTimeMillis()).sessions.first { it.workoutId == "pt-lower" }
        compose.onNodeWithTag("workout_list").performScrollToNode(hasTestTag("scheduled_${session.id}"))
        compose.onNodeWithTag("scheduled_${session.id}").assertIsDisplayed()
    }
}
