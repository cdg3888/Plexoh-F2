package com.cdgapp.plexoh.ui.components

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotNull
import org.junit.Test

class MediaPlayerShareUriTest {
    @Test
    fun resolvesPlainFilesystemPath() {
        val file = Files.createTempFile("plexoh-share-", ".mp4").toFile()
        try {
            assertEquals(file.canonicalFile, resolveShareFile(file.absolutePath)?.canonicalFile)
        } finally {
            file.delete()
        }
    }

    @Test
    fun resolvesFileSchemeUriToFilesystemPath() {
        val file = Files.createTempFile("plexoh-share-uri-", ".mp4").toFile()
        try {
            assertEquals(file.canonicalFile, resolveShareFile(file.toURI().toString())?.canonicalFile)
        } finally {
            file.delete()
        }
    }

    @Test
    fun rejectsMissingAndBlankFiles() {
        assertNull(resolveShareFile("  "))
        assertNull(resolveShareFile(File("missing-plexoh-share-file.mp4").absolutePath))
    }

    @Test
    fun rejectsDirectoriesAsMediaFiles() {
        val directory = Files.createTempDirectory("plexoh-share-dir-").toFile()
        try {
            assertNull(resolveShareFile(directory.absolutePath))
        } finally {
            directory.delete()
        }
    }
}