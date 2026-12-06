package com.homeflixlab.bribebank.core.data.invite

import com.homeflixlab.bribebank.core.network.ServerUrl
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.URI
import java.net.URLDecoder
import javax.inject.Inject
import javax.inject.Singleton

/**
 * An invitation from a shared join link: the server's page opens
 * `bribebank://join?code=K7MX2Q&server=https%3A%2F%2Fbank.example.com`.
 * [server] is null when the page couldn't tell (scripts off): the app's own server is used.
 */
data class JoinInvite(val code: String, val server: String?) {
    companion object {
        private val CODE = Regex("^[A-Z0-9]{4,12}$")

        /** The invite in [uri], or null when it isn't a well-formed join link. */
        fun parse(uri: String?): JoinInvite? {
            if (uri == null) return null
            val parsed = runCatching { URI(uri) }.getOrNull() ?: return null
            if (!parsed.scheme.equals("bribebank", ignoreCase = true) || !parsed.host.equals("join", ignoreCase = true)) return null
            val params = parsed.rawQuery.orEmpty().split('&').mapNotNull { pair ->
                val name = pair.substringBefore('=', "")
                if (name.isEmpty()) return@mapNotNull null
                name to runCatching { URLDecoder.decode(pair.substringAfter('='), Charsets.UTF_8) }.getOrDefault("")
            }.toMap()
            val code = params["code"]?.uppercase()?.takeIf(CODE::matches) ?: return null
            // Only a real http(s) address; anything else is dropped rather than trusted.
            val server = params["server"]
                ?.let(ServerUrl::parse)
                ?.let { it as? ServerUrl.ParseResult.Valid }
                ?.takeIf { it.url.scheme == "http" || it.url.scheme == "https" }
                ?.normalized
            return JoinInvite(code, server)
        }

        /** The link to share: the server's join page for [code]. */
        fun link(serverUrl: String, code: String): String = "${serverUrl.removeSuffix("/")}/join/$code"
    }
}

/**
 * Holds a join link the app was opened with until the person answers it, and then the code
 * waiting to be filled into "Join your family".
 */
@Singleton
class InviteRepository @Inject constructor() {
    private val _pending = MutableStateFlow<JoinInvite?>(null)

    /** A link that arrived and hasn't been answered yet. */
    val pending: StateFlow<JoinInvite?> = _pending.asStateFlow()

    private val _prefill = MutableStateFlow<String?>(null)

    /** A code accepted from a link, for the join screen to fill in. */
    val prefill: StateFlow<String?> = _prefill.asStateFlow()

    /** Returns true when [uri] was a join link. */
    fun offer(uri: String?): Boolean {
        val invite = JoinInvite.parse(uri) ?: return false
        _pending.value = invite
        return true
    }

    fun dismiss() {
        _pending.value = null
    }

    fun accepted(invite: JoinInvite) {
        _pending.value = null
        _prefill.value = invite.code
    }

    /** The join screen took the code. */
    fun takePrefill(): String? = _prefill.value.also { _prefill.value = null }
}
