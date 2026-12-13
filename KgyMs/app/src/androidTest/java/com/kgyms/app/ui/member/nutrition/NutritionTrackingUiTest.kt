package com.kgyms.app.ui.member.nutrition

import android.content.Context
import android.util.AtomicFile
import androidx.test.core.app.ApplicationProvider
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.kgyms.app.data.local.LocalNutritionIntakeStore
import com.kgyms.app.data.local.NutritionCalendarPreferences
import com.kgyms.app.data.model.*
import com.kgyms.app.data.repository.NutritionIntakeRepository
import com.kgyms.app.data.repository.NutritionIntakeStore
import com.kgyms.app.data.repository.NutritionCalendarRepository
import com.kgyms.app.ui.member.profile.MemberShellAppearance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import kotlinx.coroutines.runBlocking
import java.util.UUID
import java.util.TimeZone
import java.io.File

class NutritionTrackingUiTest {
    @get:Rule val compose = createComposeRule()

    @Test fun compactDashboardCanSearchLogEditAndRemoveFood() {
        val repo = fixture()
        compose.setContent {
            MemberShellAppearance(false, "vi") {
                Box(Modifier.requiredWidth(320.dp).fillMaxHeight()) {
                    MemberNutritionTab("fixture", 0, {}, {}, intake = repo)
                }
            }
        }
        MealSlot.entries.forEach { slot ->
            val card = "nutrition_meal_${slot.name}"
            scroll(card)
            tag(card).assert(hasAnyDescendant(hasText("Chưa ghi nhận")))
        }
        scroll("nutrition_add_LUNCH")
        tag("nutrition_add_LUNCH").performClick()
        tag("nutrition_food_search").performTextInput("uc ga")
        tag("nutrition_group_MEAT_FISH").performClick().assertIsSelected()
        tag("nutrition_food_fdc:171477").performClick()
        tag("nutrition_portion_input").performScrollTo().performTextReplacement("150")
        tag("nutrition_food_add").performClick()
        compose.waitUntil { repo.state.value.data?.entries?.size == 1 }
        tag("nutrition_confirm_slot_LUNCH").assertDoesNotExist()
        val row = requireNotNull(repo.state.value.data).entries.single()
        assertEquals(MealSlot.LUNCH, row.slot)
        assertEquals(150.0, row.quantity, 0.0)
        scroll("nutrition_logged_kcal")
        tag("nutrition_logged_kcal").assertTextEquals("248")
        scroll("nutrition_entry_${row.id}")
        tag("nutrition_entry_${row.id}").performClick()
        tag("nutrition_portion_input").performTextReplacement("100")
        tag("nutrition_intake_confirm").performClick()
        compose.waitUntil { repo.state.value.data?.entries?.singleOrNull()?.quantity == 100.0 }
        scroll("nutrition_logged_kcal")
        tag("nutrition_logged_kcal").assertTextEquals("165")
        scroll("nutrition_entry_${row.id}")
        tag("nutrition_entry_${row.id}").performClick()
        tag("nutrition_delete_entry").performClick()
        tag("nutrition_delete_confirm").performClick()
        compose.waitUntil { repo.state.value.data?.entries?.isEmpty() == true }
        scroll("nutrition_logged_kcal")
        tag("nutrition_logged_kcal").assertTextEquals("0")
        scroll("nutrition_meal_LUNCH")
        tag("nutrition_meal_LUNCH").assert(hasAnyDescendant(hasText("Chưa ghi nhận")))
    }

    @Test fun allMealButtonsKeepContextAndGeneralSearchStillAsksForMeal() {
        val repo = fixture()
        val restoration = StateRestorationTester(compose)
        val today = PlanDates.date(System.currentTimeMillis(), TimeZone.getDefault().id)
        restoration.setContent {
            MemberShellAppearance(false, "vi") { MemberNutritionTab("fixture", 0, {}, {}, intake = repo) }
        }
        MealSlot.entries.forEachIndexed { index, slot ->
            scroll("nutrition_add_${slot.name}")
            tag("nutrition_add_${slot.name}").performClick()
            openChicken()
            tag("nutrition_food_detail_back").performClick()
            tag("nutrition_food_fdc:171477").performClick()
            if (index == 0) restoration.emulateSavedInstanceStateRestore()
            tag("nutrition_log_destination").assertTextContains(slot.vi, substring = true)
            tag("nutrition_food_add").performClick()
            compose.waitUntil { repo.state.value.data?.entries?.size == index + 1 }
            tag("nutrition_intake_confirm").assertDoesNotExist()
            tag("nutrition_dashboard").assertExists()
            assertEquals(today, repo.state.value.data!!.entries.single { it.slot == slot }.date)
        }

        scroll("nutrition_add_DINNER")
        tag("nutrition_add_DINNER").performClick()
        openChicken()
        tag("nutrition_food_detail_back").performClick()
        tag("nutrition_library_back").performClick()
        scroll("nutrition_open_library")
        tag("nutrition_open_library").performClick()
        openChicken()
        tag("nutrition_log_destination").assertDoesNotExist()
        tag("nutrition_food_add").performClick()
        tag("nutrition_confirm_slot_BREAKFAST").performClick().assertIsSelected()
        tag("nutrition_intake_confirm").performClick()
        compose.waitUntil { repo.state.value.data?.entries?.size == 5 }
        assertEquals(2, repo.state.value.data!!.on(today).count { it.slot == MealSlot.BREAKFAST })
    }

