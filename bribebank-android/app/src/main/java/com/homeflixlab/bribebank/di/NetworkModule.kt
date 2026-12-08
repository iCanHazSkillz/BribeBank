package com.homeflixlab.bribebank.di

import com.homeflixlab.bribebank.BuildConfig
import com.homeflixlab.bribebank.core.network.AuthInterceptor
import com.homeflixlab.bribebank.core.network.AuthTokenProvider
import com.homeflixlab.bribebank.core.network.BaseUrlInterceptor
import com.homeflixlab.bribebank.core.network.MediaInterceptor
import com.homeflixlab.bribebank.core.network.NetworkFactory
import com.homeflixlab.bribebank.core.network.ServerConfig
import com.homeflixlab.bribebank.core.network.ServerProbe
import com.homeflixlab.bribebank.core.network.SessionEventBus
import com.homeflixlab.bribebank.core.network.api.ActivityApi
import com.homeflixlab.bribebank.core.network.api.AppApi
import com.homeflixlab.bribebank.core.network.api.AuthApi
import com.homeflixlab.bribebank.core.network.api.BountyApi
import com.homeflixlab.bribebank.core.network.api.EconomyApi
import com.homeflixlab.bribebank.core.network.api.RewardApi
import com.homeflixlab.bribebank.core.network.api.UserApi
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.create
import java.util.concurrent.TimeUnit
import javax.inject.Qualifier
import javax.inject.Singleton

/** OkHttp client wired to the configured BribeBank server (base URL, auth, logging). */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ApiClient

/** OkHttp client for the image loader: server media with the token, other hosts without it. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class MediaClient

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    @Provides
    @Singleton
    fun provideJson(): Json = NetworkFactory.createJson()

    /** Shared base client; derive specialised clients from it with `newBuilder()` to share pools. */
    @Provides
    @Singleton
    fun provideBaseOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        // Photo uploads over a slow connection.
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    @Provides
    @Singleton
    @ApiClient
    fun provideApiOkHttpClient(
        base: OkHttpClient,
        serverConfig: ServerConfig,
        tokenProvider: AuthTokenProvider,
        sessionEvents: SessionEventBus,
    ): OkHttpClient = base.newBuilder()
        .addInterceptor(BaseUrlInterceptor { serverConfig.baseUrl.value })
        .addInterceptor(AuthInterceptor(tokenProvider, sessionEvents))
        .apply {
            if (BuildConfig.DEBUG) {
                addInterceptor(
                    HttpLoggingInterceptor().apply {
                        level = HttpLoggingInterceptor.Level.BASIC
                        redactHeader("Authorization")
                        // The realtime stream (GET /events?token=...) carries the JWT in the URL.
                        redactQueryParams("token")
                    },
                )
            }
        }
        .build()

    @Provides
    @Singleton
    @MediaClient
    fun provideMediaOkHttpClient(
        base: OkHttpClient,
        serverConfig: ServerConfig,
        tokenProvider: AuthTokenProvider,
    ): OkHttpClient = base.newBuilder()
        .addInterceptor(MediaInterceptor({ serverConfig.baseUrl.value }, tokenProvider))
        .build()

    @Provides
    @Singleton
    fun provideRetrofit(@ApiClient client: dagger.Lazy<OkHttpClient>, json: Json): Retrofit =
        // The client is built on the first request, not while the app starts up.
        NetworkFactory.createRetrofit(okhttp3.Call.Factory { client.get().newCall(it) }, json)

    @Provides @Singleton fun provideAuthApi(retrofit: Retrofit): AuthApi = retrofit.create()
    @Provides @Singleton fun provideUserApi(retrofit: Retrofit): UserApi = retrofit.create()
    @Provides @Singleton fun provideRewardApi(retrofit: Retrofit): RewardApi = retrofit.create()
    @Provides @Singleton fun provideBountyApi(retrofit: Retrofit): BountyApi = retrofit.create()
    @Provides @Singleton fun provideEconomyApi(retrofit: Retrofit): EconomyApi = retrofit.create()
    @Provides @Singleton fun provideActivityApi(retrofit: Retrofit): ActivityApi = retrofit.create()
    @Provides @Singleton fun provideAppApi(retrofit: Retrofit): AppApi = retrofit.create()

    @Provides
    @Singleton
    fun provideServerProbe(
        base: OkHttpClient,
        json: Json,
        @IoDispatcher ioDispatcher: CoroutineDispatcher,
    ): ServerProbe = ServerProbe(base, json, ioDispatcher)
}
