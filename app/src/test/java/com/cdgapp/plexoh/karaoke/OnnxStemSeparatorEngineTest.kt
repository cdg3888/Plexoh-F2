package com.cdgapp.plexoh.karaoke

import android.app.Application
import android.content.Context
import com.cdgapp.plexoh.karaoke.data.ai.OnnxStemSeparatorEngine
import com.cdgapp.plexoh.karaoke.domain.contracts.FfmpegBridge
import com.cdgapp.plexoh.karaoke.domain.contracts.FfmpegExecResult
import java.io.File
import java.io.RandomAccessFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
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
class OnnxStemSeparatorEngineTest {

    private lateinit var context: Context
    private lateinit var testCacheDir: File
    private lateinit var outputFile: File

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        testCacheDir = File(context.cacheDir, "onnx_engine_test").apply {
            deleteRecursively()
            mkdirs()
        }
        outputFile = File(testCacheDir, "final_inst.mp3")
        File(context.filesDir, "onnx_models").deleteRecursively()
    }

    @After
    fun tearDown() {
        testCacheDir.deleteRecursively()
        File(context.filesDir, "onnx_models").deleteRecursively()
    }

    @Test
    fun cancellationDuringSeparationSkipsFfmpegFallbackAndCleansTemps() {
        runBlocking {
            var shouldStop = false
            val bridge = FakeEngineFfmpegBridge(testCacheDir) { cmd ->
                // Simula que la conversión inicial a WAV termina pero inmediatamente llega cancelación
                shouldStop = true
                File(cmd.last()).writeBytes(ByteArray(512))
                FfmpegExecResult(success = true, output = "OK")
            }
            val engine = OnnxStemSeparatorEngine(context, bridge)

            var caughtCancellation = false
            try {
                engine.separateStems(
                    inputFilePath = "/tmp/input.mp3",
                    outputInstrumentalFile = outputFile,
                    exportFormat = "mp3",
                    shouldStop = { shouldStop }
                )
            } catch (_: CancellationException) {
                caughtCancellation = true
            }

            assertTrue("Debe propagar CancellationException sin ejecutar fallback", caughtCancellation)
            assertEquals("Solo debió ejecutarse el comando de conversión inicial", 1, bridge.executedCommands.size)
            assertFalse(outputFile.exists())
            assertTrue(
                "Los WAV temporales deben borrarse en finally",
                testCacheDir.listFiles().orEmpty().none { it.name.startsWith("stem_") }
            )
        }
    }

    @Test
    fun modelDownloadStopsImmediatelyWhenCancelledWithoutCreatingModelFile() {
        runBlocking {
            val modelsDir = File(context.filesDir, "onnx_models").apply { mkdirs() }
            val modelFile = File(modelsDir, "UVR-MDX-NET-Inst_HQ_3.onnx")
            val engine = OnnxStemSeparatorEngine(context, FakeEngineFfmpegBridge(testCacheDir))

            var caught = false
            try {
                engine.ensureModelDownloaded(shouldStop = { true })
            } catch (_: CancellationException) {
                caught = true
            }

            assertTrue(caught)
            assertFalse(modelFile.exists())
        }
    }

    @Test
    fun onnxFailureFallsBackToFfmpegCleanlyAndDeletesIntermediateWavs() {
        runBlocking {
            val modelsDir = File(context.filesDir, "onnx_models").apply { mkdirs() }
            val modelFile = File(modelsDir, "UVR-MDX-NET-Inst_HQ_3.onnx")
            RandomAccessFile(modelFile, "rw").use { it.setLength(20_000_001L) }

            val stages = mutableListOf<String>()
            val bridge = FakeEngineFfmpegBridge(testCacheDir) { cmd ->
                File(cmd.last()).writeBytes(ByteArray(512))
                FfmpegExecResult(success = true, output = "OK")
            }
            val engine = OnnxStemSeparatorEngine(context, bridge)

            val result = engine.separateStems(
                inputFilePath = "/tmp/input.wav",
                outputInstrumentalFile = outputFile,
                exportFormat = "mp3",
                shouldStop = { false },
                onProgress = { _, stage -> stages.add(stage) }
            )

            assertTrue(result.success)
            assertTrue(result.output.startsWith("FFmpeg-Fallback:"))
            assertEquals(3, bridge.executedCommands.size)
            assertTrue(outputFile.exists())
            assertTrue(bridge.diagnostics.isNotEmpty())
            assertTrue(stages.any { it.contains("FFmpeg", ignoreCase = true) })
            assertTrue(
                testCacheDir.listFiles().orEmpty().none { it.name.startsWith("stem_") }
            )
        }
    }

    @Test
    fun cancellationBeforeVideoMuxingSkipsFfmpegInvocation() {
        runBlocking {
            val bridge = FakeEngineFfmpegBridge(testCacheDir)
            val engine = OnnxStemSeparatorEngine(context, bridge)
            val outVideo = File(testCacheDir, "out_karaoke.mp4")

            var caught = false
            try {
                engine.createKaraokeVideo(
                    videoInputPath = "/tmp/video.mp4",
                    instrumentalAudioPath = "/tmp/inst.wav",
                    outputVideoFile = outVideo,
                    shouldStop = { true }
                )
            } catch (_: CancellationException) {
                caught = true
            }

            assertTrue(caught)
            assertTrue(bridge.executedCommands.isEmpty())
            assertFalse(outVideo.exists())
        }
    }

    private class FakeEngineFfmpegBridge(
        private val cacheDir: File,
        private val handler: (List<String>) -> FfmpegExecResult = { FfmpegExecResult(true, "OK") }
    ) : FfmpegBridge {
        val executedCommands = mutableListOf<List<String>>()
        val diagnostics = mutableListOf<String>()

        override suspend fun executeCommand(command: List<String>): FfmpegExecResult {
            executedCommands.add(command)
            return handler(command)
        }

        override fun getNativeLibraryDir(): String = "/system/lib64"

        override fun getCacheDir(): File = cacheDir

        override fun reportDiagnosticError(source: String, message: String, error: Throwable?) {
            diagnostics.add("$source:$message")
        }
    }
}
