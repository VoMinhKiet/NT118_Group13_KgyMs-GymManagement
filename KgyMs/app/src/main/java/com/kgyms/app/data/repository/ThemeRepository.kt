package com.kgyms.app.data.repository

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/**
 * Lựa chọn giao diện sáng/tối trên máy, dùng chung cho đăng nhập, hội viên và admin.
 * null = người dùng chưa chọn ⇒ đi theo giao diện của thiết bị.
 */
class ThemeRepository(context: Context) {

    private val storage: SharedPreferences =
        context.applicationContext.getSharedPreferences(LanguageRepository.PREFS_NAME, Context.MODE_PRIVATE)

    fun chosenDark(): Boolean? = if (storage.contains(KEY_DARK)) storage.getBoolean(KEY_DARK, true) else null

    fun setDark(dark: Boolean) {
        storage.edit().putBoolean(KEY_DARK, dark).apply()
    }

    fun chosenDarkFlow(): Flow<Boolean?> = callbackFlow {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == KEY_DARK || key == null) trySend(chosenDark())
        }
        storage.registerOnSharedPreferenceChangeListener(listener)
        trySend(chosenDark())
        awaitClose { storage.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    companion object {
        const val KEY_DARK = "dark"
    }
}
