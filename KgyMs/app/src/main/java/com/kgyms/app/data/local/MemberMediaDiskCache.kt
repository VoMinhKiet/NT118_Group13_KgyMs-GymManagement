package com.kgyms.app.data.local

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.io.IOException
import java.security.MessageDigest

/** Bounded locks let concurrent callers recheck the cache before fetching the same rendition. */
internal class MemberMediaRequestLocks {
    private val locks = Array(32) { Mutex() }

    suspend fun <T> withUrl(url: String, load: suspend () -> T): T =
        locks[(url.hashCode() and Int.MAX_VALUE) % locks.size].withLock { load() }
}

internal class MemberMediaDiskCache(
    private val directory: File,
    private val maxBytes: Long,
    private val maxEntryBytes: Int,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private var recovered = false

    @Synchronized
    fun read(key: String): ByteArray? = ioOrNull {
        recover()
        val item = file(key)
        if (!item.isFile) return@ioOrNull null
        if (item.length() !in 1L..maxEntryBytes.toLong()) {
            item.delete()
            return@ioOrNull null
        }
        item.readBytes().also { item.setLastModified(now()) }
    }

    @Synchronized
    fun write(key: String, bytes: ByteArray): Boolean {
        if (bytes.isEmpty() || bytes.size > maxEntryBytes || bytes.size > maxBytes) return false
        return ioOrNull {
            if (!directory.isDirectory && !directory.mkdirs()) return@ioOrNull false
            recover()
            val destination = file(key)
            if (destination.isFile) return@ioOrNull true
            val temp = File.createTempFile("photo-", ".tmp", directory)
            try {
                temp.outputStream().use { it.write(bytes) }
                if (!temp.renameTo(destination)) return@ioOrNull false
                destination.setLastModified(now())
                trim()
                destination.isFile
            } finally {
                if (temp.exists()) temp.delete()
            }
        } ?: false
    }

    @Synchronized
    fun remove(key: String) {
        ioOrNull { file(key).delete() }
    }

    private fun file(key: String): File {
        val hash = MessageDigest.getInstance("SHA-256").digest(key.toByteArray(Charsets.UTF_8))
        return File(directory, hash.joinToString("") { "%02x".format(it.toInt() and 255) } + ".img")
    }

    private fun trim() {
        val entries = directory.listFiles().orEmpty().filter { it.isFile && it.extension == "img" }.sortedBy { it.lastModified() }
        var remaining = entries.sumOf { it.length() }
        for (entry in entries) {
            if (remaining <= maxBytes) break
            val bytes = entry.length()
            if (entry.delete()) remaining -= bytes
        }
    }

    private fun recover() {
        if (recovered) return
        directory.listFiles().orEmpty().filter { it.isFile && it.name.startsWith("photo-") && it.extension == "tmp" }
            .forEach { it.delete() }
        recovered = true
    }

    private inline fun <T> ioOrNull(operation: () -> T?): T? = try {
        operation()
    } catch (_: IOException) {
        null
    }
}

internal enum class MemberMediaLoadEvent(val label: String) {
    DiskMiss("DISK_CACHE phase=MISS"),
    DiskHit("DISK_CACHE phase=HIT"),
    DiskDecodeFailed("DISK_CACHE phase=FAILED reason=DECODE_FAILED"),
    DiskStored("DISK_CACHE phase=STORED"),
    DiskStoreFailed("DISK_CACHE phase=FAILED reason=STORE_UNAVAILABLE"),
    NetworkReady("NETWORK phase=READY"),
    NetworkDecodeFailed("NETWORK phase=FAILED reason=DECODE_FAILED"),
}

/** Null lets the caller keep drawing the bundled asset. Cancellation is not treated as a network error. */
internal suspend fun <T : Any> loadCachedMemberMedia(
    key: String,
    cache: MemberMediaDiskCache,
    decode: (ByteArray) -> T?,
    onEvent: ((MemberMediaLoadEvent) -> Unit)? = null,
    download: suspend (String) -> ByteArray?,
): T? {
    val cached = cache.read(key)
    if (cached == null) {
        onEvent?.invoke(MemberMediaLoadEvent.DiskMiss)
    } else {
        decode(cached)?.let {
            onEvent?.invoke(MemberMediaLoadEvent.DiskHit)
            return it
        }
        onEvent?.invoke(MemberMediaLoadEvent.DiskDecodeFailed)
        cache.remove(key)
    }
    val fresh = try { download(key) } catch (_: IOException) { null } ?: return null
    val result = decode(fresh)
    if (result == null) {
        onEvent?.invoke(MemberMediaLoadEvent.NetworkDecodeFailed)
        return null
    }
    onEvent?.invoke(MemberMediaLoadEvent.NetworkReady)
    val stored = cache.write(key, fresh)
    onEvent?.invoke(if (stored) MemberMediaLoadEvent.DiskStored else MemberMediaLoadEvent.DiskStoreFailed)
    return result
}
