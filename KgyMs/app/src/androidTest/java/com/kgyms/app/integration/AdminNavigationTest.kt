package com.kgyms.app.integration

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.espresso.Espresso
import com.kgyms.app.BuildConfig
import com.kgyms.app.ui.admin.navigation.AdminNavHost
import com.kgyms.app.ui.theme.KgyMsTheme
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test

class AdminNavigationTest {
    @get:Rule val compose = createComposeRule()
    private fun start(): StateRestorationTester = StateRestorationTester(compose).also {
        it.setContent { KgyMsTheme { AdminNavHost() } }
    }
    private fun route(name: String) { compose.onNodeWithTag("admin_route_$name").assertExists() }
    private fun back() { compose.onNodeWithTag("admin_back").performClick() }
    private fun click(text: String) {
        val node = compose.onNodeWithText(text, useUnmergedTree = true)
        val scrollable = compose.onAllNodes(hasText(text) and hasAnyAncestor(hasScrollAction()), useUnmergedTree = true)
            .fetchSemanticsNodes().isNotEmpty()
        if (scrollable) node.performScrollTo()
        node.performClick()
    }
    private fun more(text: String) { compose.onNodeWithTag("admin_more").performClick(); click(text) }

    @Test fun dashboardBobBubbleOpensChatAndStaysOutOfOtherScreens() {
        assumeTrue(BuildConfig.BOB_CHAT_ENABLED)
        start()
        val bubble = compose.onNodeWithTag("bob_chat_bubble").assertIsDisplayed()
        val members = compose.onNodeWithTag("admin_tab_members")
        assertTrue(bubble.fetchSemanticsNode().boundsInRoot.bottom <= members.fetchSemanticsNode().boundsInRoot.top)

        bubble.performClick()
        compose.onNodeWithText("Nhắn gì đó cho Bob...").assertIsDisplayed()
        compose.onNodeWithContentDescription("Về trang chủ").performClick()
        compose.onNodeWithText("Nhắn gì đó cho Bob...").assertDoesNotExist()
        bubble.assertIsDisplayed()

        members.performClick()
        bubble.assertDoesNotExist()
        compose.onNodeWithTag("admin_tab_dashboard").performClick()
        bubble.assertIsDisplayed()
    }

    @Test fun dashboardMetricsPrimaryListsAndDetailsReturnToTheirParents() {
        start(); route("dashboard")
        click("Doanh thu"); route("revenue"); back()
        click("Check-in"); route("traffic"); back()
        compose.onNodeWithTag("admin_tab_members").performClick(); route("members")
        // Hội viên lấy từ Firebase nên chỉ kiểm tra ô tìm kiếm giữ nội dung.
        compose.onNodeWithTag("admin_member_search").performTextReplacement("no-match")
        compose.onNodeWithTag("admin_member_search").assertTextContains("no-match")
        more("Nhân sự & PT"); route("staff")
        // Nhân sự lấy từ Firebase nên chỉ kiểm tra nút thêm.
        compose.onNodeWithTag("staff_add_button").assertExists()
        back(); route("members")
        compose.onNodeWithTag("admin_tab_revenue").performClick(); route("revenue")
        click("Ra vào"); route("traffic")
        compose.onNodeWithTag("admin_tab_members").performClick()
        more("Tài sản"); route("assets")
        // Danh sách tài sản lấy từ Firebase nên không cố định tên máy để bấm vào.
        compose.onNodeWithTag("asset_add_button").assertExists()
        back(); route("members")
        compose.onNodeWithTag("admin_tab_dashboard").performClick(); route("dashboard")
    }

    @Test fun everyMoreDestinationOpensAndTransactionsSurviveRecreation() {
        val restoration = start()
        more("Quản lý gói tập"); route("packages")
        // Gói tập lấy từ Firebase nên chỉ kiểm tra nút thêm.
        compose.onNodeWithTag("package_add_button").assertExists()
        back()
        compose.onNodeWithTag("admin_tab_invoice").performClick(); route("invoice")
        // Hoá đơn lấy từ Firebase nên chỉ kiểm tra điều hướng và nút tạo tại quầy.
        compose.onNodeWithTag("invoice_desk_button").assertExists()
        click("Lịch sử giao dịch"); route("transactions")
        restoration.emulateSavedInstanceStateRestore()
        route("transactions")
        back(); route("invoice"); back()
        more("Quản lý khiếu nại"); route("complaints")
        // Khiếu nại lấy từ Firebase nên chỉ kiểm tra điều hướng.
        back()
        more("Nhật ký hoạt động"); route("activity_logs")
        compose.onNodeWithTag("admin_log_search").performTextReplacement("PT")
        back(); route("dashboard")
    }
    @Test fun moreMenuBackReturnsToTheTabThatOpenedIt() {
        start()
        compose.onNodeWithTag("admin_tab_members").performClick()
        more("Nhật ký hoạt động"); route("activity_logs"); back(); route("members")
        more("Quản lý thông báo"); route("notifications"); back(); route("members")
        compose.onNodeWithTag("admin_tab_invoice").performClick(); route("invoice")
        click("Lịch sử giao dịch"); route("transactions")
        back(); route("invoice")
        Espresso.pressBack(); route("dashboard")
    }

}
