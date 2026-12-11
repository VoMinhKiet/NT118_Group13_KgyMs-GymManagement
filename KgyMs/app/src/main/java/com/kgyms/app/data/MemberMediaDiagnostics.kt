package com.kgyms.app.data

import android.util.Log
import com.kgyms.app.BuildConfig

internal inline fun logMemberMedia(message: () -> String) {
    if (BuildConfig.DEBUG) Log.d("MemberMedia", message())
}
