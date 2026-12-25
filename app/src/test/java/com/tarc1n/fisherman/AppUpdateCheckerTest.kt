package com.tarc1n.fisherman

import com.tarc1n.fisherman.data.AppVersionComparator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateCheckerTest {

    @Test
    fun normalizeStripsPrefixAndSuffixes() {
        assertEquals("0.1.2", AppVersionComparator.normalize("v0.1.2"))
        assertEquals("1.2.3", AppVersionComparator.normalize("  V1.2.3-beta1+build5 "))
        assertEquals("2.0", AppVersionComparator.normalize("2.0"))
    }

    @Test
    fun isNewerComparesNumericSegmentsProperly() {
        assertTrue(AppVersionComparator.isNewer("v0.1.2", "0.1.1"))
        assertTrue(AppVersionComparator.isNewer("v0.1.10", "0.1.2"))
        assertTrue(AppVersionComparator.isNewer("v1.0.0", "0.9.99"))
        assertTrue(AppVersionComparator.isNewer("v0.2", "0.1.9"))

        assertFalse(AppVersionComparator.isNewer("v0.1.1", "0.1.1"))
        assertFalse(AppVersionComparator.isNewer("v0.1.0", "0.1.1"))
        assertFalse(AppVersionComparator.isNewer("v0.1", "0.1.0"))
        assertFalse(AppVersionComparator.isNewer("invalid", "0.1.1"))
        assertFalse(AppVersionComparator.isNewer("v0.1.2", ""))
    }
}
