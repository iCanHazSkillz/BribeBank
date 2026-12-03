package com.homeflixlab.bribebank.core.data.family

import com.homeflixlab.bribebank.core.data.auth.SessionRepository
import com.homeflixlab.bribebank.core.data.auth.SessionState
import com.homeflixlab.bribebank.core.network.AuthTokenProvider
import com.homeflixlab.bribebank.core.realtime.RealtimeClient
import com.homeflixlab.bribebank.core.realtime.RealtimeStatus
import com.homeflixlab.bribebank.core.realtime.SyncTarget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Clock
import java.time.Duration
import java.time.Instant

/**
 * Keeps [FamilyDataRepository] in sync with the server:
 *  - on sign-in: binds the cache to the user and seeds it from the offline snapshot;
 *  - when signed in and visible: refreshes everything, then holds the realtime connection open
 *    and refreshes only what each event invalidates, batching bursts into one refresh;
 *  - on each reconnect: refreshes everything (events may have been missed while disconnected);
 *  - in the background: disconnects (Android would kill an idle socket anyway; push covers it in M9);
 *  - on sign-out: clears memory and deletes the snapshot.
 */
class FamilySync(
    private val sessionRepository: SessionRepository,
    private val repository: FamilyDataRepository,
    private val snapshotStore: FamilySnapshotStore,
    private val realtime: RealtimeClient,
    private val tokenProvider: AuthTokenProvider,
    /** True while the app is visible (ProcessLifecycleOwner STARTED). */
    private val foreground: Flow<Boolean>,
    private val scope: CoroutineScope,
    private val clock: Clock = Clock.systemUTC(),
    private val batchWindowMillis: Long = 300,
) {
    val connectionStatus: StateFlow<RealtimeStatus> get() = realtime.status

    private val pending = Channel<Set<SyncTarget>>(Channel.UNLIMITED)
    private var lastFullRefresh: Instant = Instant.MIN

    fun start() {
        scope.launch { runRefreshLoop() }
        scope.launch {
            val signedInContext = sessionRepository.state.map { state ->
                (state as? SessionState.SignedIn)?.currentUser?.let {
                    FamilyContext(it.user.familyId, it.user.id, it.user.isParent)
                }
            }.distinctUntilChanged()

            combine(signedInContext, foreground.distinctUntilChanged()) { ctx, visible -> ctx to visible }
                .collectLatest { (ctx, visible) ->
                    if (ctx == null) {
                        if (repository.context != null) {
                            repository.clear()
                            snapshotStore.clear()
                        }
                        return@collectLatest
                    }
                    if (repository.context != ctx) {
                        repository.bind(ctx)
                        snapshotStore.load()?.let(repository::restore)
                    }
                    if (!visible) return@collectLatest
                    // Load right away; don't depend on the event stream (it may be blocked or slow).
                    requestRefresh(SyncTarget.ALL)
                    val token = tokenProvider.currentToken() ?: return@collectLatest
                    realtime.events(token).collect { event -> requestRefresh(SyncTarget.forEvent(event)) }
                }
        }
    }

    /** Asks for a refresh outside realtime (pull-to-refresh, after a change made elsewhere). */
    fun requestRefresh(targets: Set<SyncTarget>) {
        if (targets.isNotEmpty()) pending.trySend(targets)
    }

    /** Merges requests arriving within [batchWindowMillis] into one refresh, then saves the snapshot. */
    private suspend fun runRefreshLoop() {
        while (true) {
            val batch = pending.receive().toMutableSet()
            withTimeoutOrNull(batchWindowMillis) {
                while (true) batch += pending.receive()
            }
            if (batch == SyncTarget.ALL) {
                // The stream's first "connected" event right after a full refresh adds nothing.
                val now = clock.instant()
                if (Duration.between(lastFullRefresh, now) < FULL_REFRESH_DEDUPE) continue
                lastFullRefresh = now
            }
            repository.refresh(batch)
            repository.snapshot()?.let { snapshotStore.save(it) }
        }
    }

    private companion object {
        val FULL_REFRESH_DEDUPE: Duration = Duration.ofSeconds(3)
    }
}
