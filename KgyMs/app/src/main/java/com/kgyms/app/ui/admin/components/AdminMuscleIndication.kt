package com.kgyms.app.ui.admin.components

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/*
 * ================================================================
 * HIỆU ỨNG "QUẢ TẠ ĐẬP VỠ NÚT" (theo nút vỡ trong game Crash)
 * ----------------------------------------------------------------
 * Nhấn:  quả tạ đôi (dáng theo localWorkspace/qua_ta.png) hiện ngay chỗ ngón tay
 *        chạm, làm nền mờ phía sau chữ, có bóng mờ bên dưới. Giữ tay thì tạ đứng yên.
 * Thả:   tạ nhỏ dần và nghiêng nhẹ như đang rơi (0,17s), bóng gọn và đậm dần.
 *        Chạm nút: rung nhẹ, chớp sáng + vòng sóng, nền đổi sang màu nhấn Admin, vết nứt
 *        kiểu Crash (rãnh có viền sáng) chạy từ chỗ chạm ra mép, vài mảnh quanh tạ lún
 *        xuống, mảnh vụn xoay văng ra, cả nút giật 1 cái (rememberPressScale).
 *        Giữ 0,26s rồi vết nứt liền lại từ mép vào trong lúc nền mờ về (0,22s).
 *        Hành động của nút vẫn chạy ngay lúc thả tay, không phải chờ hiệu ứng.
 * Huỷ:   (vuốt cuộn danh sách) tạ mờ đi, không nứt.
 *
 * Dùng thay cho ripple: AdminAppearance cung cấp qua LocalIndication nên mọi
 * clickable/selectable/combinedClickable trong Admin tự có hiệu ứng.
 * Nút Material (Button, IconButton, FAB) tự dùng ripple riêng -> dùng
 * rememberAdminMuscle(shape, container, content) và để màu nền nút trong suốt.
 * ================================================================
 */

/**
 * Indication "quả tạ đập vỡ nút", cắt theo [shape].
 * [container]: khác Transparent thì tự vẽ nền nút dưới lớp hiệu ứng (nút Material).
 * [content]: màu chữ/icon của nút, để chọn màu nứt cho chữ vẫn đọc được
 * (Unspecified = màu chữ chính của Admin).
 */
class AdminMuscleIndication(
    private val shape: Shape = RectangleShape,
    private val container: Color = Color.Transparent,
    private val content: Color = Color.Unspecified,
) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode =
        DumbbellIndicationNode(interactionSource, shape, container, content)

    override fun equals(other: Any?): Boolean =
        other is AdminMuscleIndication && other.shape == shape &&
            other.container == container && other.content == content

    override fun hashCode(): Int = (31 * shape.hashCode() + container.hashCode()) * 31 + content.hashCode()

    companion object {
        /** Bản mặc định, AdminAppearance cung cấp qua LocalIndication. */
        val Default = AdminMuscleIndication()
    }
}

/**
 * Source + modifier cho một nút Material: hiệu ứng quả tạ dưới chữ + cú giật lúc tạ chạm nút.
 * Truyền source vào interactionSource của nút, đặt modifier ĐẦU chuỗi modifier,
 * và cho màu nền của nút = Color.Transparent (nền thật truyền qua [container]).
 */
@Composable
internal fun rememberAdminMuscle(
    shape: Shape,
    container: Color = Color.Transparent,
    content: Color = Color.Unspecified,
): Pair<MutableInteractionSource, Modifier> {
    val (source, flex) = rememberPressScale()
    return source to flex.indication(source, AdminMuscleIndication(shape, container, content))
}

/* ============================ THAM SỐ ============================ */

/** Thời gian tạ rơi sau khi thả tay; rememberPressScale giật nút đúng lúc này. */
internal const val ADMIN_DUMBBELL_FALL_MS = 170

