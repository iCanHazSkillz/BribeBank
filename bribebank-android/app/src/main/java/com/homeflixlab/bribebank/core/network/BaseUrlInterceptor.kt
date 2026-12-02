package com.homeflixlab.bribebank.core.network

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException

/** Thrown when an API call is made before a server address has been configured. */
class NoServerConfiguredException : IOException("No BribeBank server configured")

/**
 * Retrofit is built once with [PLACEHOLDER_BASE_URL]; this interceptor rewrites each request
 * to the user-configured server, preserving any path prefix (e.g. a reverse proxy at `/api`).
 */
class BaseUrlInterceptor(
    private val currentBaseUrl: () -> HttpUrl?,
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (request.url.host != PLACEHOLDER_HOST) return chain.proceed(request)

        val base = currentBaseUrl() ?: throw NoServerConfiguredException()
        return chain.proceed(request.newBuilder().url(rewrite(base, request.url)).build())
    }

    companion object {
        const val PLACEHOLDER_HOST = "bribebank.invalid"
        const val PLACEHOLDER_BASE_URL = "http://$PLACEHOLDER_HOST/"

        val placeholder: HttpUrl = PLACEHOLDER_BASE_URL.toHttpUrl()

        fun rewrite(base: HttpUrl, original: HttpUrl): HttpUrl {
            val builder = base.newBuilder().encodedPath("/")
            base.encodedPathSegments.filter { it.isNotEmpty() }.forEach { builder.addEncodedPathSegment(it) }
            original.encodedPathSegments.filter { it.isNotEmpty() }.forEach { builder.addEncodedPathSegment(it) }
            if (original.encodedPath.endsWith("/") && original.encodedPathSegments.any { it.isNotEmpty() }) {
                builder.addPathSegment("")
            }
            return builder.encodedQuery(original.encodedQuery).build()
        }
    }
}
