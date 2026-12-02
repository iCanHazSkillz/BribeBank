package com.homeflixlab.bribebank.core.network

import com.homeflixlab.bribebank.core.data.settings.AppSettingsRepository
import com.homeflixlab.bribebank.di.ApplicationScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import okhttp3.HttpUrl
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Holds the currently configured API base URL so network components can read it
 * synchronously (OkHttp interceptors are not suspending).
 */
@Singleton
class ServerConfig @Inject constructor(
    settingsRepository: AppSettingsRepository,
    @ApplicationScope scope: CoroutineScope,
) {
    val baseUrl: StateFlow<HttpUrl?> = settingsRepository.settings
        .map { settings ->
            (settings.serverUrl?.let(ServerUrl::parse) as? ServerUrl.ParseResult.Valid)?.url
        }
        .stateIn(scope, SharingStarted.Eagerly, null)
}
