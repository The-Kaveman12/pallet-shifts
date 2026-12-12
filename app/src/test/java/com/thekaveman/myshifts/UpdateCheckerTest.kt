package com.thekaveman.myshifts

import com.thekaveman.myshifts.data.UpdateChecker.isNewer
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckerTest {
    @Test
    fun comparesNumerically() {
        assertTrue(isNewer("0.2", "0.1"))
        assertTrue(isNewer("0.10", "0.9"))
        assertTrue(isNewer("1.0", "0.9.9"))
        assertTrue(isNewer("0.1.1", "0.1"))
    }

    @Test
    fun sameOrOlderIsNotNewer() {
        assertFalse(isNewer("0.1", "0.1"))
        assertFalse(isNewer("0.1.0", "0.1"))
        assertFalse(isNewer("0.1", "0.2"))
    }

    @Test
    fun ignoresPrefixesAndSuffixes() {
        assertTrue(isNewer("v0.2", "0.1-demo"))
        assertFalse(isNewer("v0.1", "0.1-demo"))
    }

    @Test
    fun letterPatches() {
        assertTrue(isNewer("v0.1.1a", "0.1.1"))
        assertTrue(isNewer("0.1.1b", "0.1.1a"))
        assertTrue(isNewer("0.1.2", "0.1.1a"))
        assertTrue(isNewer("0.1.1a", "0.1"))
        assertFalse(isNewer("0.1.1a", "0.1.1a"))
        assertFalse(isNewer("0.1.1", "0.1.1a"))
        assertFalse(isNewer("0.1a.1", "0.1")) // letters only on the last part
    }

    @Test
    fun garbageIsNeverNewer() {
        assertFalse(isNewer("latest", "0.1"))
        assertFalse(isNewer("", "0.1"))
        assertFalse(isNewer("0.2", "unknown"))
    }
}
