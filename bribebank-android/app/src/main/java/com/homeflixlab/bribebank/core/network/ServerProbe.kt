package com.homeflixlab.bribebank.core.network

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.UnknownServiceException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException

/** Checks that a URL points at a reachable BribeBank API (`GET /` → `{"message":"BribeBank API Online"}`). */
class ServerProbe(
    baseClient: OkHttpClient,
    private val json: Json,
    private val ioDispatcher: CoroutineDispatcher,
) {
    private val client = baseClient.newBuilder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .callTimeout(8, TimeUnit.SECONDS)
        .build()

    sealed interface Result {
        data object Online : Result
        /** Server answered, but not like a BribeBank API. */
        data class NotBribeBank(val httpCode: Int) : Result
        /** Plain HTTP is blocked by the network security config (release builds). */
        data object CleartextBlocked : Result
        data class TlsError(val message: String?) : Result
        data class Unreachable(val message: String?) : Result
    }

    @Serializable
    private data class RootResponse(val message: String? = null)

    suspend fun probe(baseUrl: HttpUrl): Result = withContext(ioDispatcher) {
        val request = Request.Builder().url(baseUrl.newBuilder().addPathSegment("").build()).get().build()
        try {
            client.newCall(request).execute().use { response ->
                val body = response.body.string()
                val message = runCatching { json.decodeFromString<RootResponse>(body).message }.getOrNull()
                if (response.isSuccessful && message?.contains("BribeBank", ignoreCase = true) == true) {
                    Result.Online
                } else {
                    Result.NotBribeBank(response.code)
                }
            }
        } catch (e: UnknownServiceException) {
            // OkHttp reports "CLEARTEXT communication ... not permitted by network security policy".
            if (e.message?.contains("CLEARTEXT", ignoreCase = true) == true) Result.CleartextBlocked
            else Result.Unreachable(e.message)
        } catch (e: SSLException) {
            Result.TlsError(e.message)
        } catch (e: IOException) {
            Result.Unreachable(e.message)
        }
    }
}
