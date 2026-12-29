package com.cdgapp.plexoh.capture

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AnalysisInFlightRegistryTest {
    @Test
    fun rejectsDuplicateWorkForSameIdUntilCurrentWorkFinishes() {
        val registry = AnalysisInFlightRegistry()

        assertTrue(registry.tryStart("capture-1"))
        assertFalse(registry.tryStart("capture-1"))
        registry.finish("capture-1")
        assertTrue(registry.tryStart("capture-1"))
    }

    @Test
    fun allowsDifferentIdsToBeAnalyzedConcurrently() {
        val registry = AnalysisInFlightRegistry()

        assertTrue(registry.tryStart("capture-1"))
        assertTrue(registry.tryStart("capture-2"))
        assertFalse(registry.tryStart("capture-1"))
    }

    @Test
    fun finishingOneIdDoesNotReleaseAnotherId() {
        val registry = AnalysisInFlightRegistry()

        assertTrue(registry.tryStart("capture-1"))
        assertTrue(registry.tryStart("capture-2"))
        registry.finish("capture-1")

        assertTrue(registry.tryStart("capture-1"))
        assertFalse(registry.tryStart("capture-2"))
    }
}
