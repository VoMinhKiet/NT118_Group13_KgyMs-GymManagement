package com.kgyms.app.data.firebase

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.FirebaseDatabase
import com.kgyms.app.data.model.*
import com.kgyms.app.data.repository.IntakeRemoteHead
import com.kgyms.app.data.repository.NutritionIntakeRemote

/** Reuses Member connection, UID/token checks and connectivity without observing Workout Plan data. */
internal class NutritionIntakeFirebase private constructor(
    private val transport: NutritionRecordTransport,
    database: FirebaseDatabase,
    private val uid: String,
) : NutritionIntakeRemote {
    override val connected = transport.connected
    private val days = database.getReference("memberNutritionIntakes").child(uid).child("days")
    private val goal = database.getReference("memberNutritionGoals").child(uid)

    override fun start() = transport.start()
    override fun stop() = transport.stop()

    override fun observe(date: String?) = transport.observe(if (date == null) goal else days.child(IntakeKey(date, "_").date)) { snapshot ->
        if (date == null) {
            listOfNotNull(if (snapshot.exists()) decodeSnapshot(snapshot, IntakeKey.Goal) else null)
        } else {
            if (snapshot.exists() && !snapshot.hasChildren()) throw NutritionUnreadable()
            snapshot.children.map { row -> decodeSnapshot(row, IntakeKey(date, checkNotNull(row.key))) }
        }
    }

    private fun decodeSnapshot(snapshot: DataSnapshot, key: IntakeKey): IntakeRecord {
        @Suppress("UNCHECKED_CAST")
        val fields = snapshot.value as? Map<String, Any?> ?: throw NutritionUnreadable()
        return IntakeSyncCodec.decode(uid, key, fields)
    }

    override suspend fun fetch(key: IntakeKey): IntakeRemoteHead {
        val (record, etag) = transport.fetch(path(key)) { IntakeSyncCodec.decode(uid, key, it) }
        return IntakeRemoteHead(record, etag)
    }

    override suspend fun write(etag: String, record: IntakeRecord): Boolean {
        require(record.value.entry == null || record.value.entry.uid == uid)
        return transport.write(path(record.key), etag, IntakeSyncCodec.encode(record.key, record.revision, record.writeId, record.value))
    }

    private fun path(key: IntakeKey) = if (key.isGoal) "memberNutritionGoals/$uid"
        else "memberNutritionIntakes/$uid/days/${key.date}/${key.id}"

    companion object {
        fun production(context: Context, uid: String): NutritionIntakeFirebase? {
            val connection = PersonalPlanProductionConnection.open(context, uid, observePlanState = false) ?: return null
            val app = FirebaseApp.getApps(context).single { it.name == FirebaseApp.DEFAULT_APP_NAME }
            val database = FirebaseDatabase.getInstance(app, PersonalPlanProductionPolicy.DATABASE)
            return NutritionIntakeFirebase(NutritionRecordTransport(connection, uid), database, uid)
        }
    }
}
