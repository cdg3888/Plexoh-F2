package com.cdgapp.plexoh.karaoke.domain.contracts

import java.io.File

data class FfmpegExecResult(val success: Boolean, val output: String = "")

interface FfmpegBridge {
    suspend fun executeCommand(command: List<String>): FfmpegExecResult
    fun getNativeLibraryDir(): String
    fun getCacheDir(): File
    fun reportDiagnosticError(source: String, message: String, error: Throwable?) {}
}

interface MediaDownloaderBridge {
    suspend fun downloadUrlTo(url: String, destFile: File): Boolean
}

interface LibraryIndexerBridge {
    suspend fun indexNewFile(filePath: String, title: String, isInstrumental: Boolean, isKaraoke: Boolean)
}
