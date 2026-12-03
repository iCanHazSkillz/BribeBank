package com.homeflixlab.bribebank.core.network

import com.homeflixlab.bribebank.testing.FakeTokenProvider
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class MediaUrlsTest {

    private lateinit var server: MockWebServer

    @Before fun setUp() {
        server = MockWebServer().apply { start() }
    }

    @After fun tearDown() = server.close()

    @Test fun `server media maps to the placeholder host, external urls pass through`() {
        val id = "0123456789abcdef0123456789abcdef"
        assertEquals("http://bribebank.invalid/media/$id", MediaUrls.model("/media/$id"))
        assertEquals("http://bribebank.invalid/media/$id?size=thumb", MediaUrls.model("/media/$id?size=thumb", thumb = true))
        assertEquals("http://bribebank.invalid/media/$id?size=thumb", MediaUrls.model("/media/$id", thumb = true))
        assertEquals("https://example.com/a.jpg", MediaUrls.model("https://example.com/a.jpg", thumb = true))
        assertNull(MediaUrls.model(null))
        assertNull(MediaUrls.model("data:image/png;base64,AAAA"))
    }

    @Test fun `media requests go to the server with the token`() = runTest {
        server.enqueue(MockResponse.Builder().body("img").build())
        val client = OkHttpClient.Builder()
            .addInterceptor(MediaInterceptor({ server.url("/api/") }, FakeTokenProvider("jwt-1")))
            .build()

        client.newCall(Request.Builder().url(MediaUrls.model("/media/abc", thumb = true)!!).build()).execute().close()

        val request = server.takeRequest()
        assertEquals("/api/media/abc", request.url.encodedPath)
        assertEquals("thumb", request.url.queryParameter("size"))
        assertEquals("Bearer jwt-1", request.headers["Authorization"])
    }

    @Test fun `other hosts never get the token`() = runTest {
        server.enqueue(MockResponse.Builder().body("img").build())
        val client = OkHttpClient.Builder()
            .addInterceptor(MediaInterceptor({ null }, FakeTokenProvider("jwt-1")))
            .build()

        client.newCall(Request.Builder().url(server.url("/product.jpg")).build()).execute().close()

        assertNull(server.takeRequest().headers["Authorization"])
    }
}
