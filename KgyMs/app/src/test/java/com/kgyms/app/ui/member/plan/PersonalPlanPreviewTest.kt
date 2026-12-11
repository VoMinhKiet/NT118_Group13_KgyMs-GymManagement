package com.kgyms.app.ui.member.plan

import com.kgyms.app.data.model.PersonalPlan
import com.kgyms.app.data.model.PersonalPlanConfig
import com.kgyms.app.data.model.PersonalPlanSession
import com.kgyms.app.data.model.PlanDates
import com.kgyms.app.data.model.WorkoutLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PersonalPlanPreviewTest {
    private val first = PersonalPlanSession("initial", "2027-01-04", "lower", listOf("squat"))
    private val second = PersonalPlanSession("next", "2027-01-06", "upper", listOf("row", "press"))
    private val nextWeek = PersonalPlanSession("week2", "2027-01-11", "core", listOf("plank"))
    private val plan = PersonalPlan(
        "fixture", "member",
        PersonalPlanConfig(WorkoutLevel.Beginner, 2, "2027-01-04", "UTC", listOf(0, 2)),
        listOf(first, second, nextWeek), repeated = false,
    )

    @Test fun trainingAndRecoveryShowOnlyTheRequestedDaysData() {
        val dates = PlanDates.weekDates(plan, 0)
        val training = personalPreviewDay(plan, dates, dates.first(), second.date, second.id)
        assertEquals(second, training.session)
        assertEquals(listOf("row", "press"), training.session?.exerciseIds)

        val recovery = personalPreviewDay(plan, dates, dates.first(), dates[1], null)
        assertEquals(dates[1], recovery.date)
        assertNull(recovery.session)
    }

    @Test fun movesFollowTheSessionWithinAWeekAndPriorWeekSelectionsDoNotLeak() {
        val dates = PlanDates.weekDates(plan, 0)
        val moved = second.copy(date = dates[3])
        val edited = plan.copy(sessions = listOf(first, moved, nextWeek))
        assertEquals(moved, personalPreviewDay(edited, dates, dates.first(), second.date, second.id).session)

        val followingDates = PlanDates.weekDates(edited, 1)
        val result = personalPreviewDay(edited, followingDates, followingDates.first(), moved.date, moved.id)
        assertEquals(nextWeek.date, result.date)
        assertEquals(nextWeek, result.session)
    }
}
