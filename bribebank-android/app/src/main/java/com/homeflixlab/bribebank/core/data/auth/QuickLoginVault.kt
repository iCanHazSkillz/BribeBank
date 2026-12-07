package com.homeflixlab.bribebank.core.data.auth

import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import dagger.hilt.android.qualifiers.ApplicationContext
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.spec.MGF1ParameterSpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.spec.OAEPParameterSpec
import javax.crypto.spec.PSource
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Keeps the server's quick-login device token so only a fingerprint (or face) can use it.
 *
 * An RSA key pair lives in the Keystore. Its private key is usable only right after a strong
 * biometric check and is destroyed when someone adds a new fingerprint. Wrapping uses the public
 * key and needs no check, so the token can be renewed (after a password change) without asking;
 * unwrapping needs the [Cipher] that a BiometricPrompt has unlocked.
 */
interface QuickLoginVault {
    /** This phone has a strong biometric set up. */
    fun canUseBiometrics(): Boolean

    fun wrap(token: String): ByteArray

    /** A cipher for the BiometricPrompt; null when the key is gone (new fingerprint added, reset). */
    fun unlockCipher(): Cipher?

    /** With the cipher the prompt unlocked. */
    fun unwrap(cipher: Cipher, wrapped: ByteArray): String

    fun forget()
}

@Singleton
class KeystoreQuickLoginVault @Inject constructor(
    @ApplicationContext private val context: Context,
) : QuickLoginVault {

    override fun canUseBiometrics(): Boolean = runCatching {
        context.getSystemService(BiometricManager::class.java)
            ?.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS
    }.getOrDefault(false)

    override fun wrap(token: String): ByteArray {
        val certificate = keyStore().getCertificate(ALIAS) ?: run { generate(); keyStore().getCertificate(ALIAS) }
        // The public half through the regular provider: no biometric check for wrapping.
        val publicKey = KeyFactory.getInstance(KeyProperties.KEY_ALGORITHM_RSA)
            .generatePublic(X509EncodedKeySpec(certificate.publicKey.encoded))
        return Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, publicKey, OAEP) }
            .doFinal(token.encodeToByteArray())
    }

    override fun unlockCipher(): Cipher? {
        val key = keyStore().getKey(ALIAS, null) as? PrivateKey ?: return null
        return try {
            Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.DECRYPT_MODE, key, OAEP) }
        } catch (_: KeyPermanentlyInvalidatedException) {
            forget()
            null
        }
    }

    override fun unwrap(cipher: Cipher, wrapped: ByteArray): String = cipher.doFinal(wrapped).decodeToString()

    override fun forget() {
        runCatching { keyStore().deleteEntry(ALIAS) }
    }

    private fun keyStore() = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }

    private fun generate() {
        KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_RSA, ANDROID_KEYSTORE).apply {
            initialize(
                KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setKeySize(2048)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_RSA_OAEP)
                    .setDigests(KeyProperties.DIGEST_SHA256, KeyProperties.DIGEST_SHA1)
                    .setUserAuthenticationRequired(true)
                    .setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG)
                    .setInvalidatedByBiometricEnrollment(true)
                    .build(),
            )
        }.generateKeyPair()
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val ALIAS = "bribebank_quick_login_v1"
        const val TRANSFORMATION = "RSA/ECB/OAEPWithSHA-256AndMGF1Padding"

        // Keystore's OAEP takes SHA-256 for the message but only SHA-1 for MGF1.
        val OAEP = OAEPParameterSpec("SHA-256", "MGF1", MGF1ParameterSpec.SHA1, PSource.PSpecified.DEFAULT)
    }
}
