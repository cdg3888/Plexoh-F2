package com.cdgapp.plexoh.karaoke

import android.app.Application
import android.content.Context
import android.os.Looper
import android.util.Log
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import com.cdgapp.plexoh.karaoke.data.ai.OnnxStemSeparatorEngine
import com.cdgapp.plexoh.karaoke.data.worker.KaraokeEnqueueOutcome
import com.cdgapp.plexoh.karaoke.data.worker.KaraokeStudioWorker
import com.cdgapp.plexoh.karaoke.data.worker.KaraokeWorkScheduler
import com.cdgapp.plexoh.karaoke.domain.contracts.FfmpegBridge
import com.cdgapp.plexoh.karaoke.domain.contracts.FfmpegExecResult
import com.cdgapp.plexoh.karaoke.domain.contracts.LibraryIndexerBridge
import com.cdgapp.plexoh.karaoke.domain.contracts.MediaDownloaderBridge
import java.io.File
import java.io.RandomAccessFile
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.async
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = TestKaraokeApplication::class, sdk = [34])
class KaraokeStudioWorkerAndSchedulerTest {

    private lateinit var context: Context
    private lateinit var workManager: WorkManager
    private lateinit var sampleAudioFile: File

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        workManager = WorkManager.getInstance(context)
        runCatching {
            workManager.cancelAllWork().result.get()
            awaitAllKaraokeWorkFinished()
            workManager.pruneWork().result.get()
        }
        drainMainLooperIfNeeded()
        TestKaraokeEnvironment.reset(context)

