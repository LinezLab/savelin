package com.pinfold.app.ui.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pinfold.app.crypto.AtRest
import com.pinfold.app.crypto.RecoveryKey
import com.pinfold.app.diagnostics.CrashReporter
import com.pinfold.app.reminders.repeatMinutesFromSetting
import com.pinfold.app.ui.components.AppIcons
import com.pinfold.app.ui.components.stableTopInsets
import com.pinfold.app.ui.detail.rememberTextShimmerBrush
import com.pinfold.app.ui.glass.Capsule
import com.pinfold.app.ui.glass.GlassSlider
import com.pinfold.app.ui.glass.GlassTextField
import com.pinfold.app.ui.glass.SavelinGlassDialog
import com.pinfold.app.ui.glass.GlassSettings
import com.pinfold.app.ui.glass.MotionSettings
import com.pinfold.app.ui.glass.theme.Candy
import com.pinfold.app.ui.glass.theme.clear
import com.pinfold.app.ui.home.HomeTab
import com.pinfold.app.ui.home.HomeViewModel
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(viewModel: HomeViewModel, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsState()
    var recoveryText by remember { mutableStateOf(AtRest.backupKey()?.let { RecoveryKey.encode(it) }.orEmpty()) }
    var backupMessage by remember { mutableStateOf("") }
    var pendingExportPass by remember { mutableStateOf<CharArray?>(null) }
    var importUri by remember { mutableStateOf<Uri?>(null) }
    var exportOpen by remember { mutableStateOf(false) }
    var exportPass by remember { mutableStateOf("") }
    var exportPlain by remember { mutableStateOf(false) }
    var exportPlainConfirmed by remember { mutableStateOf(false) }
    var importPass by remember { mutableStateOf("") }
    var importLegacy by remember { mutableStateOf(false) }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri: Uri? ->
        if (uri != null) viewModel.exportBackup(uri, pendingExportPass)
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            importUri = uri
            importPass = ""
            importLegacy = false
        }
    }
    var driveMessage by remember { mutableStateOf("") }
    var driveToken by remember { mutableStateOf(com.pinfold.app.backup.DriveTokenStore.load(context)) }
    var recoveryOpen by remember { mutableStateOf(false) }
    var restoreOpen by remember { mutableStateOf(false) }
    var restoreKey by remember { mutableStateOf("") }
    val glass = GlassSettings.style
    val motion = MotionSettings.style

    SettingsScaffold(
        "Settings",
        onBack = { viewModel.selectTab(HomeTab.HOME) },
        topInsets = stableTopInsets(settings.immersiveMode),
    ) {
        SettingsSection("LOOK AND FEEL") {
            SettingsCard {
                SettingsChoiceRow(AppIcons.Appearance, Candy.Grape, "Theme", settings.themeMode, listOf("AUTO", "LIGHT", "DARK")) { viewModel.setSetting("themeMode", it) }
                SettingsRow(AppIcons.Appearance, Candy.Lemon, "Shimmer effects", trailing = {
                    GlassSwitch(settings.shimmerEnabled, onChange = { viewModel.setSetting("shimmerEnabled", it) })
                })
                if (settings.shimmerEnabled) {
                    SettingsChoiceRow(
                        AppIcons.Appearance,
                        Candy.Mint,
                        "Shimmer colour",
                        settings.shimmerColor,
                        listOf("LEMON", "GREY", "WHITE", "BLACK", "DARK_WHITE_GREY", "CUSTOM"),
                    ) { viewModel.setSetting("shimmerColor", it) }
                    if (settings.shimmerColor == "CUSTOM") {
                        ShimmerColourCustomizer(
                            argb = settings.shimmerCustomColor,
                            reduceMotion = settings.reduceMotion,
                            onChange = { viewModel.setSetting("shimmerCustomColor", it) },
                        )
                    }
                    SettingsChoiceRow(AppIcons.Appearance, Candy.Sky, "Shimmer speed", settings.shimmerSpeed, listOf("SLOW", "NORMAL", "FAST")) { viewModel.setSetting("shimmerSpeed", it) }
                }
                SettingsRow(AppIcons.Appearance, Candy.Grape, "Liquid glass and motion", "${glass.blur} · ${motion.label}", onClick = viewModel::openGlassMotion)
                SettingsRow(AppIcons.CustomImage, Candy.Bubblegum, "Artwork background", trailing = {
                    GlassSwitch(settings.detailAmbientBackground, onChange = { viewModel.setSetting("detailAmbientBackground", it) })
                })
                SettingsChoiceRow(AppIcons.Language, Candy.Sky, "App language", settings.language, listOf("System", "English")) { viewModel.setSetting("language", it) }
                SettingsRow(AppIcons.Haptics, Candy.Mint, "Haptic feedback", trailing = {
                    GlassSwitch(settings.haptics != "OFF", onChange = { viewModel.setHaptics(if (it) "LIGHT" else "OFF") })
                })
            }
        }

        SettingsSection("LIBRARY") {
            SettingsCard {
                SettingsChoiceRow(AppIcons.Filter, Candy.Grape, "Columns", settings.cardColumns.toString(), (1..4).map { it.toString() }) { viewModel.setCardColumns(it.toInt()) }
                SettingsChoiceRow(AppIcons.Compact, Candy.Bubblegum, "Card caption", settings.cardCaptionStyle, listOf("BELOW", "GLASS_STRIP", "IMAGE_ONLY")) { viewModel.setCardCaptionStyle(it) }
                SettingsRow(AppIcons.Hide, Candy.Grape, "Hide icons and title on posters", trailing = {
                    GlassSwitch(settings.hidePosterBranding, onChange = { viewModel.setSetting("hidePosterBranding", it) })
                })
            }
        }

        SettingsSection("LINKS AND PREVIEWS") {
            SettingsCard {
                SettingsChoiceRow(AppIcons.Biometric, Candy.Grape, "Preview identity", settings.previewIdentity, listOf("MOBILE", "CRAWLER")) { viewModel.setSetting("previewIdentity", it) }
                SettingsRow(AppIcons.Warning, Candy.Tangerine, "Third-party preview helpers", trailing = {
                    GlassSwitch(settings.proxiesEnabled, onChange = { viewModel.setProxies(it) })
                })
                SettingsRow(AppIcons.Refetch, Candy.Mint, "Refetch missing previews", trailing = {
                    GlassSwitch(settings.refetchMissing, onChange = { viewModel.setSetting("refetchMissing", it) })
                })
            }
        }

        SettingsSection("REMINDERS") {
            SettingsCard {
                SettingsRow(AppIcons.Reminder, Candy.Tangerine, "Notifications", trailing = {
                    GlassSwitch(settings.notifications, onChange = { viewModel.setSetting("notifications", it) })
                })
                SettingsChoiceRow(AppIcons.Snooze, Candy.Lime, "Default snooze (min)", settings.defaultSnoozeMinutes.toString(), listOf("5", "15", "30", "60", "120")) { viewModel.setSetting("defaultSnoozeMinutes", it.toInt()) }
                SettingsChoiceRow(
                    AppIcons.Snooze,
                    Candy.Lime,
                    "Repeat unopened",
                    if (settings.reminderRepeatMinutes == 0) "OFF" else settings.reminderRepeatMinutes.toString(),
                    listOf("OFF", "5", "15", "30", "60"),
                ) { viewModel.setSetting("reminderRepeatMinutes", repeatMinutesFromSetting(it)) }
                SettingsRow(AppIcons.Hide, Candy.Grape, "Hide details on lock screen", trailing = {
                    GlassSwitch(settings.hideDetailsOnLockScreen, onChange = { viewModel.setHideDetailsOnLockScreen(it) })
                })
            }
        }

        SettingsSection("PRIVACY AND SECURITY") {
            SettingsCard {
                SettingsRow(AppIcons.Lock, Candy.Sky, "App lock", trailing = {
                    GlassSwitch(settings.biometricLock, onChange = { viewModel.setBiometricLock(it) })
                })
                SettingsRow(AppIcons.Hide, Candy.Grape, "Private vault",
                    subtitle = "Show private items in Home",
                    trailing = { GlassSwitch(settings.privateVault, onChange = { viewModel.setSetting("privateVault", it) }) })
                SettingsRow(AppIcons.Hide, Candy.Grape, "Long press Settings to open vault",
                    subtitle = "Off: long press opens Settings",
                    trailing = { GlassSwitch(settings.longPressSettingsVault, onChange = { viewModel.setSetting("longPressSettingsVault", it) }) })
                SettingsRow(AppIcons.Warning, Candy.Tomato, "Block screenshots", trailing = {
                    GlassSwitch(settings.blockScreenshots, onChange = { viewModel.setSetting("blockScreenshots", it) })
                })
                SettingsRow(AppIcons.Paste, Candy.Mint, "Clipboard link suggestion", trailing = {
                    GlassSwitch(settings.enableClipboardChip, onChange = { viewModel.setEnableClipboardChip(it) })
                })
                SettingsRow(AppIcons.Hide, Candy.Grape, "Save links privately by default", trailing = {
                    GlassSwitch(settings.saveLinksPrivateByDefault, onChange = {
                        viewModel.setSetting("saveLinksPrivateByDefault", it)
                    })
                })
                SettingsRow(AppIcons.Offline, Candy.Tangerine, "Offline mode", trailing = {
                    GlassSwitch(settings.offlineMode, onChange = { viewModel.setOffline(it) })
                })
            }
        }

        SettingsSection("DATA") {
            SettingsCard {
                SettingsRow(AppIcons.Export, Candy.Sky, "Backup and export", "Encrypted with a passphrase") {
                    exportPass = recoveryText
                    exportPlain = false
                    exportPlainConfirmed = false
                    exportOpen = true
                }
                SettingsRow(AppIcons.Import, Candy.Mint, "Import") { importLauncher.launch("application/zip") }
                SettingsRow(AppIcons.Open, Candy.Tangerine, "Laptop access", "Serve your library over the local network") { viewModel.openLaptopAccess() }
                if (backupMessage.isNotBlank()) {
                    Text(backupMessage, color = com.pinfold.app.ui.glass.theme.clear.ink)
                }
            }
        }

        SettingsSection("GOOGLE DRIVE BACKUP") {
            SettingsCard {
                val host = context as? com.pinfold.app.sync.DriveSignInHost
                val signIn = host?.driveSignIn
                val currentToken = driveToken
                val appId = remember(context) { com.pinfold.app.sync.DriveSignInDiagnostics.applicationId(context) }
                val apkSha1 = remember(context) { com.pinfold.app.sync.DriveSignInDiagnostics.sha1(context) }
                val (playAvailable, playDetail) = remember(context) {
                    com.pinfold.app.sync.DriveSignInDiagnostics.playServices(context)
                }
                SettingsRow(
                    AppIcons.Drive,
                    Candy.Sky,
                    "Google Drive",
                    when {
                        currentToken == null -> "Not connected"
                        currentToken.expiresAt > System.currentTimeMillis() -> "Connected"
                        else -> "Session expired - sign in again"
                    },
                ) {
                    when {
                        signIn == null -> driveMessage = "Sign-in is unavailable in this screen"
                        !playAvailable -> driveMessage = "Google Play services: $playDetail"
                        else -> signIn.signIn { result ->
                            when (result) {
                                is com.pinfold.app.sync.SignInResult.Success -> {
                                    driveToken = com.pinfold.app.backup.DriveToken(
                                        result.token,
                                        System.currentTimeMillis() + 55L * 60 * 1000,
                                    )
                                    viewModel.onDriveSignedIn(result.token) { driveMessage = it }
                                }
                                is com.pinfold.app.sync.SignInResult.Cancelled ->
                                    driveMessage = "Sign-in cancelled (code ${result.code})"
                                is com.pinfold.app.sync.SignInResult.Failure ->
                                    driveMessage = result.message
                            }
                        }
                    }
                }
                SettingsRow(
                    AppIcons.Export,
                    Candy.Mint,
                    "Save backup to Drive (no sign-in)",
                    "Uses the system file picker: choose Drive as the destination. No Google sign-in needed.",
                ) {
                    exportPass = recoveryText
                    exportPlain = false
                    exportPlainConfirmed = false
                    exportOpen = true
                }
                SettingsRow(
                    AppIcons.KeyRound,
                    Candy.Grape,
                    "APK identity for OAuth",
                    "Tap to copy the package name and SHA-1",
                ) {
                    val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE)
                        as? android.content.ClipboardManager
                    clipboard?.setPrimaryClip(
                        android.content.ClipData.newPlainText("Savelin OAuth identity", "$appId $apkSha1"),
                    )
                    driveMessage = "Copied $appId and the APK SHA-1"
                }
                Text("Package: $appId", style = MaterialTheme.typography.bodySmall, color = clear.onGlassSoft)
                Text("APK SHA-1: $apkSha1", style = MaterialTheme.typography.bodySmall, color = clear.onGlassSoft)
                if (!playAvailable) {
                    Text("Google Play services: $playDetail", style = MaterialTheme.typography.bodySmall, color = clear.onGlassSoft)
                }
                if (currentToken != null) {
                    SettingsRow(AppIcons.Undo, Candy.Tomato, "Disconnect Google Drive") {
                        viewModel.disconnectDrive()
                        driveToken = null
                        driveMessage = "Disconnected. Local data is untouched."
                    }
                }
                SettingsRow(
                    AppIcons.KeyRound,
                    Candy.Grape,
                    "Recovery key",
                    if (recoveryText.isBlank()) "Not created yet" else "Kept in this device's Keystore",
                ) {
                    recoveryText = runCatching { RecoveryKey.encode(AtRest.ensureBackupKey()) }.getOrDefault("")
                    if (recoveryText.isNotBlank()) recoveryOpen = true
                }
                SettingsRow(AppIcons.Refetch, Candy.Mint, "Back up now", "Encrypted snapshot to Drive") {
                    viewModel.backupNow { driveMessage = it }
                }
                SettingsRow(AppIcons.Refetch, Candy.Tangerine, "Restore latest backup", "Download and merge the newest Drive backup") {
                    if (driveToken == null) driveMessage = "Sign in to Google Drive first" else restoreOpen = true
                }
                SettingsRow(AppIcons.Refetch, Candy.Sky, "Automatic backup", trailing = {
                    GlassSwitch(settings.driveAutoBackup, onChange = { viewModel.setSetting("driveAutoBackup", it) })
                })
                SettingsRow(AppIcons.Wifi, Candy.Grape, "Wi-Fi only", trailing = {
                    GlassSwitch(settings.driveWifiOnly, onChange = { viewModel.setDriveWifiOnly(it) })
                })
                Text(
                    "Automatic Drive backup requires a Google Cloud OAuth client registered for this app's package and SHA-1.",
                    style = MaterialTheme.typography.bodySmall,
                    color = clear.onGlassSoft,
                )
                SettingsRow(
                    AppIcons.History,
                    Candy.Lime,
                    "Last backup",
                    subtitle = buildString {
                        append(
                            if (settings.driveLastBackupAt > 0) {
                                com.pinfold.app.backup.DriveBackupWorker.stamp(settings.driveLastBackupAt)
                            } else {
                                "Never"
                            },
                        )
                        if (settings.driveLastBackupStatus.isNotBlank()) {
                            append(" · ").append(settings.driveLastBackupStatus)
                        }
                    },
                    trailing = {},
                )
                if (driveMessage.isNotBlank()) Text(driveMessage, color = clear.ink)
            }
        }

        SettingsSection("ACCESSIBILITY") {
            SettingsCard {
                SettingsRow(AppIcons.Motion, Candy.Bubblegum, "Reduce motion", trailing = {
                    GlassSwitch(settings.reduceMotion, onChange = { viewModel.setReduceMotion(it) })
                })
                SettingsRow(AppIcons.Appearance, Candy.Sky, "Reduce transparency", trailing = {
                    GlassSwitch(settings.reduceTransparency, onChange = { viewModel.setReduceTransparency(it) })
                })
                SettingsChoiceRow(AppIcons.Tags, Candy.Lemon, "Icon labels", settings.iconLabels, listOf("ICONS_ONLY", "SELECTED", "ALWAYS")) { viewModel.setSetting("iconLabels", it) }
                SettingsRow(AppIcons.Expand, Candy.Tangerine, "Immersive mode", trailing = {
                    GlassSwitch(settings.immersiveMode, onChange = { viewModel.setSetting("immersiveMode", it) })
                })
            }
        }

        SettingsSection("ABOUT") {
            SettingsCard {
                SettingsRow(AppIcons.Licences, Candy.Sky, "Open source licences")
                SettingsRow(AppIcons.Lock, Candy.Mint, "Privacy promises")
                SettingsRow(AppIcons.Info, Candy.Grape, "Version", CrashReporter.appVersionLabel(context))
            }
        }
    }

    if (exportOpen) {
        SavelinGlassDialog(
            onDismiss = { exportOpen = false },
            title = "Backup and export",
            confirm = if (exportPlain) "Export without encryption" else "Encrypt and export",
            confirmEnabled = if (exportPlain) exportPlainConfirmed else exportPass.isNotBlank(),
            onConfirm = {
                pendingExportPass = if (exportPlain) null else exportPass.toCharArray()
                exportOpen = false
                exportLauncher.launch("sonil-backup.zip")
            },
            dismiss = "Cancel",
        ) {
            Text(
                "Your backup is encrypted with this passphrase. The recovery key is prefilled when one exists.",
                color = com.pinfold.app.ui.glass.theme.clear.inkSoft,
            )
            GlassTextField(
                value = exportPass,
                onValueChange = { exportPass = it },
                placeholder = "Passphrase or recovery key",
                password = true,
            )
            SettingsRow(AppIcons.Warning, Candy.Tangerine, "Save without encryption", trailing = {
                GlassSwitch(exportPlain, onChange = {
                    exportPlain = it
                    exportPlainConfirmed = false
                })
            })
            if (exportPlain) {
                Text(
                    "Anyone who gets this file can read your links and images. Only do this for a trusted destination.",
                    color = Candy.Tomato,
                )
                SettingsRow(AppIcons.Warning, Candy.Tomato, "I understand the risk", trailing = {
                    GlassSwitch(exportPlainConfirmed, onChange = { exportPlainConfirmed = it })
                })
            }
        }
    }

    importUri?.let { uri ->
        SavelinGlassDialog(
            onDismiss = { importUri = null },
            title = "Import backup",
            confirm = "Import",
            onConfirm = {
                viewModel.importBackup(
                    uri,
                    importPass.takeIf { it.isNotBlank() }?.toCharArray(),
                    importLegacy,
                ) { message -> backupMessage = message }
                importUri = null
            },
            dismiss = "Cancel",
        ) {
            Text(
                "Enter the backup passphrase or recovery key. Leave it empty only for an old unencrypted backup.",
                color = com.pinfold.app.ui.glass.theme.clear.inkSoft,
            )
            GlassTextField(
                value = importPass,
                onValueChange = { importPass = it },
                placeholder = "Passphrase or recovery key",
                password = true,
            )
            SettingsRow(AppIcons.Warning, Candy.Tangerine, "Old unencrypted backup", trailing = {
                GlassSwitch(importLegacy, onChange = { importLegacy = it })
            })
            if (importLegacy) {
                Text(
                    "An unencrypted backup is not authenticated. Only import a file you created yourself.",
                    color = Candy.Tomato,
                )
            }
        }
    }

    if (recoveryOpen) {
        SavelinGlassDialog(
            onDismiss = { recoveryOpen = false },
            title = "Recovery key",
            confirm = "Copy",
            onConfirm = {
                val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE)
                    as? android.content.ClipboardManager
                clipboard?.setPrimaryClip(
                    android.content.ClipData.newPlainText("Sonil recovery key", recoveryText),
                )
                driveMessage = "Recovery key copied"
                recoveryOpen = false
            },
            dismiss = "Close",
        ) {
            Text(recoveryText, color = clear.ink)
            Text(
                "This key opens your Drive backups. Keep it somewhere safe: a lost phone without it means the backups cannot be read.",
                color = clear.inkSoft,
            )
        }
    }

    if (restoreOpen) {
        SavelinGlassDialog(
            onDismiss = { restoreOpen = false },
            title = "Restore latest backup",
            confirm = "Restore",
            onConfirm = {
                viewModel.restoreLatestBackup(restoreKey) { driveMessage = it }
                restoreOpen = false
            },
            dismiss = "Cancel",
        ) {
            Text(
                "The newest encrypted backup in Drive is downloaded and merged into your library.",
                color = clear.inkSoft,
            )
            GlassTextField(
                value = restoreKey,
                onValueChange = { restoreKey = it },
                placeholder = "Recovery key or passphrase",
                password = true,
            )
        }
    }
}

