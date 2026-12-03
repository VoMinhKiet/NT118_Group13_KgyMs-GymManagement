package com.kgyms.app.data.repository

import com.kgyms.app.data.model.Coaching
import com.kgyms.app.data.model.InBodyData
import com.kgyms.app.data.model.InBodyRecord
import com.kgyms.app.data.model.ProgressEntry
import com.kgyms.app.data.server.KgyMsServerService
import org.json.JSONArray
import org.json.JSONObject

/** InBody, giáo án/tiến độ và bảo lưu. Tất cả đi qua server. */
class BenefitRepository(private val server: KgyMsServerService = KgyMsServerService()) {

    /** [memberUid] null = của chính mình; khác null = admin xem hội viên. */
    suspend fun inbody(memberUid: String? = null): InBodyData {
        val json = if (memberUid == null) server.myInbody() else server.memberInbody(memberUid)
        return InBodyData(
            perMonth = json.optInt("perMonth"),
            records = json.optJSONArray("records").objects().map {
                InBodyRecord(it.optString("id"), it.optString("date"), it.optDouble("weightKg", 0.0),
                    it.optDouble("bodyFatPct", 0.0), it.optDouble("muscleKg", 0.0), it.optString("note"))
            }
        )
    }

    suspend fun addInbody(uid: String, weightKg: Double, bodyFatPct: Double, muscleKg: Double, note: String) =
        server.addInbody(uid, weightKg, bodyFatPct, muscleKg, note.trim())

    suspend fun setFreeze(membershipId: String, freeze: Boolean) = server.setFreeze(membershipId, freeze)

    suspend fun coaching(conversationId: String): Coaching {
        val json = server.coaching(conversationId)
        return Coaching(
            canWrite = json.optBoolean("canWrite"),
            plan = json.optString("plan"),
            planUpdatedAt = json.optString("planUpdatedAt"),
            progress = json.optJSONArray("progress").objects().map {
                ProgressEntry(it.optString("id"), it.optString("date"), it.optString("note"), it.optDouble("weightKg", 0.0))
            }
        )
    }

    suspend fun savePlan(conversationId: String, text: String) = server.savePlan(conversationId, text.trim())

    suspend fun addProgress(conversationId: String, note: String, weightKg: Double) =
        server.addProgress(conversationId, note.trim(), weightKg)

    private fun JSONArray?.objects(): List<JSONObject> =
        if (this == null) emptyList() else List(length()) { getJSONObject(it) }
}
