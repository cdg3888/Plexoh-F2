package com.cdgapp.plexoh.di

import android.content.Context
import android.media.MediaScannerConnection
import android.os.Build
import com.cdgapp.plexoh.data.diagnostics.DiagnosticLogger
import com.cdgapp.plexoh.domain.contracts.LibraryRepository
import com.cdgapp.plexoh.karaoke.domain.contracts.FfmpegBridge
import com.cdgapp.plexoh.karaoke.domain.contracts.FfmpegExecResult
import com.cdgapp.plexoh.karaoke.domain.contracts.LibraryIndexerBridge
import com.cdgapp.plexoh.karaoke.domain.contracts.MediaDownloaderBridge
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

@Module
@InstallIn(SingletonComponent::class)
object KaraokeBridgeModule {

    @Provides
    @Singleton
    fun provideFfmpegBridge(
        @ApplicationContext context: Context
    ): FfmpegBridge = object : FfmpegBridge {
        override suspend fun executeCommand(command: List<String>): FfmpegExecResult = withContext(Dispatchers.IO) {
            var process: Process? = null
            try {
                com.yausername.youtubedl_android.YoutubeDL.getInstance().init(context)
                com.yausername.ffmpeg.FFmpeg.getInstance().init(context)

                val nativeDir = context.applicationInfo.nativeLibraryDir
                val ffmpegPkgLib = File(context.noBackupFilesDir, "youtubedl-android/packages/ffmpeg/usr/lib").absolutePath
                val pythonPkgLib = File(context.noBackupFilesDir, "youtubedl-android/packages/python/usr/lib").absolutePath
                val ffmpegBin = File(nativeDir, "libffmpeg.so")

                val fullArgs = listOf(ffmpegBin.absolutePath) + command
                val pb = ProcessBuilder(fullArgs).apply {
                    redirectErrorStream(true)
                    val env = environment()
                    val existingLd = env["LD_LIBRARY_PATH"].orEmpty()
                    env["LD_LIBRARY_PATH"] = listOf(nativeDir, ffmpegPkgLib, pythonPkgLib, existingLd)
                        .filter { it.isNotBlank() }
                        .joinToString(":")
                    env["TMPDIR"] = context.cacheDir.absolutePath
                }
                val startedProcess = pb.start()
                process = startedProcess

                val recentLines = ArrayDeque<String>(80)
                val runnerRef = AtomicReference<Thread?>(null)
                val (exitCode, output) = suspendCancellableCoroutine<Pair<Int, String>> { continuation ->
                    continuation.invokeOnCancellation {
                        runCatching { startedProcess.destroyCompat() }
                        runCatching { runnerRef.get()?.interrupt() }
                    }
                    val runner = Thread {
                        try {
                            startedProcess.inputStream.bufferedReader().use { reader ->
                                var line = reader.readLine()
                                while (line != null) {
                                    if (recentLines.size >= 80) {
                                        recentLines.removeFirst()
                                    }
                                    recentLines.addLast(line)
                                    line = reader.readLine()
                                }
                            }
                            val code = startedProcess.waitFor()
                            if (continuation.isActive) {
                                continuation.resume(code to recentLines.joinToString("\n"))
                            }
                        } catch (t: Throwable) {
                            if (continuation.isActive) {
                                continuation.resume(-1 to (t.message ?: t.javaClass.simpleName))
                            }
                        }
                    }.apply {
                        isDaemon = true
                        name = "plexoh-ffmpeg-exec"
                    }
                    runnerRef.set(runner)
                    if (continuation.isActive) {
                        runner.start()
                    } else {
                        runCatching { startedProcess.destroyCompat() }
                    }
                }

                val sanitizedOutput = sanitizeDiagnosticOutput(output)
                val ok = exitCode == 0
                if (!ok) {
                    android.util.Log.e("KaraokeFFmpeg", "FFmpeg exit $exitCode: $sanitizedOutput")
                    DiagnosticLogger.record(
                        "KaraokeFFmpeg",
                        "FFmpeg falló con código $exitCode: ${sanitizedOutput.takeLast(500)}",
                        RuntimeException("FFmpeg exit $exitCode")
                    )
                }
                FfmpegExecResult(success = ok, output = sanitizedOutput)
            } catch (ce: CancellationException) {
                runCatching {
                    process?.destroyCompat()
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        process?.waitFor(1500, TimeUnit.MILLISECONDS)
                    }
                }
                throw ce
            } catch (t: Throwable) {
                runCatching {
                    process?.destroyCompat()
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        process?.waitFor(1500, TimeUnit.MILLISECONDS)
                    }
                }
                android.util.Log.e("KaraokeFFmpeg", "FFmpeg exception (${t.javaClass.simpleName})")
                DiagnosticLogger.record("KaraokeFFmpeg", "Excepción ejecutando FFmpeg (${t.javaClass.simpleName})", t)
                FfmpegExecResult(success = false, output = sanitizeDiagnosticOutput(t.message ?: t.javaClass.simpleName))
            }
        }

        override fun getNativeLibraryDir(): String {
            return context.applicationInfo.nativeLibraryDir
        }

        override fun getCacheDir(): File {
            return context.cacheDir
        }

        override fun reportDiagnosticError(source: String, message: String, error: Throwable?) {
            DiagnosticLogger.record(source, sanitizeDiagnosticOutput(message), error)
        }
    }

    @Provides
    @Singleton
    fun provideMediaDownloaderBridge(
        @ApplicationContext context: Context
    ): MediaDownloaderBridge = object : MediaDownloaderBridge {
        override suspend fun downloadUrlTo(url: String, destFile: File): Boolean = withContext(Dispatchers.IO) {
            coroutineContext.ensureActive()
            val cleanUrl = url.trim()
            if (!cleanUrl.startsWith("http://", ignoreCase = true) &&
                !cleanUrl.startsWith("https://", ignoreCase = true)
            ) {
                return@withContext false
            }
            val processId = "karaoke_dl_${UUID.randomUUID()}"
            val cancelHandle = coroutineContext[Job]?.invokeOnCompletion { cause ->
                if (cause != null) {
                    runCatching { YoutubeDL.getInstance().destroyProcessById(processId) }
                }
            }
            try {
                YoutubeDL.getInstance().init(context)
                destFile.parentFile?.mkdirs()
                val request = YoutubeDLRequest(cleanUrl).apply {
                    addOption("--no-playlist")
                    addOption("--no-part")
                    addOption("--force-overwrites")
                    addOption("-o", destFile.absolutePath)
                }
                val response = YoutubeDL.getInstance().execute(request, processId)
                coroutineContext.ensureActive()
                response != null && destFile.exists() && destFile.length() > 0L
            } catch (ce: CancellationException) {
                runCatching { YoutubeDL.getInstance().destroyProcessById(processId) }
                runCatching { destFile.delete() }
                throw ce
            } catch (t: Throwable) {
                runCatching { destFile.delete() }
                DiagnosticLogger.record(
                    "KaraokeDownloader",
                    "Falló descarga remota de pista (${t.javaClass.simpleName})",
                    t
                )
                false
            } finally {
                cancelHandle?.dispose()
            }
        }
    }

    @Provides
    @Singleton
    fun provideLibraryIndexerBridge(
        @ApplicationContext context: Context,
        libraryRepository: LibraryRepository
    ): LibraryIndexerBridge = object : LibraryIndexerBridge {
        override suspend fun indexNewFile(
            filePath: String,
            title: String,
            isInstrumental: Boolean,
            isKaraoke: Boolean
        ): Unit = withContext(Dispatchers.IO) {
            runCatching {
                if (!filePath.startsWith("content://", ignoreCase = true)) {
                    MediaScannerConnection.scanFile(context, arrayOf(filePath), null, null)
                }
                libraryRepository.verifyAndSyncLocalStorage(false)
            }
            Unit
        }
    }

    private fun sanitizeDiagnosticOutput(raw: String): String {
        return raw
            .replace(Regex("""(https?|content|file)://\S+""", RegexOption.IGNORE_CASE), "[uri]")
            .replace(Regex("""/(?:storage|sdcard|data|mnt)/\S+"""), "[path]")
    }
}


private fun Process.destroyCompat() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        destroyForcibly()
    } else {
        destroy()
    }
}
