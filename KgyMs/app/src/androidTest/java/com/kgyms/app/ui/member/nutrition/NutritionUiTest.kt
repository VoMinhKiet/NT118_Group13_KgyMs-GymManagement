package com.kgyms.app.ui.member.nutrition

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso
import com.kgyms.app.data.local.NutritionJournalPreferences
import com.kgyms.app.data.local.NutritionLocalStore
import com.kgyms.app.data.local.NutritionCalendarPreferences
import com.kgyms.app.data.model.*
import com.kgyms.app.data.repository.MemberAccountSession
import com.kgyms.app.data.repository.MemberProfileDataSource
import com.kgyms.app.data.repository.NutritionJournalStore
import com.kgyms.app.data.repository.NutritionRepository
import com.kgyms.app.data.repository.NutritionCalendarRepository
import com.kgyms.app.data.repository.NutritionCalendarStore
import com.kgyms.app.ui.member.LocalMemberAccount
import com.kgyms.app.ui.member.MemberAccountState
import com.kgyms.app.ui.member.MemberApp
import com.kgyms.app.ui.member.profile.ProfileAppearance
import com.kgyms.app.ui.theme.KgyMsTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.util.UUID
import java.util.Locale

class NutritionUiTest {
    @get:Rule val compose = createComposeRule()

    private val setup = NutritionSetup(NutritionGoal.MAINTAIN, NutritionActivity.LOW, NutritionDiet.REGULAR)
    private val uidA = "calendar-A-${UUID.randomUUID()}"
    private val uidB = "calendar-B-${UUID.randomUUID()}"
    private val monday get() = nutritionWeekStart(nutritionToday())
    private fun date(day: Int) = PlanDates.add(monday, day, "UTC")
    private val legacy = NutritionPlanData(setup, (0..6).associate { "$it:BREAKFAST" to "bf_oats" },
        NutritionMealCatalog.fingerprint(setup))

    @Test fun searchFilterReadRecipeChangeAndRemoveWithoutReconfiguring() {
        val store = MemoryJournal(NutritionJournal(legacy, pending = true))
        val repo = NutritionRepository(uidA, store, null, { true })
        val calendar = host(repo, dark = false, language = "en")
        compose.onNodeWithTag("nutrition_change_breakfast").performScrollTo().performClick()
        chooserItem("nutrition_selected_meal").assertTextContains("Selected:", substring = true)
        val search = compose.onNodeWithTag("nutrition_meal_search")
        search.performTextInput("zzzz")
        chooserItem("nutrition_no_matching_meals").assertIsDisplayed()
        search.performTextReplacement("pho ga")
        chooserItem("nutrition_filter_Vegetarian").performClick()
        chooserItem("nutrition_no_matching_meals").assertIsDisplayed()
        chooserItem("nutrition_filter_All").performClick()
        chooserItem("nutrition_choice_bf_pho_ga").performClick()
        compose.waitUntil(5_000) { calendar.state.value.data?.meals?.values?.any { it.mealId == "bf_pho_ga" } == true }
        assertMeal(MealSlot.BREAKFAST, "bf_pho_ga")
        compose.onNodeWithTag("nutrition_meal_feedback").assertDoesNotExist()

        compose.onNodeWithTag("nutrition_recipe_breakfast").performScrollTo().performClick()
        compose.onNodeWithTag("nutrition_meal_details").assertExists()
        compose.onNodeWithText("Preparation").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("nutrition_details_change").performScrollTo().performClick()
        chooserItem("nutrition_selected_meal").assertTextContains("Chicken pho", substring = true)
        chooserItem("nutrition_remove_meal").performClick()
        compose.onNodeWithTag("nutrition_confirm_remove").performClick()
        compose.waitUntil(5_000) { calendar.state.value.data?.meals?.size == 6 }
        compose.onNodeWithTag("nutrition_calendar_empty").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("nutrition_setup").assertDoesNotExist()
        assertEquals(legacy, store.value.plan)
    }

