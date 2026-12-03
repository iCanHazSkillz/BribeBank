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
import com.homeflixlab.bribebank.di.MediaClient
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import javax.inject.Inject

@HiltAndroidApp
class BribeBankApplication : Application(), SingletonImageLoader.Factory {

    @Inject lateinit var familySync: FamilySync
    @Inject lateinit var preferencesSync: PreferencesSync
    @Inject lateinit var sessionRepository: SessionRepository
    @Inject @MediaClient lateinit var mediaClient: dagger.Lazy<OkHttpClient>
    @Inject @ApplicationScope lateinit var appScope: CoroutineScope

    override fun onCreate() {
        super.onCreate()
        // Keeps family data fresh (realtime events while visible) for the app's lifetime.
        familySync.start()
        // Theme and win animations follow the account across devices.
        preferencesSync.start()
        // Family photos stay with the account: drop cached images on sign-out.
        appScope.launch {
            sessionRepository.state
                .filterIsInstance<SessionState.SignedOut>()
                .distinctUntilChanged()
                .collect {
                    val loader = SingletonImageLoader.get(this@BribeBankApplication)
                    loader.memoryCache?.clear()
                    loader.diskCache?.clear()
                }
        }
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader = ImageLoader.Builder(context)
        .components { add(OkHttpNetworkFetcherFactory(callFactory = { mediaClient.get() })) }
        .build()
}
