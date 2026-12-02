package com.homeflixlab.bribebank.core.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ServerUrlTest {

    private fun normalized(input: String): String {
        val result = ServerUrl.parse(input)
        assertTrue("Expected valid for '$input' but was $result", result is ServerUrl.ParseResult.Valid)
        return (result as ServerUrl.ParseResult.Valid).normalized
    }

    @Test fun `bare domain defaults to https`() =
        assertEquals("https://bribebank.example.com", normalized("bribebank.example.com"))

    @Test fun `lan ip with port defaults to http`() =
        assertEquals("http://192.168.1.20:3040", normalized("192.168.1.20:3040"))

    @Test fun `localhost defaults to http`() =
        assertEquals("http://localhost:3001", normalized("localhost:3001"))

    @Test fun `explicit scheme is kept`() =
        assertEquals("http://bribebank.example.com", normalized("http://bribebank.example.com"))

    @Test fun `whitespace and trailing slashes are trimmed`() =
        assertEquals("https://host.example.com/api", normalized("  https://host.example.com/api//  "))

    @Test fun `query and fragment are dropped`() =
        assertEquals("https://host.example.com", normalized("https://host.example.com/?a=1#frag"))

    @Test fun `empty input`() =
        assertEquals(ServerUrl.ParseResult.Empty, ServerUrl.parse("   "))

    @Test fun `garbage is invalid`() =
        assertEquals(ServerUrl.ParseResult.Invalid, ServerUrl.parse("http://"))

    @Test fun `unsupported scheme is invalid`() =
        assertEquals(ServerUrl.ParseResult.Invalid, ServerUrl.parse("ftp://host"))
}
