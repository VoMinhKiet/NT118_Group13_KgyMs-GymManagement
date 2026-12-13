package com.kgyms.app.data.local

import android.content.Context
import com.kgyms.app.data.model.*
import com.kgyms.app.data.repository.NutritionCalendarStore
import com.kgyms.app.data.repository.NutritionCalendarStoreChanged
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.json.JSONArray

internal class NutritionCalendarPreferences(context: Context, uid: String) : NutritionCalendarStore {
    private companion object { val diskLock = Mutex() }
    private val prefs = context.applicationContext.getSharedPreferences(
        "kgyms_nutrition_calendar_${memberAccountKey(uid)}", Context.MODE_PRIVATE,
    )

    override suspend fun read(): NutritionCalendar? = withContext(Dispatchers.IO) { diskLock.withLock { readStored() } }

    private fun readStored(): NutritionCalendar? {
        val raw = prefs.getString("calendar", null) ?: return null
        val json = JSONObject(raw)
        val version = json.getInt("version")
        require(version == 1 || version == 2)
        val monday = json.getString("migrationMonday")
        require(nutritionWeekStart(monday) == monday)
        val meals = json.getJSONObject("meals")
        val excluded = json.getJSONObject("excluded")
        return NutritionCalendar(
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
            sync = if (version == 2) journal(json.getJSONObject("sync")) else null,
        ).also { require(it.sync == null || it.sync.visible() == it.meals) }
    }

    override suspend fun write(expected: NutritionCalendar?, value: NutritionCalendar) = withContext(Dispatchers.IO) {
        diskLock.withLock {
            val current = readStored()
            if (current != expected) throw NutritionCalendarStoreChanged(current)
            writeStored(value)
        }
    }

    private fun writeStored(value: NutritionCalendar) {
        val meals = JSONObject()
        value.meals.forEach { (target, meal) -> meals.put(key(target), fields(meal.setup).put("mealId", meal.mealId)) }
        val excluded = JSONObject()
        value.excludedFromImport.forEach { excluded.put(key(it), true) }
        val json = JSONObject().put("version", if (value.sync == null) 1 else 2).put("migrationMonday", value.migrationMonday)
            .put("legacyImported", value.legacyImported).put("meals", meals).put("excluded", excluded)
        value.lastSetup?.let { json.put("lastSetup", fields(it)) }
        value.sync?.let { sync ->
            val confirmed = JSONObject()
            sync.confirmed.forEach { (target, row) -> confirmed.put(key(target), JSONObject(CalendarMealCodec.encode(row))) }
            json.put("sync", JSONObject().put("confirmed", confirmed)
                .put("pending", writes(sync.pending)).put("conflicts", writes(sync.conflicts.values)))
        }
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

    private fun writes(values: Collection<CalendarMealWrite>) = JSONArray().apply {
        values.forEach { put(JSONObject(CalendarMealCodec.encode(it.record())).put("target", key(it.target))) }
    }

    private fun journal(json: JSONObject): CalendarMealJournal {
        val saved = json.getJSONObject("confirmed")
        fun readWrites(name: String): List<CalendarMealWrite> {
            val rows = json.getJSONArray(name)
            return List(rows.length()) { index ->
                val row = rows.getJSONObject(index)
                val decoded = CalendarMealCodec.decode(target(row.getString("target")), row.nutritionFields() - "target")
                CalendarMealWrite(decoded.target, decoded.revision - 1, decoded.writeId, decoded.meal)
            }
        }
        return CalendarMealJournal(saved.keys().asSequence().associate { key ->
            val target = target(key)
            target to CalendarMealCodec.decode(target, saved.getJSONObject(key).nutritionFields())
        }, readWrites("pending"), readWrites("conflicts").associateBy { it.target })
    }
}
