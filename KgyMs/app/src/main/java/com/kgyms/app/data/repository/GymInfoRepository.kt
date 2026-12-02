package com.kgyms.app.data.repository

import com.kgyms.app.data.firebase.GymInfoService

class GymInfoRepository(private val service: GymInfoService = GymInfoService()) {
    /** null khi chưa cấu hình, mất mạng hoặc chưa đăng nhập. */
    suspend fun hotline(): String? = runCatching { service.hotline()?.trim()?.takeIf { it.isNotEmpty() } }.getOrNull()
}
