package com.homeflixlab.bribebank.core.network

import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Interceptor
import okhttp3.Response
import javax.inject.Inject
import javax.inject.Singleton

/** Supplies the current session JWT. M2 backs this with encrypted storage. */
interface AuthTokenProvider {
    fun currentToken(): String?
}

/** Session-level events raised by the network layer. */
sealed interface SessionEvent {
    /** An authenticated request was rejected with 401; [stale] = password changed elsewhere. */
    data class Expired(val stale: Boolean) : SessionEvent
}

@Singleton
class SessionEventBus @Inject constructor() {
    private val _events = MutableSharedFlow<SessionEvent>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val events: SharedFlow<SessionEvent> = _events.asSharedFlow()

    fun emit(event: SessionEvent) {
        _events.tryEmit(event)
    }
}

/**
 * Adds `Authorization: Bearer <jwt>` when a session exists (unless the call already set its
 * own header), and reports 401s on authenticated calls to [SessionEventBus] so the app can
 * sign the user out (the web app does the same on `SESSION_STALE`).
 */
class AuthInterceptor(
    private val tokenProvider: AuthTokenProvider,
    private val sessionEvents: SessionEventBus,
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val token = tokenProvider.currentToken()
        val request = if (token != null && original.header(AUTHORIZATION) == null) {
            original.newBuilder().header(AUTHORIZATION, "Bearer $token").build()
        } else {
            original
        }

        val response = chain.proceed(request)
        if (response.code == 401 && request.header(AUTHORIZATION) != null) {
            val errorCode = runCatching {
                Json.parseToJsonElement(response.peekBody(4_096).string())
                    .jsonObject["error"]?.jsonPrimitive?.content
            }.getOrNull()
            sessionEvents.emit(SessionEvent.Expired(stale = errorCode == ApiError.SESSION_STALE))
        }
        return response
    }

    private companion object {
        const val AUTHORIZATION = "Authorization"
    }
}
