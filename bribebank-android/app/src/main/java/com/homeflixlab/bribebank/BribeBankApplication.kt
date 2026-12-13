package com.homeflixlab.bribebank

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import com.homeflixlab.bribebank.core.data.auth.SessionRepository
import com.homeflixlab.bribebank.core.data.auth.SessionState
import com.homeflixlab.bribebank.core.data.family.FamilySync
import com.homeflixlab.bribebank.core.data.settings.PreferencesSync
import com.homeflixlab.bribebank.di.ApplicationScope
import com.homeflixlab.bribebank.di.ApiClient
import com.homeflixlab.bribebank.di.MediaClient
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.homeflixlab.bribebank.core.push.PushNotifier
import com.homeflixlab.bribebank.core.push.PushTokens
import com.homeflixlab.bribebank.widget.AppShortcuts
import com.homeflixlab.bribebank.widget.Widgets
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.filterNot
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import javax.inject.Inject

@HiltAndroidApp
class BribeBankApplication : Application(), SingletonImageLoader.Factory, Configuration.Provider {

    @Inject lateinit var familySync: FamilySync
    @Inject lateinit var serverCompatibility: com.homeflixlab.bribebank.core.network.ServerCompatibility
    @Inject lateinit var preferencesSync: PreferencesSync
    @Inject lateinit var sessionRepository: SessionRepository
    @Inject @MediaClient lateinit var mediaClient: dagger.Lazy<OkHttpClient>
    @Inject @ApiClient lateinit var apiClient: dagger.Lazy<OkHttpClient>
    @Inject @ApplicationScope lateinit var appScope: CoroutineScope
    @Inject lateinit var workerFactory: HiltWorkerFactory
    @Inject lateinit var pushTokens: PushTokens
    @Inject lateinit var notifier: PushNotifier
    @Inject lateinit var widgets: Widgets

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()

    override fun onCreate() {
        // Debug builds log main-thread disk/network work and leaks (logcat tag StrictMode).
        if (BuildConfig.DEBUG) enableStrictMode()
        // Before Hilt injects anything that might ask Firebase for a token.
        PushTokens.initFirebase(this)
        super.onCreate()
        // Build the HTTP client (TLS setup) in the background, ready for the first request.
        appScope.launch(kotlinx.coroutines.Dispatchers.IO) { apiClient.get() }
        notifier.ensureChannels()
        // Keeps family data fresh (realtime events while visible) for the app's lifetime.
        familySync.start()
        // Checks the server is new enough for this app (warns parents if not).
        serverCompatibility.start()
        // Theme and win animations follow the account across devices.
        preferencesSync.start()
        startPush()
        // Home-screen widgets follow the family data and the session.
        widgets.start()
        // Family photos stay with the account: drop cached images on sign-out.
        appScope.launch {
            sessionRepository.state
                .filterIsInstance<SessionState.SignedOut>()
                .distinctUntilChanged()
                .collect {
                    notifier.cancelAll()
                    pushTokens.forget()
                    val loader = SingletonImageLoader.get(this@BribeBankApplication)
                    loader.memoryCache?.clear()
                    loader.diskCache?.clear()
                }
        }
    }

    private fun startPush() {
        // Whoever signs in gets this phone's pushes.
        appScope.launch {
            sessionRepository.state
                .filterNot { it is SessionState.Loading }
                .map { (it as? SessionState.SignedIn)?.currentUser?.user?.let { user -> user.id to user.isParent } }
                .distinctUntilChanged()
                .collect { signedIn ->
                    if (signedIn != null) pushTokens.syncSoon()
                    // App-icon shortcuts for this kind of account (none when signed out).
                    AppShortcuts.update(this@BribeBankApplication, signedIn?.second)
                }
        }
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader = ImageLoader.Builder(context)
        .components { add(OkHttpNetworkFetcherFactory(callFactory = { mediaClient.get() })) }
        .build()

    private fun enableStrictMode() {
        android.os.StrictMode.setThreadPolicy(
            android.os.StrictMode.ThreadPolicy.Builder().detectAll().penaltyLog().build(),
        )
        android.os.StrictMode.setVmPolicy(
            android.os.StrictMode.VmPolicy.Builder().detectAll().penaltyLog().build(),
        )
    }
}
