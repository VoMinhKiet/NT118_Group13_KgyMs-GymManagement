package com.kgyms.app.data.repository

import com.google.firebase.database.core.utilities.encoding.CustomClassMapper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BobChatHistoryMappingTest {
    @Test
    fun oldFirebaseHistoryKeepsBothSendersWhenReloaded() {
        val question = readMessage(mapOf("text" to "Xin chào", "user" to true))
        val reply = readMessage(mapOf("text" to "Chào bạn, mình là Bob", "user" to false))

        assertTrue(question.isMessageFromUser)
        assertFalse(reply.isMessageFromUser)
    }

    @Test
    fun alternateBooleanFieldIsReadAndExplicitSenderStillWins() {
        assertFalse(readMessage(mapOf("isUser" to false)).isMessageFromUser)
        assertFalse(readMessage(mapOf("senderIsUser" to false)).isMessageFromUser)
        assertFalse(readMessage(mapOf("sender" to "bot", "user" to true)).isMessageFromUser)
        assertTrue(readMessage(mapOf("sender" to "user", "user" to false)).isMessageFromUser)
    }

    @Test
    fun firebaseRoundTripPreservesReplySenderAndHistoricalKey() {
        val reply = ChatMessageDto(id = "reply", text = "Chào bạn", isUser = false)
        val stored = CustomClassMapper.convertToPlainJavaTypes(reply) as Map<*, *>

        assertEquals(false, stored["user"])
        assertFalse(CustomClassMapper.convertToCustomClass(stored, ChatMessageDto::class.java).isMessageFromUser)
    }

    private fun readMessage(fields: Map<String, Any>): ChatMessageDto =
        CustomClassMapper.convertToCustomClass(fields, ChatMessageDto::class.java)
}
