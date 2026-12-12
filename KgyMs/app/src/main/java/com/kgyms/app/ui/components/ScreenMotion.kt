package com.kgyms.app.ui.components

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith

/**
 * Chuyển động chung khi đổi màn: trượt nhẹ (1/6 bề ngang) kèm mờ dần, ngắn để không thấy chậm.
 * Dùng cho AnimatedContent và NavHost để toàn app chuyển màn giống nhau.
 */
object ScreenMotion {
    private const val DURATION = 260
    private const val FADE_OUT = 120

    /** Mở màn sâu hơn: màn mới trượt vào từ phải. */
    val pushEnter: EnterTransition =
        slideInHorizontally(tween(DURATION, easing = FastOutSlowInEasing)) { it / 6 } +
            fadeIn(tween(DURATION, easing = LinearOutSlowInEasing))
    val pushExit: ExitTransition = fadeOut(tween(FADE_OUT))

    /** Quay lại: màn đang xem trượt ra phải, màn cũ hiện dần. */
    val popEnter: EnterTransition = fadeIn(tween(DURATION, easing = LinearOutSlowInEasing))
    val popExit: ExitTransition =
        slideOutHorizontally(tween(DURATION, easing = FastOutSlowInEasing)) { it / 6 } + fadeOut(tween(FADE_OUT))

    fun push(): ContentTransform = pushEnter togetherWith pushExit
    fun pop(): ContentTransform = popEnter togetherWith popExit

    /** Đổi tab ngang hàng: chỉ mờ chéo thật nhanh. */
    fun fade(): ContentTransform = fadeIn(tween(180, delayMillis = 60)) togetherWith fadeOut(tween(90))

    fun forward(isForward: Boolean): ContentTransform = if (isForward) push() else pop()
}