private const val HOLD_POP_MS = 60          // tạ bật ra lúc vừa nhấn (to hơn 8% rồi về đúng cỡ)
private const val END_SCALE = 0.5f          // tạ nhỏ lại còn một nửa khi chạm nút
private const val TILT_DEG = 9f             // tạ nghiêng tối đa giữa lúc rơi, chạm nút thì thẳng lại
private const val SPREAD_MS = 60f           // vết nứt chạy từ chỗ chạm ra tới mép
private const val FLASH_MS = 90f            // chớp sáng
private const val RING_MS = 240f            // vòng sóng lan ra
private const val CRACK_HOLD_MS = 260       // giữ vết nứt
private const val HEAL_MS = 220             // vết nứt liền lại từ mép vào, nền mờ về
private const val CANCEL_FADE_MS = 150      // huỷ nhấn (cuộn danh sách): tạ mờ đi
private const val DEBRIS_MS = 440f          // mảnh vụn bay rồi rơi
private const val DEBRIS_COUNT = 10
private const val MAX_CRACK_ROWS = 5       // giới hạn lưới vết nứt: thẻ/ô rất lớn không làm tính toán phình ra
private const val MAX_CRACK_COLS = 7
private const val DEBRIS_FIELDS = 10        // góc bay, tốc độ, tốc độ xoay, cỡ, 3 cặp (góc, bán kính) đỉnh
private const val DUMBBELL_ALPHA = 0.45f    // tạ là nền mờ, không lấn chữ
private const val DUMBBELL_ASPECT = 2.05f   // rộng / cao của quả tạ
private const val DUMBBELL_MAX_DP = 64f
private const val DENT_RATIO = 0.62f        // vùng lún quanh tạ: bán kính = 0,62 × chiều cao tạ

// Tạ xám như ảnh mẫu: vành/thân tối + mặt đĩa sáng; trên nền tối dùng tông sáng hơn.
private val HoldDarkOnDark = Color(0xFF696969)
private val HoldLightOnDark = Color(0xFF969696)
private val HoldDarkOnLight = Color(0xFF3C3C3C)
private val HoldLightOnLight = Color(0xFF646464)
private val DentShades = floatArrayOf(0.26f, 0.14f, 0.22f, 0.10f)

private enum class Phase { Idle, Hold, Fall, Crack }

/** Một đoạn vết nứt, [start] là đầu gần chỗ chạm; dày hơn ở gần chỗ chạm. */
private class CrackLine(val start: Offset, val end: Offset, val width: Float, val near: Float, val far: Float)

/** Vết nứt + các mảnh lún quanh tạ, tính 1 lần cho mỗi lần đập. */
private class CrackPlan(val lines: List<CrackLine>, val dents: List<Path>, val reach: Float)

/* ============================ NODE ============================ */

