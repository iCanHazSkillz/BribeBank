package com.homeflixlab.bribebank.di

import android.content.Context
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import com.homeflixlab.bribebank.core.data.auth.SecretCipher
import com.homeflixlab.bribebank.core.data.auth.SessionRepository
import com.homeflixlab.bribebank.core.data.family.FamilyDataRepository
import com.homeflixlab.bribebank.core.data.family.FamilySnapshotStore
import com.homeflixlab.bribebank.core.data.family.FamilySync
import com.homeflixlab.bribebank.core.data.auth.SessionState
import com.homeflixlab.bribebank.core.network.AuthTokenProvider
import com.homeflixlab.bribebank.core.network.ServerCompatibility
import com.homeflixlab.bribebank.core.network.ServerConfig
import com.homeflixlab.bribebank.core.network.ServerProbe
import com.homeflixlab.bribebank.core.network.SessionEventBus
import com.homeflixlab.bribebank.core.realtime.RealtimeClient
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import java.io.File
import java.time.Clock
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DataModule {

    @Provides
    @Singleton
    fun provideClock(): Clock = Clock.systemUTC()

    @Provides
    @Singleton
    fun provideRealtimeClient(
        @ApiClient client: dagger.Lazy<OkHttpClient>,
        json: Json,
        sessionEvents: SessionEventBus,
    ): RealtimeClient = RealtimeClient({ client.get() }, json, sessionEvents)

    /** No-backup storage: the snapshot is device-bound (encrypted with the Keystore session key). */
    @Provides
    @Singleton
    fun provideFamilySnapshotStore(
        @ApplicationContext context: Context,
        cipher: SecretCipher,
        json: Json,
        @IoDispatcher ioDispatcher: CoroutineDispatcher,
    ): FamilySnapshotStore = FamilySnapshotStore({ File(context.noBackupFilesDir, "family_snapshot.bin") }, cipher, json, ioDispatcher)

    @Provides
    @Singleton
    fun provideFamilySync(
        sessionRepository: SessionRepository,
        repository: FamilyDataRepository,
        snapshotStore: FamilySnapshotStore,
        realtime: RealtimeClient,
        tokenProvider: AuthTokenProvider,
        @ApplicationScope scope: CoroutineScope,
        clock: Clock,
    ): FamilySync = FamilySync(
        sessionRepository = sessionRepository,
        repository = repository,
        snapshotStore = snapshotStore,
        realtime = realtime,
        tokenProvider = tokenProvider,
        foreground = ProcessLifecycleOwner.get().lifecycle.currentStateFlow.map { it.isAtLeast(Lifecycle.State.STARTED) },
        scope = scope,
        clock = clock,
    )

    /** Warns parents when the family's server is too old for this app (see [ServerCompatibility]). */
    @Provides
    @Singleton
    fun provideServerCompatibility(
        probe: ServerProbe,
        serverConfig: ServerConfig,
        sessionRepository: SessionRepository,
        @ApplicationScope scope: CoroutineScope,
        clock: Clock,
    ): ServerCompatibility = ServerCompatibility(
        probe = probe::probe,
        baseUrl = serverConfig.baseUrl,
        signedIn = sessionRepository.state.map { it is SessionState.SignedIn },
        foreground = ProcessLifecycleOwner.get().lifecycle.currentStateFlow.map { it.isAtLeast(Lifecycle.State.STARTED) },
        scope = scope,
        clock = clock,
    )

    /** Gives held for a few seconds so they can be undone (see [com.homeflixlab.bribebank.feature.parent.PendingGives]). */
    @Provides
    @Singleton
    fun providePendingGives(@ApplicationScope scope: CoroutineScope): com.homeflixlab.bribebank.feature.parent.PendingGives =
        com.homeflixlab.bribebank.feature.parent.PendingGives(
            scope = scope,
            foreground = ProcessLifecycleOwner.get().lifecycle.currentStateFlow.map { it.isAtLeast(Lifecycle.State.STARTED) },
        )

    /** Signing out on purpose unregisters this phone's push token first. */
    @Provides
    fun provideBeforeLogout(pushTokens: dagger.Lazy<com.homeflixlab.bribebank.core.push.PushTokens>): com.homeflixlab.bribebank.core.data.auth.BeforeLogout =
        com.homeflixlab.bribebank.core.data.auth.BeforeLogout { pushTokens.get().unregister() }
}
