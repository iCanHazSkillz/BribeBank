package com.homeflixlab.bribebank.core.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ServerProbeTest {

    private lateinit var server: MockWebServer
    private val probe = ServerProbe(OkHttpClient(), Json { ignoreUnknownKeys = true }, Dispatchers.IO)

    @Before fun setUp() {
        server = MockWebServer().apply { start() }
    }

    @After fun tearDown() = server.close()

    @Test fun `online when API answers with BribeBank message`() = runTest {
        server.enqueue(MockResponse.Builder().code(200).body("""{"message":"BribeBank API Online"}""").build())
        assertEquals(ServerProbe.Result.Online(0), probe.probe(server.url("/")))
        assertEquals("/", server.takeRequest().url.encodedPath)
    }

    @Test fun `probe hits root under path prefix`() = runTest {
        server.enqueue(MockResponse.Builder().code(200).body("""{"message":"BribeBank API Online"}""").build())
        assertEquals(ServerProbe.Result.Online(0), probe.probe(server.url("/api")))
        assertEquals("/api/", server.takeRequest().url.encodedPath)
    }

    @Test fun `reads the server's feature level`() = runTest {
        server.enqueue(MockResponse.Builder().code(200).body("""{"message":"BribeBank API Online","apiVersion":3}""").build())
        assertEquals(ServerProbe.Result.Online(3), probe.probe(server.url("/")))
    }

    @Test fun `other server is not BribeBank`() = runTest {
        server.enqueue(MockResponse.Builder().code(200).body("<html>hello</html>").build())
        assertEquals(ServerProbe.Result.NotBribeBank(200), probe.probe(server.url("/")))
    }

    @Test fun `error status is not BribeBank`() = runTest {
        server.enqueue(MockResponse.Builder().code(404).body("""{"message":"nope"}""").build())
        assertEquals(ServerProbe.Result.NotBribeBank(404), probe.probe(server.url("/")))
    }

    @Test fun `closed port is unreachable`() = runTest {
        val url = server.url("/")
        server.close()
        assertTrue(probe.probe(url) is ServerProbe.Result.Unreachable)
    }

    @Test fun `unknown host is unreachable`() = runTest {
        assertTrue(probe.probe("http://bribebank.invalid".toHttpUrl()) is ServerProbe.Result.Unreachable)
    }
}
