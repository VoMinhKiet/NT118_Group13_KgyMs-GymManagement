package com.kgyms.app.data.reference

import com.kgyms.app.R
import com.kgyms.app.data.model.HomeMeal
import com.kgyms.app.data.model.HomeMembership
import com.kgyms.app.data.model.HomeWorkout
import com.kgyms.app.data.model.MemberHomeUiData
import com.kgyms.app.utils.calculateWeeklyGoal

/**
 * Khung Trang chủ: chỉ có bài tập và bữa ăn tham khảo. Tên, gói tập, thông báo,
 * hoạt động và PT để trống cho tới khi có dữ liệu thật của tài khoản.
 */
internal fun referenceMemberHome(language: String, weeklyTarget: Int, nowMillis: Long): MemberHomeUiData {
    fun t(vi: String, en: String) = if (language == "vi") vi else en
    return MemberHomeUiData(
        memberName = "", initials = "",
        greeting = t("Chào bạn", "Hello there"),
        motivation = t("Mỗi ngày, một phiên bản khỏe hơn.", "A little stronger, every day."),
        weeklyGoal = calculateWeeklyGoal(weeklyTarget, emptyList(), nowMillis),
        workouts = listOf(HomeWorkout("upper-body", t("Sức mạnh thân trên", "Upper Body Strength"), 45,
            t("Trung cấp", "Intermediate"), t("Sức mạnh", "Strength"), R.drawable.home_workout_upper_body)),
        meals = listOf(HomeMeal("chicken-bowl", t("Cơm gà nướng rau củ", "Grilled Chicken Bowl"), 520, 42,
            t("Bữa trưa", "Lunch"), R.drawable.home_meal_chicken_bowl)),
        membership = HomeMembership(t("Gói tập & hội viên", "Packages & Membership"), "", "", 0, available = false),
        notifications = emptyList(),
        activity = emptyList(),
        trainer = null,
    )
}
