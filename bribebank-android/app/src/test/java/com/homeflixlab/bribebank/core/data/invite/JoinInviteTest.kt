package com.homeflixlab.bribebank.core.data.invite

import com.homeflixlab.bribebank.core.model.Role
import com.homeflixlab.bribebank.feature.parent.JoinShare
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JoinInviteTest {

    @Test fun `a join link gives its code and server`() {
        val invite = JoinInvite.parse("bribebank://join?code=k7mx2q&server=https%3A%2F%2Fbank.example.com%2Fapi")
        assertEquals(JoinInvite("K7MX2Q", "https://bank.example.com/api"), invite)
    }

    @Test fun `a link without a server still carries the code`() {
        assertEquals(JoinInvite("K7MX2Q", null), JoinInvite.parse("bribebank://join?code=K7MX2Q"))
    }

    @Test fun `anything else is ignored`() {
        assertNull(JoinInvite.parse(null))
        assertNull(JoinInvite.parse("https://bank.example.com/join/K7MX2Q"))
        assertNull(JoinInvite.parse("bribebank://other?code=K7MX2Q"))
        assertNull(JoinInvite.parse("bribebank://join?code=<b>"))
        assertNull(JoinInvite.parse("bribebank://join"))
    }

    @Test fun `only an http(s) server is trusted`() {
        assertNull(JoinInvite.parse("bribebank://join?code=K7MX2Q&server=javascript%3Aalert(1)")?.server)
        assertNull(JoinInvite.parse("bribebank://join?code=K7MX2Q&server=file%3A%2F%2F%2Fetc")?.server)
        assertEquals("http://192.168.1.20:3040", JoinInvite.parse("bribebank://join?code=K7MX2Q&server=192.168.1.20%3A3040")?.server)
    }

    @Test fun `the share text has the code and the link`() {
        assertEquals("https://bank.example.com/join/K7MX2Q", JoinInvite.link("https://bank.example.com/", "K7MX2Q"))
        val text = JoinShare.text(Role.CHILD, "K7MX2Q", "https://bank.example.com")
        assertTrue(text.contains("K7MX2Q (it works for 24 hours)"))
        assertTrue(text.endsWith("https://bank.example.com/join/K7MX2Q"))
        assertFalse(JoinShare.text(Role.PARENT, "K7MX2Q", null).contains("http"))
    }

    @Test fun `an accepted invite waits for the join screen, once`() {
        val repo = InviteRepository()
        assertFalse(repo.offer("https://example.com"))
        assertTrue(repo.offer("bribebank://join?code=K7MX2Q"))
        repo.accepted(repo.pending.value!!)
        assertNull(repo.pending.value)
        assertEquals("K7MX2Q", repo.takePrefill())
        assertNull(repo.takePrefill())
    }
}
