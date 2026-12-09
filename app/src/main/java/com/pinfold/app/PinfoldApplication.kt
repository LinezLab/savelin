package com.pinfold.app

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import com.pinfold.app.diagnostics.CrashReporter
import com.pinfold.app.diagnostics.DiagnosticsLog
import com.pinfold.app.diagnostics.LogLevel
import com.pinfold.app.crypto.AtRest
import com.pinfold.app.security.MediaEncryptionMigration
import com.pinfold.app.ui.components.SealedFileFetcher
import com.pinfold.app.ui.glass.GlassSettings
import com.pinfold.app.ui.glass.InteractionSettings
import java.io.File

class PinfoldApplication : Application(), SingletonImageLoader.Factory {
    override fun onCreate() {
        super.onCreate()
        CrashReporter.install(this)
        AtRest.init(this)
        // Derived caches are rebuilt from the sealed originals; discard any plaintext leftovers
        // from earlier versions (Coil disk cache, temp ZIP, staged import).
        File(cacheDir, "image_cache").deleteRecursively()
        File(cacheDir, "sonil-backup.zip").delete()
        File(cacheDir, "backup-import").deleteRecursively()
        MediaEncryptionMigration.ensureInBackground(this)
        GlassSettings.load(this)
        InteractionSettings.load(this)
        DiagnosticsLog.log(LogLevel.INFO, "App", "Sonil started")
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .diskCache(null)
            .components { add(SealedFileFetcher.Factory()) }
            .build()
}
