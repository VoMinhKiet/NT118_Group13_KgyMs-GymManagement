package com.kgyms.app.ui.member

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Decodes bundled 4:3 JPEGs at the nearest size that covers the rendered photo. */
@Composable
internal fun MemberPhoto(resource: Int, sourceWidth: Int, modifier: Modifier, scale: ContentScale) {
    if (LocalInspectionMode.current) {
        Image(painterResource(resource), null, modifier, contentScale = scale)
        return
    }
    val resources = LocalContext.current.resources
    var size by remember { mutableStateOf(IntSize.Zero) }
    Box(modifier.onSizeChanged { size = it }) {
        if (size != IntSize.Zero) {
            val sample = memberPhotoSampleSize(sourceWidth, size.width, size.height, scale == ContentScale.Crop)
            key(resources, resource, sample) {
                val bitmap by produceState<ImageBitmap?>(null) {
                    value = withContext(Dispatchers.IO) {
                        val options = BitmapFactory.Options().apply {
                            inSampleSize = sample
                            inScaled = false
                        }
                        BitmapFactory.decodeResource(resources, resource, options)?.asImageBitmap()
                    }
                }
                bitmap?.let { Image(it, null, Modifier.matchParentSize(), contentScale = scale) }
            }
        }
    }
}

internal fun memberPhotoSampleSize(sourceWidth: Int, targetWidth: Int, targetHeight: Int, crop: Boolean): Int {
    val xScale = targetWidth.toFloat() / sourceWidth
    val yScale = targetHeight / (sourceWidth * .75f)
    val scale = if (crop) maxOf(xScale, yScale) else minOf(xScale, yScale)
    var sample = 1
    while (scale * sample * 2 <= 1f && sample < 8) sample *= 2
    return sample
}
