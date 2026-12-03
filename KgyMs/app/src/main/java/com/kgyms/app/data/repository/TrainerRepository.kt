package com.kgyms.app.data.repository

import com.kgyms.app.data.firebase.PtBookingService
import com.kgyms.app.data.model.PtBooking
import com.kgyms.app.data.model.TrainerBooking
import com.kgyms.app.data.model.TrainerOverview
import com.kgyms.app.data.model.TrainerStudent
import com.kgyms.app.data.server.KgyMsServerService
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONObject

/** Phía PT: dữ liệu đi qua server (chỉ trả lịch và học viên của chính PT). */
class TrainerRepository(
    private val bookingService: PtBookingService = PtBookingService(),
    private val serverService: KgyMsServerService = KgyMsServerService()
) {
    fun observeIsTrainer(uid: String): Flow<Boolean> = bookingService.observeIsTrainer(uid)

    fun observeBusySlots(trainerUid: String): Flow<Set<Long>> = bookingService.observeBusySlots(trainerUid)

    suspend fun overview(): TrainerOverview {
        val json = serverService.trainerOverview()
        return TrainerOverview(
            bookings = json.optJSONArray("bookings").objects().map {
                TrainerBooking(
                    PtBooking(
                        id = it.optString("id"),
                        uid = it.optString("uid"),
                        membershipId = "",
                        trainerUid = "",
                        scheduledAt = it.optLong("scheduledAt"),
                        note = it.optString("note"),
                        status = it.optString("status"),
                        reason = it.optString("reason"),
                        proposedAt = it.optLong("proposedAt")
                    ),
                    memberName = it.optString("memberName")
                )
            },
            students = json.optJSONArray("students").objects().map {
                TrainerStudent(
                    uid = it.optString("uid"),
                    name = it.optString("name"),
                    packageName = it.optString("packageName"),
                    sessions = it.optInt("sessions"),
                    sessionsUsed = it.optInt("sessionsUsed"),
                    endDate = it.optString("endDate")
                )
            }
        )
    }

    suspend fun decide(booking: PtBooking, action: String, reason: String = "", proposedAt: Long = 0) =
        serverService.trainerDecide(booking.uid, booking.id, action, reason.trim(), proposedAt)

    private fun JSONArray?.objects(): List<JSONObject> =
        if (this == null) emptyList() else List(length()) { getJSONObject(it) }
}
