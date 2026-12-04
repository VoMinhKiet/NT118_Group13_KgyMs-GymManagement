package com.kgyms.app

import android.app.Application
import com.google.firebase.FirebaseApp

class KgyMsApplication : Application() {

    override fun onCreate() {
        super.onCreate()

        FirebaseApp.initializeApp(this)
        AppCheckProviderInstaller.install()
    }
}
