package com.pinfold.app.ui.settings

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.pinfold.app.laptop.LaptopAccessService
import com.pinfold.app.laptop.LaptopAccessState
import com.pinfold.app.ui.components.AppIcons
import com.pinfold.app.ui.glass.GlassPill
import com.pinfold.app.ui.glass.SavelinGlassDialog
import com.pinfold.app.ui.glass.theme.Candy
import com.pinfold.app.ui.glass.theme.clear
import com.pinfold.app.ui.home.HomeViewModel

@Composable
fun LaptopAccessScreen(viewModel: HomeViewModel) {
    val context = LocalContext.current
    val running by LaptopAccessState.running.collectAsState()
    val pin by LaptopAccessState.pin.collectAsState()
    val fingerprint by LaptopAccessState.fingerprint.collectAsState()
    val addresses by LaptopAccessState.addresses.collectAsState()
    val pending by LaptopAccessState.pendingApproval.collectAsState()
    val activity by LaptopAccessState.activity.collectAsState()
    val lastError by LaptopAccessState.lastError.collectAsState()
    val settings by viewModel.settings.collectAsState()

    SettingsScaffold("Laptop access", onBack = viewModel::closeSettingsPage) {
        SettingsSection("CONNECTION") {
            SettingsCard {
                SettingsRow(AppIcons.Open, Candy.Mint, "Server", if (running) "Running" else "Off", trailing = {
                    GlassSwitch(running) { enabled ->
                        if (enabled) startServer(context, settings.biometricLock)
                        else context.stopService(Intent(context, LaptopAccessService::class.java))
                    }
                })
                if (lastError.isNotBlank()) {
                    Text("Could not start: $lastError", color = Candy.Tomato)
                }
                if (running) {
                    Text("Open on your laptop:", color = clear.onGlassSoft)
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                        addresses.forEach { address ->
                            GlassPill(onClick = { copyToClipboard(context, address) }, label = "Copy address") {
                                Text(address, color = clear.onGlassSoft)
                            }
                        }
                    }
                    Text("PIN: $pin", color = clear.onGlass, fontWeight = FontWeight.Bold)
                    Text("Certificate: ${fingerprint.take(16)}…", color = clear.onGlassSoft)
                }
            }
        }
        SettingsSection("ACTIVITY") {
            SettingsCard {
                if (activity.isEmpty()) Text("No local connections yet.", color = clear.onGlassSoft)
                activity.take(12).forEach { entry ->
                    Text("${entry.action} · ${entry.clientIp}", color = clear.onGlassSoft)
                }
            }
        }
    }

    pending?.let { request ->
        SavelinGlassDialog(
            onDismiss = { LaptopAccessState.resolveApproval(false) },
            title = "Allow this browser?",
            confirm = "Allow",
            onConfirm = { LaptopAccessState.resolveApproval(true) },
            dismiss = "Deny",
        ) {
            Text("${request.userAgent}", color = clear.onGlassSoft)
            Text("${request.clientIp}", color = clear.onGlassSoft)
        }
    }
}

private fun startServer(context: Context, biometricLock: Boolean) {
    // Start is gated by the entry UI; re-check happens in the service.
    ContextCompat.startForegroundService(context, Intent(context, LaptopAccessService::class.java))
}

private fun copyToClipboard(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
    cm?.setPrimaryClip(android.content.ClipData.newPlainText("Sonil address", text))
}