private class DumbbellIndicationNode(
    private val source: InteractionSource,
    private val shape: Shape,
    private val container: Color,
    private val content: Color,
) : Modifier.Node(), DrawModifierNode, CompositionLocalConsumerModifierNode {

    // Khởi tạo lười: hàng trăm nút trong danh sách không tốn bộ nhớ cho tới khi được chạm.
    private val holdPop by lazy(LazyThreadSafetyMode.NONE) { Animatable(1f) }
    private val fall by lazy(LazyThreadSafetyMode.NONE) { Animatable(0f) }
    private val fade by lazy(LazyThreadSafetyMode.NONE) { Animatable(0f) }          // độ hiện của tạ lúc giữ / lúc huỷ
    private val impactClock by lazy(LazyThreadSafetyMode.NONE) { Animatable(0f) }   // số ms kể từ lúc tạ chạm nút
    private var phase = Phase.Idle
    private var touch = Offset.Unspecified
    private var seed = 0
    private var tiltSign = 1f
    private var plan: CrackPlan? = null
    private var planSize = Size.Zero
    private var planSeed = -1
    private val debris by lazy(LazyThreadSafetyMode.NONE) { FloatArray(DEBRIS_COUNT * DEBRIS_FIELDS) }
    private var job: Job? = null
    private val clipShapePath by lazy(LazyThreadSafetyMode.NONE) { Path() }
    private val shard by lazy(LazyThreadSafetyMode.NONE) { Path() }
    private val layerPaint by lazy(LazyThreadSafetyMode.NONE) { Paint() }
    // Kích thước, tâm và cỡ tạ ghi lại lúc giữ tay để dựng vết nứt ở luồng nền trong lúc tạ rơi.
    private var lastSize = Size.Zero
    private var lastCenter = Offset.Zero
    private var lastDbH = 0f
    private var lastDp = 1f

    override fun onAttach() {
        coroutineScope.launch {
            source.interactions.collect { interaction ->
                when (interaction) {
                    is PressInteraction.Press -> onPress(interaction.pressPosition)
                    is PressInteraction.Release -> onRelease()
                    is PressInteraction.Cancel -> onCancel()
                }
            }
        }
    }

    private fun onPress(position: Offset) {
        job?.cancel()
        touch = position
        seed = System.nanoTime().toInt()
        tiltSign = if (seed and 1 == 0) 1f else -1f
        phase = Phase.Hold
        // UNDISPATCHED: hiện ngay trong lúc gọi, để chạm nhanh trong danh sách (Press rồi Release liền) vẫn thấy.
        job = coroutineScope.launch(start = CoroutineStart.UNDISPATCHED) {
            fade.snapTo(1f)
            fall.snapTo(0f)
            impactClock.snapTo(0f)
            holdPop.snapTo(0f)
            invalidateDraw()
            holdPop.animateTo(1f, tween(HOLD_POP_MS, easing = LinearEasing))
        }
    }

    private fun onRelease() {
        if (phase != Phase.Hold) return
        job?.cancel()
        val planSize0 = lastSize
        val center0 = lastCenter
        val dbH0 = lastDbH
        val dp0 = lastDp
        val seed0 = seed
        job = coroutineScope.launch {
            holdPop.snapTo(1f)
            setPhase(Phase.Fall)
            // Tính vết nứt (Voronoi) ở luồng nền song song với lúc tạ rơi, để khung hình lúc đập không bị khựng.
            val planJob = if (planSize0.minDimension > 0f) async(Dispatchers.Default) {
                buildCrackPlan(planSize0, center0, dbH0 * DENT_RATIO, dp0, Random(seed0))
            } else null
            fall.animateTo(1f, tween(ADMIN_DUMBBELL_FALL_MS, easing = LinearEasing))
            impactHaptic()
            if (planJob != null) {
                plan = planJob.await()
                planSize = planSize0
                planSeed = seed0
                seedDebris(Random(seed0 + 7))
            }
            setPhase(Phase.Crack)
            val total = CRACK_HOLD_MS + HEAL_MS
            impactClock.animateTo(total.toFloat(), tween(total, easing = LinearEasing))
            setPhase(Phase.Idle)
            // Trả bộ nhớ của vết nứt ngay sau khi xong.
            plan = null
            planSeed = -1
        }
    }

    private fun onCancel() {
        if (phase != Phase.Hold) return
        job?.cancel()
        job = coroutineScope.launch {
            fade.animateTo(0f, tween(CANCEL_FADE_MS))
            setPhase(Phase.Idle)
        }
    }

    private fun setPhase(next: Phase) {
        phase = next
        invalidateDraw()
    }

    /** Rung nhẹ đúng lúc tạ chạm nút (cùng kiểu rung với nút Xác nhận). */
    private fun impactHaptic() {
        val type = if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY
        currentValueOf(LocalView).performHapticFeedback(type)
    }

    override fun ContentDrawScope.draw() {
        val outline = if (container.alpha > 0f || shape !== RectangleShape)
            shape.createOutline(size, layoutDirection, this) else null
        if (container.alpha > 0f && outline != null) drawOutline(outline, container)

        if (phase != Phase.Idle && size.minDimension > 0f) {
            val paint: DrawScope.() -> Unit = { drawEffect() }
            if (outline == null) {
                clipRect(block = paint)
            } else {
                clipShapePath.reset()
                clipShapePath.addOutline(outline)
                clipPath(clipShapePath, block = paint)
            }
        }
        // Hiệu ứng vẽ trước nội dung -> chữ, icon luôn nằm trên.
        drawContent()
    }

    private fun DrawScope.drawEffect() {
        val w = size.width
        val h = size.height
        // Tạ cao ~80% nút (tối đa 64dp), đặt ở chỗ chạm nhưng không lòi ra ngoài nút.
        val dbH = minOf(h * 0.8f, DUMBBELL_MAX_DP.dp.toPx(), w * 0.86f / DUMBBELL_ASPECT)
        val half = dbH * DUMBBELL_ASPECT / 2f
        val p = if (touch != Offset.Unspecified) touch else Offset(w / 2f, h / 2f)
        val cx = if (w > half * 2f) p.x.coerceIn(half, w - half) else w / 2f
        val cy = if (h > dbH) p.y.coerceIn(dbH / 2f, h - dbH / 2f) else h / 2f
        val center = Offset(cx, cy)
        lastSize = size
        lastCenter = center
        lastDbH = dbH
        lastDp = 1.dp.toPx()

        when (phase) {
            Phase.Hold, Phase.Fall -> drawFalling(center, dbH)
            Phase.Crack -> drawCracked(center, dbH)
            Phase.Idle -> Unit
        }
    }

    /** Tạ lúc giữ tay và lúc đang rơi, kèm bóng đổ trên mặt nút. */
    private fun DrawScope.drawFalling(center: Offset, dbH: Float) {
        val a = fade.value
        if (a <= 0.01f) return
        val dbScale: Float
        val height: Float      // 1 = còn ở cao (vừa nhấn), 0 = chạm mặt nút
        val angle: Float
        if (phase == Phase.Hold) {
            dbScale = 1f + 0.08f * (1f - holdPop.value)
            height = 1f
            angle = 0f
        } else {
            val k = fall.value
            dbScale = 1f - (1f - END_SCALE) * k * k          // rơi nhanh dần
            height = 1f - k * k
            angle = tiltSign * TILT_DEG * sin(PI.toFloat() * k)
        }
        // Bóng: elip mờ ở cỡ lúc chạm; còn cao thì to, nhạt, lệch xuống; rơi gần tới thì gọn, đậm.
        val grow = 1f + 0.5f * height
        val shadowW = dbH * DUMBBELL_ASPECT * END_SCALE * grow * 0.5f
        val shadowH = dbH * END_SCALE * grow * 0.42f
        val shadowCenter = Offset(
            center.x + 1.5.dp.toPx() * height,
            center.y + dbH * 0.18f * END_SCALE + 6.dp.toPx() * height,
        )
        val shadowAlpha = (0.10f + 0.25f * (1f - height)) * a
        val radius = shadowH * 1.4f
        scale(scaleX = shadowW / shadowH, scaleY = 1f, pivot = shadowCenter) {
            drawCircle(
                brush = Brush.radialGradient(
                    0f to Color.Black.copy(alpha = shadowAlpha),
                    0.5f to Color.Black.copy(alpha = shadowAlpha * 0.8f),
                    1f to Color.Transparent,
                    center = shadowCenter,
                    radius = radius,
                ),
                radius = radius,
                center = shadowCenter,
            )
        }
        val darkBg = if (container.alpha > 0f) container.luminance() < 0.2f else AdminColors.isDarkTheme
        rotate(angle, pivot = center) {
            drawDumbbell(
                center, dbH * dbScale,
                if (darkBg) HoldDarkOnDark else HoldDarkOnLight,
                if (darkBg) HoldLightOnDark else HoldLightOnLight,
                DUMBBELL_ALPHA * a,
            )
        }
    }

    /** Nút sau khi tạ chạm: nền màu nhấn, vết nứt lan ra rồi liền lại, mảnh lún, chớp sáng, vòng sóng, mảnh vụn. */
    private fun DrawScope.drawCracked(center: Offset, dbH: Float) {
        val v = impactClock.value
        val heal = ((v - CRACK_HOLD_MS) / HEAL_MS).coerceIn(0f, 1f)
        val a = 1f - heal
        if (a <= 0.01f) return

        // Chữ sáng -> nền màu nhấn đậm; chữ tối -> nền màu nhấn nhạt. Vết nứt đậm hơn nền.
        val text = if (content != Color.Unspecified) content else AdminColors.TextPrimary
        val lightText = text.luminance() > 0.4f
        val accent = AdminColors.Primary
        val fill = if (lightText) lerp(accent, Color.Black, 0.25f) else lerp(accent, Color.White, 0.7f)
        val crack = if (lightText) lerp(accent, Color.Black, 0.75f) else lerp(accent, Color.Black, 0.45f)
        val darkFill = fill.luminance() < 0.5f

        if (planSeed != seed || planSize != size) {
            plan = buildCrackPlan(size, center, dbH * DENT_RATIO, 1.dp.toPx(), Random(seed))
            seedDebris(Random(seed + 7))
            planSize = size
            planSeed = seed
        }
        val crackPlan = plan ?: return

        drawRect(fill, alpha = a)
        // Vết nứt chạy ra mép trong 60ms; lúc liền lại thì rút dần về chỗ chạm.
        val reach = if (heal == 0f) crackPlan.reach * easeOut(min(1f, v / SPREAD_MS))
        else crackPlan.reach * (1f - heal * heal)
        // Mảnh lún quanh tạ.
        if (reach > dbH * DENT_RATIO * 0.5f) {
            crackPlan.dents.forEachIndexed { i, dent ->
                drawPath(dent, crack, alpha = DentShades[i % DentShades.size] * a)
            }
        }
        // Rãnh nứt: viền sáng lệch xuống-phải phía dưới, nét nứt đậm phía trên.
        val bevel = Offset(0.9.dp.toPx(), 0.9.dp.toPx())
        drawCrackLines(crackPlan, reach, bevel, lerp(fill, Color.White, 0.45f), 0.6f, a)
        drawCrackLines(crackPlan, reach, Offset.Zero, crack, 1f, a)
        // Tạ nằm lại ở tâm vết nứt.
        drawDumbbell(center, dbH * END_SCALE, crack, lerp(crack, fill, 0.35f), DUMBBELL_ALPHA * a)
        // Chớp sáng.
        if (v < FLASH_MS) drawRect(Color.White, alpha = 0.45f * (1f - v / FLASH_MS))
        // Vòng sóng.
        if (v < RING_MS) {
            val q = v / RING_MS
            drawCircle(
                color = if (darkFill) Color.White else crack,
                radius = dbH * 0.3f + crackPlan.reach * 0.9f * easeOut(q),
                center = center,
                alpha = (if (darkFill) 0.7f else 0.45f) * (1f - q),
                style = Stroke(width = (0.6f + 2.6f * (1f - q)).dp.toPx()),
            )
        }
        // Mảnh vụn: nửa màu nứt, nửa màu sáng hơn nền.
        val alt = if (darkFill) lerp(fill, Color.White, 0.4f) else lerp(fill, crack, 0.45f)
        drawDebris(center, v, crack, alt, a)
    }

    private fun DrawScope.drawCrackLines(plan: CrackPlan, reach: Float, offset: Offset, color: Color, widthScale: Float, alpha: Float) {
        for (line in plan.lines) {
            if (reach <= line.near) continue
            val end = if (reach >= line.far) line.end
            else line.start + (line.end - line.start) * ((reach - line.near) / max(1e-3f, line.far - line.near))
            drawLine(color, line.start + offset, end + offset, line.width * widthScale, StrokeCap.Round, alpha = alpha)
        }
    }

    /**
     * Tạ đôi nhìn hơi chếch từ bên trái: mỗi bên 3 đĩa bậc thang (lớn ở trong), mỗi đĩa là
     * khối trụ thân tối + mặt elip sáng ở đầu trái. Vẽ vào một lớp riêng rồi phủ [alpha]
     * để chỗ các đĩa chồng nhau không bị đậm hơn.
     */
    private fun DrawScope.drawDumbbell(c: Offset, h: Float, dark: Color, light: Color, alpha: Float) {
        if (alpha <= 0.01f || h <= 1f) return
        layerPaint.alpha = alpha
        drawContext.canvas.saveLayer(Rect(c.x - h * 1.1f, c.y - h * 0.55f, c.x + h * 1.1f, c.y + h * 0.55f), layerPaint)

        fun plate(left: Float, right: Float, heightRatio: Float) {
            val hh = heightRatio * h / 2f
            val rx = 0.26f * hh
            drawRect(dark, Offset(left, c.y - hh), Size(right - left, hh * 2f))
            drawOval(dark, Offset(right - rx, c.y - hh), Size(rx * 2f, hh * 2f))
            drawOval(light, Offset(left - rx, c.y - hh), Size(rx * 2f, hh * 2f))
        }

        val bar = h * 0.72f
        val innerRight = c.x + bar / 2f
        val innerLeft = c.x - bar / 2f
        // Bên phải: vẽ từ ngoài vào trong (đĩa gần hơn đè lên đĩa xa hơn).
        plate(innerRight + 0.37f * h, innerRight + 0.50f * h, 0.66f)
        plate(innerRight + 0.22f * h, innerRight + 0.37f * h, 0.84f)
        plate(innerRight, innerRight + 0.22f * h, 1f)
        val barH = h * 0.12f
        drawRect(light, Offset(innerLeft, c.y - barH / 2f), Size(bar, barH))
        // Bên trái: vẽ từ trong ra ngoài.
        plate(innerLeft - 0.22f * h, innerLeft, 1f)
        plate(innerLeft - 0.37f * h, innerLeft - 0.22f * h, 0.84f)
        plate(innerLeft - 0.50f * h, innerLeft - 0.37f * h, 0.66f)

        drawContext.canvas.restore()
    }

    private fun seedDebris(random: Random) {
        for (i in 0 until DEBRIS_COUNT) {
            val o = i * DEBRIS_FIELDS
            debris[o] = -PI.toFloat() * random.nextFloat()             // hướng bay (lên trên)
            debris[o + 1] = 0.08f + 0.12f * random.nextFloat()         // tốc độ, dp/ms
            debris[o + 2] = (random.nextFloat() * 2f - 1f) * 0.02f     // tốc độ xoay, rad/ms
            debris[o + 3] = 2f + 3f * random.nextFloat()               // cỡ, dp
            // 3 đỉnh tam giác méo: góc tăng dần để không tự cắt nhau.
            val angles = FloatArray(3) { random.nextFloat() * 2f * PI.toFloat() }.sorted()
            for (k in 0 until 3) {
                debris[o + 4 + k * 2] = angles[k]
                debris[o + 5 + k * 2] = 0.6f + 0.4f * random.nextFloat()
            }
        }
    }

    /** Mảnh vụn tam giác méo bắn lên từ chỗ tạ chạm, vừa bay vừa xoay, rơi theo trọng lực, nhỏ dần. */
    private fun DrawScope.drawDebris(c: Offset, t: Float, color: Color, alt: Color, a: Float) {
        if (t >= DEBRIS_MS) return
        val dp = 1.dp.toPx()
        val life = 1f - t / DEBRIS_MS
        for (i in 0 until DEBRIS_COUNT) {
            val o = i * DEBRIS_FIELDS
            val dir = debris[o]
            val speed = debris[o + 1]
            val spin = debris[o + 2] * t
            val s = debris[o + 3] * life * dp
            val x = c.x + cos(dir) * speed * t * dp
            val y = c.y + (sin(dir) * speed * t + 0.0003f * t * t) * dp
            shard.reset()
            for (k in 0 until 3) {
                val ang = debris[o + 4 + k * 2] + spin
                val r = debris[o + 5 + k * 2] * s
                if (k == 0) shard.moveTo(x + cos(ang) * r, y + sin(ang) * r)
                else shard.lineTo(x + cos(ang) * r, y + sin(ang) * r)
            }
            shard.close()
            drawPath(shard, if (i % 2 == 0) color else alt, alpha = a)
        }
    }
}

