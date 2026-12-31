package com.cdgapp.plexoh.data.worker

import android.app.Application
import android.content.Context
import android.os.Build
import com.cdgapp.plexoh.BuildConfig
import com.cdgapp.plexoh.data.preferences.PlexohPreferences
import com.cdgapp.plexoh.data.update.AppReleaseUpdate
import com.cdgapp.plexoh.data.update.AppReleaseVersion
import com.cdgapp.plexoh.data.update.GitHubAppUpdateManager
import com.cdgapp.plexoh.testutil.MainDispatcherRule
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class ConcurrencyAndUpdaterTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var context: Context
    private lateinit var originalAbis: Array<String>

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences("plexoh_app_settings", Context.MODE_PRIVATE).edit().clear().commit()
        originalAbis = Build.SUPPORTED_ABIS
    }

    @After
    fun tearDown() {
        ReflectionHelpers.setStaticField(Build::class.java, "SUPPORTED_ABIS", originalAbis)
    }

    @Test
    fun preferencesAndLimiterClampConcurrentDownloadsToRangeOneToThree() = runTest {
        val prefs = PlexohPreferences(context)
        prefs.setMaxConcurrentDownloads(99)
        assertEquals(3, prefs.state.value.maxConcurrentDownloads)
        prefs.setMaxConcurrentDownloads(0)
        assertEquals(1, prefs.state.value.maxConcurrentDownloads)

        prefs.setMaxConcurrentDownloads(2)
        val limiter = DownloadConcurrencyLimiter(prefs)
        val inFlight = AtomicInteger(0)
        val maxObserved = AtomicInteger(0)

        val jobs = (1..4).map {
            async {
                limiter.withSlot {
                    val active = inFlight.incrementAndGet()
                    maxObserved.updateAndGet { prev -> maxOf(prev, active) }
                    delay(80)
                    inFlight.decrementAndGet()
                }
            }
        }
        jobs.forEach { it.await() }
        assertTrue(maxObserved.get() <= 2)
    }

    @Test
    fun appReleaseVersionComparesSemanticVersionsCorrectly() {
        assertTrue((AppReleaseVersion.compare("1.2.0", "1.0.0") ?: 0) > 0)
        assertEquals(0, AppReleaseVersion.compare("v1.0.0", "1.0.0"))
        assertTrue((AppReleaseVersion.compare("0.9.9", "1.0.0") ?: 0) < 0)
        assertNull(AppReleaseVersion.compare("1.0-beta", "1.0.0"))
    }

    @Test
    fun updaterSelectsArm64AssetRejectsUnsupportedAbiAndVerifiesSha256() = runTest {
        val server = MockWebServer()
        server.start()
        try {
            val apkBytes = createMinimalApkZip()
            val validSha = sha256Hex(apkBytes)
            // La app ya no tiene flavors: el asset esperado es móvil y los assets TV se rechazan.
            val expectedFlavor = "mobile"
            val otherFlavor = "tv"
            val expectedAssetName = "Plexoh-$expectedFlavor-1.4.2-arm64-v8a.apk"
            val releaseJson = """
                {
                  "tag_name": "v1.4.2",
                  "body": "Mejoras de estabilidad",
                  "html_url": "https://github.com/cdg3888/Plexoh-Update/releases/tag/v1.4.2",
                  "assets": [
                    {
                      "name": "$expectedAssetName",
                      "browser_download_url": "${server.url("/$expectedAssetName")}",
                      "size": ${apkBytes.size},
                      "digest": "sha256:$validSha"
                    }
                  ]
                }
            """.trimIndent()

            val manager = GitHubAppUpdateManager(
                context = context,
                baseHttpClient = OkHttpClient(),
                latestReleaseUrl = server.url("/releases/latest").toString(),
                allowedDownloadHosts = setOf(server.hostName),
                allowInsecureHttpForTest = true,
                availableBytesProvider = { 200L * 1024L * 1024L },
                installerLauncher = null
            )

            // Unsupported ABI rejected cleanly
            ReflectionHelpers.setStaticField(Build::class.java, "SUPPORTED_ABIS", arrayOf("armeabi-v7a"))
            server.enqueue(MockResponse().setBody(releaseJson))
            assertTrue(manager.checkForUpdate().isFailure)

            // arm64-v8a matched
            ReflectionHelpers.setStaticField(Build::class.java, "SUPPORTED_ABIS", arrayOf("arm64-v8a"))
            server.enqueue(MockResponse().setBody(releaseJson))
            val checkResult = manager.checkForUpdate()
            assertTrue(checkResult.isSuccess)
            val update = checkResult.getOrNull()
            assertNotNull(update)
            assertEquals("1.4.2", update!!.versionName)
            assertEquals(validSha, update.sha256)

            // A generic APK without an explicit supported ABI must not be selected.
            server.enqueue(
                MockResponse().setBody(
                    releaseJson.replace(expectedAssetName, "Plexoh-1.4.2.apk")
                )
            )
            assertTrue(manager.checkForUpdate().isFailure)

            // A TV-flavor asset must not be installed by the mobile flavor.
            server.enqueue(
                MockResponse().setBody(
                    releaseJson.replace(expectedAssetName, "Plexoh-$otherFlavor-1.4.2-arm64-v8a.apk")
                )
            )
            assertTrue(manager.checkForUpdate().isFailure)

            // Download & SHA-256 verification succeeds
            var installedFile: File? = null
            val installManager = GitHubAppUpdateManager(
                context = context,
                baseHttpClient = OkHttpClient(),
                latestReleaseUrl = server.url("/releases/latest").toString(),
                allowedDownloadHosts = setOf(server.hostName),
                allowInsecureHttpForTest = true,
                availableBytesProvider = { 200L * 1024L * 1024L },
                installerLauncher = { file -> installedFile = file }
            )
            server.enqueue(MockResponse().setBody(Buffer().write(apkBytes)))
            val downloadOk = installManager.downloadAndInstall(update)
            assertTrue(downloadOk.isSuccess)
            assertNotNull(installedFile)
            assertTrue(installedFile!!.exists())

            // A response whose byte count differs from the published asset size is rejected.
            server.enqueue(MockResponse().setBody(Buffer().write(apkBytes)))
            val badSizeUpdate = update.copy(assetSizeBytes = apkBytes.size.toLong() + 1L)
            assertTrue(installManager.downloadAndInstall(badSizeUpdate).isFailure)

            // Reject absurd metadata before free-space arithmetic can overflow.
            val absurdSizeUpdate = update.copy(assetSizeBytes = Long.MAX_VALUE)
            assertTrue(installManager.downloadAndInstall(absurdSizeUpdate).isFailure)

            // Corrupted checksum fails cleanly
            server.enqueue(MockResponse().setBody(Buffer().write(apkBytes)))
            val badHashUpdate: AppReleaseUpdate = update.copy(sha256 = "0".repeat(64))
            assertTrue(installManager.downloadAndInstall(badHashUpdate).isFailure)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun updaterRejectsUntrustedRedirectBeforeRequestingDestination() = runTest {
        val sourceServer = MockWebServer()
        val externalServer = MockWebServer()
        sourceServer.start()
        externalServer.start()
        try {
            sourceServer.enqueue(
                MockResponse()
                    .setResponseCode(302)
                    .addHeader(
                        "Location",
                        externalServer.url("/steal.apk").newBuilder().host("127.0.0.1").build().toString()
                    )
            )
            val manager = GitHubAppUpdateManager(
                context = context,
                baseHttpClient = OkHttpClient(),
                latestReleaseUrl = sourceServer.url("/api/latest").toString(),
                allowedDownloadHosts = setOf(sourceServer.hostName),
                allowInsecureHttpForTest = true,
                availableBytesProvider = { 200L * 1024L * 1024L },
                installerLauncher = { error("No debe abrir el instalador") }
            )
            val update = AppReleaseUpdate(
                versionName = "1.4.2",
                releaseNotes = "",
                apkUrl = sourceServer.url("/update.apk").toString(),
                sha256 = null,
                assetSizeBytes = 0L
            )

            val result = manager.downloadAndInstall(update)

            assertTrue("Debe rechazarse la redirección a un host externo", result.isFailure)
            assertEquals("La petición inicial es la única petición al servidor permitido", 1, sourceServer.requestCount)
            assertEquals("El host no permitido nunca debe recibir la solicitud", 0, externalServer.requestCount)
        } finally {
            sourceServer.shutdown()
            externalServer.shutdown()
        }
    }

    @Test
    fun updaterNeverTreatsReleaseHtmlAsApkWhenApiIsRateLimited() = runTest {
        val server = MockWebServer()
        server.start()
        try {
            for (status in listOf(403, 429)) {
                server.enqueue(MockResponse().setResponseCode(status).setBody("rate limited"))
                server.enqueue(
                    MockResponse()
                        .setResponseCode(302)
                        .addHeader("Location", server.url("/releases/tag/v9999.0.0").toString())
                )
                // Follow-up response for OkHttp's redirected request: this is HTML, never an APK.
                server.enqueue(MockResponse().setBody("<html>Release page</html>"))
                val manager = GitHubAppUpdateManager(
                    context = context,
                    baseHttpClient = OkHttpClient(),
                    latestReleaseUrl = server.url("/api/latest").toString(),
                    allowedDownloadHosts = setOf(server.hostName),
                    allowInsecureHttpForTest = true,
                    availableBytesProvider = { 200L * 1024L * 1024L },
                    installerLauncher = null,
                    latestReleasePageUrl = server.url("/releases/latest").toString()
                )

                val result = manager.checkForUpdate()
                assertTrue("HTTP $status must not yield an installable HTML URL", result.isFailure)
                assertTrue(result.exceptionOrNull()?.message.orEmpty().contains("APK"))
            }
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun appUpdateWorkerRetriesTransientFailureWithoutRecordingSuccessfulCheck() = runTest {
        val server = MockWebServer()
        server.start()
        try {
            server.enqueue(MockResponse().setResponseCode(500).setBody("temporary failure"))
            val preferences = PlexohPreferences(context)
            val manager = createWorkerTestUpdateManager(server)
            val worker = createTestUpdateWorker(manager, preferences)

            val result = worker.doWork()

            assertEquals(androidx.work.ListenableWorker.Result.retry(), result)
            assertEquals(0L, preferences.state.value.lastAppUpdateCheckMillis)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun appUpdateWorkerRecordsCheckWhenNoNewVersionIsAvailable() = runTest {
        val server = MockWebServer()
        server.start()
        try {
            server.enqueue(
                MockResponse().setBody("""{"tag_name":"v${BuildConfig.VERSION_NAME}"}""")
            )
            val preferences = PlexohPreferences(context)
            val manager = createWorkerTestUpdateManager(server)
            val worker = createTestUpdateWorker(manager, preferences)

            val result = worker.doWork()

            assertEquals(androidx.work.ListenableWorker.Result.success(), result)
            assertTrue(preferences.state.value.lastAppUpdateCheckMillis > 0L)
            assertEquals("", preferences.state.value.lastNotifiedAppVersion)
            assertEquals("", preferences.state.value.pendingAppUpdateToastVersion)
        } finally {
            server.shutdown()
        }
    }

    private fun createWorkerTestUpdateManager(server: MockWebServer): GitHubAppUpdateManager =
        GitHubAppUpdateManager(
            context = context,
            baseHttpClient = OkHttpClient(),
            latestReleaseUrl = server.url("/api/latest").toString(),
            allowedDownloadHosts = setOf(server.hostName),
            allowInsecureHttpForTest = true,
            availableBytesProvider = { 200L * 1024L * 1024L },
            installerLauncher = null,
            latestReleasePageUrl = server.url("/releases/latest").toString()
        )

    private fun createTestUpdateWorker(
        manager: GitHubAppUpdateManager,
        preferences: PlexohPreferences
    ): AppUpdateCheckWorker {
        val factory = object : androidx.work.WorkerFactory() {
            override fun createWorker(
                appContext: Context,
                workerClassName: String,
                workerParameters: androidx.work.WorkerParameters
            ): androidx.work.ListenableWorker? {
                if (workerClassName != AppUpdateCheckWorker::class.java.name) return null
                return AppUpdateCheckWorker(appContext, workerParameters, manager, preferences)
            }
        }
        return androidx.work.testing.TestListenableWorkerBuilder
            .from(context, AppUpdateCheckWorker::class.java)
            .setWorkerFactory(factory)
            .build()
    }

    private fun createMinimalApkZip(): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(ZipEntry("AndroidManifest.xml"))
            zos.write(byteArrayOf(0x03, 0x00, 0x08, 0x00))
            zos.closeEntry()
        }
        return baos.toByteArray()
    }

    private fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(Locale.ROOT, it.toInt() and 0xff) }
    }
}
