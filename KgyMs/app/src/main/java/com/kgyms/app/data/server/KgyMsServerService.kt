package com.kgyms.app.data.server

import com.google.firebase.auth.FirebaseAuth
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Gọi server KgyMs (thư mục server/ trong repo, chạy trên Vercel).
 *
 * Mọi request gửi kèm "Authorization: Bearer <Firebase ID token>" của người đang đăng nhập.
 * Server trả lỗi dạng { "error": "<mã>", "message": "<tiếng Việt>" } → ném [ServerException] với message đó.
 */
class KgyMsServerService(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val baseUrl: String = BASE_URL
) {
    /* ============================ HỘI VIÊN ============================ */

    /** POST /payments: tạo (hoặc trả lại) hoá đơn chuyển khoản cho gói [packageId]. */
    suspend fun createPayment(packageId: String): CreatedPayment {
        val json = post("/payments", JSONObject().put("packageId", packageId))
        return CreatedPayment(
            paymentId = json.getString("paymentId"),
            amount = json.optLong("amount"),
            expiresAt = if (json.isNull("expiresAt")) 0L else json.optLong("expiresAt"),
            packageName = json.optString("packageName")
        )
    }

    /** POST /payments/:id/cancel: huỷ hoá đơn đang chờ của mình. */
    suspend fun cancelPayment(paymentId: String) {
        post("/payments/$paymentId/cancel", JSONObject())
    }

    /** POST /check-in: xử lý mã QR điểm danh; trả nguyên JSON kết quả. */
    suspend fun checkIn(code: String): JSONObject = post("/check-in", JSONObject().put("code", code))

    /** POST /push/token: gắn token FCM của máy này với tài khoản đang đăng nhập. */
    suspend fun registerPushToken(token: String) {
        post("/push/token", JSONObject().put("token", token))
    }

    /** POST /push/token/remove: máy này thôi nhận push của tài khoản đang đăng nhập. */
    suspend fun unregisterPushToken(token: String) {
        post("/push/token/remove", JSONObject().put("token", token))
    }

    /** POST /account/delete: xóa tài khoản đang đăng nhập (phải vừa xác thực lại). */
    suspend fun deleteAccount() {
        post("/account/delete", JSONObject())
    }

    /** POST /bookings: gửi yêu cầu hẹn PT. */
    suspend fun createBooking(membershipId: String, scheduledAt: Long, note: String) {
        post("/bookings", JSONObject().put("membershipId", membershipId).put("scheduledAt", scheduledAt).put("note", note))
    }

    /** POST /bookings/:id/cancel */
    suspend fun cancelBooking(bookingId: String) {
        post("/bookings/$bookingId/cancel", JSONObject())
    }

    /** POST /bookings/:id/respond: đồng ý hoặc không đồng ý giờ PT đề xuất. */
    suspend fun respondBooking(bookingId: String, accept: Boolean) {
        post("/bookings/$bookingId/respond", JSONObject().put("accept", accept))
    }

    /* ============================ QUYỀN LỢI GÓI ============================ */

    /** POST /inbody: kết quả InBody của chính mình. */
    suspend fun myInbody(): JSONObject = post("/inbody", JSONObject())

    suspend fun memberInbody(uid: String): JSONObject = post("/admin/inbody/$uid/list", JSONObject())

    suspend fun addInbody(uid: String, weightKg: Double, bodyFatPct: Double, muscleKg: Double, note: String) {
        post("/admin/inbody/$uid", JSONObject().put("weightKg", weightKg).put("bodyFatPct", bodyFatPct)
            .put("muscleKg", muscleKg).put("note", note))
    }

    suspend fun setFreeze(membershipId: String, freeze: Boolean) {
        post("/admin/memberships/$membershipId/freeze", JSONObject().put("freeze", freeze))
    }

    suspend fun coaching(conversationId: String): JSONObject = post("/coaching/$conversationId/get", JSONObject())

    suspend fun savePlan(conversationId: String, text: String) {
        post("/coaching/$conversationId/plan", JSONObject().put("text", text))
    }

    suspend fun addProgress(conversationId: String, note: String, weightKg: Double) {
        post("/coaching/$conversationId/progress", JSONObject().put("note", note).put("weightKg", weightKg))
    }

    /* ============================ CHAT ============================ */

    /** POST /chat/:id/open: mở cuộc trò chuyện; trả true nếu còn gửi được. */
    suspend fun openChat(conversationId: String): Boolean = post("/chat/$conversationId/open", JSONObject()).optBoolean("canSend")

    /** POST /chat/:id/messages. [type]: text | image | video. */
    suspend fun sendChatMessage(conversationId: String, type: String, text: String, url: String) {
        post("/chat/$conversationId/messages", JSONObject().put("type", type).put("text", text).put("url", url))
    }

    /** POST /chat/:id/read */
    suspend fun markChatRead(conversationId: String) {
        post("/chat/$conversationId/read", JSONObject())
    }

    /* ============================ HUẤN LUYỆN VIÊN ============================ */

    /** POST /trainer/overview: lịch hẹn và học viên của PT đang đăng nhập. */
    suspend fun trainerOverview(): JSONObject = post("/trainer/overview", JSONObject())

    /** POST /trainer/bookings/:uid/:id. [action]: confirm | reject | propose | complete | absent. */
    suspend fun trainerDecide(uid: String, bookingId: String, action: String, reason: String, proposedAt: Long) {
        val body = JSONObject().put("action", action).put("reason", reason)
        if (proposedAt > 0) body.put("proposedAt", proposedAt)
        post("/trainer/bookings/$uid/$bookingId", body)
    }

    /* ============================ ADMIN ============================ */

    /** POST /admin/bookings/release: huỷ lịch sắp tới của PT đã nghỉ hoặc bị đổi. */
    suspend fun releaseBookings() {
        post("/admin/bookings/release", JSONObject())
    }

    /** POST /admin/bookings/:uid/:id. [action]: confirm | reject | complete | absent | revert. */
    suspend fun decideBooking(uid: String, bookingId: String, action: String, reason: String) {
        post("/admin/bookings/$uid/$bookingId", JSONObject().put("action", action).put("reason", reason))
    }

    /**
     * POST /admin/push: nhờ server push cho các thông báo vừa ghi vào notifications/{uid}/{id}.
     * [targets] là các cặp (uid người nhận, id thông báo).
     */
    suspend fun pushNotifications(targets: List<Pair<String, String>>) {
        if (targets.isEmpty()) return
        targets.chunked(MAX_PUSH_BATCH).forEach { batch ->
            val items = org.json.JSONArray()
            batch.forEach { (uid, id) -> items.put(JSONObject().put("uid", uid).put("id", id)) }
            post("/admin/push", JSONObject().put("notifications", items))
        }
    }

    /** POST /admin/reconciliation/:id/resolve. [action]: activate | refunded | ignored. */
    suspend fun resolveReconciliation(id: String, action: String, paymentId: String?, note: String) {
        val body = JSONObject().put("action", action).put("note", note)
        if (!paymentId.isNullOrBlank()) body.put("paymentId", paymentId)
        post("/admin/reconciliation/$id/resolve", body)
    }

    /* ============================ HTTP ============================ */

    private suspend fun post(path: String, body: JSONObject): JSONObject {
        val user = auth.currentUser ?: throw ServerException("not_logged_in", "Bạn cần đăng nhập.")
        val token = user.getIdToken(false).await().token
            ?: throw ServerException("no_token", "Không lấy được phiên đăng nhập, vui lòng đăng nhập lại.")

        return withContext(Dispatchers.IO) {
            val connection = (URL(baseUrl.trimEnd('/') + path).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Authorization", "Bearer $token")
            }
            try {
                connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                val status = connection.responseCode
                val stream = if (status in 200..299) connection.inputStream else connection.errorStream
                val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                val json = runCatching { JSONObject(text) }.getOrNull()
                if (status !in 200..299) {
                    throw ServerException(
                        json?.optString("error").orEmpty().ifBlank { "http_$status" },
                        json?.optString("message").orEmpty().ifBlank { "Máy chủ KgyMs báo lỗi ($status), vui lòng thử lại." }
                    )
                }
                json ?: throw ServerException("bad_response", "Máy chủ KgyMs trả dữ liệu không hợp lệ.")
            } catch (e: ServerException) {
                throw e
            } catch (e: SocketTimeoutException) {
                throw ServerException("timeout", "Máy chủ KgyMs phản hồi quá lâu, vui lòng thử lại.")
            } catch (e: IOException) {
                throw ServerException("network", "Không kết nối được máy chủ KgyMs. Kiểm tra mạng rồi thử lại.")
            } finally {
                connection.disconnect()
            }
        }
    }

    companion object {
        /** Server deploy trên Vercel (Root Directory = server). */
        const val BASE_URL = "https://nt-118-group13-kgy-ms-gym-managemen.vercel.app"
        private const val MAX_PUSH_BATCH = 500
        private const val CONNECT_TIMEOUT_MS = 15_000
        private const val READ_TIMEOUT_MS = 25_000
    }
}

data class CreatedPayment(
    val paymentId: String,
    val amount: Long,
    /** millis; 0 nếu hoá đơn cũ không có hạn. */
    val expiresAt: Long,
    val packageName: String
)

/** Lỗi do server trả về; [message] là câu tiếng Việt hiển thị được cho người dùng. */
class ServerException(val code: String, message: String) : Exception(message)
