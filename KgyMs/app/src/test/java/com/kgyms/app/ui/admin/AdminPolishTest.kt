package com.kgyms.app.ui.admin

import androidx.compose.ui.graphics.Color
import com.kgyms.app.ui.admin.components.adminAvatarColor
import com.kgyms.app.ui.admin.components.adminHighlight
import com.kgyms.app.ui.admin.components.isErrorMessage
import com.kgyms.app.viewmodel.admin.DashboardViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdminPolishTest {

    @Test
    fun `nhận diện thông báo lỗi và thành công`() {
        assertTrue(isErrorMessage("Không thể kết nối máy chủ"))
        assertTrue(isErrorMessage("Vui lòng nhập nội dung phản hồi."))
        assertTrue(isErrorMessage("Gói đang có 3 hội viên sử dụng nên không thể xóa."))
        assertTrue(isErrorMessage("Chưa có tài sản nào để tạo phiếu."))
        assertFalse(isErrorMessage("Đã gửi thông báo tới 12 người"))
        assertFalse(isErrorMessage("Đã gửi lời nhắc cho 3 hội viên"))
        assertFalse(isErrorMessage("Đã gán PT Minh cho Lan"))
    }

    @Test
    fun `tô từ khoá không phân biệt dấu và hoa thường`() {
        val text = adminHighlight("Nguyễn Văn Đức", "duc", Color.Red)
        assertEquals(1, text.spanStyles.size)
        assertEquals("Đức", text.text.substring(text.spanStyles[0].start, text.spanStyles[0].end))
        assertEquals(0, adminHighlight("Nguyễn Văn Đức", "", Color.Red).spanStyles.size)
    }

    @Test
    fun `màu chữ cái đầu cố định theo tên`() {
        assertEquals(adminAvatarColor("Lan Anh"), adminAvatarColor(" lan anh "))
    }

    @Test
    fun `lời chào theo giờ`() {
        assertEquals("Chào buổi sáng", DashboardViewModel.greeting(7))
        assertEquals("Chào buổi trưa", DashboardViewModel.greeting(12))
        assertEquals("Chào buổi chiều", DashboardViewModel.greeting(15))
        assertEquals("Chào buổi tối", DashboardViewModel.greeting(21))
        assertEquals("Chào buổi tối", DashboardViewModel.greeting(2))
    }
}
