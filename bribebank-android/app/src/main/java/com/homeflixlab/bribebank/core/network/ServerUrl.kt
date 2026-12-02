package com.homeflixlab.bribebank.core.network

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** Parses and normalizes the user-entered API server address. */
object ServerUrl {

    private val IPV4 = Regex("""^\d{1,3}(\.\d{1,3}){3}$""")

    sealed interface ParseResult {
        data class Valid(val url: HttpUrl) : ParseResult {
            /** Canonical string form persisted in settings (no trailing slash). */
            val normalized: String get() = url.toString().removeSuffix("/")
        }
        data object Empty : ParseResult
        data object Invalid : ParseResult
    }

    /**
     * Accepts inputs such as `bribebank.example.com`, `192.168.1.20:3040`,
     * `https://host/api/` and returns a URL with no query/fragment and no trailing slash.
     *
     * When no scheme is given, LAN-style hosts (IPv4, `localhost`, `*.local`) default to
     * `http`, everything else to `https`.
     */
    fun parse(input: String): ParseResult {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return ParseResult.Empty

        val withScheme = if ("://" in trimmed) {
            trimmed
        } else {
            val host = trimmed.substringBefore('/').substringBefore(':').lowercase()
            val scheme = if (isLanHost(host)) "http" else "https"
            "$scheme://$trimmed"
        }

        val parsed = withScheme.toHttpUrlOrNull() ?: return ParseResult.Invalid
        if (parsed.host.isBlank()) return ParseResult.Invalid

        val segments = parsed.pathSegments.filter { it.isNotEmpty() }
        val cleaned = parsed.newBuilder()
            .query(null)
            .fragment(null)
            .encodedPath("/")
            .apply { segments.forEach { addPathSegment(it) } }
            .build()
        return ParseResult.Valid(cleaned)
    }

    fun isLanHost(host: String): Boolean =
        host == "localhost" || host.endsWith(".local") || IPV4.matches(host)
}
