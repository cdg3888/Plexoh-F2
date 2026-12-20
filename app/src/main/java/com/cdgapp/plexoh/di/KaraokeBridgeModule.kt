package com.cdgapp.plexoh.di

import android.content.Context
import android.media.MediaScannerConnection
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
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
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
                }
                val startedProcess = pb.start()
                process = startedProcess

                val recentLines = ArrayDeque<String>(80)
                val (exitCode, output) = suspendCancellableCoroutine<Pair<Int, String>> { continuation ->
                    continuation.invokeOnCancellation {
                        runCatching { startedProcess.destroyForcibly() }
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
                        start()
                    }
                }

                val ok = exitCode == 0
                if (!ok) {
                    android.util.Log.e("KaraokeFFmpeg", "FFmpeg exit $exitCode: $output")
                    DiagnosticLogger.record(
                        "KaraokeFFmpeg",
                        "FFmpeg falló con código $exitCode: ${output.takeLast(500)}",
                        RuntimeException("FFmpeg exit $exitCode")
                    )
                }
                FfmpegExecResult(success = ok, output = output)
            } catch (ce: CancellationException) {
                runCatching { process?.destroyForcibly() }
                throw ce
            } catch (t: Throwable) {
                runCatching { process?.destroyForcibly() }
                android.util.Log.e("KaraokeFFmpeg", "FFmpeg exception", t)
                DiagnosticLogger.record("KaraokeFFmpeg", "Excepción ejecutando FFmpeg", t)
                FfmpegExecResult(success = false, output = t.message ?: t.javaClass.simpleName)
            }
        }

        override fun getNativeLibraryDir(): String {
            return context.applicationInfo.nativeLibraryDir
        }

        override fun getCacheDir(): File {
            return context.cacheDir
        }

        override fun reportDiagnosticError(source: String, message: String, error: Throwable?) {
            DiagnosticLogger.record(source, message, error)
        }
    }

    @Provides
    @Singleton
    fun provideMediaDownloaderBridge(): MediaDownloaderBridge = object : MediaDownloaderBridge {
        override suspend fun downloadUrlTo(url: String, destFile: File): Boolean = withContext(Dispatchers.IO) {
            runCatching {
                val request = YoutubeDLRequest(url).apply {
                    addOption("-o", destFile.absolutePath)
                }
                val response = YoutubeDL.getInstance().execute(request)
                response != null && destFile.exists() && destFile.length() > 0L
            }.getOrDefault(false)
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
}