    @Test fun plannedMealSuggestionTracksDurableDiaryAndStaysSeparateWhenMenuChanges() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val uid = "planned-intake-${UUID.randomUUID()}"
        var repo by mutableStateOf(NutritionIntakeRepository(uid, LocalNutritionIntakeStore(context)))
        val today = PlanDates.date(System.currentTimeMillis(), TimeZone.getDefault().id)
        val target = DatedMealTarget(today, MealSlot.LUNCH)
        val setup = NutritionSetup(NutritionGoal.MAINTAIN, NutritionActivity.MODERATE, NutritionDiet.REGULAR)
        val menu = NutritionCalendarRepository(uid, NutritionCalendarPreferences(context, uid))
        runBlocking {
            menu.load(today, null)
            assertTrue(menu.edit(target, ScheduledMeal("lu_chicken", setup)))
        }
        compose.setContent {
            MemberShellAppearance(false, "vi") {
                CompositionLocalProvider(LocalNutritionCalendar provides menu) {
                    MemberNutritionTab(uid, 0, {}, {}, intake = repo)
                }
            }
        }
        val source = PlannedMealIntake(today, MealSlot.LUNCH, "lu_chicken")
        scroll("nutrition_log_planned_LUNCH")
        tag("nutrition_log_planned_LUNCH").performClick()
        compose.waitUntil { repo.state.value.data?.entries?.size == 1 }
        val recorded = repo.state.value.data!!.entries.single()
        assertTrue(source.matches(recorded))
        assertEquals(1.0, recorded.quantity, 0.0)
        scroll("nutrition_meal_LUNCH")
        tag("nutrition_planned_LUNCH").assertDoesNotExist()

        compose.runOnIdle { repo = NutritionIntakeRepository(uid, LocalNutritionIntakeStore(context)) }
        compose.waitUntil { repo.state.value.data?.entries?.size == 1 }
        scroll("nutrition_entry_${recorded.id}")
        tag("nutrition_planned_LUNCH").assertDoesNotExist()

