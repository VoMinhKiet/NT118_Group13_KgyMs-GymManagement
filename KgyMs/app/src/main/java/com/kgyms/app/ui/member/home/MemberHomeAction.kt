package com.kgyms.app.ui.member.home

sealed interface MemberHomeAction {
    data object Profile : MemberHomeAction
    data object Notifications : MemberHomeAction
    data object Booking : MemberHomeAction
    data class Membership(val openCatalog: Boolean) : MemberHomeAction
    data object Workouts : MemberHomeAction
    data object WorkoutLibrary : MemberHomeAction
    data class OpenExerciseGuide(val exerciseId: String) : MemberHomeAction
    data class OpenMealRecipe(val mealId: String) : MemberHomeAction
    data class RecommendedWorkout(val workoutId: String) : MemberHomeAction
    data object AssignedWorkout : MemberHomeAction
    data object Nutrition : MemberHomeAction
    data object Progress : MemberHomeAction
    data object CreatePersonalPlan : MemberHomeAction
    data object PersonalSchedule : MemberHomeAction
    data class PersonalSession(val sessionId: String) : MemberHomeAction
}
