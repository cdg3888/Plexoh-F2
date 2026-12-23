package com.cdgapp.plexoh.data.engines.ytdlp

import java.io.File
import java.io.IOException
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class YtDlpBinaryInstallerTest {
    @get:Rule val temporaryFolder = TemporaryFolder()

    @Test
    fun replacesBinaryAndKeepsNewExecutableValid() {
        val dir = temporaryFolder.newFolder("yt-dlp")
        val target = binary(dir, "yt-dlp", "PK")
        val temp = binary(dir, "yt-dlp.download.tmp", "#!")

        YtDlpBinaryInstaller.installValidatedBinary(temp, target)

        assertTrue(YtDlpBinaryInstaller.isValidBinary(target))
        assertTrue(target.canExecute())
        assertFalse(temp.exists())
    }

    @Test
    fun rejectsInvalidTemporaryBinaryWithoutChangingExistingTarget() {
        val dir = temporaryFolder.newFolder("invalid-temp")
        val target = binary(dir, "yt-dlp", "PK")
        val originalLength = target.length()
        val temp = File(dir, "yt-dlp.download.tmp").apply { writeText("not a binary") }

        try {
            YtDlpBinaryInstaller.installValidatedBinary(temp, target)
            throw AssertionError("Expected invalid binary to be rejected")
        } catch (_: IOException) {
            assertTrue(target.exists())
            assertTrue(YtDlpBinaryInstaller.isValidBinary(target))
            assertTrue(target.length() == originalLength)
        }
    }

    @Test
    fun recoversBackupWhenTargetIsMissing() {
        val dir = temporaryFolder.newFolder("recovery")
        val target = File(dir, "yt-dlp")
        val backup = binary(dir, "yt-dlp.install-backup", "PK")

        YtDlpBinaryInstaller.recoverInterruptedInstall(target)

        assertTrue(YtDlpBinaryInstaller.isValidBinary(target))
        assertFalse(backup.exists())
    }

    @Test
    fun restoresBackupWhenTargetIsInvalid() {
        val dir = temporaryFolder.newFolder("invalid-target")
        val target = File(dir, "yt-dlp").apply { writeText("broken") }
        val backup = binary(dir, "yt-dlp.install-backup", "#!")

        YtDlpBinaryInstaller.recoverInterruptedInstall(target)

        assertTrue(YtDlpBinaryInstaller.isValidBinary(target))
        assertFalse(backup.exists())
    }

    private fun binary(dir: File, name: String, header: String): File =
        File(dir, name).apply {
            writeBytes(header.toByteArray() + ByteArray(1_000_100))
            setExecutable(true, false)
        }
}