private fun easeOut(x: Float): Float {
    val u = 1f - x
    return 1f - u * u * u
}

/* ============================ VẾT NỨT ============================ */

private data class EdgeKey(val ax: Int, val ay: Int, val bx: Int, val by: Int)

/**
 * Vết nứt kiểu Crash: chia nút thành các mảnh Voronoi (lưới điểm hơi lệch + 4 điểm sát chỗ
 * tạ chạm để mảnh quanh đó nhỏ và dày đặc), lấy các cạnh giữa các mảnh (bỏ cạnh nằm trên
 * viền nút), bẻ mỗi cạnh thành 3 đoạn răng cưa. Nét dày ~4dp ở gần chỗ chạm, mảnh dần ra xa.
 * 4 mảnh sát chỗ chạm, cắt trong vòng tròn bán kính [dentRadius], là các mảnh bị lún.
 */
private fun buildCrackPlan(size: Size, impact: Offset, dentRadius: Float, dp: Float, random: Random): CrackPlan {
    val w = size.width
    val h = size.height
    fun jitter(range: Float) = (random.nextFloat() * 2f - 1f) * range

    val rows = if (h < 34f * dp) 1 else max(2, (h / (48f * dp)).roundToInt()).coerceAtMost(MAX_CRACK_ROWS)
    val rowH = h / rows
    val cols = max(2, (w / (rowH * 2f)).roundToInt()).coerceAtMost(MAX_CRACK_COLS)
    val colW = w / cols
    val grid = ArrayList<Offset>(rows * cols)
    for (r in 0 until rows) for (c in 0 until cols) {
        grid += Offset((c + 0.5f) * colW + jitter(0.3f) * colW, (r + 0.5f) * rowH + jitter(0.3f) * rowH)
    }
    val start = random.nextFloat() * 2f * PI.toFloat()
    val radius = min(colW, rowH) * 0.45f
    val near = List(4) { k ->
        val angle = start + k * PI.toFloat() / 2f + jitter(0.3f)
        Offset(impact.x + cos(angle) * radius, impact.y + sin(angle) * radius * 0.75f)
    }
    val minGap = min(colW, rowH) * 0.7f
    val sites = grid.filter { s -> near.all { (s - it).getDistance() > minGap } } + near
    val firstNear = sites.size - near.size

    // Vòng tròn 16 cạnh quanh chỗ chạm để cắt ra các mảnh lún.
    val disc = List(16) { i ->
        val ang = i * 2f * PI.toFloat() / 16f
        Offset(impact.x + cos(ang) * dentRadius, impact.y + sin(ang) * dentRadius)
    }

    val eps = 0.5f
    fun onBorder(p: Offset) = p.x < eps || p.x > w - eps || p.y < eps || p.y > h - eps
    val seen = HashSet<EdgeKey>()
    val lines = ArrayList<CrackLine>()
    val dents = ArrayList<Path>()
    val far = max(1f, hypot(w, h) * 0.5f)
    val maxWidth = hypot(w, h) * 0.06f
    fun add(a: Offset, b: Offset) {
        val mid = (a + b) / 2f
        val dist = min(1f, (mid - impact).getDistance() / far)
        val width = min(maxWidth, (4f - 1.6f * dist) * dp)
        val da = (a - impact).getDistance()
        val db = (b - impact).getDistance()
        lines += if (da <= db) CrackLine(a, b, width, da, db) else CrackLine(b, a, width, db, da)
    }

    for (i in sites.indices) {
        val s = sites[i]
        var cell = listOf(Offset(0f, 0f), Offset(w, 0f), Offset(w, h), Offset(0f, h))
        for (j in sites.indices) {
            if (i == j) continue
            val o = sites[j]
            val d = o - s
            val m = (s + o) / 2f
            cell = clipHalfPlane(cell, d, m.x * d.x + m.y * d.y)
            if (cell.isEmpty()) break
        }
        if (i >= firstNear && cell.size >= 3) {
            var dent = cell
            for (k in disc.indices) {
                val p0 = disc[k]
                val p1 = disc[(k + 1) % disc.size]
                val normal = Offset(p1.y - p0.y, -(p1.x - p0.x))      // pháp tuyến hướng ra ngoài
                dent = clipHalfPlane(dent, normal, p0.x * normal.x + p0.y * normal.y)
                if (dent.isEmpty()) break
            }
            if (dent.size >= 3) dents += Path().apply {
                moveTo(dent[0].x, dent[0].y)
                for (k in 1 until dent.size) lineTo(dent[k].x, dent[k].y)
                close()
            }
        }
        for (k in cell.indices) {
            val p = cell[k]
            val q = cell[(k + 1) % cell.size]
            if (onBorder(p) && onBorder(q) && (abs(p.x - q.x) < eps || abs(p.y - q.y) < eps)) continue
            val pk = p.x.roundToInt() to p.y.roundToInt()
            val qk = q.x.roundToInt() to q.y.roundToInt()
            val key = if (pk.first < qk.first || (pk.first == qk.first && pk.second <= qk.second))
                EdgeKey(pk.first, pk.second, qk.first, qk.second) else EdgeKey(qk.first, qk.second, pk.first, pk.second)
            if (!seen.add(key)) continue
            val d = q - p
            val len = d.getDistance()
            if (len < 1f) continue
            val n = Offset(-d.y / len, d.x / len)
            val p1 = p + d * 0.33f + n * (jitter(0.12f) * len)
            val p2 = p + d * 0.66f + n * (jitter(0.12f) * len)
            add(p, p1)
            add(p1, p2)
            add(p2, q)
        }
    }
    // Xa nhất từ chỗ chạm tới các góc nút: vết nứt lan tới đây là phủ kín.
    val reach = maxOf(
        hypot(impact.x, impact.y), hypot(w - impact.x, impact.y),
        hypot(impact.x, h - impact.y), hypot(w - impact.x, h - impact.y),
    )
    return CrackPlan(lines, dents, reach)
}

/** Sutherland–Hodgman: giữ phần đa giác thoả dot(p, d) <= c. */
private fun clipHalfPlane(poly: List<Offset>, d: Offset, c: Float): List<Offset> {
    val out = ArrayList<Offset>(poly.size + 2)
    for (i in poly.indices) {
        val p = poly[i]
        val q = poly[(i + 1) % poly.size]
        val fp = p.x * d.x + p.y * d.y - c
        val fq = q.x * d.x + q.y * d.y - c
        if (fp <= 0f) out += p
        if ((fp <= 0f) != (fq <= 0f)) {
            val t = fp / (fp - fq)
            out += Offset(p.x + (q.x - p.x) * t, p.y + (q.y - p.y) * t)
        }
    }
    return out
}
