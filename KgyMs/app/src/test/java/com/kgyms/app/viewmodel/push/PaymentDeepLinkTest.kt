package com.kgyms.app.viewmodel.push

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PaymentDeepLinkTest {

    @Test fun readsInvoiceFromPaymentReceivedMessage() {
        assertEquals("KGTZXC7XXK", PaymentDeepLink.fromMessage("KgyMs đã nhận 12.000đ cho hoá đơn KGTZXC7XXK (PT Online 8 buổi)."))
    }

    @Test fun ignoresOtherNotifications() {
        assertNull(PaymentDeepLink.fromMessage("Hoá đơn KGTZXC7XXK đã bị huỷ."))
        assertNull(PaymentDeepLink.fromMessage("Lịch hẹn của bạn đã được xác nhận."))
    }
}
