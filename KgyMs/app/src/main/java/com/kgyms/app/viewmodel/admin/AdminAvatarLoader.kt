package com.kgyms.app.viewmodel.admin

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Tải, thu nhỏ và giữ ảnh đại diện cho các màn Admin (Hội viên, Nhân sự & PT).
 * Bộ nhớ đệm dùng chung giữa các ViewModel, nên một người vừa là hội viên vừa là PT chỉ tải ảnh một lần.
 */
class AdminAvatarLoader(private val download: suspend (String) -> ByteArray) {

    /** Ảnh đã có sẵn trong bộ nhớ (để hiện ngay, không nháy chữ cái đầu). */
    fun cached(url: String, maxSide: Int): ImageBitmap? =
        url.takeIf { it.isNotBlank() }?.let { cache.get(key(url, maxSide)) }

    /** Tải và giải mã ở luồng nền; null khi không có ảnh hoặc tải lỗi. */
    suspend fun load(url: String, maxSide: Int): ImageBitmap? {
        if (!url.startsWith("https://")) return null
        val key = key(url, maxSide)
        cache.get(key)?.let { return it }
        return runCatching {
            val bytes = download(url)
            withContext(Dispatchers.Default) { decodeScaled(bytes, maxSide) }
        }.getOrNull()?.also { cache.put(key, it) }
    }

    private fun key(url: String, maxSide: Int) = "$maxSide|$url"

    private fun decodeScaled(bytes: ByteArray, maxSide: Int): ImageBitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)?.asImageBitmap()
    }

    private companion object {
        /** Giữ tối đa ~8MB ảnh đã giải mã. */
        val cache = object : LruCache<String, ImageBitmap>(8 * 1024 * 1024) {
            override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
        }
    }
}