        sampleAudioFile = File(context.cacheDir, "sample_track.mp3").apply {
            writeBytes(ByteArray(2048) { 0x2A })
        }
    }

    @After
    fun tearDown() {
        TestKaraokeEnvironment.ffmpegDelegate.releaseBlocker()
        runCatching {
            workManager.cancelAllWork().result.get()
            awaitAllKaraokeWorkFinished()
            workManager.pruneWork().result.get()
        }
        drainMainLooperIfNeeded()
        sampleAudioFile.delete()
    }

    @Test
    fun concurrentSameFileAndOperationReturnsTheRetainedWorkId() {
        runBlocking {
            TestKaraokeEnvironment.ffmpegDelegate.blockOnFirstCommand = true
            val startTogether = CompletableDeferred<Unit>()

            suspend fun enqueueConcurrently() = KaraokeWorkScheduler.enqueueOrObserveExisting(
                workManager = workManager,
                inputPath = sampleAudioFile.absolutePath,
                outputType = "instrumental",
                format = "flac",
                title = "Mi Cancion"
            )

            val first = async(Dispatchers.IO) {
                startTogether.await()
                enqueueConcurrently()
            }
            val second = async(Dispatchers.IO) {
                startTogether.await()
                enqueueConcurrently()
            }
            startTogether.complete(Unit)

            val results = listOf(first.await(), second.await())
            assertEquals(
                "Las dos llamadas deben observar el mismo trabajo único retenido",
                results[0].workId,
                results[1].workId
            )
            assertNotNull(results[0].workId)
            assertEquals(
                "Una sola llamada debe reportar que creó el trabajo",
                1,
                results.count { it.outcome == KaraokeEnqueueOutcome.ENQUEUED_NEW }
            )
            assertEquals(
                "La otra llamada debe reportar que ya existía un trabajo",
                1,
                results.count { it.outcome == KaraokeEnqueueOutcome.ALREADY_ACTIVE }
            )

            val retainedId = results.first().workId!!
            awaitWorkState(
                retainedId,
                setOf(WorkInfo.State.RUNNING, WorkInfo.State.ENQUEUED)
            )
            val activeUniqueWork = workManager.getWorkInfosForUniqueWork(results[0].uniqueWorkName).get()
                .filter { !it.state.isFinished }
            assertEquals("Debe existir una sola tarea activa para la operación", 1, activeUniqueWork.size)
            assertEquals(retainedId, activeUniqueWork.single().id)

            TestKaraokeEnvironment.ffmpegDelegate.releaseBlocker()
            awaitWorkState(
                retainedId,
                setOf(WorkInfo.State.SUCCEEDED, WorkInfo.State.FAILED, WorkInfo.State.CANCELLED)
            )
        }
    }

    @Test
    fun sameFileAndOperationDoesNotCreateDuplicateWorkWhenActive() {
        runBlocking {
            TestKaraokeEnvironment.ffmpegDelegate.blockOnFirstCommand = true

            val first = KaraokeWorkScheduler.enqueueOrObserveExisting(
                workManager = workManager,
                inputPath = sampleAudioFile.absolutePath,
                outputType = "instrumental",
                format = "flac",
                title = "Mi Cancion"
            )

            assertEquals(KaraokeEnqueueOutcome.ENQUEUED_NEW, first.outcome)
            assertNotNull(first.workId)

            val runningInfo = awaitWorkState(first.workId!!, setOf(WorkInfo.State.RUNNING))
            assertEquals(WorkInfo.State.RUNNING, runningInfo.state)

            // Simula volver a la pantalla o volver a elegir el mismo archivo/operación
            val second = KaraokeWorkScheduler.enqueueOrObserveExisting(
                workManager = workManager,
                inputPath = " ${sampleAudioFile.absolutePath} ",
                outputType = "INSTRUMENTAL",
                format = "FLAC",
                title = "Mi Cancion"
            )

            assertEquals(KaraokeEnqueueOutcome.ALREADY_ACTIVE, second.outcome)
            assertEquals(first.workId, second.workId)

            val allActive = workManager.getWorkInfosByTag(KaraokeStudioWorker.TAG_KARAOKE_WORK).get()
                .filter { !it.state.isFinished }
            assertEquals(1, allActive.size)

            TestKaraokeEnvironment.ffmpegDelegate.releaseBlocker()
            awaitWorkState(first.workId!!, setOf(WorkInfo.State.SUCCEEDED, WorkInfo.State.FAILED, WorkInfo.State.CANCELLED))
        }
    }

    @Test
    fun legitimateNewTasksForDifferentFormatOrFileAreAllowed() {
        runBlocking {
            TestKaraokeEnvironment.ffmpegDelegate.blockOnFirstCommand = true

            val instFlac = KaraokeWorkScheduler.enqueueOrObserveExisting(
                workManager = workManager,
                inputPath = sampleAudioFile.absolutePath,
                outputType = "instrumental",
                format = "flac",
                title = "Cancion A"
            )
            awaitWorkState(instFlac.workId!!, setOf(WorkInfo.State.RUNNING))

            val videoJob = KaraokeWorkScheduler.enqueueOrObserveExisting(
                workManager = workManager,
                inputPath = sampleAudioFile.absolutePath,
                outputType = "karaoke_video",
                format = "mp4",
                title = "Cancion A"
            )
            assertEquals(KaraokeEnqueueOutcome.ENQUEUED_NEW, videoJob.outcome)
            assertNotEquals(instFlac.workId, videoJob.workId)

            val otherFile = File(context.cacheDir, "other_track.mp3").apply { writeBytes(ByteArray(1024)) }
            try {
                val otherJob = KaraokeWorkScheduler.enqueueOrObserveExisting(
                    workManager = workManager,
                    inputPath = otherFile.absolutePath,
                    outputType = "instrumental",
                    format = "flac",
                    title = "Cancion B"
                )
                assertEquals(KaraokeEnqueueOutcome.ENQUEUED_NEW, otherJob.outcome)
                assertNotEquals(instFlac.workId, otherJob.workId)
            } finally {
                TestKaraokeEnvironment.ffmpegDelegate.releaseBlocker()
                otherFile.delete()
            }
        }
    }

    @Test
    fun cancellationStopsFfmpegAndCleansTemporaryFiles() {
        runBlocking {
            TestKaraokeEnvironment.ffmpegDelegate.suspendUntilCancelled = true

            val job = KaraokeWorkScheduler.enqueueOrObserveExisting(
                workManager = workManager,
                inputPath = sampleAudioFile.absolutePath,
                outputType = "instrumental",
                format = "wav",
                title = "Pista Cancelable"
            )
            assertEquals(KaraokeEnqueueOutcome.ENQUEUED_NEW, job.outcome)

            awaitWorkState(job.workId!!, setOf(WorkInfo.State.RUNNING))
            assertTrue(awaitDeferredTrue(TestKaraokeEnvironment.ffmpegDelegate.started))

            workManager.cancelWorkById(job.workId!!).result.get()

            val cancelledInfo = awaitWorkState(job.workId!!, setOf(WorkInfo.State.CANCELLED))
            assertEquals(WorkInfo.State.CANCELLED, cancelledInfo.state)
            awaitCondition(timeoutMs = 3_000L) {
                TestKaraokeEnvironment.ffmpegDelegate.wasCancelled && findTempLeftovers().isEmpty()
            }
            assertTrue(TestKaraokeEnvironment.ffmpegDelegate.wasCancelled)

            val leftovers = findTempLeftovers()
            assertTrue("No deben quedar temporales tras cancelar: $leftovers", leftovers.isEmpty())
        }
    }

    @Test
    fun failureRecordsSanitizedErrorAndMapsToUiStateWithoutRetrying() {
        runBlocking {
            TestKaraokeEnvironment.ffmpegDelegate.failWithOutput = "Invalid codec parameter"

            val job = KaraokeWorkScheduler.enqueueOrObserveExisting(
                workManager = workManager,
                inputPath = sampleAudioFile.absolutePath,
                outputType = "instrumental",
                format = "mp3",
                title = "Pista Con Error"
            )

            val failedInfo = awaitWorkState(job.workId!!, setOf(WorkInfo.State.FAILED))
            assertEquals(WorkInfo.State.FAILED, failedInfo.state)
            // WorkManager counts the initial execution as attempt 1; this verifies no retry occurred.
            assertEquals(1, failedInfo.runAttemptCount)

            val mapped = KaraokeWorkScheduler.mapWorkInfos(listOf(failedInfo)).single()
            assertEquals("Pista Con Error", mapped.title)
            assertTrue(mapped.errorMessage?.contains("Invalid codec parameter") == true)
            assertTrue(TestKaraokeEnvironment.ffmpegDelegate.diagnosticMessages.isNotEmpty())
            assertTrue(
                TestKaraokeEnvironment.ffmpegDelegate.diagnosticMessages.none {
                    it.contains(sampleAudioFile.absolutePath)
                }
            )
        }
    }

    @Test
    fun invalidOnnxTestModelFailsSafelyWithoutIndexingFakeOutput() {
        runBlocking {
            val job = KaraokeWorkScheduler.enqueueOrObserveExisting(
                workManager = workManager,
                inputPath = sampleAudioFile.absolutePath,
                outputType = "instrumental",
                format = "mp3",
                title = "Pista de Prueba"
            )

            val finishedInfo = awaitWorkState(
                job.workId!!,
                setOf(WorkInfo.State.SUCCEEDED, WorkInfo.State.FAILED, WorkInfo.State.CANCELLED)
            )
            assertEquals(
                "The deliberately invalid ONNX fixture must not be reported as successful AI separation",
                WorkInfo.State.FAILED,
                finishedInfo.state
            )
            assertTrue(finishedInfo.outputData.getString(KaraokeStudioWorker.KEY_ERROR).orEmpty().isNotBlank())
            assertTrue("Invalid ONNX output must not be indexed as a valid instrumental", TestKaraokeEnvironment.indexerDelegate.indexedFiles.isEmpty())
        }
    }

    @Test
    fun uniqueWorkNameIsDeterministicAndNormalizesVideoFormat() {
        val a = KaraokeStudioWorker.buildUniqueWorkName(" /storage/emulated/0/Music/song.mp3 ", "INSTRUMENTAL", "FLAC")
        val b = KaraokeStudioWorker.buildUniqueWorkName("/storage/emulated/0/Music/song.mp3", "instrumental", "flac")
        val c = KaraokeStudioWorker.buildUniqueWorkName("/storage/emulated/0/Music/song.mp3", "instrumental", "wav")
        val videoWav = KaraokeStudioWorker.buildUniqueWorkName("/storage/emulated/0/Music/song.mp3", "karaoke_video", "wav")
        val videoMp4 = KaraokeStudioWorker.buildUniqueWorkName("/storage/emulated/0/Music/song.mp3", "karaoke_video", "mp4")

        assertEquals(a, b)
        assertNotEquals(a, c)
        assertEquals(videoWav, videoMp4)
    }

    @Test
    fun failedRemoteDownloadFailsTerminallyWithoutLeakingPrivateUrl() {
        runBlocking {
            TestKaraokeEnvironment.downloaderDelegate.shouldFail = true
            val secretUrl = "https://private.example.com/audio.mp3?token=secret123"

            val job = KaraokeWorkScheduler.enqueueOrObserveExisting(
                workManager = workManager,
                inputPath = secretUrl,
                outputType = "instrumental",
                format = "mp3",
                title = "Pista Remota"
            )

            val failedInfo = awaitWorkState(job.workId!!, setOf(WorkInfo.State.FAILED))
            assertEquals(WorkInfo.State.FAILED, failedInfo.state)
            // WorkManager counts the initial execution as attempt 1; this verifies no retry occurred.
            assertEquals(1, failedInfo.runAttemptCount)

            val mapped = KaraokeWorkScheduler.mapWorkInfos(listOf(failedInfo)).single()
            assertTrue(mapped.errorMessage?.contains("descargar la pista remota") == true)
            assertTrue(TestKaraokeEnvironment.ffmpegDelegate.diagnosticMessages.isNotEmpty())
            assertTrue(
                TestKaraokeEnvironment.ffmpegDelegate.diagnosticMessages.none {
                    it.contains("private.example.com") || it.contains("secret123")
                }
            )
            val leftovers = TestKaraokeEnvironment.effectiveCacheDir(context).listFiles().orEmpty().filter {
                it.name.startsWith("karaoke_in_") || it.name.startsWith("karaoke_proc_")
            }
            assertTrue("No deben quedar temporales tras fallo de descarga: $leftovers", leftovers.isEmpty())
        }
    }

    private fun awaitWorkState(
        workId: java.util.UUID,
        targetStates: Set<WorkInfo.State>
    ): WorkInfo {
        val deadline = System.currentTimeMillis() + 10_000L
        var lastInfo: WorkInfo? = null
        while (System.currentTimeMillis() < deadline) {
            drainMainLooperIfNeeded()
            val info = workManager.getWorkInfoById(workId).get()
            if (info != null) {
                lastInfo = info
                if (info.state in targetStates) {
                    drainMainLooperIfNeeded()
                    return info
                }
                // Robolectric's WorkManager test scheduler can leave newly enqueued work
                // in ENQUEUED unless its test driver explicitly releases scheduling gates.
                // These calls are harmless for unconstrained work and make constraints/
                // initial-delay behavior deterministic instead of timing out at ENQUEUED.
                if (info.state == WorkInfo.State.ENQUEUED) {
                    runCatching {
                        WorkManagerTestInitHelper.getTestDriver(context)?.setAllConstraintsMet(workId)
                        WorkManagerTestInitHelper.getTestDriver(context)?.setInitialDelayMet(workId)
                    }
                    drainMainLooperIfNeeded()
                }
            }
            Thread.sleep(25L)
        }
        throw AssertionError("Timeout esperando estado $targetStates para $workId. Último estado: ${lastInfo?.state}")
    }

    private fun awaitDeferredTrue(
        deferred: CompletableDeferred<Boolean>,
        timeoutMs: Long = 10_000L
    ): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            drainMainLooperIfNeeded()
            if (deferred.isCompleted) {
                return runBlocking { deferred.await() }
            }
            Thread.sleep(15L)
        }
        return false
    }

    private fun awaitCondition(timeoutMs: Long = 3_000L, predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            drainMainLooperIfNeeded()
            if (predicate()) return
            Thread.sleep(20L)
        }
    }

    private fun awaitAllKaraokeWorkFinished(timeoutMs: Long = 3_000L) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            drainMainLooperIfNeeded()
            val active = runCatching {
                workManager.getWorkInfosByTag(KaraokeStudioWorker.TAG_KARAOKE_WORK).get()
                    .any { !it.state.isFinished }
            }.getOrDefault(false)
            if (!active) {
                drainMainLooperIfNeeded()
                return
            }
            Thread.sleep(20L)
        }
    }

    private fun findTempLeftovers(): List<File> {
        return TestKaraokeEnvironment.effectiveCacheDir(context).listFiles().orEmpty().filter {
            it.name.startsWith("karaoke_in_") ||
                it.name.startsWith("karaoke_proc_") ||
                it.name.startsWith("stem_input_") ||
                it.name.startsWith("stem_inst_")
        }
    }

    private fun drainMainLooperIfNeeded() {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            shadowOf(Looper.getMainLooper()).idle()
        }
    }
}

