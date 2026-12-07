package com.homeflixlab.bribebank.feature.auth

import android.content.Context
import android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG
import android.hardware.biometrics.BiometricPrompt
import android.os.CancellationSignal
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import javax.crypto.Cipher

/** Shows the system fingerprint/face sheet; [cipher] is unlocked by it for the vault. */
class BiometricAsk(private val context: Context) {
    fun ask(
        title: String,
        subtitle: String?,
        cipher: Cipher?,
        onSuccess: (Cipher?) -> Unit,
        onError: (String?) -> Unit,
    ) {
        val prompt = BiometricPrompt.Builder(context)
            .setTitle(title)
            .apply { subtitle?.let(::setSubtitle) }
            .setAllowedAuthenticators(BIOMETRIC_STRONG)
            .setNegativeButton("Use password", context.mainExecutor) { _, _ -> onError(null) }
            .build()
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                onSuccess(result.cryptoObject?.cipher)
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                val quiet = errorCode == BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED ||
                    errorCode == BiometricPrompt.BIOMETRIC_ERROR_CANCELED
                onError(if (quiet) null else errString.toString())
            }
        }
        if (cipher != null) {
            prompt.authenticate(BiometricPrompt.CryptoObject(cipher), CancellationSignal(), context.mainExecutor, callback)
        } else {
            prompt.authenticate(CancellationSignal(), context.mainExecutor, callback)
        }
    }
}

@Composable
fun rememberBiometricAsk(): BiometricAsk {
    val context = LocalContext.current
    return remember(context) { BiometricAsk(context) }
}
