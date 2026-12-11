package com.kgyms.app.ui.member

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.IntSize
import com.kgyms.app.BuildConfig
import com.kgyms.app.data.firebase.loadMemberMediaCatalog
import com.kgyms.app.data.local.MemberMediaDiskCache
import com.kgyms.app.data.local.loadCachedMemberMedia
import com.kgyms.app.data.model.MemberMediaCatalog
import com.kgyms.app.data.model.MemberMediaGroup
import com.kgyms.app.data.model.memberAccountKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URI

internal val LocalMemberMediaLinks = staticCompositionLocalOf { emptyMap<String, String>() }

@Composable
internal fun rememberMemberMediaLinks(uid: String?): Map<String, String> {
    val nutrition = rememberMediaGroup(uid, MemberMediaGroup.Nutrition, BuildConfig.NUTRITION_REMOTE_PHOTOS)
    val exercise = rememberMediaGroup(uid, MemberMediaGroup.Exercise, BuildConfig.EXERCISE_REMOTE_PHOTOS)
    return remember(nutrition, exercise) { nutrition + exercise }
}

@Composable
private fun rememberMediaGroup(uid: String?, group: MemberMediaGroup, enabled: Boolean): Map<String, String> {
    val context = LocalContext.current.applicationContext
    return key(uid, group, enabled) {
        val links by produceState(emptyMap<String, String>(), context) {
            if (!enabled || uid == null || context.packageName != "com.kgyms.app") return@produceState
            val store = context.getSharedPreferences("member_media_catalog_v1", Context.MODE_PRIVATE)
            val storageKey = "${group.node}_${memberAccountKey(uid)}"
            value = withContext(Dispatchers.IO) {
                runCatching {
                    val cached = JSONObject(store.getString(storageKey, "{}") ?: "{}")
                    val raw = MemberMediaCatalog.databaseKeys(group).mapNotNull { id ->
                        (cached.opt(id) as? String)?.let { id to it }
                    }.toMap()
                    MemberMediaCatalog.validated(group, raw)
                }.getOrDefault(emptyMap())
            }
            val fresh = try {
                loadMemberMediaCatalog(context, uid, group)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
            if (fresh != null) {
                val validated = MemberMediaCatalog.validated(group, fresh)
                value = validated
                val canonical = if (group == MemberMediaGroup.Exercise) validated.mapKeys { it.key.removePrefix("exercise:") }
                    else validated
                withContext(Dispatchers.IO) {
                    store.edit().putString(storageKey, JSONObject(canonical).toString()).apply()
                }
            }
        }
        links
    }
}

@Composable
internal fun MemberContentPhoto(
    id: String?,
    bundled: Int,
    sourceWidth: Int,
    modifier: Modifier,
    scale: ContentScale = ContentScale.Crop,
) {
    val links = LocalMemberMediaLinks.current
    val rawUrl = if (LocalInspectionMode.current) null else id?.let(links::get)
    if (rawUrl == null) {
        MemberPhoto(bundled, sourceWidth, modifier, scale)
        return
    }
    val context = LocalContext.current.applicationContext
    var size by remember { mutableStateOf(IntSize.Zero) }
    Box(modifier.onSizeChanged { size = it }) {
        val width = MemberMediaCatalog.requestedWidth(size.width, size.height, scale == ContentScale.Crop)
        val url = if (size == IntSize.Zero) null else MemberMediaCatalog.deliveryUrl(rawUrl, width)
        val bitmap = key(url) {
            val state by produceState(url?.let(MemberImageLoader::cached), context) {
                if (value == null && url != null) value = MemberImageLoader.load(context, url, width)
            }
            state
        }
        if (bitmap != null) {
            val photo = remember(bitmap) { bitmap.asImageBitmap() }
            Image(photo, null, Modifier.matchParentSize(), contentScale = scale)
        } else {
            MemberPhoto(bundled, sourceWidth, Modifier.matchParentSize(), scale)
        }
    }
}

private object MemberImageLoader {
    private const val MAX_BYTES = 2 * 1024 * 1024
    private const val MAX_EDGE = 2048
    private val downloads = Semaphore(3)
    private val bitmaps = object : LruCache<String, Bitmap>(8 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount
    }
    private var diskCache: MemberMediaDiskCache? = null

    fun cached(url: String): Bitmap? = bitmaps.get(url)

    @Synchronized
    private fun disk(context: Context): MemberMediaDiskCache =
        diskCache ?: MemberMediaDiskCache(File(context.cacheDir, "member_media_v1"), 24L * 1024 * 1024, MAX_BYTES)
            .also { diskCache = it }

    suspend fun load(context: Context, url: String, width: Int): Bitmap? = downloads.withPermit {
        cached(url) ?: withContext(Dispatchers.IO) {
            loadCachedMemberMedia(url, disk(context), { decode(it, width) }, ::fetch)
                ?.also { bitmaps.put(url, it) }
        }
    }

    private fun decode(data: ByteArray, targetWidth: Int): Bitmap? {
        val options = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
            inSampleSize = 1
        }
        BitmapFactory.decodeByteArray(data, 0, data.size, options)
        if (options.outWidth !in 1..MAX_EDGE || options.outHeight !in 1..MAX_EDGE) return null
        options.inJustDecodeBounds = false
        while (maxOf(options.outWidth, options.outHeight) / (options.inSampleSize * 2) >= targetWidth) {
            options.inSampleSize *= 2
        }
        return BitmapFactory.decodeByteArray(data, 0, data.size, options)
    }

    private suspend fun fetch(url: String): ByteArray? {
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
                    val count = input.read(buffer)
                    if (count < 0) break
                    if (output.size() + count > MAX_BYTES) return null
                    output.write(buffer, 0, count)
                }
            }
            return output.toByteArray()
        } finally {
            connection.disconnect()
        }
    }
}
