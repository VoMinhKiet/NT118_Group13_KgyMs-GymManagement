package com.kgyms.app.data.firebase

import android.content.Context
import android.net.Uri
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import com.kgyms.app.data.local.nutritionFields
import com.kgyms.app.data.model.*
import com.kgyms.app.data.repository.IntakeRemoteHead
import com.kgyms.app.data.repository.NutritionIntakeRemote
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Reuses Member connection, UID/token checks and connectivity without observing Workout Plan data. */
internal class NutritionIntakeFirebase private constructor(
    private val connection: PersonalPlanProductionConnection,
    database: FirebaseDatabase,
    private val uid: String,
) : NutritionIntakeRemote {
    override val connected = connection.available
    private val days = database.getReference("memberNutritionIntakes").child(uid).child("days")
    private val goal = database.getReference("memberNutritionGoals").child(uid)
    private val requestLock = Any()
    private var inFlight: HttpURLConnection? = null

    override fun start() = connection.start()

    override fun stop() {
        connection.stop()
        synchronized(requestLock) { inFlight?.disconnect() }
    }

    override fun observe(date: String?) = callbackFlow {
        connection.guard(uid)
        val reference = if (date == null) goal else days.child(IntakeKey(date, "_").date)
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) { trySend(snapshot) }
            override fun onCancelled(error: DatabaseError) {
                close(if (error.code == DatabaseError.PERMISSION_DENIED) NutritionDenied() else NutritionOffline())
            }
        }
        reference.addValueEventListener(listener)
        awaitClose { reference.removeEventListener(listener) }
    }.buffer(Channel.CONFLATED).map { snapshot ->
        withContext(Dispatchers.Default) {
            connection.guard(uid)
            if (date == null) {
                listOfNotNull(if (snapshot.exists()) decodeSnapshot(snapshot, IntakeKey.Goal) else null)
            } else {
                if (snapshot.exists() && !snapshot.hasChildren()) throw NutritionUnreadable()
                snapshot.children.map { row -> decodeSnapshot(row, IntakeKey(date, checkNotNull(row.key))) }
            }
        }
    }

    private fun decodeSnapshot(snapshot: DataSnapshot, key: IntakeKey): IntakeRecord {
        @Suppress("UNCHECKED_CAST")
        val fields = snapshot.value as? Map<String, Any?> ?: throw NutritionUnreadable()
        return IntakeSyncCodec.decode(uid, key, fields)
    }

    override suspend fun fetch(key: IntakeKey): IntakeRemoteHead = request(key) { call ->
        call.setRequestProperty("X-Firebase-ETag", "true")
        requireSuccess(call.responseCode)
        val etag = call.getHeaderField("ETag")?.takeIf { it.isNotBlank() } ?: throw NutritionUnreadable()
        val raw = call.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
            val result = StringBuilder()
            val buffer = CharArray(1024)
            while (true) {
                val size = reader.read(buffer)
                if (size < 0) break
                if (result.length + size > 8192) throw NutritionUnreadable()
                result.append(buffer, 0, size)
            }
            result.toString().trim()
        }
        val value = if (raw == "null") null else try {
            IntakeSyncCodec.decode(uid, key, JSONObject(raw).nutritionFields())
        } catch (_: Exception) {
            throw NutritionUnreadable()
        }
        IntakeRemoteHead(value, etag)
    }

    override suspend fun write(etag: String, record: IntakeRecord): Boolean = request(record.key) { call ->
        require(record.value.entry == null || record.value.entry.uid == uid)
        val body = JSONObject(IntakeSyncCodec.encode(record.key, record.revision, record.writeId, record.value))
            .toString().toByteArray(Charsets.UTF_8)
        call.requestMethod = "PUT"
        call.doOutput = true
        call.setRequestProperty("If-Match", etag)
        call.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
        call.setFixedLengthStreamingMode(body.size)
        connection.guard(uid)
        call.outputStream.use { it.write(body) }
        val code = call.responseCode
        if (code == 412) false else {
            requireSuccess(code)
            true
        }
    }

    private suspend fun <T> request(key: IntakeKey, operation: (HttpURLConnection) -> T): T {
        val token = try {
            connection.token(uid)
        } catch (_: FirebaseNetworkException) {
            throw NutritionOffline()
        } catch (_: PersonalPlanOffline) {
            throw NutritionOffline()
        }
        val path = if (key.isGoal) "memberNutritionGoals/$uid"
            else "memberNutritionIntakes/$uid/days/${key.date}/${key.id}"
        return withContext(Dispatchers.IO) {
            val root = PersonalPlanProductionPolicy.DATABASE
            val call = URL("$root/$path.json?auth=${Uri.encode(token)}").openConnection() as HttpURLConnection
            call.instanceFollowRedirects = false
            call.useCaches = false
            call.connectTimeout = 8_000
            call.readTimeout = 10_000
            try {
                synchronized(requestLock) {
                    connection.guard(uid)
                    inFlight = call
                }
                operation(call).also { connection.guard(uid) }
            } catch (_: IOException) {
                throw NutritionOffline()
            } catch (_: PersonalPlanOffline) {
                throw NutritionOffline()
            } finally {
                synchronized(requestLock) { if (inFlight === call) inFlight = null }
                call.disconnect()
            }
        }
    }

    private fun requireSuccess(code: Int) {
        when (code) {
            200 -> Unit
            401, 403 -> throw NutritionDenied()
            408, 429, in 500..599 -> throw NutritionOffline()
            else -> throw NutritionUnreadable()
        }
    }

    companion object {
        fun production(context: Context, uid: String): NutritionIntakeFirebase? {
            val connection = PersonalPlanProductionConnection.open(context, uid, observePlanState = false) ?: return null
            val app = FirebaseApp.getApps(context).single { it.name == FirebaseApp.DEFAULT_APP_NAME }
            val database = FirebaseDatabase.getInstance(app, PersonalPlanProductionPolicy.DATABASE)
            return NutritionIntakeFirebase(connection, database, uid)
        }
    }
}
