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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.pinfold.app.ui.glass.GlassSheet
import com.pinfold.app.ui.glass.GlassTextField
import com.pinfold.app.ui.glass.SheetNote
import com.pinfold.app.ui.glass.SheetSectionLabel
import com.pinfold.app.ui.glass.theme.Candy
import com.pinfold.app.ui.glass.theme.ClearType
import com.pinfold.app.ui.glass.theme.clear
import com.pinfold.app.ui.glass.theme.settingsColors
import com.pinfold.app.ui.home.HomeTab
import com.pinfold.app.ui.home.HomeViewModel
import kotlin.math.roundToInt

/**
 * One accent per category, never repeated: the cards are read as a column, so each keeps its own hue
 * and the glow behind it matches that hue.
 */
private object CategoryAccent {
    // Violet family.
    val Appearance = Color(0xFF8B6CF6)
    // Green family.
    val Interaction = Color(0xFF2FD4A8)
    val Accessibility = Color(0xFF8BD450)
    // Cool family: privacy and the data surfaces read as one blue group.
    val Privacy = Color(0xFF3D7BFF)
    val Data = Color(0xFF0A84FF)
    val Drive = Color(0xFF32C8E0)
    val About = Color(0xFF7DA2FF)
    // Warm family.
    val Preferences = Color(0xFFFFB020)
    val Reminders = Color(0xFFFF7A18)
}

/**
 * Settings, laid out like a profile page: one grouped white card after another on a neutral page,
 * each row a label with a chevron, a value or a switch. Every pop-up it opens is a [GlassSheet], so
 * the whole screen shares one sheet vocabulary.
 */
