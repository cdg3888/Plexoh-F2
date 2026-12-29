package com.cdgapp.plexoh.capture
/** Tracks active metadata analysis jobs by captured-link ID to prevent duplicate extraction. */
internal class AnalysisInFlightRegistry {
    private val activeIds = mutableSetOf<String>()

    @Synchronized
    fun tryStart(id: String): Boolean = activeIds.add(id)

    @Synchronized
    fun finish(id: String) {
        activeIds.remove(id)
    }
}
