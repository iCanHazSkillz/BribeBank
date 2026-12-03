package com.homeflixlab.bribebank.core.network

import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.Response

/**
 * Images from the API are `/media/<id>` paths on the configured server, served only with the
 * session token. The app hands Coil a URL on the placeholder host; [MediaInterceptor] then
 * points it at the current server and adds the token, so a server change needs no cache keys
 * rewritten. External `https://` images (store items) load as-is, without the token.
 */
object MediaUrls {
    private const val MEDIA_PREFIX = "/media/"

    /** The Coil model for an image field, or null when there's nothing to load. */
    fun model(url: String?, thumb: Boolean = false): String? {
        if (url.isNullOrBlank()) return null
        if (url.startsWith(MEDIA_PREFIX)) {
            val path = url.substringBefore('?').removePrefix("/")
            return BaseUrlInterceptor.PLACEHOLDER_BASE_URL + path + if (thumb) "?size=thumb" else ""
        }
        return url.takeIf { it.startsWith("https://") || it.startsWith("http://") }
    }

    fun isServerMedia(url: String?): Boolean = url?.startsWith(MEDIA_PREFIX) == true
}

/**
 * For the image loader only: rewrites placeholder-host requests to the server and adds the
 * bearer token, and leaves every other host alone so the token never goes to a third party.
 */
class MediaInterceptor(
    private val currentBaseUrl: () -> HttpUrl?,
    private val tokenProvider: AuthTokenProvider,
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (request.url.host != BaseUrlInterceptor.PLACEHOLDER_HOST) return chain.proceed(request)

        val base = currentBaseUrl() ?: throw NoServerConfiguredException()
        val builder = request.newBuilder().url(BaseUrlInterceptor.rewrite(base, request.url))
        tokenProvider.currentToken()?.let { builder.header("Authorization", "Bearer $it") }
        return chain.proceed(builder.build())
    }
}
