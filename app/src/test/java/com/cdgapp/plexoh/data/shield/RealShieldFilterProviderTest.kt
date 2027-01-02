package com.cdgapp.plexoh.data.shield

import android.app.Application
import android.content.Context
import androidx.room.Room
import com.cdgapp.plexoh.data.local.PlexohDatabase
import com.cdgapp.plexoh.domain.model.BlockReason
import com.cdgapp.plexoh.domain.model.ShieldModule
import com.cdgapp.plexoh.domain.model.ShieldProtectionMode
import com.cdgapp.plexoh.domain.model.ShieldResourceType
import java.io.File
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class RealShieldFilterProviderTest {

    private lateinit var context: Context
    private lateinit var database: PlexohDatabase
    private lateinit var provider: RealShieldFilterProvider
    private lateinit var tempDir: File

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences("plexoh_shield_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        File(context.filesDir, "shield_rules").deleteRecursively()
        database = Room.inMemoryDatabaseBuilder(context, PlexohDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        provider = RealShieldFilterProvider(context, database.shieldAllowlistDao())
        tempDir = File(context.cacheDir, "shield_test_${System.nanoTime()}").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        provider.release()
        database.close()
        tempDir.deleteRecursively()
    }

    @Test
    fun loadRulesFromFileBlocksAdsAndRespectsAllowlist() = runTest {
        val rulesFile = File(tempDir, "custom.txt").apply {
            writeText(
                """
                ||adserver.test^
                ||banner.test^${'$'}third-party
                site.example##.promo-slot
                """.trimIndent()
            )
        }

        val loadResult = provider.loadRulesFromFile(rulesFile.absolutePath)
        assertTrue(loadResult.isSuccess)
        assertTrue((loadResult.getOrNull()?.rulesLoaded ?: 0) >= 2)

        val blocked = provider.evaluateRequest(
            url = "https://adserver.test/script.js",
            pageHost = "news.example",
            isThirdParty = true,
            resourceType = ShieldResourceType.SCRIPT
        )
        assertTrue(blocked.shouldBlock)
        assertEquals(listOf(".promo-slot"), provider.getCosmeticSelectorsForSite("https://site.example/post"))

        provider.addToAllowlist("https://www.news.example/article")
        assertTrue(provider.isHostAllowlisted("news.example"))
        assertFalse(
            provider.evaluateRequest(
                url = "https://adserver.test/script.js",
                pageHost = "news.example",
                isThirdParty = true
            ).shouldBlock
        )

        provider.removeFromAllowlist("news.example")
        assertFalse(provider.isHostAllowlisted("news.example"))
        assertTrue(
            provider.evaluateRequest(
                url = "https://adserver.test/script.js",
                pageHost = "news.example",
                isThirdParty = true
            ).shouldBlock
        )
    }

    @Test
    fun loadRulesFromUrlHandlesValidAndInvalidLists() = runTest {
        val server = MockWebServer()
        server.start()
        try {
            server.enqueue(MockResponse().setBody("0.0.0.0 metrics-ad.test\n||pop.test^\$popup"))
            val ok = provider.loadRulesFromUrl(server.url("/list.txt").toString())
            assertTrue(ok.isSuccess)
            assertTrue(
                provider.evaluateRequest("https://metrics-ad.test/collect.js", "example.com", true).shouldBlock
            )

            server.enqueue(MockResponse().setBody("! empty list only comments\n"))
            val emptyFailure = provider.loadRulesFromUrl(server.url("/empty.txt").toString())
            assertTrue(emptyFailure.isFailure)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun evaluatesTrackersVideoAdsAndRedirectsWithOverrides() = runTest {
        val rulesFile = File(tempDir, "redirects.txt").apply {
            writeText("||pop-redirect.test^\$popup\n")
        }
        provider.loadRulesFromFile(rulesFile.absolutePath)

        // Trackers
        val trackerEval = provider.evaluateTrackerRequest(
            url = "https://www.google-analytics.com/analytics.js",
            pageHost = "blog.example",
            isThirdParty = true
        )
        assertTrue(trackerEval.shouldBlock)
        assertEquals(BlockReason.TRACKER, trackerEval.reason)

        provider.setSiteModuleBlocking("blog.example", ShieldModule.TRACKERS, false)
        assertFalse(
            provider.evaluateTrackerRequest(
                url = "https://www.google-analytics.com/analytics.js",
                pageHost = "blog.example",
                isThirdParty = true
            ).shouldBlock
        )

        // Video play ads
        val videoAdEval = provider.evaluateVideoAdRequest(
            url = "https://r1---sn.googlevideo.com/videoplayback?oad=1&ctier=L",
            pageHost = "youtube.com",
            isThirdParty = true
        )
        assertTrue(videoAdEval.shouldBlock)
        assertEquals(BlockReason.VIDEO_AD, videoAdEval.reason)

        provider.setVideoPlayAdBlockingForSite("youtube.com", false)
        assertFalse(
            provider.evaluateVideoAdRequest(
                url = "https://r1---sn.googlevideo.com/videoplayback?oad=1&ctier=L",
                pageHost = "youtube.com",
                isThirdParty = true
            ).shouldBlock
        )

        // Redirects & persistent exceptions
        assertTrue(provider.evaluateRedirect("https://blog.example/post", "https://external.example/go", hasUserGesture = false))
        assertTrue(provider.evaluateRedirect("https://blog.example/post", "https://pop-redirect.test/jump", hasUserGesture = true))

        provider.allowPersistentRedirect("https://blog.example/post", "https://pop-redirect.test/jump")
        assertTrue(provider.isPersistentRedirectAllowed("https://blog.example/other", "https://pop-redirect.test/new"))
        assertFalse(provider.evaluateRedirect("https://blog.example/post", "https://pop-redirect.test/jump", hasUserGesture = true))

        provider.allowTemporaryRedirect("https://temp.target/1")
        assertTrue(provider.consumeTemporaryRedirectIfAllowed("https://temp.target/1"))
        assertFalse(provider.consumeTemporaryRedirectIfAllowed("https://temp.target/1"))
    }

    @Test
    fun backupExportAndImportPreservesAllowlistAndOverrides() = runTest {
        provider.addToAllowlist("trusted.example")
        provider.setSiteModuleBlocking("media.example", ShieldModule.ADS, false)
        provider.allowPersistentRedirect("media.example", "cdn.partner.example")

        val backupJson = provider.exportShieldBackupJson()

        provider.removeFromAllowlist("trusted.example")
        provider.clearSiteModuleOverrides("media.example")
        provider.clearPersistentRedirectsForSite("media.example")
        assertFalse(provider.isHostAllowlisted("trusted.example"))
        assertFalse(provider.hasSiteOverrides("media.example"))

        val importedCount = provider.importShieldBackupJson(backupJson)
        assertTrue(importedCount >= 3)
        assertTrue(provider.isHostAllowlisted("trusted.example"))
        assertFalse(provider.isModuleBlockingActiveForSite("media.example", ShieldModule.ADS))
        assertTrue(provider.isPersistentRedirectAllowed("https://media.example", "https://cdn.partner.example/video"))
    }
    @Test
    fun changingOneModuleOnAllowlistedSitePreservesOtherGlobalProtections() = runTest {
        provider.applyProtectionMode(ShieldProtectionMode.STRICT)
        provider.addToAllowlist("deemixweb.com")
        assertTrue(provider.isHostAllowlisted("www.deemixweb.com"))

        provider.setSiteModuleBlocking("https://deemixweb.com/", ShieldModule.ADS, false)

        assertFalse(provider.isHostAllowlisted("deemixweb.com"))
        val effective = provider.getEffectiveConfigForSite("https://deemixweb.com/")
        assertFalse(effective.blockAds)
        assertTrue(effective.blockPopups)
        assertTrue(effective.blockBackgroundTabs)
        assertTrue(effective.blockClickRedirects)
        assertTrue(effective.blockTrackers)
        assertTrue(effective.blockThirdPartyCookies)
        assertTrue(provider.isModuleBlockingActiveForSite("deemixweb.com", ShieldModule.POPUPS))
        assertFalse(provider.isModuleBlockingActiveForSite("deemixweb.com", ShieldModule.ADS))
    }

    @Test
    fun trackerExplicitScriptPatternDoesNotBlockFirstPartyResource() = runTest {
        provider.applyProtectionMode(ShieldProtectionMode.STRICT)

        val evaluation = provider.evaluateTrackerRequest(
            url = "https://example.org/gtm.js",
            pageHost = "example.org",
            isThirdParty = false
        )

        assertFalse(evaluation.shouldBlock)
    }

    @Test(timeout = 30_000)
    fun youtubeVideoAdPatternRequiresYouTubeOrGoogleVideoHost() = runTest {
        System.err.println("[ShieldTestTrace] youtubeVideoAdPattern: test body started")
        provider.applyProtectionMode(ShieldProtectionMode.STRICT)
        System.err.println("[ShieldTestTrace] youtubeVideoAdPattern: protection mode applied")

        val evaluation = provider.evaluateVideoAdRequest(
            url = "https://example.org/path/youtube.com/pagead/test",
            pageHost = "youtube.com",
            isThirdParty = true
        )
        System.err.println("[ShieldTestTrace] youtubeVideoAdPattern: evaluation completed")

        assertFalse(evaluation.shouldBlock)
        System.err.println("[ShieldTestTrace] youtubeVideoAdPattern: assertion passed")
    }
}
