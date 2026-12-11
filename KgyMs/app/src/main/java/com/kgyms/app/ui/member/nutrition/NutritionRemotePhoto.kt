package com.kgyms.app.ui.member.nutrition

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import com.kgyms.app.BuildConfig
import com.kgyms.app.data.firebase.loadNutritionPhotoCatalog
import com.kgyms.app.ui.member.MemberPhoto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URI

internal val LocalNutritionPhotoLinks = staticCompositionLocalOf { emptyMap<String, String>() }

@Composable
internal fun rememberNutritionPhotoLinks(uid: String?): Map<String, String> {
    val context = LocalContext.current.applicationContext
    return key(uid) {
        val links by produceState(emptyMap<String, String>(), context, uid) {
            if (!BuildConfig.NUTRITION_REMOTE_PHOTOS || uid == null) return@produceState
            value = try {
                loadNutritionPhotoCatalog(context, uid)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                emptyMap()
            }
        }
        links
    }
}

@Composable
internal fun NutritionPhoto(id: String?, bundled: Int?, width: Int, modifier: Modifier, scale: ContentScale = ContentScale.Crop) {
    val url = if (LocalInspectionMode.current) null else LocalNutritionPhotoLinks.current[id]
    val bitmap = key(url) {
        val state by produceState(url?.let(NutritionPhotoLoader::cached)) {
            if (value == null && url != null) value = NutritionPhotoLoader.download(url)
        }
        state
    }
    if (bitmap != null) {
        val photo = remember(bitmap) { bitmap.asImageBitmap() }
        Image(photo, null, modifier, contentScale = scale)
    } else if (bundled != null) {
        MemberPhoto(bundled, width, modifier, scale)
    }
}

private object NutritionPhotoLoader {
    private const val MAX_BYTES = 2 * 1024 * 1024
    private const val MAX_EDGE = 2048
    private val downloads = Semaphore(3)
    private val bitmaps = object : LruCache<String, Bitmap>(6 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount
    }

    fun cached(url: String): Bitmap? = bitmaps.get(url)

    suspend fun download(url: String): Bitmap? = downloads.withPermit {
        cached(url) ?: withContext(Dispatchers.IO) {
            try {
                fetch(url)?.also { bitmaps.put(url, it) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
        }
    }

    private suspend fun fetch(url: String): Bitmap? {
        val connection = (URI(url).toURL().openConnection() as HttpURLConnection).apply {
            connectTimeout = 5_000
            readTimeout = 5_000
            instanceFollowRedirects = false
        }
        try {
            if (connection.responseCode != HttpURLConnection.HTTP_OK ||
                connection.contentLength > MAX_BYTES ||
                connection.contentType?.substringBefore(';') !in setOf("image/jpeg", "image/png", "image/webp", "image/avif")) return null
            val output = ByteArrayOutputStream()
            connection.inputStream.use { input ->
                val buffer = ByteArray(8192)
                while (true) {
                    kotlin.coroutines.coroutineContext.ensureActive()
                    val size = input.read(buffer)
                    if (size < 0) break
                    if (output.size() + size > MAX_BYTES) return null
                    output.write(buffer, 0, size)
                }
            }
            val data = output.toByteArray()
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(data, 0, data.size, options)
            if (options.outWidth !in 1..MAX_EDGE || options.outHeight !in 1..MAX_EDGE) return null
            options.inJustDecodeBounds = false
            while (maxOf(options.outWidth, options.outHeight) / (options.inSampleSize.coerceAtLeast(1) * 2) >= 640) {
                options.inSampleSize = options.inSampleSize.coerceAtLeast(1) * 2
            }
            return BitmapFactory.decodeByteArray(data, 0, data.size, options)
        } finally {
            connection.disconnect()
        }
    }
}
