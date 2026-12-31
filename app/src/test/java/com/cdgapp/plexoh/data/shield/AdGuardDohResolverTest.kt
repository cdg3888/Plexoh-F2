package com.cdgapp.plexoh.data.shield

import org.junit.Assert.assertNull
import org.junit.Test

class AdGuardDohResolverTest {
    private val resolver = AdGuardDohResolver()

    @Test
    fun parserRejectsDnsPacketThatIsNotAResponse() {
        val packet = ByteArray(12)
        packet[5] = 1
        assertNull(resolver.parseDnsAResponse(packet, 1_000L))
    }

    @Test
    fun parserRejectsTruncatedAnswerInsteadOfTreatingItAsBlocked() {
        val packet = ByteArray(12)
        packet[2] = 0x80.toByte() // QR: response
        packet[5] = 1 // one question, intentionally missing
        packet[7] = 1 // one answer, intentionally missing
        assertNull(resolver.parseDnsAResponse(packet, 1_000L))
    }
}
