package com.pinfold.app

import android.Manifest
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.pinfold.app.backup.DriveBackupScheduler
import com.pinfold.app.data.db.PinfoldDatabase
import com.pinfold.app.data.settings.SettingsRepository
import com.pinfold.app.reminders.ReminderScheduler
import com.pinfold.app.sync.DriveSignInHost
import com.pinfold.app.sync.GoogleDriveSignIn
import com.pinfold.app.ui.App
import com.pinfold.app.ui.glass.GlassSettings
import com.pinfold.app.ui.glass.ProvideGlassHaptics
import com.pinfold.app.ui.glass.ProvideScreenInk
import com.pinfold.app.ui.glass.theme.SavelinTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext

class MainActivity : FragmentActivity(), DriveSignInHost {
    override val driveSignIn = GoogleDriveSignIn(this)
    private val requestNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}
    private var immersiveEnabled = false
    private val incomingShare = MutableStateFlow<String?>(null)
    private val clipboardShare = MutableStateFlow<Pair<String, Long>?>(null)
    private val openBookmark = MutableStateFlow<Pair<Long, Long>?>(null)
    private var openSequence = 0L
    private var lastClipUrl: String? = null
    private var clipSequence = 0L
    private lateinit var repository: SettingsRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        repository = SettingsRepository(applicationContext)
        val initialTheme = runBlocking(Dispatchers.IO) {
            repository.settings.map { it.themeMode }.first()
        }
        val themeMode = repository.settings.map { it.themeMode }.distinctUntilChanged()

        lifecycleScope.launch {
            repository.settings
                .map { it.blockScreenshots }
                .distinctUntilChanged()
                .collect { block ->
                    if (block) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
        }
        lifecycleScope.launch {
            repository.settings
                .map { it.immersiveMode }
                .distinctUntilChanged()
                .collect { immersive -> applyImmersive(immersive) }
        }

        incomingShare.value = sharedText(intent)
        readOpenIntent(intent)
        setContent {
            val mode by themeMode.collectAsState(initial = initialTheme)
            val dark = when (mode) {
                "LIGHT" -> false
                "DARK" -> true
                else -> isSystemInDarkTheme()
            }
            LaunchedEffect(dark) {
                val controller = WindowInsetsControllerCompat(window, window.decorView)
                controller.isAppearanceLightStatusBars = !dark
                controller.isAppearanceLightNavigationBars = !dark
            }
            SavelinTheme(dark = dark) {
                // Adaptive luminance: one window sampler feeds every glass control's ink, so text
                // and icons read dark or light to suit what is really behind them.
                ProvideScreenInk(enabled = GlassSettings.adaptive) {
                    ProvideGlassHaptics {
                        App(
                            sharedText = incomingShare.collectAsState().value,
                            clipboardShare = clipboardShare.collectAsState().value,
                            openBookmark = openBookmark.collectAsState().value,
                        )
                    }
                }
            }
        }
    }

    private fun applyImmersive(immersive: Boolean) {
        immersiveEnabled = immersive
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        if (immersive) {
            controller.hide(WindowInsetsCompat.Type.systemBars())
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        driveSignIn.onNewIntent(intent)
        if (intent.action == Intent.ACTION_SEND) incomingShare.value = sharedText(intent)
        readOpenIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        driveSignIn.onResume(intent)
        if (!::repository.isInitialized) return
        lifecycleScope.launch(Dispatchers.IO) {
            val current = repository.settings.first()
            withContext(Dispatchers.Main) { applyImmersive(current.immersiveMode) }
            if (com.pinfold.app.backup.DriveTokenStore.load(applicationContext) != null) {
                DriveBackupScheduler.schedule(applicationContext, current.driveWifiOnly)
                DriveBackupScheduler.opportunistic(applicationContext, current.driveWifiOnly)
            }
        }
        checkClipboard()
    }

    /**
     * Android only allows the focused app to read the clipboard, so this runs on resume and on
     * window focus. Without the focus pass a link copied in another app while ours stayed
     * resumed was never detected until the activity was paused again.
     */
    private fun checkClipboard() {
        if (!::repository.isInitialized) return
        lifecycleScope.launch {
            if (!repository.settings.first().enableClipboardChip) return@launch
            val clip = (getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)?.primaryClip
                ?.takeIf { it.itemCount > 0 }
            val text = clip?.getItemAt(0)?.coerceToText(this@MainActivity)?.toString()?.trim()
            val url = text?.let { Regex("https?://\\S+").find(it)?.value } ?: return@launch
            if (url == lastClipUrl) return@launch
            lastClipUrl = url
            clipboardShare.value = url to ++clipSequence
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            applyImmersive(immersiveEnabled)
            checkClipboard()
        }
    }

    private fun readOpenIntent(source: Intent?) {
        val id = source?.getLongExtra(ReminderScheduler.EXTRA_BOOKMARK_ID, -1L) ?: -1L
        if (id >= 0) openBookmark.value = id to ++openSequence
        val reminderId = source?.getLongExtra(ReminderScheduler.EXTRA_REMINDER_ID, -1L) ?: -1L
        if (reminderId >= 0) {
            lifecycleScope.launch(Dispatchers.IO) {
                PinfoldDatabase.get(applicationContext).reminderDao().delete(reminderId)
                ReminderScheduler.cancel(applicationContext, reminderId)
            }
        }
    }

    private fun sharedText(source: Intent?): String? = source?.takeIf { it.action == Intent.ACTION_SEND }?.let {
        it.getStringExtra(Intent.EXTRA_TEXT)
            ?: it.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
            ?: it.getStringExtra(Intent.EXTRA_SUBJECT)
    }
}
