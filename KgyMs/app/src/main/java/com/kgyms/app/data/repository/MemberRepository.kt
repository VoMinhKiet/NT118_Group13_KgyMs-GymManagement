package com.kgyms.app.data.repository

import com.kgyms.app.data.cloudinary.CloudinaryService
import com.kgyms.app.data.server.KgyMsServerService
import com.kgyms.app.data.model.TrainerOption
import com.kgyms.app.data.firebase.MemberService
import com.kgyms.app.data.firebase.PackageService
import com.kgyms.app.data.firebase.PaymentService
import com.kgyms.app.data.firebase.StaffService
import com.kgyms.app.data.model.ActivityLogAction
import com.kgyms.app.data.model.MemberDirectory
import com.kgyms.app.data.model.MemberProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onStart

/**
 * Hội viên cho admin: ghép users + memberships + payments + checkIns + packages + staff.
 * Node phụ đọc lỗi thì coi như rỗng; chỉ users lỗi mới làm cả màn lỗi.
 */
class MemberRepository(
    private val memberService: MemberService = MemberService(),
    private val paymentService: PaymentService = PaymentService(),
    private val packageService: PackageService = PackageService(),
    private val staffService: StaffService = StaffService(),
    private val activityLogRepository: ActivityLogRepository = ActivityLogRepository(),
    private val cloudinary: CloudinaryService = CloudinaryService()
) {
    /** Tải ảnh đại diện của hội viên (link https trên Cloudinary). */
    suspend fun downloadAvatar(url: String): ByteArray = cloudinary.download(url)

    fun observeDirectory(): Flow<MemberDirectory> {
        val memberships = paymentService.observeAllMemberships().orEmpty()
        val payments = paymentService.observeAllPayments().orEmpty()
        val checkIns = memberService.observeCheckIns().orEmpty()
        val packages = packageService.observePackages().orEmpty()
        val staff = staffService.observeStaff().orEmpty()

        return combine(
            memberService.observeMembers(),
            memberships,
            payments,
            combine(checkIns, packages, staff) { c, p, s -> Triple(c, p, s) }
        ) { members, ms, ps, (cs, pkgs, st) ->
            MemberDirectory(
                members = members,
                memberships = ms,
                payments = ps,
                checkIns = cs,
                packages = pkgs.associateBy { it.id },
                staffNames = st.associate { it.uid to it.fullName }
            )
        }
    }

    /**
     * Chuyển các gói còn ghi "active" nhưng đã quá ngày kết thúc sang "expired" để dữ liệu thô
     * khớp với những gì hội viên và admin đang thấy. Đọc lại dữ liệu mới nhất ngay lúc quét,
     * chỉ đụng tới trạng thái, không sửa ngày hay số buổi. Trả về số gói đã chuyển.
     */
    suspend fun expireOverdueMemberships(): Int {
        val today = com.kgyms.app.data.util.AppDates.startOfDay()
        val overdue = paymentService.getAllMemberships().filter { ms ->
            ms.id.isNotBlank() && !ms.id.startsWith("_") && ms.status == com.kgyms.app.data.model.MembershipStatus.ACTIVE &&
                (com.kgyms.app.data.util.AppDates.parseDay(ms.endDate) ?: Long.MAX_VALUE) < today
        }
        if (overdue.isEmpty()) return 0
        paymentService.updatePaths(overdue.associate { "memberships/${it.id}/status" to com.kgyms.app.data.model.MembershipStatus.EXPIRED })
        return overdue.size
    }

    suspend fun assignMemberCode(member: MemberProfile): String {
        val code = memberService.assignMemberCode(member.uid)
        activityLogRepository.log(ActivityLogAction.ACCOUNT, "cấp mã hội viên $code cho ${member.displayName}")
        return code
    }

    suspend fun setLocked(member: MemberProfile, locked: Boolean) {
        memberService.setStatus(member.uid, if (locked) "locked" else "active")
        activityLogRepository.log(
            ActivityLogAction.ACCOUNT,
            if (locked) "khoá tài khoản ${member.displayName}" else "mở khoá tài khoản ${member.displayName}"
        )
    }

    suspend fun trainers(): List<TrainerOption> = packageService.getTrainers()

    suspend fun assignTrainer(membershipId: String, trainer: TrainerOption, member: String, packageName: String) {
        memberService.setMembershipTrainer(membershipId, trainer.uid)
        releaseStaleBookings()
        activityLogRepository.log(ActivityLogAction.MEMBERSHIP, "gán PT ${trainer.name} cho $member ($packageName)")
    }

    /** Huỷ lịch hẹn của PT cũ. Lỗi server không làm hỏng việc phân công vừa lưu. */
    private suspend fun releaseStaleBookings() {
        runCatching { KgyMsServerService().releaseBookings() }
    }

    private fun <T> Flow<List<T>>.orEmpty(): Flow<List<T>> = onStart { emit(emptyList()) }.catch { emit(emptyList()) }
}
