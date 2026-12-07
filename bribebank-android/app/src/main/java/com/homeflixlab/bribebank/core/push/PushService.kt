package com.homeflixlab.bribebank.core.push

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.homeflixlab.bribebank.core.data.family.FamilyDataRepository
import com.homeflixlab.bribebank.core.realtime.SyncTarget
import com.homeflixlab.bribebank.di.ApplicationScope
import com.homeflixlab.bribebank.widget.Widgets
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** Receives BribeBank pushes (data messages) and new tokens from Firebase. */
@AndroidEntryPoint
class PushService : FirebaseMessagingService() {

    @Inject lateinit var tokens: PushTokens
    @Inject lateinit var notifier: PushNotifier
    @Inject lateinit var family: FamilyDataRepository
    @Inject lateinit var widgets: Widgets
    @Inject @ApplicationScope lateinit var scope: CoroutineScope

    override fun onNewToken(token: String) {
        tokens.syncSoon()
    }

    override fun onMessageReceived(remote: RemoteMessage) {
        val message = PushMessage.parse(remote.data) ?: return
        // On screen, the app already shows it live (realtime events); a notification would be noise.
        if (!appVisible()) notifier.show(message)
        scope.launch {
            runCatching { family.refresh(SyncTarget.ALL) }
            widgets.updateAll()
        }
    }

    private fun appVisible(): Boolean =
        ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
}

/**
 * Where the app should go next, from a notification tap or an app shortcut. Held until the
 * signed-in shell picks it up, so a cold start (splash, session restore) doesn't lose it.
 */
@Singleton
class PushNavigation @Inject constructor() {
    private val _pending = MutableStateFlow<PushDestination?>(null)
    val pending: StateFlow<PushDestination?> = _pending.asStateFlow()

    /** True when [uri] was a BribeBank "open" link. */
    fun offer(uri: String?): Boolean {
        val destination = PushDestination.parse(uri) ?: return false
        _pending.value = destination
        return true
    }

    fun take(): PushDestination? = _pending.value.also { _pending.value = null }
}
