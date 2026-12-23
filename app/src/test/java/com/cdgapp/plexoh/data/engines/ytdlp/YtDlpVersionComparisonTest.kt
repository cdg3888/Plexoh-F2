package com.cdgapp.plexoh.data.engines.ytdlp

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class YtDlpVersionComparisonTest {
    @Test
    fun matchesExactStableAndNightlyIdentifiers() {
        assertTrue(ytDlpVersionsMatch("2026.12.22.1", "2026.12.22.1"))
        assertTrue(ytDlpVersionsMatch("v2026.12.22.1", "2026.12.22.1"))
        assertTrue(ytDlpVersionsMatch("refs/tags/v2026.12.22.1", "2026.12.22.1"))
        assertTrue(ytDlpVersionsMatch("NIGHTLY", "nightly"))
    }

    @Test
    fun doesNotTreatVersionPrefixesAsEqual() {
        assertFalse(ytDlpVersionsMatch("2026.12", "2026.12.2"))
        assertFalse(ytDlpVersionsMatch("2026.12.22.10", "2026.12.22.1"))
        assertFalse(ytDlpVersionsMatch("nightly-2026.12.22", "nightly"))
        assertFalse(ytDlpVersionsMatch("", "nightly"))
    }
}
