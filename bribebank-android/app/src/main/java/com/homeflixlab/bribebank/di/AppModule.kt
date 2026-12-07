package com.homeflixlab.bribebank.di

import com.homeflixlab.bribebank.core.data.win.DataStoreSeenBalanceStore
import com.homeflixlab.bribebank.core.data.win.SeenBalanceStore
import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import com.homeflixlab.bribebank.core.data.auth.KeystoreSecretCipher
import com.homeflixlab.bribebank.core.data.auth.SecretCipher
import com.homeflixlab.bribebank.core.data.auth.SessionStore
import com.homeflixlab.bribebank.core.data.settings.AppSettingsRepository
import com.homeflixlab.bribebank.core.data.settings.DataStoreAppSettingsRepository
import com.homeflixlab.bribebank.core.network.AndroidLocalNetworkPermission
import com.homeflixlab.bribebank.core.network.AuthTokenProvider
import com.homeflixlab.bribebank.core.network.LocalNetworkPermission
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import javax.inject.Qualifier
import javax.inject.Singleton

/** App-lifetime coroutine scope for work that must outlive any single screen. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ApplicationScope

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class IoDispatcher

/** DataStore holding the encrypted session; a separate file so it can be excluded from backups. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class SessionPreferences

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @IoDispatcher
    fun provideIoDispatcher(): CoroutineDispatcher = Dispatchers.IO

    @Provides
    @Singleton
    @ApplicationScope
    fun provideApplicationScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Provides
    @Singleton
    fun providePreferencesDataStore(
        @ApplicationContext context: Context,
        @ApplicationScope scope: CoroutineScope,
    ): DataStore<Preferences> = PreferenceDataStoreFactory.create(
        scope = scope,
        produceFile = { context.preferencesDataStoreFile("app_settings") },
    )

    @Provides
    @Singleton
    @SessionPreferences
    fun provideSessionDataStore(
        @ApplicationContext context: Context,
        @ApplicationScope scope: CoroutineScope,
    ): DataStore<Preferences> = PreferenceDataStoreFactory.create(
        scope = scope,
        produceFile = { context.preferencesDataStoreFile("session") },
    )
}

@Module
@InstallIn(SingletonComponent::class)
abstract class DataBindingsModule {
    @Binds
    abstract fun bindAppSettingsRepository(impl: DataStoreAppSettingsRepository): AppSettingsRepository

    @Binds
    abstract fun bindSecretCipher(impl: KeystoreSecretCipher): SecretCipher

    @Binds
    abstract fun bindLocalNetworkPermission(impl: AndroidLocalNetworkPermission): LocalNetworkPermission

    @Binds
    abstract fun bindSeenBalanceStore(impl: DataStoreSeenBalanceStore): SeenBalanceStore

    @Binds
    abstract fun bindQuickLoginVault(impl: com.homeflixlab.bribebank.core.data.auth.KeystoreQuickLoginVault): com.homeflixlab.bribebank.core.data.auth.QuickLoginVault

    @Binds
    abstract fun bindSeenRewardsStore(impl: com.homeflixlab.bribebank.core.data.win.DataStoreSeenRewardsStore): com.homeflixlab.bribebank.core.data.win.SeenRewardsStore

    /** The network layer reads the session token from the persistent session store. */
    @Binds
    abstract fun bindAuthTokenProvider(impl: SessionStore): AuthTokenProvider
}
