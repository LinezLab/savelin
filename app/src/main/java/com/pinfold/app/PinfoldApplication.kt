package com.pinfold.app

import android.app.Application
import com.pinfold.app.diagnostics.CrashReporter
import com.pinfold.app.diagnostics.DiagnosticsLog
import com.pinfold.app.diagnostics.LogLevel
import com.pinfold.app.crypto.AtRest
import com.pinfold.app.ui.glass.GlassSettings
import com.pinfold.app.ui.glass.InteractionSettings

class PinfoldApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashReporter.install(this)
        AtRest.init(this)
        GlassSettings.load(this)
        InteractionSettings.load(this)
        DiagnosticsLog.log(LogLevel.INFO, "App", "Sonil started")
    }
}