@Composable
private fun ShimmerColourCustomizer(
    argb: Long,
    reduceMotion: Boolean,
    onChange: (Long) -> Unit,
) {
    val red = (argb shr 16).toInt() and 0xFF
    val green = (argb shr 8).toInt() and 0xFF
    val blue = argb.toInt() and 0xFF
    fun packed(r: Int, g: Int, b: Int): Long =
        ((argb and 0xFF000000L) or (r.toLong() shl 16) or (g.toLong() shl 8) or b.toLong()) and 0xFFFFFFFFL

    Text(
        "Custom colour",
        style = MaterialTheme.typography.labelMedium,
        color = clear.onGlassSoft,
        modifier = Modifier.padding(top = 10.dp),
    )
    ColorChannelSlider("Red", red, Candy.Tangerine) { onChange(packed(it, green, blue)) }
    ColorChannelSlider("Green", green, Candy.Mint) { onChange(packed(red, it, blue)) }
    ColorChannelSlider("Blue", blue, Candy.Sky) { onChange(packed(red, green, it)) }
    Row(
        Modifier.fillMaxWidth().padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier.size(48.dp).clip(Capsule).background(Color(argb.toInt())),
        )
        ShimmerColourPreview(argb, reduceMotion)
    }
}

@Composable
private fun ColorChannelSlider(label: String, value: Int, accent: Color, onChange: (Int) -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
    ) {
        Text("$label: $value", style = MaterialTheme.typography.bodyMedium, color = clear.onGlass)
        GlassSlider(
            value = value.toFloat(),
            onChange = { onChange(it.roundToInt()) },
            range = 0f..255f,
            accent = accent,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun ShimmerColourPreview(argb: Long, reduceMotion: Boolean) {
    val measurer = rememberTextMeasurer()
    val style = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
    val layout = remember(measurer, style) { measurer.measure("Preview", style = style) }
    val brush = rememberTextShimmerBrush(
        clear.onGlass,
        layout.size.width.toFloat(),
        reduceMotion,
        enabled = true,
        color = "CUSTOM",
        customArgb = argb,
    )
    val density = LocalDensity.current
    val width = with(density) { layout.size.width.toDp() }
    val height = with(density) { layout.size.height.toDp() }
    Canvas(
        Modifier.size(width, height),
    ) {
        drawText(layout, brush = brush)
    }
}
