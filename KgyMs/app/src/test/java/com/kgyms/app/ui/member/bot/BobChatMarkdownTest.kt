package com.kgyms.app.ui.member.bot

import androidx.compose.ui.text.font.FontWeight
import org.junit.Assert.assertEquals
import org.junit.Test

class BobChatMarkdownTest {
    @Test
    fun boldPairsDoNotConsumeAnUnmatchedMarker() {
        val result = parseMarkdown("Chào **bạn**! Còn **")

        assertEquals("Chào bạn! Còn **", result.text)
        val bold = result.spanStyles.single()
        assertEquals(FontWeight.Bold, bold.item.fontWeight)
        assertEquals("bạn", result.text.substring(bold.start, bold.end))
    }
}
