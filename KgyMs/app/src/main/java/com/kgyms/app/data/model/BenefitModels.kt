package com.kgyms.app.data.model

data class InBodyRecord(
    val id: String,
    val date: String,
    val weightKg: Double,
    val bodyFatPct: Double,
    val muscleKg: Double,
    val note: String
)

/** [perMonth]: 0 = gói hiện tại không có InBody, -1 = không giới hạn. */
data class InBodyData(val perMonth: Int = 0, val records: List<InBodyRecord> = emptyList())

data class ProgressEntry(val id: String, val date: String, val note: String, val weightKg: Double)

data class Coaching(
    val canWrite: Boolean = false,
    val plan: String = "",
    val planUpdatedAt: String = "",
    val progress: List<ProgressEntry> = emptyList()
)
