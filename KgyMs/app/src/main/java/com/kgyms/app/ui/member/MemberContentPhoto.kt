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
import com.kgyms.app.data.local.MemberMediaRequestLocks
import com.kgyms.app.data.local.loadCachedMemberMedia
import com.kgyms.app.data.logMemberMedia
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
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URI
import java.net.UnknownHostException
import javax.net.ssl.SSLException

internal val LocalMemberMediaLinks = staticCompositionLocalOf { emptyMap<String, String>() }
private const val MEMBER_CONTENT_FALLBACK_WIDTH = 320

@Composable
internal fun rememberMemberMediaLinks(uid: String?): Map<String, String> {
    if (BuildConfig.DEBUG) {
        val appPackage = LocalContext.current.packageName
        LaunchedEffect(uid, appPackage) {
            logMemberMedia {
                "CONFIG package=$appPackage nutritionRemote=${BuildConfig.NUTRITION_REMOTE_PHOTOS} " +
                    "exerciseRemote=${BuildConfig.EXERCISE_REMOTE_PHOTOS} memberUidPresent=${uid != null}"
            }
        }
    }
    val nutrition = rememberMediaGroup(uid, MemberMediaGroup.Nutrition, BuildConfig.NUTRITION_REMOTE_PHOTOS)
    val exercise = rememberMediaGroup(uid, MemberMediaGroup.Exercise, BuildConfig.EXERCISE_REMOTE_PHOTOS)
    return remember(nutrition, exercise) { nutrition + exercise }
}

