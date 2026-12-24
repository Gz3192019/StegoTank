package com.setgo.tank.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class LsbDiffTest {
    @Test
    fun identicalPixelsAreBackground() {
        val a = intArrayOf(0xFF102030.toInt(), 0xFFABCDEF.toInt())
        val out = LsbDiff.diffPixels(a, a.copyOf())
        assertEquals(LsbDiff.BG_ARGB, out[0])
        assertEquals(LsbDiff.BG_ARGB, out[1])
        assertEquals(0, LsbDiff.changedCount(a, a.copyOf()))
    }

    @Test
    fun lsbDifferenceMapsToDistinctHeatLevels() {
        val base = 0xFF404040.toInt()
        val d1 = base xor 0x1
        val d2 = base xor 0x3 // diff 3 on blue (or set channel diff 2)
        val out = LsbDiff.diffPixels(intArrayOf(base, base), intArrayOf(d1, d2))
        assertNotEquals(LsbDiff.BG_ARGB, out[0])
        assertEquals(LsbDiff.changedCount(intArrayOf(base), intArrayOf(d1)), 1)
        assertEquals(LsbDiff.heatColor(base, base xor 0x1), LsbDiff.heatColor(base, base xor 0x10000))
    }

    @Test(expected = IllegalArgumentException::class)
    fun mismatchedSizesRejected() {
        LsbDiff.diffPixels(intArrayOf(1), intArrayOf(1, 2))
    }
}