class TestKaraokeApplication :
    Application(),
    Configuration.Provider,
    KaraokeStudioWorker.KaraokeWorkerEntryPoint {

    override fun onCreate() {
        super.onCreate()
        WorkManagerTestInitHelper.initializeTestWorkManager(this, workManagerConfiguration)
    }

    override val workManagerConfiguration: Configuration by lazy {
        Configuration.Builder()
            .setMinimumLoggingLevel(Log.DEBUG)
            .setExecutor(Executors.newFixedThreadPool(2))
            .build()
    }

    override fun stemSeparatorEngine(): OnnxStemSeparatorEngine {
        TestKaraokeEnvironment.bindWorkerApplication(this)
        return OnnxStemSeparatorEngine(this, TestKaraokeEnvironment.ffmpegDelegate)
    }

    override fun libraryIndexerBridge(): LibraryIndexerBridge =
        TestKaraokeEnvironment.indexerDelegate

    override fun mediaDownloaderBridge(): MediaDownloaderBridge =
        TestKaraokeEnvironment.downloaderDelegate

    override fun ffmpegBridge(): FfmpegBridge = TestKaraokeEnvironment.ffmpegDelegate
}

object TestKaraokeEnvironment {
    @Volatile
    private var workerApp: Application? = null

    @Volatile
    var ffmpegDelegate = RecordingFfmpegBridge()