    @Test fun recipePortionPreviewScalesValuesWithoutChangingTheSavedMeal() {
        val store = MemoryJournal(NutritionJournal(legacy, pending = true))
        val repo = NutritionRepository(uidA, store, null, { true })
        host(repo, dark = false, language = "en")
        selectDay(0)
        val recipe = checkNotNull(NutritionMealCatalog.byId("bf_oats")?.recipe)
        val one = recipe.perServing
        fun energy(tag: String) = compose.onNode(hasTestTag("nutrition_energy") and hasAnyAncestor(hasTestTag(tag)))
        fun kcal(value: Double) = String.format(Locale.US, "≈ %.0f kcal", value)

        energy("nutrition_daily_totals").performScrollTo().assertTextEquals(kcal(one.kcal))
        compose.onNodeWithTag("nutrition_recipe_breakfast").performScrollTo().performClick()
        compose.onNodeWithTag("nutrition_portion_less").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithTag("nutrition_portion_more").performScrollTo().performTouchInput { click() }
        compose.onNodeWithTag("nutrition_portion_count").assertTextEquals("2")
        energy("nutrition_portion_totals").performScrollTo().assertTextEquals(kcal(one.kcal * 2))
        val firstIngredient = recipe.ingredients.first()
        val scaledGrams = String.format(Locale.US, "%.0f", firstIngredient.grams * 2 / recipe.servings)
        compose.onNodeWithText("• ${firstIngredient.en} — $scaledGrams g").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("nutrition_portion_less").performScrollTo().performClick()
        compose.onNodeWithTag("nutrition_portion_count").assertTextEquals("1")
        compose.onNodeWithText("Close").performScrollTo().performClick()

        energy("nutrition_daily_totals").performScrollTo().assertTextEquals(kcal(one.kcal))
        assertEquals(legacy, store.value.plan)
    }

    @Test fun searchStaysReachableAndCanResetFromNoResults() {
        val repo = NutritionRepository(uidA, MemoryJournal(NutritionJournal(legacy)), null, { true })
        host(repo, dark = false, language = "en")
        selectDay(0)
        compose.onNodeWithTag("nutrition_change_breakfast").performScrollTo().performClick()
        val lastMeal = NutritionMealCatalog.available(MealSlot.BREAKFAST, setup).last()
        chooserItem("nutrition_choice_${lastMeal.id}").assertIsDisplayed()
        val search = compose.onNodeWithTag("nutrition_meal_search")
        search.assertIsDisplayed().performTextReplacement("zzzz")
        chooserItem("nutrition_no_matching_meals").assertIsDisplayed()
        compose.onNodeWithTag("nutrition_clear_search").performClick()
        chooserItem("nutrition_choice_bf_oats").assertIsDisplayed()
        search.performTextReplacement("zzzz")
        chooserItem("nutrition_reset_search").performClick()
        search.assert(!hasText("zzzz"))
        chooserItem("nutrition_choice_bf_oats").assertIsDisplayed()
    }

