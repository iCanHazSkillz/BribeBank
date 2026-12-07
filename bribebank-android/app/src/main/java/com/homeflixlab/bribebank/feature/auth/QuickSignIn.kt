package com.homeflixlab.bribebank.feature.auth

import android.content.Context
import android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG
import android.hardware.biometrics.BiometricPrompt
import android.os.CancellationSignal
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CreatePublicKeyCredentialRequest
import androidx.credentials.CreatePublicKeyCredentialResponse
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetPublicKeyCredentialOption
import androidx.credentials.PublicKeyCredential
import androidx.credentials.exceptions.CreateCredentialCancellationException
import androidx.credentials.exceptions.CreateCredentialException
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.homeflixlab.bribebank.core.data.auth.SessionRepository
import com.homeflixlab.bribebank.core.data.remote.AuthRemoteDataSource
import com.homeflixlab.bribebank.core.network.ApiError
import com.homeflixlab.bribebank.core.network.ApiResult
import javax.crypto.Cipher
import javax.inject.Inject
import javax.inject.Singleton

/** How a passkey ceremony ended, in words for the person. */
sealed interface PasskeyOutcome {
    data object Done : PasskeyOutcome
    /** They backed out of the system sheet: say nothing. */
    data object Cancelled : PasskeyOutcome
    data class Failed(val message: String) : PasskeyOutcome
}

/**
 * Passkeys through Credential Manager: the server makes the WebAuthn options, the phone's password
 * manager makes or uses the key, the server checks the answer. Android only lets an app use
 * passkeys for a web address that vouches for it (`/.well-known/assetlinks.json` over https), so
 * on a home-network server without a domain these fail with a plain explanation.
 */
@Singleton
class Passkeys @Inject constructor(
    private val auth: AuthRemoteDataSource,
    private val sessions: SessionRepository,
) {
    /** [activity] must be an Activity context: the system shows its sheet over it. */
    suspend fun create(activity: Context): PasskeyOutcome {
        val options = when (val r = auth.passkeyRegisterOptions()) {
            is ApiResult.Failure -> return PasskeyOutcome.Failed(PasskeyText.server(r.error))
            is ApiResult.Success -> r.data
        }
        val response = try {
            CredentialManager.create(activity).createCredential(activity, CreatePublicKeyCredentialRequest(options.optionsJson))
                as? CreatePublicKeyCredentialResponse ?: return PasskeyOutcome.Failed(PasskeyText.UNSUPPORTED)
        } catch (_: CreateCredentialCancellationException) {
            return PasskeyOutcome.Cancelled
        } catch (e: CreateCredentialException) {
            return PasskeyOutcome.Failed(PasskeyText.system(e.type, e.errorMessage?.toString()))
        }
        return when (val r = auth.verifyPasskeyRegistration(options.challengeId, response.registrationResponseJson)) {
            is ApiResult.Success -> PasskeyOutcome.Done
            is ApiResult.Failure -> PasskeyOutcome.Failed(PasskeyText.server(r.error))
        }
    }

    suspend fun signIn(activity: Context): PasskeyOutcome {
        val options = when (val r = auth.passkeyAuthOptions()) {
            is ApiResult.Failure -> return PasskeyOutcome.Failed(PasskeyText.server(r.error))
            is ApiResult.Success -> r.data
        }
        val credential = try {
            CredentialManager.create(activity)
                .getCredential(activity, GetCredentialRequest(listOf(GetPublicKeyCredentialOption(options.optionsJson))))
                .credential as? PublicKeyCredential ?: return PasskeyOutcome.Failed(PasskeyText.UNSUPPORTED)
        } catch (_: GetCredentialCancellationException) {
            return PasskeyOutcome.Cancelled
        } catch (_: NoCredentialException) {
            return PasskeyOutcome.Failed(PasskeyText.NONE_HERE)
        } catch (e: GetCredentialException) {
            return PasskeyOutcome.Failed(PasskeyText.system(e.type, e.errorMessage?.toString()))
        }
        val token = when (val r = auth.verifyPasskeyAuthentication(options.challengeId, credential.authenticationResponseJson)) {
            is ApiResult.Failure -> return PasskeyOutcome.Failed(PasskeyText.server(r.error))
            is ApiResult.Success -> r.data
        }
        return when (val r = sessions.loginWithSessionToken(token)) {
            is ApiResult.Success -> PasskeyOutcome.Done
            is ApiResult.Failure -> PasskeyOutcome.Failed(PasskeyText.server(r.error))
        }
    }
}

object PasskeyText {
    const val NONE_HERE = "There's no BribeBank passkey on this phone yet. Sign in with your password, then add one under Me."
    const val UNSUPPORTED = "This phone can't use passkeys here."
    const val NEEDS_DOMAIN = "Passkeys only work when BribeBank is on its own https web address. Use your password or fingerprint instead."

    fun system(type: String, message: String?): String = when {
        // The server's address doesn't vouch for the app (no domain, http, or no assetlinks.json).
        type.contains("DOM", ignoreCase = true) || message.orEmpty().contains("RP ID", ignoreCase = true) ||
            message.orEmpty().contains("asset", ignoreCase = true) -> NEEDS_DOMAIN
        else -> "The passkey didn't work this time. Try again, or use your password."
    }

    fun server(error: ApiError): String = when {
        error is ApiError.Network -> "Can't reach your BribeBank server right now."
        error is ApiError.Http && error.errorCode == "PASSKEY_NOT_FOUND" -> "That passkey was removed. Sign in with your password."
        error is ApiError.Http && error.errorCode == "PASSKEY_ALREADY_REGISTERED" -> "That passkey is already set up."
        error is ApiError.Http && error.errorCode in setOf("PASSKEY_AUTH_FAILED", "PASSKEY_REGISTRATION_FAILED") -> NEEDS_DOMAIN
        else -> "The passkey didn't work this time. Try again, or use your password."
    }
}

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
