package com.homeflixlab.bribebank.core.data.auth

import com.homeflixlab.bribebank.core.network.AuthTokenProvider
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Holds the session JWT in memory only. Placeholder until M2 adds encrypted, persistent
 * session storage; until then a process restart signs the user out.
 */
@Singleton
class InMemoryAuthTokenStore @Inject constructor() : AuthTokenProvider {
    @Volatile
    private var token: String? = null

    override fun currentToken(): String? = token

    fun setToken(value: String?) {
        token = value
    }
}
