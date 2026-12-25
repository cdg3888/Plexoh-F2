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
    fun rejectsMalformedNestedShieldConfigBeforeImport() {
        assertThrows(IllegalArgumentException::class.java) {
            PlexohBackupImportValidator.validate(JSONObject("""{"shield":{"globalConfig":{"blockAds":"yes"}}}"""))
        }
        assertThrows(IllegalArgumentException::class.java) {
            PlexohBackupImportValidator.validate(JSONObject("""{"shield":{"globalConfig":[]}}"""))
        }
        assertThrows(IllegalArgumentException::class.java) {
            PlexohBackupImportValidator.validate(JSONObject("""{"shield":{"allowlist":[12]}}"""))
        }
        assertThrows(IllegalArgumentException::class.java) {
            PlexohBackupImportValidator.validate(JSONObject("""{"shield":{"siteOverrides":{"example.com":{"ADS":"false"}}}}"""))
        }
        assertThrows(IllegalArgumentException::class.java) {
            PlexohBackupImportValidator.validate(JSONObject("""{"shield":{"siteRedirectAllowlist":{"example.com":[true]}}}"""))
        }
        assertThrows(IllegalArgumentException::class.java) {
            PlexohBackupImportValidator.validate(JSONObject("""{"shield":{"customRulesContent":[]}}"""))
        }
    }

    @Test
    fun acceptsValidAndLegacyShieldBackupSections() {
        PlexohBackupImportValidator.validate(JSONObject("""{"version":2,"shield":{"globalConfig":{"blockAds":true,"dohMode":"OFF"},"allowlist":["example.com"],"siteOverrides":{"example.com":{"ADS":false}},"siteRedirectAllowlist":{"example.com":["cdn.example"]},"activeSourceLabel":"custom","customRulesContent":"||ad.example^"}}"""))
        PlexohBackupImportValidator.validate(JSONObject("""{"shield":{"globalConfig":{},"allowlist":[]}}"""))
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
