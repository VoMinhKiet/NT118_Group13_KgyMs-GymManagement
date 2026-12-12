package com.kgyms.app.data.local

import android.content.Context
import com.kgyms.app.data.model.*
import com.kgyms.app.data.repository.NutritionCalendarStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

internal class NutritionCalendarPreferences(context: Context, uid: String) : NutritionCalendarStore {
    private val prefs = context.applicationContext.getSharedPreferences(
        "kgyms_nutrition_calendar_${memberAccountKey(uid)}", Context.MODE_PRIVATE,
    )

    override suspend fun read(): NutritionCalendar? = withContext(Dispatchers.IO) {
        val raw = prefs.getString("calendar", null) ?: return@withContext null
        val json = JSONObject(raw)
        require(json.getInt("version") == 1)
        val monday = json.getString("migrationMonday")
        require(nutritionWeekStart(monday) == monday)
        val meals = json.getJSONObject("meals")
        val excluded = json.getJSONObject("excluded")
        NutritionCalendar(
            migrationMonday = monday,
            legacyImported = json.getBoolean("legacyImported"),
            excludedFromImport = excluded.keys().asSequence().map(::target).toSet(),
            meals = meals.keys().asSequence().associate { key ->
                val target = target(key)
                val row = meals.getJSONObject(key)
                val id = row.getString("mealId")
                require(NutritionMealCatalog.byId(id)?.slot == target.slot)
                target to ScheduledMeal(id, setup(row))
            },
            lastSetup = json.optJSONObject("lastSetup")?.let(::setup),
        )
    }

    override suspend fun write(value: NutritionCalendar) = withContext(Dispatchers.IO) {
        val meals = JSONObject()
        value.meals.forEach { (target, meal) -> meals.put(key(target), fields(meal.setup).put("mealId", meal.mealId)) }
        val excluded = JSONObject()
        value.excludedFromImport.forEach { excluded.put(key(it), true) }
        val json = JSONObject().put("version", 1).put("migrationMonday", value.migrationMonday)
            .put("legacyImported", value.legacyImported).put("meals", meals).put("excluded", excluded)
        value.lastSetup?.let { json.put("lastSetup", fields(it)) }
        check(prefs.edit().putString("calendar", json.toString()).commit())
    }

    private fun key(target: DatedMealTarget) = "${target.date}:${target.slot.name}"

    private fun target(key: String): DatedMealTarget {
        val date = key.substringBefore(':')
        PlanDates.pickerMillis(date)
        return DatedMealTarget(date, MealSlot.valueOf(key.substringAfter(':')))
    }

    private fun fields(value: NutritionSetup) = JSONObject().put("goal", value.goal.name)
        .put("activity", value.activity.name).put("diet", value.diet.name)

    private fun setup(json: JSONObject) = NutritionSetup(NutritionGoal.valueOf(json.getString("goal")),
        NutritionActivity.valueOf(json.getString("activity")), NutritionDiet.valueOf(json.getString("diet")))
}
