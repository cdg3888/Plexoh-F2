package com.cdgapp.plexoh.data.repository

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LibraryFilesystemPathResolverTest {
    @Test
    fun resolvesAbsoluteFilesystemPathWithoutChangingIt() {
        val path = "/storage/emulated/0/Download/video.mp4"
        assertEquals(File(path), resolveLibraryFilesystemFile(path))
    }

    @Test
    fun decodesSpacesFromFileUri() {
        assertEquals(
            File("/storage/emulated/0/Download/video file.mp4"),
            resolveLibraryFilesystemFile("file:///storage/emulated/0/Download/video%20file.mp4")
        )
    }

    @Test
    fun decodesUnicodeFromFileUri() {
        assertEquals(
            File("/storage/emulated/0/Download/Música_日本.mp4"),
            resolveLibraryFilesystemFile("file:///storage/emulated/0/Download/M%C3%BAsica_%E6%97%A5%E6%9C%AC.mp4")
        )
    }

    @Test
    fun doesNotTreatContentUriAsFilesystemPath() {
        assertNull(resolveLibraryFilesystemFile("content://media/external/video/media/42"))
    }

    @Test
    fun rejectsRemoteFileAuthorityAndMalformedUri() {
        assertNull(resolveLibraryFilesystemFile("file://remote-host/storage/video.mp4"))
        assertNull(resolveLibraryFilesystemFile("file:///%ZZ"))
    }
}
