package com.cdgapp.plexoh.data.backup

import java.io.ByteArrayInputStream
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PlexohBackupImportValidatorTest {
    @Test
    fun rootAllowlistIsUsedOnlyWhenNestedShieldAllowlistIsAbsent() {
        assertTrue(shouldImportLegacyRootShieldAllowlist(null))
        assertTrue(shouldImportLegacyRootShieldAllowlist(JSONObject("""{"globalConfig":{}}""")))
        assertTrue(!shouldImportLegacyRootShieldAllowlist(JSONObject("""{"allowlist":[]}""")))
        assertTrue(!shouldImportLegacyRootShieldAllowlist(JSONObject("""{"allowlist":["example.com"]}""")))
    }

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
    fun rejectsInvalidSettingsFieldTypesBeforeImport() {
        val invalidSettings = listOf(
            """{"browserUseInternalPlayer":"false"}""",
            """{"maxConcurrentDownloads":"3"}""",
            """{"simpleCacheMaxMb":256.5}""",
            """{"searchEngine":false}""",
            """{"downloadSubfolder":null}""",
            """{"trimAutoFallbackEnabled":0}"""
        )
        invalidSettings.forEach { settings ->
            assertThrows(IllegalArgumentException::class.java) {
                PlexohBackupImportValidator.validate(
                    JSONObject("""{"version":2,"settings":$settings}""")
                )
            }
        }
    }

    @Test
    fun rejectsUnknownSettingsEnumValuesBeforeImport() {
        val invalidEnumSettings = listOf(
            """{"searchEngine":"NOT_A_SEARCH_ENGINE"}""",
            """{"youtubeEngine":"UNKNOWN_ENGINE"}""",
            """{"videoPlayerEngine":"UNKNOWN_PLAYER"}""",
            """{"audioTrimEngine":"UNKNOWN_TRIM_ENGINE"}"""
        )
        invalidEnumSettings.forEach { settings ->
            assertThrows(IllegalArgumentException::class.java) {
                PlexohBackupImportValidator.validate(
                    JSONObject("""{"version":2,"settings":$settings}""")
                )
            }
        }
    }

    @Test
    fun rejectsUnknownShieldDohModeBeforeImport() {
        assertThrows(IllegalArgumentException::class.java) {
            PlexohBackupImportValidator.validate(
                JSONObject("""{"version":2,"shield":{"globalConfig":{"dohMode":"UNKNOWN_MODE"}}}""")
            )
        }
    }

    @Test
    fun acceptsValidSettingsFieldTypes() {
        PlexohBackupImportValidator.validate(
            JSONObject(
                """{"version":2,"settings":{"browserHomeUrl":"https://example.com","browserUseInternalPlayer":true,"maxConcurrentDownloads":2,"simpleCacheMaxMb":256,"searchEngine":"DUCKDUCKGO","youtubeEngine":"NEWPIPE","audioTrimEngine":"AUTO","videoTrimEngine":"AUTO","trimAutoFallbackEnabled":false}}"""
            )
        )
    }

    @Test
    fun rejectsSettingsNumbersOutsideIntRange() {
        val invalidSettings = listOf(
            """{"settings":{"maxConcurrentDownloads":2147483648}}""",
            """{"settings":{"simpleCacheMaxMb":-2147483649}}"""
        )
        invalidSettings.forEach { backup ->
            assertThrows(IllegalArgumentException::class.java) {
                PlexohBackupImportValidator.validate(JSONObject(backup))
            }
        }
    }

    @Test
    fun exportSizeMustStayWithinImportLimit() {
        PlexohBackupImportValidator.validateExportSize(1)
        PlexohBackupImportValidator.validateExportSize(PlexohBackupImportValidator.MAX_BACKUP_BYTES)

        assertThrows(IllegalArgumentException::class.java) {
            PlexohBackupImportValidator.validateExportSize(0)
        }
        assertThrows(IllegalArgumentException::class.java) {
            PlexohBackupImportValidator.validateExportSize(
                PlexohBackupImportValidator.MAX_BACKUP_BYTES + 1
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

    @Test
    fun rejectsFractionalOrNegativeRecordTimestampsAndDurations() {
        val invalidRecords = listOf(
            """{"favorites":[{"createdAtMillis":1.5}]}""",
            """{"favorites":[{"createdAtMillis":-1}]}""",
            """{"watchLater":[{"durationSeconds":-3}]}""",
            """{"watchLater":[{"addedAtMillis":2.25}]}""",
            """{"capturedLinks":[{"capturedAtMillis":-1}]}"""
        )
        invalidRecords.forEach { backup ->
            assertThrows(IllegalArgumentException::class.java) {
                PlexohBackupImportValidator.validate(JSONObject(backup))
            }
        }
    }

    @Test
    fun acceptsIntegerNonNegativeRecordTimestampsAndDurations() {
        PlexohBackupImportValidator.validate(
            JSONObject("""{"version":2,"favorites":[{"createdAtMillis":0}],"watchLater":[{"addedAtMillis":1,"durationSeconds":0}],"capturedLinks":[{"capturedAtMillis":2}]}""")
        )
    }

    @Test
    fun rejectsRecordNumbersOutsideLongRangeAndAcceptsLongMaxValue() {
        assertThrows(IllegalArgumentException::class.java) {
            PlexohBackupImportValidator.validate(
                JSONObject("""{"favorites":[{"createdAtMillis":9223372036854775808}]}""")
            )
        }
        PlexohBackupImportValidator.validate(
            JSONObject("""{"favorites":[{"createdAtMillis":9223372036854775807}]}""")
        )
    }
}
