package com.kgyms.app.data.repository

import com.kgyms.app.data.firebase.PaymentService
import com.kgyms.app.data.firebase.PtBookingService
import com.kgyms.app.data.firebase.StaffService
import com.kgyms.app.data.model.PtBooking
import com.kgyms.app.data.server.KgyMsServerService
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow

/** Lịch hẹn kèm tên hội viên và tên PT, cho màn admin. */
data class PtBookingRecord(val booking: PtBooking, val memberName: String, val trainerName: String)

/** Lịch hẹn PT: đọc realtime từ Firebase, mọi thay đổi gọi server. */
class PtBookingRepository(
    private val service: PtBookingService = PtBookingService(),
    private val serverService: KgyMsServerService = KgyMsServerService()
) {
    fun observeMine(uid: String): Flow<List<PtBooking>> = service.observeMine(uid)

    fun observeBusySlots(trainerUid: String): Flow<Set<Long>> = service.observeBusySlots(trainerUid)

    fun observeAll(): Flow<List<PtBooking>> = service.observeAll()

    fun observeRecords(
        staff: StaffService = StaffService(),
        payments: PaymentService = PaymentService()
    ): Flow<List<PtBookingRecord>> {
        val names = flow { emit(runCatching { payments.getUserNames() }.getOrDefault(emptyMap())) }
        return combine(service.observeAll(), staff.observeStaff(), names) { bookings, trainers, members ->
            val trainerNames = trainers.associate { it.uid to it.fullName }
            bookings.map {
                PtBookingRecord(
                    booking = it,
                    memberName = members[it.uid].orEmpty().ifBlank { it.uid },
                    trainerName = trainerNames[it.trainerUid].orEmpty().ifBlank { it.trainerUid }
                )
            }
        }
    }

    suspend fun create(membershipId: String, scheduledAt: Long, note: String) =
        serverService.createBooking(membershipId, scheduledAt, note.trim())

    suspend fun cancel(bookingId: String) = serverService.cancelBooking(bookingId)

    suspend fun respond(bookingId: String, accept: Boolean) = serverService.respondBooking(bookingId, accept)

    /** Admin: confirm | reject | complete | absent | revert. */
    suspend fun decide(uid: String, bookingId: String, action: String, reason: String) =
        serverService.decideBooking(uid, bookingId, action, reason.trim())
}
