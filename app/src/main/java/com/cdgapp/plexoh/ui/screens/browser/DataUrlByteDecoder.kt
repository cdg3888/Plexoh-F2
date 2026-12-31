package com.cdgapp.plexoh.ui.screens.browser

import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets

/**
 * Decodes the body of a non-base64 data: URL without interpreting percent-encoded
 * octets as Unicode. Percent escapes represent bytes, including arbitrary binary
 * values that may not form valid UTF-8 sequences.
 */
internal object DataUrlByteDecoder {
    fun decodePercentEncodedBody(body: String): ByteArray {
        val output = ByteArrayOutputStream(body.length)
        var index = 0
        while (index < body.length) {
            if (body[index] == '%') {
                require(index + 2 < body.length) { "Escape porcentual incompleto en URI data:" }
                val high = body[index + 1].digitToIntOrNull(16)
                val low = body[index + 2].digitToIntOrNull(16)
                require(high != null && low != null) { "Escape porcentual inválido en URI data:" }
                output.write((high shl 4) or low)
                index += 3
            } else {
                val segmentStart = index
                while (index < body.length && body[index] != '%') index++
                output.write(body.substring(segmentStart, index).toByteArray(StandardCharsets.UTF_8))
            }
        }
        return output.toByteArray()
    }
}
