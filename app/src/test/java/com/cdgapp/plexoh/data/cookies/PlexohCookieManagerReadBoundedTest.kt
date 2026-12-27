package com.cdgapp.plexoh.data.cookies

import java.io.ByteArrayInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class PlexohCookieManagerReadBoundedTest {
    @Test
    fun readsUtf8WhenInputSizeIsUnknown() {
        val input = ByteArrayInputStream("cookie=á\n".toByteArray(Charsets.UTF_8))
        assertEquals("cookie=á\n", PlexohCookieManager.readBoundedUtf8(input, 32))
    }

    @Test
    fun acceptsContentExactlyAtLimit() {
        val input = ByteArrayInputStream("12345".toByteArray(Charsets.UTF_8))
        assertEquals("12345", PlexohCookieManager.readBoundedUtf8(input, 5))
    }

    @Test
    fun rejectsContentLargerThanLimit() {
        val input = ByteArrayInputStream("123456".toByteArray(Charsets.UTF_8))
        assertThrows(IllegalArgumentException::class.java) {
            PlexohCookieManager.readBoundedUtf8(input, 5)
        }
    }

    @Test
    fun rejectsNonPositiveLimit() {
        assertThrows(IllegalArgumentException::class.java) {
            PlexohCookieManager.readBoundedUtf8(ByteArrayInputStream(byteArrayOf(1)), 0)
        }
    }
}
