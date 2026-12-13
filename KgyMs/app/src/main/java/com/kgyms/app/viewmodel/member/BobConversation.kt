package com.kgyms.app.viewmodel.member

import com.kgyms.app.data.repository.ChatMessageDto
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal data class BobTurn(val fromUser: Boolean, val text: String)

internal fun buildBobPrompt(history: List<ChatMessageDto>, question: String): List<BobTurn> {
    val recent = history.asSequence()
        .filter { it.text.isNotBlank() }
        .toList()
        .takeLast(15)
        .dropWhile { !it.isMessageFromUser }
        .map { BobTurn(it.isMessageFromUser, it.text) }

    return buildList {
        for (turn in recent + BobTurn(fromUser = true, question)) {
            val previous = lastOrNull()
            if (previous?.fromUser == turn.fromUser) {
                this[lastIndex] = previous.copy(text = "${previous.text}\n\n${turn.text}")
            } else {
                add(turn)
            }
        }
    }
}

internal fun normalizeBobQuestion(question: String): String =
    Normalizer.normalize(question.lowercase(Locale.ROOT), Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")
        .replace('đ', 'd')
        .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
        .trim()

internal fun answerBobDateTime(question: String, now: Date = Date()): String? {
    val normalized = normalizeBobQuestion(question)
    val vietnamese = normalized.removePrefix("cho minh hoi ").removeSuffix(" vay")
        .removeSuffix(" roi").removeSuffix(" the")
    val vi = Locale.forLanguageTag("vi-VN")

    return when {
        localTimeVi.matches(vietnamese) ->
            "Bây giờ là ${SimpleDateFormat("HH:mm", vi).format(now)} theo giờ trên thiết bị."
        localDateVi.matches(vietnamese) ->
            "Hôm nay là ${SimpleDateFormat("EEEE, dd/MM/yyyy", vi).format(now)}."
        normalized in setOf("what time is it", "what time is it now", "current time") ->
            "It's ${SimpleDateFormat("HH:mm", Locale.ENGLISH).format(now)} on your device."
        normalized in setOf("what date is it", "what is today s date", "what day is it", "what day is it today") ->
            "Today is ${SimpleDateFormat("EEEE, d MMMM yyyy", Locale.ENGLISH).format(now)}."
        else -> null
    }
}

private val localTimeVi = Regex(
    "(?:(?:bay gio|hien tai|luc nay) (?:la )?)?(?:may gio|may h|gio la bao nhieu)|gio (?:hien tai|luc nay)(?: la may gio)?"
)
private val localDateVi = Regex(
    "(?:hom nay (?:la )?)?(?:ngay may|ngay bao nhieu|thu may|thu may ngay may)|ngay(?: thang)? hom nay"
)
