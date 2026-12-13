package com.kgyms.app.data.firebase

import android.net.Uri
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.Query
import com.google.firebase.database.ValueEventListener
import com.kgyms.app.data.local.nutritionFields
import com.kgyms.app.data.model.NutritionDenied
import com.kgyms.app.data.model.NutritionOffline
import com.kgyms.app.data.model.NutritionUnreadable
import com.kgyms.app.data.model.PersonalPlanOffline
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

/** Shared RTDB listener and conditional per-record REST transport for Member nutrition. */
internal class NutritionRecordTransport(
    private val connection: PersonalPlanProductionConnection,
    private val uid: String,
) {
    val connected = connection.available
    private val requestLock = Any()
    private val inFlight = mutableSetOf<HttpURLConnection>()

    fun start() = connection.start()

    fun stop() {
        connection.stop()
        synchronized(requestLock) { inFlight.forEach { it.disconnect() } }
    }

    fun <T> observe(reference: Query, decode: (DataSnapshot) -> T) = callbackFlow {
        connection.guard(uid)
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
            decode(snapshot)
        }
    }

    suspend fun <T> fetch(path: String, decode: (Map<String, Any?>) -> T): Pair<T?, String> = request(path) { call ->
        call.setRequestProperty("X-Firebase-ETag", "true")
        requireSuccess(call.responseCode)
        val etag = call.getHeaderField("ETag")?.takeIf { it.isNotBlank() } ?: throw NutritionUnreadable()
        val value = readObject(call, 8192)?.let(decode)
        value to etag
    }

    suspend fun readWeek(path: String, from: String, to: String): Map<String, Any?>? {
        val query = "&orderBy=%22%24key%22&startAt=${Uri.encode(JSONObject.quote(from))}" +
            "&endAt=${Uri.encode(JSONObject.quote(to))}&limitToFirst=7"
        return request(path, query) { call ->
            requireSuccess(call.responseCode)
            readObject(call, 32_768)
        }
    }

    private fun readObject(call: HttpURLConnection, limit: Int): Map<String, Any?>? {
        val raw = call.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
            val result = StringBuilder()
            val buffer = CharArray(1024)
            while (true) {
                val size = reader.read(buffer)
                if (size < 0) break
                if (result.length + size > limit) throw NutritionUnreadable()
                result.append(buffer, 0, size)
            }
            result.toString().trim()
        }
        return if (raw == "null") null else try {
            JSONObject(raw).nutritionFields()
        } catch (_: Exception) {
            throw NutritionUnreadable()
        }
    }

    suspend fun write(path: String, etag: String, fields: Map<String, Any>): Boolean = request(path) { call ->
        val body = JSONObject(fields).toString().toByteArray(Charsets.UTF_8)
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

    private suspend fun <T> request(path: String, query: String = "", operation: (HttpURLConnection) -> T): T {
        val token = try {
            connection.token(uid)
        } catch (_: FirebaseNetworkException) {
            throw NutritionOffline()
        } catch (_: PersonalPlanOffline) {
            throw NutritionOffline()
        }
        return withContext(Dispatchers.IO) {
            val root = PersonalPlanProductionPolicy.DATABASE
            val call = URL("$root/$path.json?auth=${Uri.encode(token)}$query").openConnection() as HttpURLConnection
            call.instanceFollowRedirects = false
            call.useCaches = false
            call.connectTimeout = 8_000
            call.readTimeout = 10_000
            try {
                synchronized(requestLock) {
                    connection.guard(uid)
                    inFlight.add(call)
                }
                operation(call).also { connection.guard(uid) }
            } catch (_: IOException) {
                throw NutritionOffline()
            } catch (_: PersonalPlanOffline) {
                throw NutritionOffline()
            } finally {
                synchronized(requestLock) { inFlight.remove(call) }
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
}
