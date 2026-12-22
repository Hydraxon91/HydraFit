package com.hydrafit.app

import android.app.Application

class HydraFitApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // A receiver-started process (reminders, rest alerts, boot) has no MainActivity to attach
        // the saved app language, so apply it to the process default before any resource is read.
        AppLanguageSupport.wrap(this)
        initKoin(this, BuildConfig.VERSION_NAME)
    }
}
