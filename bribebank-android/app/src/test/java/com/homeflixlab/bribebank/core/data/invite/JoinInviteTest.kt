package com.homeflixlab.bribebank.core.data.invite

import com.homeflixlab.bribebank.core.model.Role
import com.homeflixlab.bribebank.core.model.ServerInvite
import com.homeflixlab.bribebank.feature.account.ServerInviteShare
import com.homeflixlab.bribebank.feature.onboarding.InviteEntryCopy
import com.homeflixlab.bribebank.feature.parent.JoinShare
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset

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

    @Test fun `a server invite link starts a new family`() {
        assertEquals(
            JoinInvite("K7MX2QAB", "https://bank.example.com", InviteKind.SERVER),
            JoinInvite.parse("bribebank://invite?code=k7mx2qab&server=https%3A%2F%2Fbank.example.com"),
        )
        assertEquals("https://bank.example.com/invite/K7MX2QAB", JoinInvite.link("https://bank.example.com", "K7MX2QAB", InviteKind.SERVER))
    }

    @Test fun `an invite is found in whatever was pasted`() {
        val server = JoinInvite("K7MX2QAB", "https://bank.example.com", InviteKind.SERVER)
        assertEquals(server, JoinInvite.fromText("https://bank.example.com/invite/K7MX2QAB"))
        assertEquals(server, JoinInvite.fromText("  bank.example.com/invite/k7mx2qab/ "))
        assertEquals(server, JoinInvite.fromText("Hi! (https://bank.example.com/invite/K7MX2QAB). See you"))
        assertEquals(JoinInvite("K7MX2Q", "http://192.168.1.20:3040"), JoinInvite.fromText("192.168.1.20:3040/join/K7MX2Q"))
        assertEquals(JoinInvite("K7MX2Q", "https://example.com/bank"), JoinInvite.fromText("https://example.com/bank/join/K7MX2Q"))
    }

    @Test fun `our own share messages can be pasted whole`() {
        val invite = ServerInvite("K7MX2QAB", Instant.parse("2027-01-29T12:00:00Z"), 0)
        val message = ServerInviteShare.text(invite, "https://bank.example.com", ZoneOffset.UTC)
        assertTrue(message.contains("play.google.com"))
        assertEquals(JoinInvite("K7MX2QAB", "https://bank.example.com", InviteKind.SERVER), JoinInvite.fromText(message))
        assertEquals(JoinInvite("K7MX2Q", "https://bank.example.com"), JoinInvite.fromText(JoinShare.text(Role.CHILD, "K7MX2Q", "https://bank.example.com")))
    }

    @Test fun `text without an invite link says what's missing`() {
        for (text in listOf("", "K7MX2QAB", "https://bank.example.com", "javascript:x/invite/<b>", "ftp://x.com/invite/K7MX2QAB")) assertNull(text, JoinInvite.fromText(text))
        assertTrue(InviteEntryCopy.problem("K7MX2QAB").startsWith("That's only the code"))
        assertTrue(InviteEntryCopy.problem("K7M X2Q").startsWith("That's only the code"))
        assertTrue(InviteEntryCopy.problem("https://bank.example.com").startsWith("There's no invite link"))
    }

    @Test fun `an accepted server invite opens sign-up once and keeps its code`() {
        val repo = InviteRepository()
        repo.offer(JoinInvite("K7MX2QAB", null, InviteKind.SERVER))
        repo.accepted(repo.pending.value!!, server = "https://bank.example.com")
        assertNull(repo.pending.value)
        assertNull(repo.takePrefill())
        assertTrue(repo.createFamily.value)
        repo.takeCreateFamily()
        assertFalse(repo.createFamily.value)
        assertEquals("https://bank.example.com", repo.serverInvite.value?.server)
        repo.clearServerInvite()
        assertNull(repo.serverInvite.value)
    }
}
