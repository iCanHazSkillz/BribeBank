package com.homeflixlab.bribebank.feature.library

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.InputStream

class ReadUpToTest {

    /** Hands out at most [chunk] bytes per read, like a slow content provider. */
    private class Trickle(private val data: ByteArray, private val chunk: Int) : InputStream() {
        private var pos = 0
        override fun read(): Int = if (pos < data.size) data[pos++].toInt() and 0xFF else -1
        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (pos >= data.size) return -1
            val n = minOf(len, chunk, data.size - pos)
            System.arraycopy(data, pos, b, off, n)
            pos += n
            return n
        }
    }

    @Test fun `short input is read whole`() {
        val data = ByteArray(100) { it.toByte() }
        assertArrayEquals(data, ByteArrayInputStream(data).readUpTo(1_000))
    }

    @Test fun `long input stops at the limit`() {
        val data = ByteArray(50_000) { it.toByte() }
        val read = ByteArrayInputStream(data).readUpTo(20_001)
        assertEquals(20_001, read.size)
        assertArrayEquals(data.copyOf(20_001), read)
    }

    @Test fun `small reads are stitched together`() {
        val data = ByteArray(30_000) { (it * 7).toByte() }
        assertArrayEquals(data, Trickle(data, chunk = 333).readUpTo(40_000))
        assertEquals(12_345, Trickle(data, chunk = 333).readUpTo(12_345).size)
    }
}
