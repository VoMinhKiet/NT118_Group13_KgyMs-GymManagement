package com.kgyms.app.ui.member.recommendation

import android.content.Context
import com.kgyms.app.data.model.memberAccountKey
import java.net.URLDecoder
import java.net.URLEncoder

internal fun recommendationOwnerKey(uid: String?): String =
    if (uid.isNullOrBlank()) "guest" else "member_${memberAccountKey(uid)}"

internal class RecommendationPreferences(context: Context, private val ownerKey: String) : RecommendationStore {
    private val storage = context.getSharedPreferences("kgyms_home_recommendations_v1", Context.MODE_PRIVATE)
    override fun read() = RecommendationJournalCodec.decode(storage.getString(ownerKey, null).orEmpty())
    override fun save(journal: RecommendationJournal) {
        storage.edit().putString(ownerKey, RecommendationJournalCodec.encode(journal)).apply()
    }
}

/** Only local exposure history and presentation IDs are persisted. */
internal object RecommendationJournalCodec {
    private fun escape(value: String) = URLEncoder.encode(value, "UTF-8")
    private fun unescape(value: String) = URLDecoder.decode(value, "UTF-8")

    fun encode(journal: RecommendationJournal): String = buildString {
        journal.selections.forEach { (channel, selection) ->
            appendLine(listOf("S", escape(channel), selection.day.toString(), escape(selection.context))
                .plus(selection.ids.map(::escape)).joinToString("\t"))
        }
        journal.exposures.forEach { (channel, entries) ->
            entries.forEach { entry -> appendLine("E\t${escape(channel)}\t${entry.day}\t${escape(entry.id)}") }
        }
    }

    fun decode(encoded: String): RecommendationJournal {
        val selections = mutableMapOf<String, RecommendationSelection>()
        val exposures = mutableMapOf<String, MutableList<RecommendationExposure>>()
        encoded.lineSequence().take(800).forEach { line ->
            val pieces = line.split('\t')
            val day = pieces.getOrNull(2)?.toLongOrNull() ?: return@forEach
            if (pieces.size !in 4..7) return@forEach
            try {
                val channel = unescape(pieces[1])
                when (pieces[0]) {
                    "S" -> selections[channel] = RecommendationSelection(day, unescape(pieces[3]),
                        pieces.drop(4).map(::unescape).distinct())
                    "E" -> exposures.getOrPut(channel, ::mutableListOf).add(RecommendationExposure(day, unescape(pieces[3])))
                }
            } catch (_: IllegalArgumentException) {
                // A corrupt local row does not invalidate other channels.
            }
        }
        return RecommendationJournal(selections, exposures)
    }
}
