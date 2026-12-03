package com.homeflixlab.bribebank.testing

import com.homeflixlab.bribebank.core.data.auth.SecretCipher
import com.homeflixlab.bribebank.core.data.settings.AppSettings
import com.homeflixlab.bribebank.core.data.settings.AppSettingsRepository
import com.homeflixlab.bribebank.core.model.ThemeMode
import com.homeflixlab.bribebank.core.network.LocalNetworkPermission
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

class FakeSettingsRepository(initial: AppSettings = AppSettings()) : AppSettingsRepository {
    val state = MutableStateFlow(initial)
    override val settings = state
    override suspend fun setServerUrl(url: String?) = state.update { it.copy(serverUrl = url) }
    override suspend fun setThemeMode(mode: ThemeMode) = state.update { it.copy(themeMode = mode) }
    override suspend fun setDynamicColor(enabled: Boolean) = state.update { it.copy(dynamicColor = enabled) }
    override suspend fun setLastUsername(username: String?) = state.update { it.copy(lastUsername = username) }
}

/** Reversible stand-in for the Keystore cipher (the Keystore is unavailable on the JVM). */
class FakeSecretCipher : SecretCipher {
    var failDecrypt = false
    override fun encrypt(plaintext: ByteArray): ByteArray = plaintext.reversedArray()
    override fun decrypt(ciphertext: ByteArray): ByteArray {
        check(!failDecrypt) { "key lost" }
        return ciphertext.reversedArray()
    }
}

class FakeLocalNetworkPermission(var granted: Boolean = true) : LocalNetworkPermission {
    override fun isGranted(): Boolean = granted
}
