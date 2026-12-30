package com.homeflixlab.bribebank.core.data.invite

import com.homeflixlab.bribebank.core.network.ServerUrl
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.URI
import java.net.URLDecoder
import javax.inject.Inject
import javax.inject.Singleton

/** What an invite is for. [path] is its place in links: `<server>/join/<code>`, `bribebank://join?…`. */
enum class InviteKind(val path: String) {
    /** Joins an existing family, as a kid or a parent. */
    FAMILY("join"),

    /** Starts a new family on a server someone else runs. */
    SERVER("invite"),
}

/**
 * An invitation from a shared link: the server's page opens
 * `bribebank://join?code=K7MX2Q&server=https%3A%2F%2Fbank.example.com`.
 * [server] is null when the page couldn't tell (scripts off): the app's own server is used.
 */
data class JoinInvite(val code: String, val server: String?, val kind: InviteKind = InviteKind.FAMILY) {
    companion object {
        private val CODE = Regex("^[A-Z0-9]{4,12}$")

        /** The invite in [uri], or null when it isn't a well-formed join link. */
        fun parse(uri: String?): JoinInvite? {
            if (uri == null) return null
            val parsed = runCatching { URI(uri) }.getOrNull() ?: return null
            if (!parsed.scheme.equals("bribebank", ignoreCase = true)) return null
            val kind = InviteKind.entries.firstOrNull { it.path.equals(parsed.host, ignoreCase = true) } ?: return null
            val params = parsed.rawQuery.orEmpty().split('&').mapNotNull { pair ->
                val name = pair.substringBefore('=', "")
                if (name.isEmpty()) return@mapNotNull null
                name to runCatching { URLDecoder.decode(pair.substringAfter('='), "UTF-8") }.getOrDefault("")
            }.toMap()
            val code = params["code"]?.uppercase()?.takeIf(CODE::matches) ?: return null
            // Only a real http(s) address; anything else is dropped rather than trusted.
            return JoinInvite(code, params["server"]?.let(::server), kind)
        }

        private val LINK = Regex("""(\S+)/(join|invite)/([A-Za-z0-9]{4,12})(?![A-Za-z0-9])""", RegexOption.IGNORE_CASE)

        /**
         * The invite in something pasted or typed: a link (with or without https://), or a whole
         * message with a link in it. Null when there's no link that names a server.
         */
        fun fromText(text: String): JoinInvite? {
            for (match in LINK.findAll(text)) {
                val (address, path, code) = match.destructured
                val server = server(address.trimStart('(', '<', '"', '\'', '[')) ?: continue
                val kind = InviteKind.entries.first { it.path.equals(path, ignoreCase = true) }
                return JoinInvite(code.uppercase(), server, kind)
            }
            return null
        }

        private fun server(address: String): String? = (ServerUrl.parse(address) as? ServerUrl.ParseResult.Valid)
            ?.takeIf { it.url.scheme == "http" || it.url.scheme == "https" }
            ?.normalized

        /** The link to share: the server's page for [code]. */
        fun link(serverUrl: String, code: String, kind: InviteKind = InviteKind.FAMILY): String =
            "${serverUrl.removeSuffix("/")}/${kind.path}/$code"
    }
}

/**
 * Holds an invite the app was opened with (or that was pasted) until the person answers it. Then
 * a family code waits to be filled into "Join your family", and a server invite is kept for
 * "Create your family".
 */
@Singleton
class InviteRepository @Inject constructor() {
    private val _pending = MutableStateFlow<JoinInvite?>(null)

    /** A link that arrived and hasn't been answered yet. */
    val pending: StateFlow<JoinInvite?> = _pending.asStateFlow()

    private val _prefill = MutableStateFlow<String?>(null)

    /** A code accepted from a link, for the join screen to fill in. */
    val prefill: StateFlow<String?> = _prefill.asStateFlow()

    private val _serverInvite = MutableStateFlow<JoinInvite?>(null)

    /** The accepted invite to start a family with; its server is always filled in. */
    val serverInvite: StateFlow<JoinInvite?> = _serverInvite.asStateFlow()

    private val _createFamily = MutableStateFlow(false)

    /** True when a server invite was just accepted, so "Create your family" should open. */
    val createFamily: StateFlow<Boolean> = _createFamily.asStateFlow()

    /** Returns true when [uri] was an invite link. */
    fun offer(uri: String?): Boolean {
        offer(JoinInvite.parse(uri) ?: return false)
        return true
    }

    fun offer(invite: JoinInvite) {
        _pending.value = invite
    }

    fun dismiss() {
        _pending.value = null
    }

    /** [server] is the address the app is on now, which is the invite's own if it named one. */
    fun accepted(invite: JoinInvite, server: String? = invite.server) {
        when (invite.kind) {
            InviteKind.FAMILY -> _prefill.value = invite.code
            InviteKind.SERVER -> {
                _serverInvite.value = invite.copy(server = server)
                _createFamily.value = true
            }
        }
        _pending.value = null
    }

    /** "Create your family" opened. */
    fun takeCreateFamily() {
        _createFamily.value = false
    }

    /** The invite was used, or isn't wanted. */
    fun clearServerInvite() {
        _serverInvite.value = null
    }

    /** The join screen took the code. */
    fun takePrefill(): String? = _prefill.value.also { _prefill.value = null }
}
