package com.cdgapp.plexoh.ui.screens.browser

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class DataUrlByteDecoderTest {
    @Test
    fun preservesArbitraryPercentEncodedBinaryBytes() {
        val decoded = DataUrlByteDecoder.decodePercentEncodedBody("%00%7F%80%FE%FF")

        assertArrayEquals(byteArrayOf(0x00, 0x7F, 0x80.toByte(), 0xFE.toByte(), 0xFF.toByte()), decoded)
    }

    @Test
    fun combinesPercentEncodedBytesAndLiteralUtf8Text() {
        val decoded = DataUrlByteDecoder.decodePercentEncodedBody("hola%20mundo-%C3%B1-ñ")

        assertEquals("hola mundo-ñ-ñ", decoded.toString(Charsets.UTF_8))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsIncompletePercentEscape() {
        DataUrlByteDecoder.decodePercentEncodedBody("abc%F")
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsNonHexPercentEscape() {
        DataUrlByteDecoder.decodePercentEncodedBody("abc%XZ")
    }
}
