package com.kgyms.app.data.local

import java.io.File
import java.io.IOException
import java.security.MessageDigest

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
    fun write(key: String, bytes: ByteArray) {
        if (bytes.isEmpty() || bytes.size > maxEntryBytes || bytes.size > maxBytes) return
        ioOrNull {
            if (!directory.isDirectory && !directory.mkdirs()) return@ioOrNull null
            recover()
            val destination = file(key)
            if (destination.isFile) return@ioOrNull null
            val temp = File.createTempFile("photo-", ".tmp", directory)
            try {
                temp.outputStream().use { it.write(bytes) }
                if (temp.renameTo(destination)) {
                    destination.setLastModified(now())
                    trim()
                }
            } finally {
                if (temp.exists()) temp.delete()
            }
        }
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

/** Null lets the caller keep drawing the bundled asset. Cancellation is not treated as a network error. */
internal suspend fun <T : Any> loadCachedMemberMedia(
    key: String,
    cache: MemberMediaDiskCache,
    decode: (ByteArray) -> T?,
    download: suspend (String) -> ByteArray?,
): T? {
    cache.read(key)?.let { bytes ->
        decode(bytes)?.let { return it }
        cache.remove(key)
    }
    val fresh = try { download(key) } catch (_: IOException) { null } ?: return null
    return decode(fresh)?.also { cache.write(key, fresh) }
}
