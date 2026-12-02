package com.homeflixlab.bribebank.core.network

import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import retrofit2.HttpException
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** Result of a BribeBank API call. */
sealed interface ApiResult<out T> {
    data class Success<out T>(val data: T) : ApiResult<T>
    data class Failure(val error: ApiError) : ApiResult<Nothing>
}

/** Every way an API call can fail, normalized from HTTP, network and parsing errors. */
sealed interface ApiError {
    /**
     * Non-2xx response. [errorCode] is the server's `{ "error": "..." }` value: usually a
     * code such as `USERNAME_TAKEN` or `RECURRING_NOT_ALLOWED_WITH_DEADLINE`, sometimes a
     * human message such as `Invalid credentials`.
     */
    data class Http(val status: Int, val errorCode: String?) : ApiError

    /** 401: token missing, invalid, or invalidated by a password change ([isSessionStale]). */
    data class Unauthorized(val errorCode: String?) : ApiError {
        val isSessionStale: Boolean get() = errorCode == SESSION_STALE
    }

    /** Could not reach the server (offline, DNS, timeout, refused...). */
    data class Network(val cause: IOException) : ApiError

    /** No server address configured yet. */
    data object NoServer : ApiError

    /** Response could not be parsed, or another unexpected client-side failure. */
    data class Unexpected(val cause: Throwable) : ApiError

    companion object {
        const val SESSION_STALE = "SESSION_STALE"
    }
}

inline fun <T, R> ApiResult<T>.map(transform: (T) -> R): ApiResult<R> = when (this) {
    is ApiResult.Success -> ApiResult.Success(transform(data))
    is ApiResult.Failure -> this
}

fun <T> ApiResult<T>.getOrNull(): T? = (this as? ApiResult.Success)?.data

/** Runs Retrofit calls and converts any failure into [ApiResult.Failure]. */
@Singleton
class ApiCaller @Inject constructor(private val json: Json) {

    @Serializable
    private data class ErrorBody(val error: String? = null)

    suspend operator fun <T> invoke(block: suspend () -> T): ApiResult<T> = try {
        ApiResult.Success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: HttpException) {
        ApiResult.Failure(toApiError(e.code(), e.response()?.errorBody()?.string()))
    } catch (e: NoServerConfiguredException) {
        ApiResult.Failure(ApiError.NoServer)
    } catch (e: IOException) {
        ApiResult.Failure(ApiError.Network(e))
    } catch (e: SerializationException) {
        ApiResult.Failure(ApiError.Unexpected(e))
    } catch (e: IllegalArgumentException) {
        // kotlinx.serialization reports some malformed input as IllegalArgumentException.
        ApiResult.Failure(ApiError.Unexpected(e))
    }

    fun toApiError(status: Int, body: String?): ApiError {
        val code = parseErrorCode(body)
        return if (status == 401) ApiError.Unauthorized(code) else ApiError.Http(status, code)
    }

    fun parseErrorCode(body: String?): String? {
        if (body.isNullOrBlank()) return null
        return runCatching { json.decodeFromString<ErrorBody>(body).error }.getOrNull()
    }
}
