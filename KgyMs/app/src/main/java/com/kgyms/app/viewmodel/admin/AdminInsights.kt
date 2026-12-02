package com.kgyms.app.viewmodel.admin

import java.util.Calendar

/** Một phần của biểu đồ tròn / một thanh ngang: [fraction] nằm trong 0..1. */
data class ChartSliceUi(val label: String, val value: String, val fraction: Float)

/** Các câu giải thích bằng lời cho số liệu Admin. Hàm thuần để kiểm thử được. */
object AdminInsights {

    /** Khoảng [đầu tháng trước, hết ngày tương ứng của tháng trước] để so sánh cùng kỳ. */
    fun lastMonthSamePeriod(now: Long): LongRange {
        val start = Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val thisMonthStart = start.timeInMillis
        start.add(Calendar.MONTH, -1)
        // add(MONTH) tự kéo ngày 31 về ngày cuối của tháng ngắn hơn.
        val sameDay = Calendar.getInstance().apply {
            timeInMillis = now
            add(Calendar.MONTH, -1)
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }
        return start.timeInMillis..minOf(sameDay.timeInMillis, thisMonthStart - 1)
    }

    fun revenue(current: Long, previousSamePeriod: Long): String = when {
        current == 0L && previousSamePeriod == 0L -> "Tháng này chưa thu được khoản nào."
        previousSamePeriod == 0L -> "Cùng kỳ tháng trước chưa có doanh thu nên chưa so sánh được."
        current == previousSamePeriod -> "Doanh thu bằng cùng kỳ tháng trước."
        else -> {
            val percent = Math.round(Math.abs(current - previousSamePeriod) * 100.0 / previousSamePeriod)
            val direction = if (current > previousSamePeriod) "tăng" else "giảm"
            "Doanh thu $direction $percent% so với cùng kỳ tháng trước."
        }
    }

    fun revenueTone(current: Long, previousSamePeriod: Long): AdminTone = when {
        previousSamePeriod == 0L -> AdminTone.Neutral
        current >= previousSamePeriod -> AdminTone.Positive
        else -> AdminTone.Critical
    }

    fun checkIns(today: Int, yesterday: Int): String = when {
        today == 0 -> "Hôm nay chưa có ai check-in."
        today > yesterday -> "Hôm nay có $today lượt vào, nhiều hơn hôm qua ${today - yesterday} lượt."
        today < yesterday -> "Hôm nay có $today lượt vào, ít hơn hôm qua ${yesterday - today} lượt."
        else -> "Hôm nay có $today lượt vào, bằng hôm qua."
    }

    fun members(active: Int, total: Int): String = when {
        total == 0 -> "Chưa có hội viên nào."
        active == 0 -> "Chưa hội viên nào đang có gói tập."
        active >= total -> "Tất cả $total hội viên đều đang có gói tập."
        else -> "$active trên $total hội viên đang có gói, còn ${total - active} người có thể mời đăng ký."
    }

    fun fraction(part: Long, total: Long): Float =
        if (total <= 0L) 0f else (part.toFloat() / total).coerceIn(0f, 1f)
}
