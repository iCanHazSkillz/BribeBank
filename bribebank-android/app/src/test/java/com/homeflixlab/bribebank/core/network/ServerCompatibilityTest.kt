package com.homeflixlab.bribebank.core.network

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class ServerCompatibilityTest {

    private val home = "https://bank.example.com/".toHttpUrl()
    private val url = MutableStateFlow<HttpUrl?>(home)
    private val signedIn = MutableStateFlow(true)
    private val foreground = MutableStateFlow(true)
    private var answer: ServerProbe.Result = ServerProbe.Result.Online(ServerCompatibility.MIN_API_VERSION)
    private var probes = 0
    private var now = Instant.parse("2026-12-13T12:00:00Z")
    private val clock = object : Clock() {
        override fun getZone() = ZoneOffset.UTC
        override fun withZone(zone: java.time.ZoneId?) = this
        override fun instant() = now
    }

    private fun TestScope.start() = ServerCompatibility(
        probe = { probes++; answer },
        baseUrl = url,
        signedIn = signedIn,
        foreground = foreground,
        scope = backgroundScope,
        clock = clock,
        recheck = Duration.ofMinutes(30),
    ).also { it.start(); runCurrent() }

    @Test fun `a current server is fine`() = runTest {
        val check = start()
        assertFalse(check.outdated.value)
        assertEquals(ServerCompatibility.MIN_API_VERSION, check.serverVersion.value)
    }

    @Test fun `a server from before apiVersion reads as out of date`() = runTest {
        answer = ServerProbe.Result.Online(0)
        val check = start()
        assertTrue(check.outdated.value)
        assertEquals(0, check.serverVersion.value)
    }

    @Test fun `an unreachable server says nothing either way`() = runTest {
        answer = ServerProbe.Result.Online(0)
        val check = start()
        assertTrue(check.outdated.value)
        answer = ServerProbe.Result.Unreachable("down")
        now += Duration.ofHours(1)
        foreground.value = false; runCurrent()
        foreground.value = true; runCurrent()
        assertTrue(check.outdated.value)
    }

    @Test fun `coming back to the app rechecks, but not too often`() = runTest {
        answer = ServerProbe.Result.Online(0)
        val check = start()
        assertEquals(1, probes)
        // Server updated meanwhile; a quick switch away and back doesn't ask again yet.
        answer = ServerProbe.Result.Online(ServerCompatibility.MIN_API_VERSION)
        foreground.value = false; runCurrent()
        foreground.value = true; runCurrent()
        assertEquals(1, probes)
        assertTrue(check.outdated.value)
        now += Duration.ofMinutes(31)
        foreground.value = false; runCurrent()
        foreground.value = true; runCurrent()
        assertEquals(2, probes)
        assertFalse(check.outdated.value)
    }

    @Test fun `nothing is checked while signed out or in the background`() = runTest {
        signedIn.value = false
        foreground.value = false
        start()
        assertEquals(0, probes)
        signedIn.value = true; runCurrent()
        assertEquals(0, probes)
        foreground.value = true; runCurrent()
        assertEquals(1, probes)
    }

    @Test fun `a new server address clears the warning and checks again`() = runTest {
        answer = ServerProbe.Result.Online(0)
        val check = start()
        assertTrue(check.outdated.value)
        answer = ServerProbe.Result.Online(ServerCompatibility.MIN_API_VERSION)
        url.value = "https://other.example.com/".toHttpUrl(); runCurrent()
        assertEquals(2, probes)
        assertFalse(check.outdated.value)
        assertEquals(ServerCompatibility.MIN_API_VERSION, check.serverVersion.value)
    }

    @Test fun `parents see the server's version next to the latest`() {
        assertEquals("Server v0 · latest v1", com.homeflixlab.bribebank.feature.home.ServerVersionCopy.versions(0, latest = 1))
        assertEquals(null, com.homeflixlab.bribebank.feature.home.ServerVersionCopy.versions(null))
    }

    @Test fun `a dropped save marks the server out of date`() = runTest {
        val check = start()
        check.reportOutdated()
        assertTrue(check.outdated.value)
    }
}
