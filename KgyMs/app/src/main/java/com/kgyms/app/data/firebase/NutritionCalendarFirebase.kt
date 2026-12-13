package com.kgyms.app.data.firebase

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.database.FirebaseDatabase
import com.kgyms.app.data.model.*
import com.kgyms.app.data.repository.NutritionCalendarRemote

internal class NutritionCalendarFirebase private constructor(
    private val transport: NutritionRecordTransport,
    database: FirebaseDatabase,
    private val uid: String,
) : NutritionCalendarRemote {
    override val connected = transport.connected
    private val root = "memberNutritionCalendar/$uid/days"
    private val days = database.getReference(root)

    override fun start() = transport.start()
    override fun stop() = transport.stop()

    override fun observeWeek(monday: String) =
        transport.observe(days.orderByKey().startAt(monday).endAt(PlanDates.add(monday, 6, "UTC")).limitToFirst(7)) { snapshot ->
            if (snapshot.exists() && !snapshot.hasChildren()) throw NutritionUnreadable()
            snapshot.children.flatMap { day ->
                if (!day.hasChildren()) throw NutritionUnreadable()
                day.children.map { row ->
                    try {
                        val target = DatedMealTarget(checkNotNull(day.key), MealSlot.valueOf(checkNotNull(row.key)))
                        @Suppress("UNCHECKED_CAST")
                        val fields = row.value as? Map<String, Any?> ?: throw NutritionUnreadable()
                        CalendarMealCodec.decode(target, fields)
                    } catch (_: Exception) {
                        throw NutritionUnreadable()
                    }
                }
            }
        }

    override suspend fun fetch(target: DatedMealTarget) =
        transport.fetch(path(target)) { CalendarMealCodec.decode(target, it) }

    override suspend fun readWeek(monday: String): List<CalendarMealRecord> {
        val days = transport.readWeek(root, monday, PlanDates.add(monday, 6, "UTC")).orEmpty()
        return days.flatMap { (date, raw) ->
            val meals = raw as? Map<*, *> ?: throw NutritionUnreadable()
            meals.map { (slot, value) ->
                @Suppress("UNCHECKED_CAST")
                val fields = value as? Map<String, Any?> ?: throw NutritionUnreadable()
                CalendarMealCodec.decode(DatedMealTarget(date, MealSlot.valueOf(slot as String)), fields)
            }
        }
    }

    override suspend fun write(etag: String, record: CalendarMealRecord) =
        transport.write(path(record.target), etag, CalendarMealCodec.encode(record))

    private fun path(target: DatedMealTarget): String {
        PlanDates.pickerMillis(target.date)
        return "$root/${target.date}/${target.slot.name}"
    }

    companion object {
        fun production(context: Context, uid: String): NutritionCalendarFirebase? {
            val connection = PersonalPlanProductionConnection.open(context, uid, observePlanState = false) ?: return null
            val app = FirebaseApp.getApps(context).single { it.name == FirebaseApp.DEFAULT_APP_NAME }
            val database = FirebaseDatabase.getInstance(app, PersonalPlanProductionPolicy.DATABASE)
            return NutritionCalendarFirebase(NutritionRecordTransport(connection, uid), database, uid)
        }
    }
}
