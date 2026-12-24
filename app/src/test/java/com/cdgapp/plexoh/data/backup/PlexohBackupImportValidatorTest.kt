package com.cdgapp.plexoh.data.backup

import java.io.ByteArrayInputStream
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PlexohBackupImportValidatorTest {
    @Test
    fun acceptsVersionOneLegacyBackupWithoutVersionField() {
        PlexohBackupImportValidator.validate(
            JSONObject("""{"favorites":[],"musicSearchHistory":[]}""")
        )
    }

    @Test
    fun acceptsCurrentVersionTwoBackup() {
        PlexohBackupImportValidator.validate(
            JSONObject("""{"version":2,"settings":{},"watchLater":[],"capturedLinks":[]}""")
        )
    }

    @Test
    fun rejectsUnsupportedOrNonNumericVersion() {
        assertThrows(IllegalArgumentException::class.java) {
            PlexohBackupImportValidator.validate(JSONObject("""{"version":3,"favorites":[]}"""))
        }
        assertThrows(IllegalArgumentException::class.java) {
            PlexohBackupImportValidator.validate(JSONObject("""{"version":"2","favorites":[]}"""))
        }
    }

    @Test
    fun rejectsMalformedTopLevelSectionsBeforeImport() {
        assertThrows(IllegalArgumentException::class.java) {
            PlexohBackupImportValidator.validate(JSONObject("""{"settings":[],"favorites":[]}"""))
        }
        assertThrows(IllegalArgumentException::class.java) {
            PlexohBackupImportValidator.validate(JSONObject("""{"favorites":[null]}"""))
        }
        assertThrows(IllegalArgumentException::class.java) {
            PlexohBackupImportValidator.validate(JSONObject("""{"musicSearchHistory":[1]}"""))
        }
        assertThrows(IllegalArgumentException::class.java) {
            PlexohBackupImportValidator.validate(JSONObject("""{}"""))
        }
    }

    @Test
    fun rejectsInvalidNestedFieldTypesBeforeImport() {
        assertThrows(IllegalArgumentException::class.java) {
            PlexohBackupImportValidator.validate(
                JSONObject("""{"favorites":[{"url":12}]}""")
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            PlexohBackupImportValidator.validate(
                JSONObject("""{"favorites":[{"showOnHome":"yes"}]}""")
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            PlexohBackupImportValidator.validate(
                JSONObject("""{"watchLater":[{"durationSeconds":"long"}]}""")
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            PlexohBackupImportValidator.validate(
                JSONObject("""{"capturedLinks":[{"capturedAtMillis":[]}]}""")
            )
        }
    }

    @Test
    fun boundedReaderAcceptsInputWithinLimit() {
        val result = PlexohBackupImportValidator.readBoundedUtf8(
            ByteArrayInputStream("""{"favorites":[]}""".toByteArray(Charsets.UTF_8))
        )
        assertEquals("""{"favorites":[]}""", result)
    }

    @Test
    fun boundedReaderRejectsInputOverTenMib() {
        val oversized = ByteArray(
            PlexohBackupImportValidator.MAX_BACKUP_BYTES + 1
        ) { 'x'.code.toByte() }
        assertThrows(IllegalArgumentException::class.java) {
            PlexohBackupImportValidator.readBoundedUtf8(ByteArrayInputStream(oversized))
        }
    }
}
