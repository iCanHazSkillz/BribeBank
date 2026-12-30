package com.homeflixlab.bribebank.core.network

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import okhttp3.HttpUrl
import java.time.Clock
import java.time.Duration
import java.time.Instant

/**
 * Tells whether the family's server is too old for this app (shown to parents under Me): some changes (card styles, the
 * newer themes) look saved but the server drops them. Checked from `GET /`'s `apiVersion`:
 *  - while signed in, each time the app comes to the front (at most every [recheck]);
 *  - again straight away when the server address changes (which also clears the warning).
 * An unreachable server tells us nothing, so the last answer stands. A request that comes back
 * without what was sent also marks the server old ([reportOutdated]).
 */
class ServerCompatibility(
    private val probe: suspend (HttpUrl) -> ServerProbe.Result,
    private val baseUrl: Flow<HttpUrl?>,
    private val signedIn: Flow<Boolean>,
    /** True while the app is visible (ProcessLifecycleOwner STARTED). */
    private val foreground: Flow<Boolean>,
    private val scope: CoroutineScope,
    private val clock: Clock = Clock.systemUTC(),
    private val recheck: Duration = Duration.ofMinutes(30),
) {
    private val _outdated = MutableStateFlow(false)
    /** True once the server is known to be older than [MIN_API_VERSION]. */
    val outdated: StateFlow<Boolean> = _outdated.asStateFlow()

    private val _serverVersion = MutableStateFlow<Int?>(null)
    /** The server's `apiVersion` from its last answer (0 for servers too old to send it); null until one answers. */
    val serverVersion: StateFlow<Int?> = _serverVersion.asStateFlow()

    private var checkedUrl: HttpUrl? = null
    private var checkedAt: Instant = Instant.MIN

    fun start() {
        scope.launch {
            combine(baseUrl.distinctUntilChanged(), signedIn.distinctUntilChanged(), foreground.distinctUntilChanged()) { url, inside, visible ->
                Triple(url, inside, visible)
            }.collectLatest { (url, inside, visible) ->
                if (url != checkedUrl) {
                    checkedUrl = url
                    checkedAt = Instant.MIN
                    _outdated.value = false
                    _serverVersion.value = null
                }
                if (url == null || !inside || !visible) return@collectLatest
                if (Duration.between(checkedAt, clock.instant()) < recheck) return@collectLatest
                val result = probe(url)
                if (result is ServerProbe.Result.Online) {
                    checkedAt = clock.instant()
                    _serverVersion.value = result.apiVersion
                    _outdated.value = result.apiVersion < MIN_API_VERSION
                }
            }
        }
    }

    /** A save came back without the change: the server doesn't know about it yet. */
    fun reportOutdated() {
        _outdated.value = true
    }

    companion object {
        /**
         * The server feature level this app needs (`bribebank-api/src/lib/apiVersion.ts`).
         * 1 = M14: kid card styles and the Deep Sea / Lemonade themes.
         * 2 = server invites.
         */
        const val MIN_API_VERSION = 2

        /** The newest server version this app knows about (shown to parents as "latest"). */
        const val LATEST_API_VERSION = MIN_API_VERSION
    }
}
