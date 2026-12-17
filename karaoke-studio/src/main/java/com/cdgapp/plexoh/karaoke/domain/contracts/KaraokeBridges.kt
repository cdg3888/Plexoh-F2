package com.cdgapp.plexoh.karaoke.domain.contracts

import java.io.File

interface FfmpegBridge {
    suspend fun executeCommand(command: List<String>): Boolean
    fun getNativeLibraryDir(): String
    fun getCacheDir(): File
}

interface MediaDownloaderBridge {
    suspend fun downloadUrlTo(url: String, destFile: File): Boolean
}

interface LibraryIndexerBridge {
    suspend fun indexNewFile(filePath: String, title: String, isInstrumental: Boolean, isKaraoke: Boolean)
}