        runBlocking { assertTrue(menu.edit(target, ScheduledMeal("lu_tofu", setup))) }
        scroll("nutrition_planned_LUNCH")
        tag("nutrition_planned_LUNCH").assert(hasAnyDescendant(hasText("Cơm đậu hũ sốt nấm")))
        assertEquals(recorded, repo.state.value.data!!.entries.single())
        runBlocking { assertTrue(menu.edit(target, ScheduledMeal("lu_chicken", setup))) }
        scroll("nutrition_entry_${recorded.id}")
        tag("nutrition_entry_${recorded.id}").performClick()
        tag("nutrition_delete_entry").performClick()
        tag("nutrition_delete_confirm").performClick()
        compose.waitUntil { repo.state.value.data?.entries?.isEmpty() == true }
        scroll("nutrition_log_planned_LUNCH")
        tag("nutrition_log_planned_LUNCH").assertIsDisplayed()
        assertEquals("lu_chicken", menu.state.value.data!!.meals.getValue(target).mealId)
    }

    @Test fun addingFromALogOnAnotherDateReturnsToThatDate() {
        val repo = fixture()
        val today = PlanDates.date(System.currentTimeMillis(), TimeZone.getDefault().id)
        val date = PlanDates.add(today, if (today.endsWith("-01")) 1 else -1, "UTC")
        compose.setContent {
            MemberShellAppearance(false, "vi") { MemberNutritionTab("fixture", 0, {}, {}, intake = repo) }
        }
        tag("nutrition_pick_date").performClick()
        compose.onNode(hasText(date.takeLast(2).toInt().toString()) and hasClickAction() and
            hasAnyAncestor(hasTestTag("nutrition_date_picker"))).performClick()
        tag("nutrition_date_confirm").performClick()
        tag("nutrition_dashboard_date").assertTextEquals(PlanDates.display(date))
        scroll("nutrition_add_SNACK")
        tag("nutrition_add_SNACK").performClick()
        openChicken()
        tag("nutrition_food_add").performClick()
        compose.waitUntil { repo.state.value.data?.on(date)?.size == 1 }
        scroll("nutrition_dashboard_date")
        tag("nutrition_dashboard_date").assertTextEquals(PlanDates.display(date))
        assertTrue(repo.state.value.data!!.on(today).isEmpty())
    }

    private fun openChicken() {
        tag("nutrition_food_search").performTextInput("uc ga")
        tag("nutrition_food_fdc:171477").performClick()
    }

    @Test fun darkDetailRestoresPortionAndBackPreservesSearchWithoutLogging() {
        val repo = fixture()
        val restoration = StateRestorationTester(compose)
        restoration.setContent {
            MemberShellAppearance(true, "vi") { MemberNutritionTab("fixture", 0, {}, {}, intake = repo) }
        }
        tag("nutrition_open_library").performClick()
        tag("nutrition_food_search").performTextInput("yen mach kho")
        tag("nutrition_food_fdc:173904").performClick()
        tag("nutrition_portion_input").performScrollTo().performTextReplacement("200")
        restoration.emulateSavedInstanceStateRestore()
        tag("nutrition_portion_input").performScrollTo().assertTextContains("200")
        tag("nutrition_food_detail_back").performClick()
        tag("nutrition_food_search").assertTextContains("yen mach kho")
        assertTrue(repo.state.value.data!!.entries.isEmpty())
    }

    @Test fun supplementalNutrientsAndUsdaSourceOpenInComparison() {
        val salmon = checkNotNull(NutritionFoodCatalog.find("fdc:175168"))
        compose.setContent {
            MemberShellAppearance(false, "vi") {
                NutritionAppearance {
                    NutritionFoodDetails(salmon, canLog = false, onBack = {}, onAdd = {})
                }
            }
        }
        tag("nutrition_supplement_VITAMIN_B12").assertDoesNotExist()
        tag("nutrition_portion_input").performScrollTo().performTextReplacement("150")
        tag("nutrition_compare_toggle").performScrollTo().performClick()
        tag("nutrition_supplement_VITAMIN_B12").performScrollTo()
            .assert(hasAnyDescendant(hasText("4,2 µg")))
        compose.onNodeWithText("FDC 175168 ↗").performScrollTo().assertIsDisplayed()
    }

    @Test fun localFileRoundTripPreservesSnapshotAndSeparatesAccounts() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val uid = "intake-test-${UUID.randomUUID()}"
        val repo = NutritionIntakeRepository(uid, LocalNutritionIntakeStore(context))
        val food = checkNotNull(NutritionFoodCatalog.find("fdc:171477"))
        val entry = NutritionIntakeEntry.fromFood("one", uid, "2026-12-11", MealSlot.LUNCH, food, 150.0)
        repo.load()
        assertTrue(repo.setGoal(1900))
        assertTrue(repo.add(entry))
        val restarted = NutritionIntakeRepository(uid, LocalNutritionIntakeStore(context))
        restarted.load()
        assertEquals(listOf(entry), restarted.state.value.data!!.entries)
        assertEquals(1900, restarted.state.value.data!!.energyGoal)
        val another = NutritionIntakeRepository("other-$uid", LocalNutritionIntakeStore(context))
        another.load()
        assertEquals(NutritionIntake(), another.state.value.data)
    }

    @Test fun legacyFileIsPreservedAndItsPendingWriteIdsSurviveProcessRecreation() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val uid = "legacy-intake-test-${UUID.randomUUID()}"
        val directory = context.noBackupFilesDir
        val key = memberAccountKey(uid)
        val legacy = File(directory, "nutrition_intake_$key.json")
        val sync = AtomicFile(File(directory, "nutrition_intake_sync_$key.json"))
        val original = """{"version":1,"account":"$key","energyGoal":1900,"entries":[{"id":"old","date":"2026-12-11","slot":"LUNCH","foodId":"fdc:171477","vi":"Ức gà","en":"Chicken","portion":"GRAMS","quantity":150,"referenceQuantity":100,"amounts":{"ENERGY":154}}]}"""
        legacy.writeText(original)
        try {
            val first = LocalNutritionIntakeStore(context).read(uid)
            val restarted = LocalNutritionIntakeStore(context).read(uid)
            assertEquals(first, restarted)
            assertEquals(2, restarted.pending.size)
            assertEquals(231.0, restarted.visible().entries.single().nutrition[com.kgyms.app.data.model.FoodNutrient.ENERGY]!!, 0.0)
            assertEquals(original, legacy.readText())
        } finally {
            sync.delete()
            legacy.delete()
        }
    }

    private fun tag(name: String) = compose.onNodeWithTag(name)
    private fun scroll(name: String) = tag("nutrition_dashboard").performScrollToNode(hasTestTag(name))

    private fun fixture() = NutritionIntakeRepository("fixture", object : NutritionIntakeStore {
        private var saved = IntakeJournal()
        override suspend fun read(uid: String) = saved
        override suspend fun write(uid: String, data: IntakeJournal) { saved = data }
    })
}
