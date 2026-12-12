package com.kgyms.app.ui.admin.components

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kgyms.app.viewmodel.admin.AdminTone
import com.kgyms.app.viewmodel.admin.ChartSliceUi

/* Biểu đồ và khối giải thích tự vẽ bằng Compose, dùng chung cho các màn Admin. */

private val chartColors: List<Color>
    get() = listOf(AdminColors.Primary, AdminColors.Cyan, AdminColors.Yellow, AdminColors.Green, AdminColors.Pink)

/** Câu giải thích bằng lời, nền tô nhạt theo sắc thái. */
@Composable
fun AdminInsight(text: String, modifier: Modifier = Modifier, tone: AdminTone = AdminTone.Brand) {
    val color = if (tone == AdminTone.Neutral) AdminColors.TextSecondary else tone.color
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(color.copy(alpha = 0.12f))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(10.dp))
        Text(text, color = AdminColors.TextPrimary, fontSize = 13.sp, lineHeight = 18.sp)
    }
}

/** Thanh tiến độ ngang. */
@Composable
fun AdminProgressBar(fraction: Float, modifier: Modifier = Modifier, color: Color = AdminColors.Primary) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(AdminColors.SurfaceLight)
    ) {
        if (fraction > 0f) {
            Box(
                Modifier
                    .fillMaxWidth(fraction.coerceIn(0.02f, 1f))
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(4.dp))
                    .background(color)
            )
        }
    }
}

/** Thẻ "tỷ lệ": số lớn, thanh tiến độ và câu giải thích. */
@Composable
fun AdminRatioCard(
    title: String,
    value: String,
    fraction: Float,
    explanation: String,
    modifier: Modifier = Modifier,
    tone: AdminTone = AdminTone.Brand,
    onClick: (() -> Unit)? = null
) {
    val color = tone.color
    AdminCard(modifier = modifier, onClick = onClick) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(title, color = AdminColors.TextSecondary, fontSize = 13.sp, modifier = Modifier.weight(1f))
            Text(value, color = AdminColors.TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(10.dp))
        AdminProgressBar(fraction, color = color)
        Spacer(Modifier.height(8.dp))
        Text(explanation, color = AdminColors.TextSecondary, fontSize = 12.sp, lineHeight = 17.sp)
    }
}

/** Biểu đồ vòng tròn kèm chú thích: tên, số tiền và phần trăm của từng phần. */
@Composable
fun AdminDonutCard(title: String, slices: List<ChartSliceUi>, centerText: String, emptyText: String) {
    val colors = chartColors
    val track = AdminColors.SurfaceLight
    AdminCard {
        Text(title, color = AdminColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(12.dp))
        if (slices.none { it.fraction > 0f }) {
            Text(emptyText, color = AdminColors.TextSecondary, fontSize = 13.sp)
            return@AdminCard
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(112.dp)
                    .semantics { contentDescription = slices.joinToString { "${it.label} ${it.value}" } },
                contentAlignment = Alignment.Center
            ) {
                Canvas(Modifier.size(112.dp)) {
                    val stroke = 16.dp.toPx()
                    val topLeft = Offset(stroke / 2, stroke / 2)
                    val arc = Size(size.width - stroke, size.height - stroke)
                    drawArc(track, 0f, 360f, false, topLeft, arc, style = Stroke(stroke))
                    var start = -90f
                    slices.forEachIndexed { index, slice ->
                        val sweep = slice.fraction * 360f
                        drawArc(colors[index % colors.size], start, sweep, false, topLeft, arc, style = Stroke(stroke))
                        start += sweep
                    }
                }
                Text(centerText, color = AdminColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                slices.forEachIndexed { index, slice ->
                    Row(verticalAlignment = Alignment.Top) {
                        Box(Modifier.padding(top = 4.dp).size(10.dp).clip(CircleShape).background(colors[index % colors.size]))
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(slice.label, color = AdminColors.TextPrimary, fontSize = 13.sp)
                            Text(slice.value, color = AdminColors.TextSecondary, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}

/** Danh sách thanh ngang để so sánh (gói bán chạy, khung giờ). */
@Composable
fun AdminHorizontalBarsCard(title: String, slices: List<ChartSliceUi>) {
    val longest = slices.maxOfOrNull { it.fraction } ?: 0f
    AdminCard {
        Text(title, color = AdminColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        slices.forEach { slice ->
            val top = longest > 0f && slice.fraction == longest
            Spacer(Modifier.height(12.dp))
            Row {
                Text(slice.label, color = AdminColors.TextPrimary, fontSize = 13.sp, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                Text(slice.value, color = AdminColors.TextSecondary, fontSize = 12.sp, textAlign = TextAlign.End)
            }
            Spacer(Modifier.height(5.dp))
            AdminProgressBar(
                fraction = if (longest > 0f) slice.fraction / longest else 0f,
                color = if (top) AdminColors.Primary else AdminColors.Primary.copy(alpha = 0.45f)
            )
        }
    }
}

/** Công tắc 2 phần ở đầu trang Báo cáo. */
@Composable
fun AdminSegmented(options: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(AdminColors.SurfaceLight)
            .padding(4.dp)
    ) {
        options.forEach { (key, label) ->
            val active = key == selected
            val (press, flex) = rememberPressScale()
            Box(
                modifier = Modifier
                    .weight(1f)
                    .then(flex)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (active) AdminColors.Surface else Color.Transparent)
                    .clickable(press, LocalIndication.current, role = Role.Tab) { onSelect(key) }
                    .semantics { this.selected = active }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label,
                    color = if (active) AdminColors.Primary else AdminColors.TextSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}
