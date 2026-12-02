package com.homeflixlab.bribebank.core.network

import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class BaseUrlInterceptorTest {

    @Test fun `rewrites host and keeps path and query`() {
        val result = BaseUrlInterceptor.rewrite(
            base = "https://bribebank.example.com".toHttpUrl(),
            original = "http://bribebank.invalid/families/abc/rewards?userId=1".toHttpUrl(),
        )
        assertEquals("https://bribebank.example.com/families/abc/rewards?userId=1", result.toString())
    }

    @Test fun `prepends base path prefix`() {
        val result = BaseUrlInterceptor.rewrite(
            base = "http://192.168.1.20:3040/api".toHttpUrl(),
            original = "http://bribebank.invalid/auth/login".toHttpUrl(),
        )
        assertEquals("http://192.168.1.20:3040/api/auth/login", result.toString())
    }

    @Test fun `root request stays root`() {
        val result = BaseUrlInterceptor.rewrite(
            base = "https://host.example.com".toHttpUrl(),
            original = "http://bribebank.invalid/".toHttpUrl(),
        )
        assertEquals("https://host.example.com/", result.toString())
    }

    private lateinit var server: MockWebServer

    @Before fun setUp() {
        server = MockWebServer().apply { start() }
    }

    @After fun tearDown() = server.close()

    @Test fun `requests to placeholder are sent to configured server`() {
        server.enqueue(MockResponse.Builder().code(200).body("{}").build())
        val client = OkHttpClient.Builder()
            .addInterceptor(BaseUrlInterceptor { server.url("/prefix") })
            .build()

        client.newCall(Request.Builder().url("${BaseUrlInterceptor.PLACEHOLDER_BASE_URL}auth/me").build())
            .execute().close()

        assertEquals("/prefix/auth/me", server.takeRequest().url.encodedPath)
    }

    @Test(expected = NoServerConfiguredException::class)
    fun `throws when no server configured`() {
        val client = OkHttpClient.Builder().addInterceptor(BaseUrlInterceptor { null }).build()
        client.newCall(Request.Builder().url(BaseUrlInterceptor.PLACEHOLDER_BASE_URL).build()).execute()
    }
}
