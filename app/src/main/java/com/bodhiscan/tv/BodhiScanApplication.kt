package com.bodhiscan.tv

import android.app.Application
import com.bodhiscan.tv.data.network.SentryLogger

class BodhiScanApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        if (!java.lang.Boolean.getBoolean("bodhiscan.test")) {
            runCatching { SentryLogger.install(noBackupFilesDir) }
        }
    }
}
