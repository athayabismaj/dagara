package com.tbterminal.app.ui.auth

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

enum class BiometricPromptMode {
    STRONG_OR_DEVICE_CREDENTIAL,
    STRONG_ONLY,
    DEVICE_CREDENTIAL_KEYGUARD,
    UNAVAILABLE,
}

internal fun resolveBiometricPromptMode(
    sdkInt: Int,
    canAuthenticateStrongOrCredential: Boolean,
    canAuthenticateStrong: Boolean,
    isDeviceSecure: Boolean,
): BiometricPromptMode {
    if (sdkInt >= Build.VERSION_CODES.R) {
        return if (canAuthenticateStrongOrCredential) {
            BiometricPromptMode.STRONG_OR_DEVICE_CREDENTIAL
        } else {
            BiometricPromptMode.UNAVAILABLE
        }
    }
    return when {
        canAuthenticateStrong -> BiometricPromptMode.STRONG_ONLY
        isDeviceSecure -> BiometricPromptMode.DEVICE_CREDENTIAL_KEYGUARD
        else -> BiometricPromptMode.UNAVAILABLE
    }
}

internal fun resolveOwnerBiometricMode(context: Context): BiometricPromptMode = runCatching {
    val biometricManager = BiometricManager.from(context)
    val keyguardManager = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
    val canStrongOrCredential = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        biometricManager.canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
        ) == BiometricManager.BIOMETRIC_SUCCESS
    } else {
        false
    }
    val canStrong = biometricManager.canAuthenticate(
        BiometricManager.Authenticators.BIOMETRIC_STRONG
    ) == BiometricManager.BIOMETRIC_SUCCESS
    val isDeviceSecure = keyguardManager?.isDeviceSecure == true

    resolveBiometricPromptMode(
        sdkInt = Build.VERSION.SDK_INT,
        canAuthenticateStrongOrCredential = canStrongOrCredential,
        canAuthenticateStrong = canStrong,
        isDeviceSecure = isDeviceSecure,
    )
}.getOrDefault(BiometricPromptMode.UNAVAILABLE)

internal fun Context.findFragmentActivity(): FragmentActivity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is FragmentActivity) return current
        current = current.baseContext
    }
    return null
}

@Composable
internal fun rememberOwnerBiometricPromptLauncher(
    onSuccess: () -> Unit,
    onError: (String) -> Unit,
    onCancelled: () -> Unit = {},
): Pair<BiometricPromptMode, () -> Unit> {
    val context = LocalContext.current
    val mode = remember(context) { resolveOwnerBiometricMode(context) }

    val keyguardLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            onSuccess()
        } else {
            onCancelled()
        }
    }

    val launchPrompt: () -> Unit = {
        val activity = context.findFragmentActivity()
        when (mode) {
            BiometricPromptMode.UNAVAILABLE -> {
                onError("Biometrik atau kunci perangkat tidak tersedia di HP ini.")
            }

            BiometricPromptMode.DEVICE_CREDENTIAL_KEYGUARD -> {
                val keyguardManager = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
                @Suppress("DEPRECATION")
                val intent = keyguardManager?.createConfirmDeviceCredentialIntent(
                    "Buka Kunci Aplikasi",
                    "Verifikasi identitas pemilik dengan kunci perangkat",
                )
                if (intent != null) {
                    keyguardLauncher.launch(intent)
                } else {
                    onError("Kunci perangkat tidak tersedia. Gunakan PIN.")
                }
            }

            BiometricPromptMode.STRONG_OR_DEVICE_CREDENTIAL,
            BiometricPromptMode.STRONG_ONLY -> {
                if (activity == null) {
                    onError("Prompt biometrik tidak tersedia. Gunakan PIN.")
                } else {
                    val executor = ContextCompat.getMainExecutor(context)
                    val prompt = BiometricPrompt(
                        activity,
                        executor,
                        object : BiometricPrompt.AuthenticationCallback() {
                            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                                onSuccess()
                            }

                            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                                when (errorCode) {
                                    BiometricPrompt.ERROR_NEGATIVE_BUTTON,
                                    BiometricPrompt.ERROR_USER_CANCELED,
                                    BiometricPrompt.ERROR_CANCELED -> onCancelled()
                                    else -> onError(errString.toString().ifBlank { "Verifikasi biometrik gagal. Gunakan PIN." })
                                }
                            }
                        },
                    )
                    val builder = BiometricPrompt.PromptInfo.Builder()
                        .setTitle("Buka Kunci Aplikasi")
                        .setSubtitle("Verifikasi identitas pemilik")
                    if (mode == BiometricPromptMode.STRONG_OR_DEVICE_CREDENTIAL &&
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                    ) {
                        builder.setAllowedAuthenticators(
                            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                                BiometricManager.Authenticators.DEVICE_CREDENTIAL
                        )
                    } else {
                        builder.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
                        builder.setNegativeButtonText("Gunakan PIN")
                    }
                    runCatching { prompt.authenticate(builder.build()) }
                        .onFailure { onError("Verifikasi biometrik gagal dibuka. Gunakan PIN.") }
                }
            }
        }
    }

    return mode to launchPrompt
}