    @Volatile
    var indexerDelegate = RecordingIndexerBridge()

    @Volatile
    var downloaderDelegate = RecordingDownloaderBridge()

    fun bindWorkerApplication(app: Application) {
        if (workerApp == null) {
            workerApp = app
        }
        ensureDummyOnnxModel(app.filesDir)
    }

    fun effectiveCacheDir(fallbackContext: Context): File {
        return workerApp?.cacheDir ?: fallbackContext.cacheDir
    }

    fun reset(context: Context) {
        val cacheTarget = workerApp?.cacheDir ?: context.cacheDir
        val filesTarget = workerApp?.filesDir ?: context.filesDir
        ensureDummyOnnxModel(filesTarget)
        ffmpegDelegate = RecordingFfmpegBridge(cacheDirOverride = cacheTarget)
        indexerDelegate = RecordingIndexerBridge()
        downloaderDelegate = RecordingDownloaderBridge()
    }

    private fun ensureDummyOnnxModel(filesDir: File) {
        val modelsDir = File(filesDir, "onnx_models").apply { mkdirs() }
        val modelFile = File(modelsDir, "UVR-MDX-NET-Inst_HQ_3.onnx")
        if (!modelFile.exists() || modelFile.length() <= 20_000_000L) {
            RandomAccessFile(modelFile, "rw").use { raf ->
                raf.setLength(20_000_001L)
            }
        }
    }
}