    @Test fun narrowVietnameseLayoutKeepsMacrosAndDatesReachableWithLargeText() {
        val dayPlan = legacy.copy(meals = mapOf("0:BREAKFAST" to "bf_oats"))
        val repo = NutritionRepository(uidA, MemoryJournal(NutritionJournal(dayPlan)), null, { true })
        compose.setContent {
            LaunchedEffect(repo) { repo.load() }
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 1.6f), LocalNutritionRepository provides repo) {
                ProfileAppearance(true, "vi") {
                    Box(Modifier.width(320.dp).fillMaxHeight()) {
                        NutritionScreen(repo.uid, onBack = {}, onHome = {})
                    }
                }
            }
        }
        selectDay(0)
        listOf("Chất đạm", "Bột đường", "Chất béo").forEach {
            compose.onNodeWithText(it).performScrollTo().assertIsDisplayed()
        }
        selectDay(6)
        compose.onNodeWithTag("nutrition_day_6").assertIsSelected()
        compose.onNodeWithTag("nutrition_calendar_empty").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("nutrition_energy").assertDoesNotExist()
        compose.onNodeWithTag("nutrition_create_calendar").performScrollTo().assertIsDisplayed()
    }

    @Test fun applyingTheMealFromItsRecipeSavesTheChosenSlot() {
        val store = MemoryJournal(NutritionJournal(legacy, pending = true))
        val repo = NutritionRepository(uidA, store, null, { true })
        val calendar = host(repo, dark = false, language = "en")
        compose.onNodeWithTag("nutrition_day_0").performScrollTo().performClick()
        compose.onNodeWithTag("nutrition_change_breakfast").performScrollTo().performClick()
        val choiceTag = "nutrition_choice_bf_pho_ga"
        chooserItem(choiceTag)
        compose.onNodeWithTag("nutrition_preview_bf_pho_ga").performClick()
        compose.onNodeWithTag("nutrition_meal_details").assertExists()
        compose.onNodeWithTag("nutrition_details_change").performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals("The recipe's primary action must save the chosen dish", "bf_pho_ga",
            calendar.state.value.data?.meals?.get(DatedMealTarget(date(0), MealSlot.BREAKFAST))?.mealId)
        assertEquals(legacy, store.value.plan)
        compose.onNodeWithTag("nutrition_meal_chooser").assertDoesNotExist()
    }

    @Test fun oldWeeklyConflictIsResolvedBeforeImportInVietnameseDarkTheme() {
        val remotePlan = legacy.copy(meals = (0..6).associate { "$it:BREAKFAST" to "bf_pho_ga" })
        val remote = NutritionRemoteRecord(2, "a".repeat(32), 100, remotePlan)
        val store = MemoryJournal(NutritionJournal(legacy, pending = true, conflict = remote))
        val repo = NutritionRepository(uidA, store, null, { true })
        val calendar = host(repo, dark = true, language = "vi")
        compose.onNodeWithTag("nutrition_sync_conflict").performScrollTo().performClick()
        compose.onNodeWithText("Số bữa có món khác nhau: 7").assertExists()
        assertEquals(legacy, repo.view.value.plan)
        compose.onNodeWithTag("nutrition_sync_keep_cloud").performClick()
        compose.waitUntil(5_000) { repo.view.value.plan == remotePlan }
        compose.waitUntil(5_000) { calendar.state.value.data?.legacyImported == true }
        assertEquals("bf_pho_ga", calendar.state.value.data!!.on(date(0)).getValue(MealSlot.BREAKFAST).mealId)
        assertFalse(store.value.pending)
        assertNull(repo.view.value.cloudConflict)
    }

    @Test fun resolvingTheOldCloudVersionKeepsDatedEditsAndImportsOtherDays() {
        val cloudPlan = legacy.copy(meals = legacy.meals + ("0:BREAKFAST" to "bf_pho_ga"))
        val cloud = NutritionRemoteRecord(2, "a".repeat(32), 100, cloudPlan)
        val store = MemoryJournal(NutritionJournal(legacy, pending = true, conflict = cloud))
        val repo = NutritionRepository(uidA, store, null, { true })
        val calendar = host(repo, dark = false, language = "en")

        choose(0, MealSlot.BREAKFAST, "bf_pancake_yen_mach")
        assertMeal(MealSlot.BREAKFAST, "bf_pancake_yen_mach")
        compose.onNodeWithTag("nutrition_sync_conflict").performScrollTo().performClick()
        compose.onNodeWithTag("nutrition_sync_keep_cloud").performClick()
        compose.waitUntil(5_000) { repo.view.value.plan == cloudPlan }
        compose.waitUntil(5_000) { calendar.state.value.data?.legacyImported == true }
        assertMeal(MealSlot.BREAKFAST, "bf_pancake_yen_mach")
        selectDay(1)
        assertMeal(MealSlot.BREAKFAST, "bf_oats")
        compose.onNodeWithTag("nutrition_meal_feedback").assertDoesNotExist()
    }

    @Test fun datedPreviewOnlySavesOnConfirmationAndCanReplaceAndDeleteExactDates() {
        val first = "2027-01-04"
        val second = "2027-01-05"
        val repo = NutritionRepository(uidA, MemoryJournal(NutritionJournal(legacy.copy(meals = emptyMap()))), null, { true })
        val calendar = host(repo, false, "en", initialDate = first)
        fun tag(name: String) = compose.onNodeWithTag(name)
        tag("nutrition_calendar_empty").performScrollTo().assertIsDisplayed()
        tag("nutrition_week_toolbar").performTouchInput { swipeLeft() }
        tag("nutrition_week_range").assertTextContains("11/01/2027", substring = true)
        tag("nutrition_previous_week").performClick()
        tag("nutrition_day_0").assertIsSelected()
        tag("nutrition_create_calendar").performScrollTo().performClick()
        listOf("BREAKFAST", "DINNER", "SNACK").forEach { tag("nutrition_setup_slot_$it").performScrollTo().performClick() }
        tag("nutrition_save_setup").performScrollTo().performClick()
        tag("nutrition_calendar_preview").assertExists()
        assertTrue(calendar.state.value.data!!.meals.isEmpty())
        tag("nutrition_confirm_calendar").performClick()
        compose.waitUntil { calendar.state.value.data?.meals?.size == 1 }
        tag("nutrition_create_calendar").performScrollTo().performClick()
        listOf("BREAKFAST", "DINNER", "SNACK").forEach { tag("nutrition_setup_slot_$it").performScrollTo().performClick() }
        tag("nutrition_setup_to").performScrollTo().performClick()
        compose.onNode(hasText("5") and hasClickAction() and hasAnyAncestor(hasTestTag("nutrition_setup_date_picker"))).performClick()
        tag("nutrition_setup_date_confirm").performClick()
        tag("nutrition_save_setup").performScrollTo().performClick()
        tag("nutrition_preview_list").performScrollToNode(hasTestTag("nutrition_preview_${first}_LUNCH"))
        compose.onNode(hasTestTag("nutrition_change_lunch") and hasAnyAncestor(hasTestTag("nutrition_preview_${first}_LUNCH")))
            .performClick()
        chooserItem("nutrition_choice_lu_tofu").performClick()
        tag("nutrition_confirm_calendar").performClick()
        tag("nutrition_overlap_replace").assertIsDisplayed().performClick()
        compose.waitUntil { calendar.state.value.data?.meals?.size == 2 }
        assertEquals("lu_tofu", calendar.state.value.data!!.on(first).getValue(MealSlot.LUNCH).mealId)
        tag("nutrition_delete_range").performScrollTo().performClick()
        tag("nutrition_delete_calendar_confirm").performClick()
        compose.waitUntil { calendar.state.value.data?.meals?.size == 1 }
        assertTrue(calendar.state.value.data!!.on(first).isEmpty())
        assertTrue(MealSlot.LUNCH in calendar.state.value.data!!.on(second))
    }

    @Test fun realPreferencesImportLegacyOnceKeepItAndIsolateTheJournalByUid() = runBlocking<Unit> {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val uid = "nutrition-ui-" + UUID.randomUUID()
        val source = NutritionLocalStore(context, uid)
        assertTrue(source.save(legacy))
        val store = NutritionJournalPreferences(context, uid)
        assertEquals(NutritionJournal(legacy, pending = true), store.read())
        val edited = legacy.copy(meals = legacy.meals + ("0:BREAKFAST" to "bf_pho_ga"))
        val sent = NutritionPush(1, "b".repeat(32), edited)
        val queued = NutritionJournal(edited, pending = true, sent = sent)
        store.save(queued)

        assertEquals(queued, NutritionJournalPreferences(context, uid).read())
        assertEquals(legacy, source.read())
        assertEquals(NutritionJournal(), NutritionJournalPreferences(context, "other-$uid").read())
    }


    @Test fun homeAndBottomTabOpenTheSameSavedNutrition() {
        val uid = "nutrition-nav-" + UUID.randomUUID()
        val store = MemoryJournal(NutritionJournal(legacy, pending = true))
        val repo = NutritionRepository(uid, store, null, { true })
        val calendar = NutritionCalendarRepository(uid, NutritionCalendarPreferences(
            ApplicationProvider.getApplicationContext<Context>(), uid))
        runBlocking { calendar.load(nutritionToday(), legacy) }
        val profiles = object : MemberProfileDataSource {
            override suspend fun load(uid: String) = User(uid = uid)
            override suspend fun save(uid: String, edit: MemberProfileEdit) = error("Unexpected profile write")
        }
        compose.setContent {
            val scope = rememberCoroutineScope()
            val account = remember { MemberAccountState(MemberAccountSession(uid, profiles) { uid }, scope) }
            LaunchedEffect(repo) { repo.load() }
            CompositionLocalProvider(LocalMemberAccount provides account, LocalNutritionRepository provides repo,
                LocalNutritionCalendar provides calendar) {
                KgyMsTheme { MemberApp() }
            }
        }
        compose.onNodeWithTag("member_screen_home").performScrollToNode(hasTestTag("home_action_nutrition"))
        compose.onNodeWithTag("home_action_nutrition").performClick()
        compose.onNodeWithTag("member_tab_nutrition").assertIsSelected()
        compose.onNodeWithTag("nutrition_dashboard").performScrollToNode(hasTestTag("nutrition_open_meal_plan"))
        compose.onNodeWithTag("nutrition_open_meal_plan").performClick()
        compose.onNodeWithTag("nutrition_hub").assertIsDisplayed()
        choose(2, MealSlot.BREAKFAST, "bf_pho_ga")
        compose.onNodeWithTag("member_tab_plan").performClick()
        compose.onNodeWithTag("plan_nutrition").assertDoesNotExist()
        compose.onNodeWithTag("member_tab_nutrition").performClick()
        compose.onNodeWithTag("member_tab_nutrition").assertIsSelected()
        compose.onNodeWithTag("nutrition_dashboard").performScrollToNode(hasTestTag("nutrition_open_meal_plan"))
        compose.onNodeWithTag("nutrition_open_meal_plan").performClick()
        compose.onNodeWithTag("nutrition_hub").assertIsDisplayed()
        selectDay(2)
        compose.onNodeWithTag("nutrition_meal_name_breakfast").performScrollTo()
            .assert(hasText("Phở gà") or hasText("Chicken pho"))
        assertEquals("bf_pho_ga", calendar.state.value.data?.on(date(2))?.get(MealSlot.BREAKFAST)?.mealId)
    }


    @Test fun choosingWithTouchWritesAllSlotsOnTheCorrectDaysAndSurvivesReopening() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val uid = "nutrition-meals-" + UUID.randomUUID()
        val store = NutritionJournalPreferences(context, uid)
        val repo = NutritionRepository(uid, store, null, { true })
        assertTrue(NutritionLocalStore(context, uid).save(legacy))
        var visible by mutableStateOf(true)
        compose.setContent {
            LaunchedEffect(repo) { repo.load() }
            ProfileAppearance(false, "en") {
                CompositionLocalProvider(LocalNutritionRepository provides repo) {
                    if (visible) NutritionScreen(uid, onBack = {}, onHome = {})
                }
            }
        }
        data class Edit(val day: Int, val slot: MealSlot, val id: String)
        val edits = listOf(
            Edit(0, MealSlot.BREAKFAST, "bf_pho_ga"),
            Edit(2, MealSlot.LUNCH, "lu_com_bo_xao"),
            Edit(2, MealSlot.DINNER, "di_ca_hap_gung"),
            Edit(6, MealSlot.SNACK, "sn_sua_chua_granola"),
        )
        edits.forEach { (day, slot, meal) ->
            choose(day, slot, meal)
            assertMeal(slot, meal)
            compose.onNodeWithTag("nutrition_meal_feedback").assertDoesNotExist()
        }
        val expected = NutritionCalendar(monday).importLegacy(legacy).meals +
            edits.associate { DatedMealTarget(date(it.day), it.slot) to ScheduledMeal(it.id, setup) }
        assertEquals(expected, runBlocking { NutritionCalendarPreferences(context, uid).read() }?.meals)
        assertEquals(legacy, NutritionLocalStore(context, uid).read())

        compose.runOnIdle { visible = false }
        compose.onNodeWithTag("nutrition_hub").assertDoesNotExist()
        compose.runOnIdle { visible = true }
        edits.forEach { (day, slot, meal) ->
            selectDay(day)
            assertMeal(slot, meal)
        }
    }

    @Test fun localWriteFailureKeepsPickerOpenAndRetrySavesTheSameSlot() {
        val store = MemoryJournal(NutritionJournal(legacy, pending = true))
        val repo = NutritionRepository(uidA, store, null, { true })
        val datedStore = MemoryCalendar()
        val calendar = host(repo, dark = true, language = "en", store = datedStore)
        selectDay(1)
        compose.onNodeWithTag("nutrition_change_breakfast").performScrollTo().performClick()
        datedStore.failWrites = true
        chooserItem("nutrition_choice_bf_pho_ga").performTouchInput { click() }
        compose.onNodeWithTag("nutrition_meal_save_error").assertIsDisplayed()
        compose.onNodeWithTag("nutrition_meal_chooser").assertIsDisplayed()
        assertEquals("bf_oats", calendar.state.value.data?.on(date(1))?.get(MealSlot.BREAKFAST)?.mealId)
        datedStore.failWrites = false
        compose.onNodeWithTag("nutrition_meal_save_retry").performClick()
        compose.onNodeWithTag("nutrition_meal_chooser").assertDoesNotExist()
        assertMeal(MealSlot.BREAKFAST, "bf_pho_ga")
        assertEquals("bf_pho_ga", calendar.state.value.data?.on(date(1))?.get(MealSlot.BREAKFAST)?.mealId)
        assertEquals("bf_oats", store.value.plan?.meals?.get("0:BREAKFAST"))
    }

    @Test fun switchingUidDismissesPickerAndShowsOnlyTheNewOwnersMeals() {
        val repoA = NutritionRepository(uidA, MemoryJournal(NutritionJournal(legacy, pending = true)), null, { true })
        val bMeals = legacy.copy(meals = mapOf("0:BREAKFAST" to "bf_pancake_yen_mach"))
        val repoB = NutritionRepository(uidB, MemoryJournal(NutritionJournal(bMeals, pending = true)), null, { true })
        var owner by mutableStateOf(repoA)
        compose.setContent {
            val repository = owner
            LaunchedEffect(repository) { repository.load() }
            ProfileAppearance(false, "en") {
                CompositionLocalProvider(LocalNutritionRepository provides repository) {
                    NutritionScreen(repository.uid, onBack = {}, onHome = {})
                }
            }
        }
        choose(0, MealSlot.BREAKFAST, "bf_pho_ga")
        assertMeal(MealSlot.BREAKFAST, "bf_pho_ga")
        compose.onNodeWithTag("nutrition_change_breakfast").performScrollTo().performClick()
        compose.onNodeWithTag("nutrition_meal_chooser").assertExists()
        compose.runOnIdle { owner = repoB }
        compose.onNodeWithTag("nutrition_meal_chooser").assertDoesNotExist()
        selectDay(0)
        assertMeal(MealSlot.BREAKFAST, "bf_pancake_yen_mach")
        compose.runOnIdle { owner = repoA }
        selectDay(0)
        assertMeal(MealSlot.BREAKFAST, "bf_pho_ga")
    }

    private fun selectDay(day: Int) {
        compose.onNodeWithTag("nutrition_day_$day").performScrollTo().performClick()
    }

    private fun choose(day: Int, slot: MealSlot, meal: String) {
        selectDay(day)
        if (compose.onAllNodesWithTag("nutrition_calendar_empty").fetchSemanticsNodes().isNotEmpty()) {
            compose.onNodeWithTag("nutrition_manual_add").performScrollTo().performClick()
            compose.onNodeWithTag("nutrition_manual_${slot.name}").performClick()
        } else compose.onNodeWithTag("nutrition_change_${slot.name.lowercase()}").performScrollTo().performClick()
        chooserItem("nutrition_choice_$meal").performTouchInput { click() }
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodesWithTag("nutrition_meal_chooser").fetchSemanticsNodes().isEmpty()
        }
    }

    private fun assertMeal(slot: MealSlot, mealId: String) {
        compose.onNodeWithTag("nutrition_meal_name_${slot.name.lowercase()}").performScrollTo()
            .assertTextEquals(requireNotNull(NutritionMealCatalog.byId(mealId)).en).assertIsDisplayed()
    }

    private fun host(repo: NutritionRepository, dark: Boolean, language: String, store: MemoryCalendar = MemoryCalendar(),
        initialDate: String? = null): NutritionCalendarRepository {
        val calendar = NutritionCalendarRepository(repo.uid, store)
        compose.setContent {
            LaunchedEffect(repo) {
                repo.load()
                repo.view.collect { calendar.load(nutritionToday(), it.plan.takeUnless { _ -> it.cloudConflict != null }) }
            }
            ProfileAppearance(dark, language) {
                CompositionLocalProvider(LocalNutritionRepository provides repo, LocalNutritionCalendar provides calendar) {
                    NutritionScreen(repo.uid, onBack = {}, onHome = {}, initialDate = initialDate)
                }
            }
        }
        return calendar
    }

    private fun chooserItem(tag: String): SemanticsNodeInteraction {
        compose.onNodeWithTag("nutrition_meal_options").performScrollToNode(hasTestTag(tag))
        return compose.onNodeWithTag(tag)
    }

    private class MemoryJournal(@Volatile var value: NutritionJournal) : NutritionJournalStore {
        override suspend fun read() = value
        override suspend fun save(value: NutritionJournal) { this.value = value }
    }

    private class MemoryCalendar : NutritionCalendarStore {
        @Volatile private var value: NutritionCalendar? = null
        @Volatile var failWrites = false
        override suspend fun read() = value
        override suspend fun write(expected: NutritionCalendar?, value: NutritionCalendar) {
            check(!failWrites) { "Simulated local write failure" }
            check(this.value == expected)
            this.value = value
        }
    }
}