@Composable
private fun rememberMediaGroup(uid: String?, group: MemberMediaGroup, enabled: Boolean): Map<String, String> {
    val context = LocalContext.current.applicationContext
    return key(uid, group, enabled) {
        val links by produceState(emptyMap<String, String>(), context) {
            if (!enabled || uid == null || context.packageName != "com.kgyms.app") {
                logMemberMedia {
                    val reason = when {
                        !enabled -> "FLAG_DISABLED"
                        uid == null -> "MEMBER_UID_MISSING"
                        else -> "PACKAGE_MISMATCH"
                    }
                    "CATALOG_SKIP catalog=${group.node} reason=$reason"
                }
                return@produceState
            }
            val store = context.getSharedPreferences("member_media_catalog_v1", Context.MODE_PRIVATE)
            val storageKey = "${group.node}_${memberAccountKey(uid)}"
            value = withContext(Dispatchers.IO) {
                runCatching {
                    val cached = JSONObject(store.getString(storageKey, "{}") ?: "{}")
                    val raw = MemberMediaCatalog.databaseKeys(group).mapNotNull { id ->
                        (cached.opt(id) as? String)?.let { id to it }
                    }.toMap()
                    MemberMediaCatalog.validated(group, raw)
                }.getOrElse {
                    logMemberMedia { "CATALOG_CACHE catalog=${group.node} phase=FAILED type=${it.javaClass.simpleName}" }
                    emptyMap()
                }
            }
            logMemberMedia { "CATALOG_CACHE catalog=${group.node} phase=READ accepted=${value.size}" }
            val fresh = try {
                loadMemberMediaCatalog(context, uid, group)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                logMemberMedia {
                    val message = error.message.orEmpty()
                    val reason = when {
                        message.contains("permission denied", ignoreCase = true) -> "PERMISSION_DENIED"
                        message.contains("offline", ignoreCase = true) -> "OFFLINE"
                        message.contains("disconnect", ignoreCase = true) -> "DISCONNECTED"
                        else -> "READ_FAILED"
                    }
                    "CATALOG_READ catalog=${group.node} phase=FAILED reason=$reason type=${error.javaClass.simpleName}"
                }
                null
            }
            if (fresh != null) {
                val validated = MemberMediaCatalog.validated(group, fresh)
                logMemberMedia {
                    val rejected = fresh.keys.filter { key ->
                        val lookup = if (group == MemberMediaGroup.Exercise) "exercise:$key" else key
                        lookup !in validated
                    }
                    "CATALOG_MAPPING catalog=${group.node} accepted=${validated.size} rejected=${rejected.size} " +
                        "acceptedIds=${validated.keys.take(8)} rejectedIds=${rejected.take(8)}"
                }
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
    modifier: Modifier,
    scale: ContentScale = ContentScale.Crop,
) {
    val links = LocalMemberMediaLinks.current
    val preview = LocalInspectionMode.current
    val rawUrl = if (preview) null else id?.let(links::get)
    if (rawUrl == null || id == null) {
        if (BuildConfig.DEBUG && !preview) {
            LaunchedEffect(id) {
                logMemberMedia {
                    val enabled = if (id?.startsWith("exercise:") == true) BuildConfig.EXERCISE_REMOTE_PHOTOS
                        else BuildConfig.NUTRITION_REMOTE_PHOTOS
                    val reason = when {
                        id == null -> "CONTENT_ID_MISSING"
                        !enabled -> "FLAG_DISABLED"
                        else -> "CATALOG_URL_UNAVAILABLE"
                    }
                    "LOCAL_FALLBACK id=$id reason=$reason"
                }
            }
        }
        MemberPhoto(bundled, MEMBER_CONTENT_FALLBACK_WIDTH, modifier, scale)
        return
    }
    val context = LocalContext.current.applicationContext
    var size by remember { mutableStateOf(IntSize.Zero) }
    Box(modifier.onSizeChanged { size = it }) {
        val width = MemberMediaCatalog.requestedWidth(size.width, size.height, scale == ContentScale.Crop)
        val url = if (size == IntSize.Zero) null else MemberMediaCatalog.deliveryUrl(rawUrl, width)
        if (BuildConfig.DEBUG && url == null) {
            val reason = if (size == IntSize.Zero) "WAITING_FOR_LAYOUT" else "INVALID_DELIVERY_URL"
            LaunchedEffect(id, reason) { logMemberMedia { "LOCAL_FALLBACK id=$id reason=$reason" } }
        }
        val bitmap = key(url) {
            val initial = remember { url?.let(MemberImageLoader::cached) }
            val state by produceState(initial, context, id) {
                if (url == null) return@produceState
                if (value != null) {
                    logMemberMedia { "MEMORY_CACHE phase=HIT id=$id width=$width" }
                    return@produceState
                }
                value = MemberImageLoader.load(context, id, url, width)
                if (value == null) logMemberMedia { "LOCAL_FALLBACK id=$id width=$width reason=REMOTE_LOAD_FAILED" }
            }
            state
        }
        if (bitmap != null) {
            val photo = remember(bitmap) { bitmap.asImageBitmap() }
            Image(photo, null, Modifier.matchParentSize(), contentScale = scale)
        } else {
            MemberPhoto(bundled, MEMBER_CONTENT_FALLBACK_WIDTH, Modifier.matchParentSize(), scale)
        }
    }
}

private object MemberImageLoader {
    private const val MAX_BYTES = 2 * 1024 * 1024
    private const val MAX_EDGE = 2048
    private val requests = MemberMediaRequestLocks()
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

    suspend fun load(context: Context, id: String, url: String, width: Int): Bitmap? = requests.withUrl(url) {
        cached(url)?.let {
            logMemberMedia { "MEMORY_CACHE phase=HIT id=$id width=$width" }
            return@withUrl it
        }
        logMemberMedia { "MEMORY_CACHE phase=MISS id=$id width=$width" }
        downloads.withPermit {
            withContext(Dispatchers.IO) {
                loadCachedMemberMedia(url, disk(context), { decode(it, width) }, onEvent = if (BuildConfig.DEBUG) {
                    { event -> logMemberMedia { "${event.label} id=$id width=$width" } }
                } else null) {
                    fetch(it, id, width)
                }?.also { bitmaps.put(url, it) }
            }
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

    private suspend fun fetch(url: String, id: String, width: Int): ByteArray? {
        fun failed(reason: String): ByteArray? {
            logMemberMedia { "NETWORK phase=FAILED id=$id width=$width reason=$reason" }
            return null
        }
        logMemberMedia { "NETWORK phase=START id=$id width=$width" }
        var connection: HttpURLConnection? = null
        try {
            val request = (URI(url).toURL().openConnection() as HttpURLConnection).apply {
                connectTimeout = 5_000
                readTimeout = 5_000
                instanceFollowRedirects = false
            }
            connection = request
            val status = request.responseCode
            if (status != HttpURLConnection.HTTP_OK) return failed("HTTP_$status")
            if (request.contentLength > MAX_BYTES) return failed("BODY_TOO_LARGE")
            if (request.contentType?.substringBefore(';') !in setOf("image/jpeg", "image/png", "image/webp", "image/avif")) {
                return failed("UNSUPPORTED_CONTENT_TYPE")
            }
            val output = ByteArrayOutputStream()
            request.inputStream.use { input ->
                val buffer = ByteArray(8192)
                while (true) {
                    kotlin.coroutines.coroutineContext.ensureActive()
                    val count = input.read(buffer)
                    if (count < 0) break
                    if (output.size() + count > MAX_BYTES) return failed("BODY_TOO_LARGE")
                    output.write(buffer, 0, count)
                }
            }
            logMemberMedia { "NETWORK phase=RECEIVED id=$id width=$width http=$status bytes=${output.size()}" }
            return output.toByteArray()
        } catch (error: IOException) {
            return failed(when (error) {
                is UnknownHostException -> "DNS_UNAVAILABLE"
                is SocketTimeoutException -> "TIMEOUT"
                is SSLException -> "TLS_FAILED"
                else -> "IO_${error.javaClass.simpleName}"
            })
        } finally {
            connection?.disconnect()
        }
    }
}
