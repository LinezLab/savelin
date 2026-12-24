package com.pinfold.app.laptop

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.pinfold.app.ui.glass.SavelinGlassDialog
import com.pinfold.app.ui.glass.theme.clear

/**
 * Shown over any screen when a browser asks to pair: the request is approved with the
 * device's own biometric/credential prompt instead of a typed PIN.
 */
@Composable
fun LaptopApprovalHost() {
    val pending by LaptopAccessState.pendingApproval.collectAsState()
    val context = LocalContext.current
    var error by remember { mutableStateOf("") }

    pending?.let { request ->
        SavelinGlassDialog(
            onDismiss = { LaptopAccessState.resolveApproval(false) },
            title = "Allow this browser?",
            confirm = "Unlock to approve",
            onConfirm = {
                error = ""
                launchDeviceUnlock(context) { allowed ->
                    if (allowed) LaptopAccessState.resolveApproval(true)
                    else error = "Device unlock failed or was cancelled."
                }
            },
            dismiss = "Deny",
            onDismissButton = { LaptopAccessState.resolveApproval(false) },
        ) {
            Text(request.clientIp, color = clear.onGlassSoft)
            Text(request.userAgent.take(120), color = clear.onGlassSoft)
            if (error.isNotBlank()) Text(error, color = clear.onGlass)
        }
    }
}

private fun launchDeviceUnlock(context: Context, onResult: (Boolean) -> Unit) {
    val activity = context as? FragmentActivity
    if (activity == null) {
        onResult(false)
        return
    }
    val prompt = BiometricPrompt(
        activity,
        ContextCompat.getMainExecutor(context),
        object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                onResult(true)
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                onResult(false)
            }
        },
    )
    val info = BiometricPrompt.PromptInfo.Builder()
        .setTitle("Approve desktop access")
        .setSubtitle("Confirm it is you to allow this browser")
        .setAllowedAuthenticators(
            BiometricManager.Authenticators.BIOMETRIC_WEAK or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL,
        )
        .build()
    prompt.authenticate(info)
}
