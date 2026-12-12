package com.kgyms.app.ui.member.nutrition

import android.content.Context
import android.util.AtomicFile
import androidx.test.core.app.ApplicationProvider
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.kgyms.app.data.local.LocalNutritionIntakeStore
import com.kgyms.app.data.model.MealSlot
import com.kgyms.app.data.model.IntakeJournal
import com.kgyms.app.data.model.NutritionFoodCatalog
import com.kgyms.app.data.model.NutritionIntakeEntry
import com.kgyms.app.data.model.NutritionIntake
import com.kgyms.app.data.model.memberAccountKey
import com.kgyms.app.data.repository.NutritionIntakeRepository
import com.kgyms.app.data.repository.NutritionIntakeStore
import com.kgyms.app.ui.member.profile.MemberShellAppearance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import kotlinx.coroutines.runBlocking
import java.util.UUID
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
        tag("nutrition_confirm_slot_LUNCH").assertIsSelected()
        tag("nutrition_intake_confirm").performClick()
        compose.waitUntil { repo.state.value.data?.entries?.size == 1 }
        val row = requireNotNull(repo.state.value.data).entries.single()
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
