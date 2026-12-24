package com.cdgapp.plexoh.karaoke.data.ai

import java.io.File
import kotlinx.coroutines.CancellationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelSha256Test {
    @Test
    fun sha256MatchesKnownVectorWithoutLoadingWholeFile() {
        val file = File.createTempFile("plexoh-sha256-", ".bin")
        try {
            file.writeText("abc")
            assertEquals(
                "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
                sha256Hex(file)
            )
        } finally {
            file.delete()
        }
    }

    @Test
    fun modelProfilesPinExpectedSha256AndHttpsMirrors() {
        KaraokeQualityProfile.entries.forEach { profile ->
            assertTrue(profile.expectedSha256.matches(Regex("^[0-9a-f]{64}$")))
            assertTrue(profile.modelUrls.isNotEmpty())
            assertTrue(profile.modelUrls.all { it.startsWith("https://") })
        }
        assertEquals(
            "f4f365207c56deb115bceedff3ad8fe98a751c745f9e370cecec6226b8b47184",
            KaraokeQualityProfile.FAST.expectedSha256
        )
        assertEquals(
            "317554b07fe1ea5279a77f2b1520a41ea4b93432560c4ffd08792c30fddf9adc",
            KaraokeQualityProfile.HIGH_QUALITY.expectedSha256
        )
    }

    @Test(expected = CancellationException::class)
    fun sha256CanBeCancelledBetweenChunks() {
        val file = File.createTempFile("plexoh-sha256-cancel-", ".bin")
        try {
            file.writeBytes(ByteArray(128 * 1024))
            sha256Hex(file) { true }
        } finally {
            file.delete()
        }
    }
}
