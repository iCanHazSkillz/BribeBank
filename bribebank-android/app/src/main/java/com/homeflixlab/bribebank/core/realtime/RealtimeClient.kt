package com.homeflixlab.bribebank.core.realtime

import com.homeflixlab.bribebank.core.network.ApiError
import com.homeflixlab.bribebank.core.network.BaseUrlInterceptor
import com.homeflixlab.bribebank.core.network.SessionEvent
import com.homeflixlab.bribebank.core.network.SessionEventBus
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.channels.trySendBlocking
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.sse.EventSource
import okhttp3.sse.EventSourceListener
import okhttp3.sse.EventSources
import kotlin.random.Random

enum class RealtimeStatus { DISCONNECTED, CONNECTING, CONNECTED }

/**
 * Server-Sent Events from `GET /events?token=<jwt>`.
 *
 * [events] emits while collected and reconnects forever with exponential backoff (1s → 30s,
 * with jitter), except when the server rejects the token: then it reports session expiry
 * (like any other 401) and stops. Cancel the collection to disconnect.
 */
class RealtimeClient(
    /**
     * The app's API client (base-URL rewriting); read timeouts are relaxed here. Fetched on first
     * connect, so building it (TLS setup) stays off the main thread at app start.
     */
    apiClient: () -> OkHttpClient,
    private val json: Json,
    private val sessionEvents: SessionEventBus,
    private val backoff: Backoff = Backoff(),
) {
    // The server writes a keep-alive comment every 25s; 60s without bytes means the link is dead.
    private val client by lazy {
        apiClient().newBuilder()
            .readTimeout(60, java.util.concurrent.TimeUnit.SECONDS)
            .retryOnConnectionFailure(false)
            .build()
    }

    private val _status = MutableStateFlow(RealtimeStatus.DISCONNECTED)
    val status: StateFlow<RealtimeStatus> = _status.asStateFlow()

    /** Connect with [token] and stream events until cancelled or the session is rejected. */
    fun events(token: String): Flow<RealtimeEvent> = flow {
        var attempt = 0
        try {
            while (true) {
                _status.value = RealtimeStatus.CONNECTING
                when (val outcome = connectOnce(token) { event ->
                    if (event == RealtimeEvent.Connected) {
                        attempt = 0
                        _status.value = RealtimeStatus.CONNECTED
                    }
                    emit(event)
                }) {
                    is Outcome.Rejected -> {
                        sessionEvents.emit(SessionEvent.Expired(stale = outcome.errorCode == ApiError.SESSION_STALE))
                        return@flow
                    }
                    Outcome.Closed -> Unit
                }
                _status.value = RealtimeStatus.DISCONNECTED
                delay(backoff.delayMillis(attempt++))
            }
        } finally {
            _status.value = RealtimeStatus.DISCONNECTED
        }
    }

    private sealed interface Outcome {
        /** Stream ended or failed; retry. */
        data object Closed : Outcome

        /** 401: token invalid/stale; don't retry. */
        data class Rejected(val errorCode: String?) : Outcome
    }

    private sealed interface Signal {
        data class Event(val event: RealtimeEvent) : Signal
        data class End(val outcome: Outcome) : Signal
    }

    private suspend fun connectOnce(token: String, onEvent: suspend (RealtimeEvent) -> Unit): Outcome {
        val request = Request.Builder()
            .url(
                BaseUrlInterceptor.placeholder.newBuilder()
                    .addPathSegment("events")
                    .addQueryParameter("token", token)
                    .build(),
            )
            .header("Accept", "text/event-stream")
            .build()

        val signals = callbackFlow {
            val source = EventSources.createFactory(client).newEventSource(
                request,
                object : EventSourceListener() {
                    override fun onEvent(eventSource: EventSource, id: String?, type: String?, data: String) {
                        RealtimeEvent.parse(data, json)?.let { trySendBlocking(Signal.Event(it)) }
                    }

                    override fun onClosed(eventSource: EventSource) {
                        trySendBlocking(Signal.End(Outcome.Closed))
                        channel.close()
                    }

                    override fun onFailure(eventSource: EventSource, t: Throwable?, response: Response?) {
                        val outcome = if (response?.code == 401) {
                            Outcome.Rejected(errorCode(response))
                        } else {
                            Outcome.Closed
                        }
                        trySendBlocking(Signal.End(outcome))
                        channel.close()
                    }
                },
            )
            awaitClose { source.cancel() }
        }

        var outcome: Outcome = Outcome.Closed
        signals.collect { signal ->
            when (signal) {
                is Signal.Event -> onEvent(signal.event)
                is Signal.End -> outcome = signal.outcome
            }
        }
        return outcome
    }

    private fun errorCode(response: Response): String? = runCatching {
        json.parseToJsonElement(response.peekBody(4_096).string()).jsonObject["error"]?.jsonPrimitive?.content
    }.getOrNull()
}

/** Exponential backoff with ±20% jitter: 1s, 2s, 4s, 8s, 16s, 30s, 30s... */
class Backoff(
    private val baseMillis: Long = 1_000,
    private val maxMillis: Long = 30_000,
    private val random: Random = Random.Default,
) {
    fun delayMillis(attempt: Int): Long {
        val exp = (baseMillis shl attempt.coerceIn(0, 16)).coerceAtMost(maxMillis)
        val jitter = (exp * 0.2 * (random.nextDouble() * 2 - 1)).toLong()
        return (exp + jitter).coerceAtLeast(0)
    }
}
