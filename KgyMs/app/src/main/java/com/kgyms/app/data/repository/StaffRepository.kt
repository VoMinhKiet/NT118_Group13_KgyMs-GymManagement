package com.kgyms.app.data.repository

import com.kgyms.app.data.cloudinary.CloudinaryService
import com.kgyms.app.data.server.KgyMsServerService
import com.kgyms.app.data.firebase.StaffService
import com.kgyms.app.data.model.ActivityLogAction
import com.kgyms.app.data.model.StaffCandidate
import com.kgyms.app.data.model.StaffMember
import com.kgyms.app.data.model.StaffStatus
import kotlinx.coroutines.flow.Flow

/** Nhân sự (staff + users.isStaff). Mọi thao tác ghi đều lưu vào nhật ký hoạt động. */
class StaffRepository(
    private val service: StaffService = StaffService(),
    private val activityLogRepository: ActivityLogRepository = ActivityLogRepository(),
    private val cloudinary: CloudinaryService = CloudinaryService()
) {
    /** Tải ảnh đại diện (link https trên Cloudinary). */
    suspend fun downloadAvatar(url: String): ByteArray = cloudinary.download(url)

    fun observeStaff(): Flow<List<StaffMember>> = service.observeStaff()

    fun observeUsers(): Flow<List<StaffCandidate>> = service.observeUsers()

    fun observeAssignedPackages(): Flow<Map<String, List<String>>> = service.observeAssignedPackages()

    suspend fun addStaff(staff: StaffMember, positionLabel: String) {
        service.saveStaff(staff)
        activityLogRepository.log(ActivityLogAction.STAFF, "thêm ${staff.fullName} làm $positionLabel")
    }

    /** @return số gói hội viên vừa được gỡ PT (khi người này không còn là PT đang làm). */
    suspend fun updateStaff(staff: StaffMember): Int {
        val released = service.saveStaff(staff)
        runCatching { KgyMsServerService().releaseBookings() }
        activityLogRepository.log(ActivityLogAction.STAFF, "cập nhật hồ sơ nhân sự ${staff.fullName}" + releasedNote(released))
        return released
    }

    /** @return số gói hội viên vừa được gỡ PT (khi cho nghỉ việc). */
    suspend fun setStatus(staff: StaffMember, status: String): Int {
        val released = service.setStatus(staff, status)
        // Lịch PT sắp tới của các gói vừa gỡ PT được huỷ, không trừ buổi.
        runCatching { KgyMsServerService().releaseBookings() }
        activityLogRepository.log(
            ActivityLogAction.STAFF,
            (if (status == StaffStatus.ACTIVE) "cho ${staff.fullName} làm việc lại" else "cho ${staff.fullName} nghỉ việc") +
                releasedNote(released)
        )
        return released
    }

    private fun releasedNote(released: Int) = if (released > 0) ", gỡ PT khỏi $released gói hội viên cần gán lại" else ""
}