class RecordingFfmpegBridge(
    private val cacheDirOverride: File? = null
) : FfmpegBridge {
    var blockOnFirstCommand: Boolean = false
    var suspendUntilCancelled: Boolean = false
    var failWithOutput: String? = null
    val diagnosticMessages = CopyOnWriteArrayList<String>()
    val commands = CopyOnWriteArrayList<List<String>>()
    val started = CompletableDeferred<Boolean>()

    @Volatile
    var wasCancelled: Boolean = false

    @Volatile
    private var gate: CompletableDeferred<Unit>? = CompletableDeferred()

    fun releaseBlocker() {
        gate?.complete(Unit)
    }

    override suspend fun executeCommand(command: List<String>): FfmpegExecResult {
        commands.add(command)
        started.complete(true)

        if (suspendUntilCancelled) {
            try {
                awaitCancellation()
            } catch (ce: CancellationException) {
                wasCancelled = true
                throw ce
            }
        }

        if (blockOnFirstCommand && commands.size == 1) {
            gate?.await()
        }

        failWithOutput?.let { errorOut ->
            return FfmpegExecResult(success = false, output = errorOut)
        }

        val outputPath = command.lastOrNull()
        if (!outputPath.isNullOrBlank()) {
            File(outputPath).apply {
                parentFile?.mkdirs()
                writeBytes(ByteArray(1024) { 0x11 })
            }
        }
        return FfmpegExecResult(success = true, output = "OK")
    }

    override fun getNativeLibraryDir(): String = "/system/lib64"

    override fun getCacheDir(): File =
        cacheDirOverride ?: File(System.getProperty("java.io.tmpdir") ?: ".")

    override fun reportDiagnosticError(source: String, message: String, error: Throwable?) {
        diagnosticMessages.add("$source: $message")
    }
}

class RecordingIndexerBridge : LibraryIndexerBridge {
    data class IndexedEntry(
        val filePath: String,
        val title: String,
        val isInstrumental: Boolean,
        val isKaraoke: Boolean
    )

    val indexedFiles = CopyOnWriteArrayList<IndexedEntry>()

    override suspend fun indexNewFile(
        filePath: String,
        title: String,
        isInstrumental: Boolean,
        isKaraoke: Boolean
    ) {
        indexedFiles.add(IndexedEntry(filePath, title, isInstrumental, isKaraoke))
    }
}

class RecordingDownloaderBridge : MediaDownloaderBridge {
    @Volatile
    var shouldFail: Boolean = false

    override suspend fun downloadUrlTo(url: String, destFile: File): Boolean {
        if (shouldFail) return false
        destFile.writeBytes(ByteArray(1024) { 0x33 })
        return true
    }
}
