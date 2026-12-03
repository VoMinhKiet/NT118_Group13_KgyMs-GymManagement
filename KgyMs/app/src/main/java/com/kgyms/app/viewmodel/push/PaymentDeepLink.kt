package com.kgyms.app.viewmodel.push

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Hoá đơn cần mở vé khi app được bật từ thông báo thanh toán (lúc app đang tắt). */
object PaymentDeepLink {
    const val EXTRA_PAYMENT_ID = "kgyms.paymentId"

    private val _paymentId = MutableStateFlow<String?>(null)
    val paymentId: StateFlow<String?> = _paymentId.asStateFlow()

    private val invoiceCode = Regex("""\bKG[A-Z0-9]{8}\b""")

    /** Mã hoá đơn trong thông báo "đã nhận tiền"; null nếu là thông báo khác. */
    fun fromMessage(message: String): String? =
        if (message.contains("đã nhận", ignoreCase = true)) invoiceCode.find(message)?.value else null

    fun open(id: String) {
        if (invoiceCode.matches(id)) _paymentId.value = id
    }

    fun consume() {
        _paymentId.value = null
    }
}
