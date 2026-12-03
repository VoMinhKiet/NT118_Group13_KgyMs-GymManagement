package com.kgyms.app.data.model

import com.kgyms.app.data.reference.referenceMemberHome

/** Nội dung tham khảo kèm danh tính và gói tập của đúng tài khoản này. */
internal fun User.memberHome(language: String, target: Int, now: Long): MemberHomeUiData {
    val profile = memberProfile(language)
    return referenceMemberHome(language, target, now).copy(
        memberName = profile.name, initials = profile.initials, avatarUri = avatarUrl.ifBlank { null },
        membership = HomeMembership(profile.membership, profile.membership, profile.membership, 0, available = false),
    )
}