@Composable
fun SettingsScreen(viewModel: HomeViewModel, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsState()
    val theme = settingsColors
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
    val glass = com.pinfold.app.ui.glass.GlassSettings.style
    val motion = com.pinfold.app.ui.glass.MotionSettings.style
    val appName = remember(context) { CrashReporter.appVersionLabel(context) }
    var detail by remember { mutableStateOf<String?>(null) }

    SettingsScaffold(
        detail ?: "Settings",
        onBack = { if (detail != null) detail = null else viewModel.selectTab(HomeTab.HOME) },
        topInsets = stableTopInsets(settings.immersiveMode),
    ) {
        if (detail == null) {
        SettingsProfileCard(
            name = "Sonil",
            subtitle = "Local vault · $appName",
            onClick = { recoveryText = runCatching { RecoveryKey.encode(AtRest.ensureBackupKey()) }.getOrDefault(""); if (recoveryText.isNotBlank()) recoveryOpen = true },
        )

        SettingsCategory(
            "Appearance",
            "Theme, cards, background and effects",
            accent = CategoryAccent.Appearance,
            categoryIcon = AppIcons.Appearance,
            onClick = { detail = "Appearance" },
        )

        SettingsCategory(
            "Interaction",
            "Haptics, glass and motion",
            accent = CategoryAccent.Interaction,
            categoryIcon = AppIcons.Haptics,
            onClick = { detail = "Interaction" },
        )

        SettingsCategory(
            "Privacy",
            "Lock, private vault and offline control",
            accent = CategoryAccent.Privacy,
            categoryIcon = AppIcons.Lock,
            onClick = { detail = "Privacy" },
        )

        SettingsCategory(
            "Preferences",
            "Previews and clipboard helpers",
            accent = CategoryAccent.Preferences,
            categoryIcon = AppIcons.Refetch,
            onClick = { detail = "Preferences" },
        )

        SettingsCategory(
            "Reminders",
            "Notifications, snooze and repeats",
            accent = CategoryAccent.Reminders,
            categoryIcon = AppIcons.Reminder,
            onClick = { detail = "Reminders" },
        )

        SettingsCategory(
            "Accessibility",
            "Motion, transparency and labels",
            accent = CategoryAccent.Accessibility,
            categoryIcon = AppIcons.Motion,
            onClick = { detail = "Accessibility" },
        )

        SettingsCategory(
            "Data",
            "Backup, import and desktop access",
            accent = CategoryAccent.Data,
            categoryIcon = AppIcons.Export,
            onClick = { detail = "Data" },
        )

        SettingsCategory(
            "Google Drive",
            "Cloud backup and recovery",
            accent = CategoryAccent.Drive,
            categoryIcon = AppIcons.Drive,
            onClick = { detail = "Google Drive" },
        )

        SettingsCategory(
            "About",
            "Licences, promises and version",
            accent = CategoryAccent.About,
            categoryIcon = AppIcons.Info,
            onClick = { detail = "About" },
        )
        } else when (detail) {
            "Appearance" -> {
                SettingsDetailGroup("General", CategoryAccent.Appearance) {
                    SettingsChoiceRow(AppIcons.Appearance, Candy.Grape, "Theme", settings.themeMode, listOf("AUTO", "LIGHT", "DARK")) { viewModel.setSetting("themeMode", it) }
                    SettingsDivider()
                    SettingsChoiceRow(AppIcons.Language, Candy.Sky, "App language", settings.language, listOf("System", "English")) { viewModel.setSetting("language", it) }
                }
                SettingsDetailGroup("Cards", CategoryAccent.Appearance) {
                    SettingsChoiceRow(AppIcons.Filter, Candy.Grape, "Columns", settings.cardColumns.toString(), (1..4).map { it.toString() }) { viewModel.setCardColumns(it.toInt()) }
                    SettingsDivider()
                    SettingsChoiceRow(AppIcons.Compact, Candy.Bubblegum, "Card caption", settings.cardCaptionStyle, listOf("BELOW", "GLASS_STRIP", "IMAGE_ONLY")) { viewModel.setCardCaptionStyle(it) }
                    SettingsDivider()
                    SettingsRow(AppIcons.Hide, Candy.Grape, "Hide icons and title on posters", trailing = {
                        GlassSwitch(settings.hidePosterBranding, onChange = { viewModel.setSetting("hidePosterBranding", it) })
                    })
                    SettingsDivider()
                    SettingsChoiceRow(AppIcons.Appearance, Candy.Grape, "Folder card style", settings.homeFolderCardStyle, listOf("LIGHT", "OVERLAY")) { viewModel.setSetting("homeFolderCardStyle", it) }
                    SettingsDivider()
                    SettingsRow(AppIcons.Hide, Candy.Bubblegum, "Show folder cards", trailing = {
                        GlassSwitch(settings.showHomeFolderCards, onChange = { viewModel.setSetting("showHomeFolderCards", it) })
                    })
                }
                SettingsDetailGroup("Effects", CategoryAccent.Appearance) {
                    SettingsRow(AppIcons.Appearance, Candy.Bubblegum, "Artwork background", trailing = {
                        GlassSwitch(settings.detailAmbientBackground, onChange = { viewModel.setSetting("detailAmbientBackground", it) })
                    })
                    SettingsDivider()
                    SettingsRow(AppIcons.Appearance, Candy.Lemon, "Shimmer effects", trailing = {
                        GlassSwitch(settings.shimmerEnabled, onChange = { viewModel.setSetting("shimmerEnabled", it) })
                    })
                }
                Spacer(Modifier.height(6.dp))
            }

            "Interaction" -> SettingsCard {
                SettingsRow(AppIcons.Haptics, Candy.Mint, "Haptic feedback", trailing = {
                    GlassSwitch(settings.haptics != "OFF", onChange = { viewModel.setHaptics(if (it) "LIGHT" else "OFF") })
                })
                SettingsDivider()
                SettingsRow(AppIcons.Motion, Candy.Grape, "Liquid glass and motion", "${glass.blur} · ${motion.label}", onClick = viewModel::openGlassMotion)
            }

            "Privacy" -> SettingsCard {
                SettingsRow(AppIcons.Lock, Candy.Sky, "Enable finger print / Face ID", trailing = {
                    GlassSwitch(settings.biometricLock, onChange = { viewModel.setBiometricLock(it) })
                })
                SettingsDivider()
                SettingsRow(AppIcons.Hide, Candy.Grape, "Show private vault items in Home", trailing = {
                    GlassSwitch(settings.privateVault, onChange = { viewModel.setSetting("privateVault", it) })
                })
                SettingsDivider()
                SettingsRow(AppIcons.Lock, Candy.Grape, "Long press Settings to open vault", "Off: long press opens Settings", trailing = {
                    GlassSwitch(settings.longPressSettingsVault, onChange = { viewModel.setSetting("longPressSettingsVault", it) })
                })
                SettingsDivider()
                SettingsRow(AppIcons.Warning, Candy.Tomato, "Block screenshots", trailing = {
                    GlassSwitch(settings.blockScreenshots, onChange = { viewModel.setSetting("blockScreenshots", it) })
                })
                SettingsDivider()
                SettingsRow(AppIcons.Hide, Candy.Grape, "Save links privately by default", trailing = {
                    GlassSwitch(settings.saveLinksPrivateByDefault, onChange = { viewModel.setSetting("saveLinksPrivateByDefault", it) })
                })
                SettingsDivider()
                SettingsRow(AppIcons.Offline, Candy.Tangerine, "Offline mode", trailing = {
                    GlassSwitch(settings.offlineMode, onChange = { viewModel.setOffline(it) })
                })
            }

            "Preferences" -> SettingsCard {
                SettingsRow(AppIcons.Refetch, Candy.Mint, "Refetch missing previews", trailing = {
                    GlassSwitch(settings.refetchMissing, onChange = { viewModel.setSetting("refetchMissing", it) })
                })
                SettingsDivider()
                SettingsRow(AppIcons.Warning, Candy.Tangerine, "Third-party preview helpers", trailing = {
                    GlassSwitch(settings.proxiesEnabled, onChange = { viewModel.setProxies(it) })
                })
                SettingsDivider()
                SettingsChoiceRow(AppIcons.Biometric, Candy.Grape, "Preview identity", settings.previewIdentity, listOf("MOBILE", "CRAWLER")) { viewModel.setSetting("previewIdentity", it) }
                SettingsDivider()
                SettingsRow(AppIcons.Paste, Candy.Mint, "Clipboard link suggestion", trailing = {
                    GlassSwitch(settings.enableClipboardChip, onChange = { viewModel.setEnableClipboardChip(it) })
                })
            }

            "Reminders" -> SettingsCard {
                SettingsRow(AppIcons.Reminder, Candy.Tangerine, "Notifications", trailing = {
                    GlassSwitch(settings.notifications, onChange = { viewModel.setSetting("notifications", it) })
                })
                SettingsDivider()
                SettingsChoiceRow(AppIcons.Snooze, Candy.Lime, "Default snooze (min)", settings.defaultSnoozeMinutes.toString(), listOf("5", "15", "30", "60", "120")) { viewModel.setSetting("defaultSnoozeMinutes", it.toInt()) }
                SettingsDivider()
                SettingsChoiceRow(
                    AppIcons.Snooze,
                    Candy.Lime,
                    "Repeat unopened",
                    if (settings.reminderRepeatMinutes == 0) "OFF" else settings.reminderRepeatMinutes.toString(),
                    listOf("OFF", "5", "15", "30", "60"),
                ) { viewModel.setSetting("reminderRepeatMinutes", repeatMinutesFromSetting(it)) }
                SettingsDivider()
                SettingsRow(AppIcons.Hide, Candy.Grape, "Hide details on lock screen", trailing = {
                    GlassSwitch(settings.hideDetailsOnLockScreen, onChange = { viewModel.setHideDetailsOnLockScreen(it) })
                })
            }

            "Accessibility" -> SettingsCard {
                SettingsRow(AppIcons.Motion, Candy.Bubblegum, "Reduce motion", trailing = {
                    GlassSwitch(settings.reduceMotion, onChange = { viewModel.setReduceMotion(it) })
                })
                SettingsDivider()
                SettingsRow(AppIcons.Appearance, Candy.Sky, "Reduce transparency", trailing = {
                    GlassSwitch(settings.reduceTransparency, onChange = { viewModel.setReduceTransparency(it) })
                })
                SettingsDivider()
                SettingsChoiceRow(AppIcons.Tags, Candy.Lemon, "Icon labels", settings.iconLabels, listOf("ICONS_ONLY", "SELECTED", "ALWAYS")) { viewModel.setSetting("iconLabels", it) }
                SettingsDivider()
                SettingsRow(AppIcons.Expand, Candy.Tangerine, "Immersive mode", trailing = {
                    GlassSwitch(settings.immersiveMode, onChange = { viewModel.setSetting("immersiveMode", it) })
                })
            }

            "Data" -> SettingsCard {
                SettingsRow(AppIcons.Export, Candy.Sky, "Backup and export", "Encrypted with a passphrase") {
                    exportPass = recoveryText
                    exportPlain = false
                    exportPlainConfirmed = false
                    exportOpen = true
                }
                SettingsDivider()
                SettingsRow(AppIcons.Import, Candy.Mint, "Import") { importLauncher.launch("application/zip") }
                SettingsDivider()
                SettingsRow(AppIcons.Open, Candy.Tangerine, "Desktop access", "Open your library in a desktop browser") { viewModel.openLaptopAccess() }
                if (backupMessage.isNotBlank()) {
                    SettingsDivider()
                    SettingsRow(AppIcons.Info, Candy.Mint, "Last import", backupMessage, trailing = {})
                }
            }

            "Google Drive" -> SettingsCard {
                val host = context as? com.pinfold.app.sync.DriveSignInHost
                val signIn = host?.driveSignIn
                val currentToken = driveToken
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
                SettingsDivider()
                SettingsRow(AppIcons.Refetch, Candy.Mint, "Back up now", "Encrypted snapshot to Drive") {
                    viewModel.backupNow { driveMessage = it }
                }
                SettingsDivider()
                SettingsRow(AppIcons.Refetch, Candy.Tangerine, "Restore latest backup") {
                    if (driveToken == null) driveMessage = "Sign in to Google Drive first" else restoreOpen = true
                }
                SettingsDivider()
                SettingsRow(AppIcons.Refetch, Candy.Sky, "Automatic backup", trailing = {
                    GlassSwitch(settings.driveAutoBackup, onChange = { viewModel.setSetting("driveAutoBackup", it) })
                })
                SettingsDivider()
                SettingsRow(AppIcons.Wifi, Candy.Grape, "Wi-Fi only", trailing = {
                    GlassSwitch(settings.driveWifiOnly, onChange = { viewModel.setDriveWifiOnly(it) })
                })
                SettingsDivider()
                SettingsRow(
                    AppIcons.KeyRound,
                    Candy.Grape,
                    "Recovery key",
                    if (recoveryText.isBlank()) "Not created yet" else "Kept in this device's Keystore",
                ) {
                    recoveryText = runCatching { RecoveryKey.encode(AtRest.ensureBackupKey()) }.getOrDefault("")
                    if (recoveryText.isNotBlank()) recoveryOpen = true
                }
                SettingsDivider()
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
                        if (settings.driveLastBackupStatus.isNotBlank()) append(" · ").append(settings.driveLastBackupStatus)
                    },
                    trailing = {},
                )
                if (currentToken != null) {
                    SettingsDivider()
                    SettingsRow(AppIcons.Undo, Candy.Tomato, "Disconnect Google Drive") {
                        viewModel.disconnectDrive()
                        driveToken = null
                        driveMessage = "Disconnected. Local data is untouched."
                    }
                }
                if (driveMessage.isNotBlank()) {
                    SizedBox(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp)) {
                        Text(driveMessage, style = ClearType.Caption, color = theme.inkSoft)
                    }
                }
            }

            "About" -> SettingsCard {
                SettingsRow(AppIcons.Licences, Candy.Sky, "Open source licences", trailing = {})
                SettingsDivider()
                SettingsRow(AppIcons.Lock, Candy.Mint, "Privacy promises", trailing = {})
                SettingsDivider()
                SettingsRow(AppIcons.Info, Candy.Grape, "Version", appName, trailing = {})
            }
        }
    }

    if (exportOpen) {
        GlassSheet(
            onDismiss = { exportOpen = false },
            title = "Backup and export",
            subtitle = "Your backup is encrypted with this passphrase.",
            confirm = if (exportPlain) "Export without encryption" else "Encrypt and export",
            confirmEnabled = if (exportPlain) exportPlainConfirmed else exportPass.isNotBlank(),
            onConfirm = {
                pendingExportPass = if (exportPlain) null else exportPass.toCharArray()
                exportOpen = false
                exportLauncher.launch("sonil-backup.zip")
            },
            dismiss = "Cancel",
        ) {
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
                SheetNote("Anyone who gets this file can read your links and images. Only do this for a trusted destination.", warning = true)
                SettingsRow(AppIcons.Warning, Candy.Tomato, "I understand the risk", trailing = {
                    GlassSwitch(exportPlainConfirmed, onChange = { exportPlainConfirmed = it })
                })
            }
        }
    }

    importUri?.let { uri ->
        GlassSheet(
            onDismiss = { importUri = null },
            title = "Import backup",
            subtitle = "Enter the backup passphrase or leave it empty for an old unencrypted backup.",
            confirm = "Import",
            onConfirm = {
                viewModel.importBackup(uri, importPass.takeIf { it.isNotBlank() }?.toCharArray(), importLegacy) { message ->
                    backupMessage = message
                }
                importUri = null
            },
            dismiss = "Cancel",
        ) {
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
                SheetNote("An unencrypted backup is not authenticated. Only import a file you created yourself.", warning = true)
            }
        }
    }

    if (recoveryOpen) {
        GlassSheet(
            onDismiss = { recoveryOpen = false },
            title = "Recovery key",
            subtitle = "This key opens your Drive backups. Keep it somewhere safe.",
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
            SheetNote(recoveryText)
        }
    }

    if (restoreOpen) {
        GlassSheet(
            onDismiss = { restoreOpen = false },
            title = "Restore latest backup",
            subtitle = "The newest encrypted backup in Drive is downloaded and merged into your library.",
            confirm = "Restore",
            onConfirm = {
                viewModel.restoreLatestBackup(restoreKey) { driveMessage = it }
                restoreOpen = false
            },
            dismiss = "Cancel",
        ) {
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
private fun SizedBox(modifier: Modifier, content: @Composable () -> Unit) {
    Box(modifier) { content() }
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

    SheetSectionLabel("Custom colour")
    ColorChannelSlider("Red", red, Candy.Tangerine) { onChange(packed(it, green, blue)) }
    ColorChannelSlider("Green", green, Candy.Mint) { onChange(packed(red, it, blue)) }
    ColorChannelSlider("Blue", blue, Candy.Sky) { onChange(packed(red, green, it)) }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(48.dp).clip(Capsule).background(Color(argb.toInt())))
        ShimmerColourPreview(argb, reduceMotion)
    }
}

@Composable
private fun ColorChannelSlider(label: String, value: Int, accent: Color, onChange: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp)) {
        Text("$label: $value", style = ClearType.Caption, color = clear.onGlass)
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
    Canvas(Modifier.size(width, height)) { drawText(layout, brush = brush) }
}
