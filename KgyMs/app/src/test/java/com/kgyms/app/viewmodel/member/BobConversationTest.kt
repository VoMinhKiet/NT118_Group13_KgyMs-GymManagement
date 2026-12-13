package com.kgyms.app.viewmodel.member

import com.kgyms.app.data.repository.ChatMessageDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Date

class BobConversationTest {
    @Test
    fun skipsAnOrphanedAssistantAndKeepsUnansweredUserTurns() {
        val history = listOf(
            ChatMessageDto(text = "Trả lời cũ", sender = "bot"),
            ChatMessageDto(text = "Tôi tập ba buổi", senderIsUser = true),
            ChatMessageDto(text = "Mỗi buổi 45 phút", sender = "user"),
            ChatMessageDto(text = "Bạn muốn tập gì?", isUser = false),
            ChatMessageDto(text = "Tăng sức bền", sender = "user"),
        )

        assertEquals(
            listOf(
                BobTurn(true, "Tôi tập ba buổi\n\nMỗi buổi 45 phút"),
                BobTurn(false, "Bạn muốn tập gì?"),
                BobTurn(true, "Tăng sức bền\n\nGợi ý giúp tôi"),
            ),
            buildBobPrompt(history, "Gợi ý giúp tôi"),
        )
    }

    @Test
    fun trimmingLongHistoryStillStartsWithAUserTurn() {
        val history = (1..9).flatMap { index ->
            listOf(
                ChatMessageDto(text = "Câu hỏi $index", sender = "user"),
                ChatMessageDto(text = "Câu trả lời $index", sender = "bot"),
            )
        }
        val turns = buildBobPrompt(history, "Câu tiếp theo")

        assertEquals(BobTurn(true, "Câu hỏi 3"), turns.first())
        assertEquals(BobTurn(true, "Câu tiếp theo"), turns.last())
        assertEquals(15, turns.size)
    }

    @Test
    fun onlyStandaloneCurrentTimeAndDateQuestionsUseDeviceTime() {
        val now = Date(1_800_000_000_000)
        listOf("Bây giờ là mấy giờ?", "Hôm nay là thứ mấy?", "What time is it?").forEach {
            assertNotNull(it, answerBobDateTime(it, now))
        }
        listOf(
            "Phòng gym mở cửa mấy giờ?",
            "Ngày nào trong tuần nên tập chân?",
            "What time is it in Tokyo?",
            "Ngày mai là ngày mấy?",
            "Hôm nay PT của mình dạy lúc mấy giờ?",
        ).forEach {
            assertNull(it, answerBobDateTime(it, now))
        }
    }
}
