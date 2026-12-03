package com.homeflixlab.bribebank.core.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress

class LocalAddressesTest {

    private fun ip(literal: String) = InetAddress.getByName(literal)

    @Test fun `private and link-local addresses need the permission`() {
        listOf("192.168.10.12", "10.0.0.5", "172.16.4.1", "172.31.255.1", "169.254.1.1", "fe80::1", "fd12:3456::1")
            .forEach { assertTrue(it, LocalAddresses.isLocalNetworkAddress(ip(it))) }
    }

    @Test fun `loopback and public addresses do not`() {
        listOf("127.0.0.1", "::1", "8.8.8.8", "172.32.0.1", "2606:4700::1111")
            .forEach { assertFalse(it, LocalAddresses.isLocalNetworkAddress(ip(it))) }
    }

    @Test fun `ip literals resolve without DNS`() = runTest {
        assertTrue(LocalAddresses.resolvesToLocalNetwork("192.168.10.12", Dispatchers.IO))
        assertFalse(LocalAddresses.resolvesToLocalNetwork("127.0.0.1", Dispatchers.IO))
        assertFalse(LocalAddresses.resolvesToLocalNetwork("localhost", Dispatchers.IO))
    }

    @Test fun `unresolvable names fall back to name rules`() {
        assertTrue(LocalAddresses.looksLocal("nas.local"))
        assertTrue(LocalAddresses.looksLocal("bribebank.home.arpa"))
        assertTrue(LocalAddresses.looksLocal("homeserver"))
        assertFalse(LocalAddresses.looksLocal("bribebank.example.com"))
        assertFalse(LocalAddresses.looksLocal("localhost"))
    }
}
