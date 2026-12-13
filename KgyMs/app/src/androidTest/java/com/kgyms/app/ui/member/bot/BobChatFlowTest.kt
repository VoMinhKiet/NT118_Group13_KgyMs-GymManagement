package com.kgyms.app.ui.member.bot

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.kgyms.app.BuildConfig
import com.kgyms.app.ui.theme.KgyMsTheme
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test

class BobChatFlowTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun guestCanSendALocalQuestionAndClearTheConversation() {
        assumeTrue(BuildConfig.BOB_CHAT_ENABLED)
        compose.setContent { KgyMsTheme { BobChatScreen() } }

        compose.onNode(hasSetTextAction()).performTextInput("12 × 3")
        compose.onNodeWithContentDescription("Gửi").performClick()
        compose.onNodeWithText("12 × 3").assertIsDisplayed()
        compose.onNodeWithText("Kết quả là 36.").assertIsDisplayed()

        compose.onNodeWithContentDescription("Xóa lịch sử").performClick()
        compose.onNodeWithText("Hủy").performClick()
        compose.onNodeWithText("Kết quả là 36.").assertIsDisplayed()

        compose.onNodeWithContentDescription("Xóa lịch sử").performClick()
        compose.onNodeWithText("Xóa", substring = false).performClick()
        compose.onNodeWithText("12 × 3").assertDoesNotExist()
        compose.onNodeWithText("Lịch sử trò chuyện đã được làm mới.", substring = true)
            .assertIsDisplayed()
    }
}
