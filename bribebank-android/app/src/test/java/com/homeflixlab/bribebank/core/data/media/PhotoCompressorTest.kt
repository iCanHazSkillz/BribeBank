package com.homeflixlab.bribebank.core.data.media

import org.junit.Assert.assertEquals
import org.junit.Test

class PhotoCompressorTest {
    @Test fun `shrinks the longest edge and keeps the shape`() {
        assertEquals(1600 to 1200, PhotoCompressor.targetSize(4000, 3000, 1600))
        assertEquals(900 to 1600, PhotoCompressor.targetSize(2268, 4032, 1600))
    }

    @Test fun `never enlarges small photos`() {
        assertEquals(800 to 600, PhotoCompressor.targetSize(800, 600, 1600))
        assertEquals(1600 to 1600, PhotoCompressor.targetSize(1600, 1600, 1600))
    }
}
