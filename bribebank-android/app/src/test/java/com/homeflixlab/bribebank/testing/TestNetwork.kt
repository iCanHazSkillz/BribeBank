package com.homeflixlab.bribebank.testing

import com.homeflixlab.bribebank.core.network.ApiCaller
import com.homeflixlab.bribebank.core.network.AuthInterceptor
import com.homeflixlab.bribebank.core.network.AuthTokenProvider
import com.homeflixlab.bribebank.core.network.BaseUrlInterceptor
import com.homeflixlab.bribebank.core.network.NetworkFactory
import com.homeflixlab.bribebank.core.network.SessionEventBus
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.create

/** Reads a recorded API response from `src/test/resources/fixtures` (see dev/capture_fixtures.py). */
object Fixtures {
    fun read(name: String): String =
        requireNotNull(javaClass.classLoader?.getResource("fixtures/$name.json")) { "Missing fixture $name.json" }
            .readText()
}

class FakeTokenProvider(var token: String? = null) : AuthTokenProvider {
    override fun currentToken(): String? = token
}

/** The production network stack (same Json, interceptors, Retrofit config) pointed at [baseUrl]. */
class TestNetwork(
    baseUrl: () -> HttpUrl?,
    val tokens: FakeTokenProvider = FakeTokenProvider(),
    provider: AuthTokenProvider = tokens,
) {
    val json: Json = NetworkFactory.createJson()
    val sessionEvents = SessionEventBus()
    val caller = ApiCaller(json)

    val client: OkHttpClient = OkHttpClient.Builder()
        .addInterceptor(BaseUrlInterceptor(baseUrl))
        .addInterceptor(AuthInterceptor(provider, sessionEvents))
        .build()

    val retrofit: Retrofit = NetworkFactory.createRetrofit(client, json)

    inline fun <reified T : Any> api(): T = retrofit.create()
}
