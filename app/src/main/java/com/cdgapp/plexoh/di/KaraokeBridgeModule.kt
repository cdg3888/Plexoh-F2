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
        override suspend fun executeCommand(command: List<String>): com.cdgapp.plexoh.karaoke.domain.contracts.FfmpegExecResult = withContext(Dispatchers.IO) {
            runCatching {
                com.yausername.youtubedl_android.YoutubeDL.getInstance().init(context)
                com.yausername.ffmpeg.FFmpeg.getInstance().init(context)
                val request = com.yausername.ffmpeg.FFmpegExecuteRequest(command.toTypedArray())
                val response = com.yausername.ffmpeg.FFmpeg.getInstance().execute(request)
                val ok = response.exitCode == 0
                if (!ok) {
                    android.util.Log.e("KaraokeFFmpeg", "FFmpeg exit ${response.exitCode}: ${response.out}")
                }
                com.cdgapp.plexoh.karaoke.domain.contracts.FfmpegExecResult(success = ok, output = response.out.orEmpty())
            }.getOrElse { e ->
                android.util.Log.e("KaraokeFFmpeg", "FFmpeg exception", e)
                com.cdgapp.plexoh.karaoke.domain.contracts.FfmpegExecResult(success = false, output = e.message ?: e.javaClass.simpleName)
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
