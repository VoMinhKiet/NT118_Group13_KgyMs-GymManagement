package com.kgyms.app.data.cloudinary

import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Upload lên Cloudinary bằng unsigned upload preset.
 * Cloud name và tên preset không phải bí mật. Tuyệt đối không đưa API Secret vào app.
 */
class CloudinaryService {

    /** Trả về secure_url của ảnh vừa upload. */
    suspend fun uploadAvatar(image: ByteArray): String =
        upload("image", AVATAR_PRESET, image.size.toLong()) { it.write(image) }

    /** Ảnh gửi trong chat (đã nén JPEG ở máy), lưu ở thư mục kgyms/chat. */
    suspend fun uploadChatImage(image: ByteArray): String =
        upload("image", CHAT_PRESET, image.size.toLong()) { it.write(image) }

    private suspend fun upload(
        resource: String,
        preset: String,
        length: Long,
        writeFile: suspend CoroutineScope.(OutputStream) -> Unit,
    ): String = withContext(Dispatchers.IO) {
        val boundary = "kgyms-" + UUID.randomUUID()
        val head = ("--$boundary\r\n" +
            "Content-Disposition: form-data; name=\"upload_preset\"\r\n\r\n$preset\r\n" +
            "--$boundary\r\n" +
            "Content-Disposition: form-data; name=\"file\"; filename=\"upload\"\r\n" +
            "Content-Type: application/octet-stream\r\n\r\n").toByteArray()
        val tail = "\r\n--$boundary--\r\n".toByteArray()
        val connection = open("https://api.cloudinary.com/v1_1/$CLOUD_NAME/$resource/upload")
        try {
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            connection.setFixedLengthStreamingMode(head.size + length + tail.size)
            connection.outputStream.use {
                it.write(head)
                writeFile(it)
                it.write(tail)
            }
            if (connection.responseCode !in 200..299) {
                throw IOException("Cloudinary upload failed: HTTP ${connection.responseCode}")
            }
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            JSONObject(body).getString("secure_url")
        } finally {
            connection.disconnect()
        }
    }

    /**
     * Đọc video theo từng khối để không nạp cả file vào bộ nhớ.
     * [onProgress] nhận 0..100 và được gọi trên luồng IO.
     */
    suspend fun uploadVideo(length: Long, open: () -> InputStream, onProgress: (Int) -> Unit): String =
        upload("video", VIDEO_PRESET, length) { output ->
            open().use { input ->
                val buffer = ByteArray(64 * 1024)
                var sent = 0L
                var percent = -1
                while (true) {
                    coroutineContext.ensureActive()
                    val read = input.read(buffer)
                    if (read < 0) break
                    output.write(buffer, 0, read)
                    sent += read
                    val next = (sent * 100 / length).toInt().coerceIn(0, 100)
                    if (next != percent) { percent = next; onProgress(next) }
                }
            }
        }

    /** Tải ảnh đại diện về để lưu cache trên máy. */
    suspend fun download(url: String): ByteArray = withContext(Dispatchers.IO) {
        require(url.startsWith("https://")) { "Unsupported avatar URL" }
        val connection = open(url)
        try {
            if (connection.responseCode !in 200..299) {
                throw IOException("Avatar download failed: HTTP ${connection.responseCode}")
            }
            connection.inputStream.use { it.readBytes() }
        } finally {
            connection.disconnect()
        }
    }

    private fun open(url: String) = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 15_000
        readTimeout = 30_000
    }

    private companion object {
        const val CLOUD_NAME = "lmt9bi0c"
        const val AVATAR_PRESET = "kgyms_avatar"
        const val VIDEO_PRESET = "kgyms_video"
        const val CHAT_PRESET = "kgyms_chat"
    }
}
