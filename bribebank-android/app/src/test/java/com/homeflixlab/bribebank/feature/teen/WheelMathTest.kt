package com.homeflixlab.bribebank.feature.teen

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WheelMathTest {

    /** Which slice sits under the top pointer after rotating clockwise by [rotation]. */
    private fun sliceAtPointer(rotation: Float, count: Int): Int {
        val sweep = 360f / count
        val angleOnWheel = (360f - rotation.mod(360f)).mod(360f) // pointer angle in wheel coordinates
        return (angleOnWheel / sweep).toInt() % count
    }

    @Test fun `lands every slice under the pointer, always moving forward several turns`() {
        for (count in listOf(2, 5, 6, 8)) {
            for (index in 0 until count) {
                for (from in listOf(0f, 123f, 1080f, 4567.5f)) {
                    val target = wheelTarget(from, index, count)
                    assertEquals("count=$count index=$index from=$from", index, sliceAtPointer(target, count))
                    assertTrue(target - from >= 5 * 360f)
                }
            }
        }
    }
}
