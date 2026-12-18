package com.cdgapp.plexoh.di

import android.content.Context
import android.media.MediaScannerConnection
import com.cdgapp.plexoh.domain.contracts.LibraryRepository
import com.cdgapp.plexoh.karaoke.domain.contracts.FfmpegBridge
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Module
@InstallIn(SingletonComponent::class)
object KaraokeBridgeModule {

    @Provides
    @Singleton
    fun provideFfmpegBridge(
        @ApplicationContext context: Context
    ): FfmpegBridge = object : FfmpegBridge {
        override suspend fun executeCommand(command: List<String>): Boolean = withContext(Dispatchers.IO) {
            runCatching {
                val nativeLibraryDir = context.applicationInfo.nativeLibraryDir
                val ffmpegBin = File(nativeLibraryDir, "libffmpeg.so")
                if (!ffmpegBin.isFile) {
                    android.util.Log.e("KaraokeFFmpeg", "libffmpeg.so not found at ${ffmpegBin.absolutePath}")
                    return@withContext false
                }
                val pb = ProcessBuilder(listOf(ffmpegBin.absolutePath) + command).redirectErrorStream(true)
                pb.environment().apply {
                    put(
                        "LD_LIBRARY_PATH",
                        listOf(nativeLibraryDir, context.noBackupFilesDir.absolutePath).joinToString(":")
                    )
                    put("TMPDIR", context.cacheDir.absolutePath)
                    put("HOME", context.noBackupFilesDir.absolutePath)
                }
                val process = pb.start()
                val logs = process.inputStream.bufferedReader().use { it.readText() }
                val exitCode = process.waitFor()
                if (exitCode != 0) {
                    android.util.Log.e("KaraokeFFmpeg", "FFmpeg failed with exit $exitCode: $logs")
                } else {
                    android.util.Log.i("KaraokeFFmpeg", "FFmpeg succeeded: ${logs.take(200)}")
                }
                exitCode == 0
            }.getOrElse { e ->
                android.util.Log.e("KaraokeFFmpeg", "Exception executing FFmpeg command", e)
                false
            }
        }

        override fun getNativeLibraryDir(): String {
            return context.applicationInfo.nativeLibraryDir
        }

        override fun getCacheDir(): File {
            return context.cacheDir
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
                MediaScannerConnection.scanFile(context, arrayOf(filePath), null, null)
                libraryRepository.verifyAndSyncLocalStorage(false)
            }
            Unit
        }
    }
}
