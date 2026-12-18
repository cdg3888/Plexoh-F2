package com.cdgapp.plexoh.karaoke.data.worker

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.cdgapp.plexoh.karaoke.data.ai.OnnxStemSeparatorEngine
import com.cdgapp.plexoh.karaoke.domain.contracts.LibraryIndexerBridge
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class KaraokeStudioWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface KaraokeWorkerEntryPoint {
        fun stemSeparatorEngine(): OnnxStemSeparatorEngine
        fun libraryIndexerBridge(): LibraryIndexerBridge
    }

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val rawInputPath = inputData.getString(KEY_INPUT_PATH) ?: return@withContext Result.failure()
        val outputType = inputData.getString(KEY_OUTPUT_TYPE) ?: "instrumental"
        val format = inputData.getString(KEY_FORMAT) ?: "wav"
        val title = inputData.getString(KEY_TITLE)?.trim()?.ifBlank { "Audio Local" } ?: "Audio Local"

        val notifId = (System.currentTimeMillis() % 100000).toInt() + 4000
        showProgressNotification(
            notifId = notifId,
            title = if (outputType == "karaoke_video") "Creando Video Karaoke" else "Extrayendo Instrumental (${format.uppercase()})",
            text = "Procesando: $title",
            indeterminate = true,
            ongoing = true
        )

        val entryPoint = EntryPointAccessors.fromApplication(
            applicationContext,
            KaraokeWorkerEntryPoint::class.java
        )
        val engine = entryPoint.stemSeparatorEngine()
        val indexer = entryPoint.libraryIndexerBridge()

        var tempCopiedInput: File? = null
        try {
            val srcExt = rawInputPath.substringAfterLast('.', "").takeIf { it.isNotBlank() && it.length <= 8 } ?: "dat"
            val tempIn = File(applicationContext.cacheDir, "karaoke_in_${System.currentTimeMillis()}.$srcExt")
            if (rawInputPath.startsWith("content://")) {
                val uri = Uri.parse(rawInputPath)
                applicationContext.contentResolver.openInputStream(uri)?.use { input ->
                    tempIn.outputStream().use { output -> input.copyTo(output) }
                }
            } else {
                val srcFile = File(rawInputPath.removePrefix("file://"))
                if (srcFile.exists()) {
                    srcFile.copyTo(tempIn, overwrite = true)
                }
            }
            if (!tempIn.exists() || tempIn.length() == 0L) {
                showProgressNotification(notifId, "Error en Estudio Karaoke", "No se pudo leer el archivo seleccionado.", false, false)
                return@withContext Result.failure()
            }
            tempCopiedInput = tempIn
            val resolvedInputPath = tempIn.absolutePath

            val subfolderName = if (outputType == "karaoke_video") "Plexoh/Karaoke" else "Plexoh/Instrumental"
            val safeTitle = title.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim()
            val ext = if (outputType == "karaoke_video") "mp4" else format.lowercase()
            val finalFileName = if (outputType == "karaoke_video") {
                "$safeTitle + karaoke.$ext"
            } else {
                "$safeTitle + instr.$ext"
            }
            val tempOutputFile = File(applicationContext.cacheDir, "karaoke_proc_${System.currentTimeMillis()}.$ext")

            var lastErrorOutput = ""
            val success = if (outputType == "karaoke_video") {
                val tempInst = File(applicationContext.cacheDir, "temp_inst_${System.currentTimeMillis()}.wav")
                val sepRes = engine.separateStems(resolvedInputPath, tempInst, "wav")
                lastErrorOutput = sepRes.output
                if (sepRes.success) {
                    val vidRes = engine.createKaraokeVideo(resolvedInputPath, tempInst.absolutePath, tempOutputFile)
                    lastErrorOutput = vidRes.output
                    tempInst.delete()
                    vidRes.success
                } else {
                    false
                }
            } else {
                val sepRes = engine.separateStems(resolvedInputPath, tempOutputFile, format)
                lastErrorOutput = sepRes.output
                sepRes.success
            }

            if (success && tempOutputFile.exists() && tempOutputFile.length() > 0L) {
                val publishedFile = publishToPublicDownloads(applicationContext, tempOutputFile, subfolderName, finalFileName)
                tempOutputFile.delete()

                val displayTitle = if (outputType == "karaoke_video") {
                    "$safeTitle + karaoke"
                } else {
                    "$safeTitle + instr"
                }
                indexer.indexNewFile(
                    filePath = publishedFile.absolutePath,
                    title = displayTitle,
                    isInstrumental = outputType != "karaoke_video",
                    isKaraoke = outputType == "karaoke_video"
                )
                showProgressNotification(
                    notifId = notifId,
                    title = if (outputType == "karaoke_video") "Video Karaoke listo" else "Instrumental listo",
                    text = "Guardado en Download/$subfolderName/$finalFileName",
                    indeterminate = false,
                    ongoing = false
                )
                Result.success(workDataOf(KEY_OUTPUT_PATH to publishedFile.absolutePath))
            } else {
                tempOutputFile.delete()
                val errorLines = lastErrorOutput.lineSequence().filter { it.isNotBlank() }.takeLast(2).joinToString("\n").ifBlank { "Error desconocido de FFmpeg" }
                showProgressNotification(
                    notifId = notifId,
                    title = "Falló el proceso de Karaoke",
                    text = errorLines,
                    indeterminate = false,
                    ongoing = false
                )
                Result.failure()
            }
        } catch (e: Exception) {
            showProgressNotification(
                notifId = notifId,
                title = "Error en Estudio Karaoke",
                text = e.message ?: "Error inesperado al procesar $title",
                indeterminate = false,
                ongoing = false
            )
            Result.failure()
        } finally {
            tempCopiedInput?.delete()
        }
    }

    private fun showProgressNotification(
        notifId: Int,
        title: String,
        text: String,
        indeterminate: Boolean,
        ongoing: Boolean
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Estudio Karaoke e Instrumental",
                NotificationManager.IMPORTANCE_LOW
            )
            manager.createNotificationChannel(channel)
        }
        val builder = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setOngoing(ongoing)
            .setAutoCancel(!ongoing)
        if (indeterminate) {
            builder.setProgress(0, 0, true)
        }
        manager.notify(notifId, builder.build())
    }

    private fun publishToPublicDownloads(context: Context, sourceFile: File, subfolder: String, targetFileName: String): File {
        val mimeType = when (targetFileName.substringAfterLast('.').lowercase()) {
            "mp4" -> "video/mp4"
            "mp3" -> "audio/mpeg"
            "flac" -> "audio/flac"
            "wav" -> "audio/wav"
            else -> "application/octet-stream"
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = android.content.ContentValues().apply {
                put(android.provider.MediaStore.Downloads.DISPLAY_NAME, targetFileName)
                put(android.provider.MediaStore.Downloads.MIME_TYPE, mimeType)
                put(android.provider.MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/$subfolder")
                put(android.provider.MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            if (uri != null) {
                runCatching {
                    resolver.openOutputStream(uri)?.use { out ->
                        sourceFile.inputStream().use { input -> input.copyTo(out) }
                    }
                    values.clear()
                    values.put(android.provider.MediaStore.Downloads.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                    
                    // Resolve absolute path or return file representation pointing to the destination
                    val publicDir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), subfolder)
                    return File(publicDir, targetFileName)
                }.onFailure {
                    runCatching { resolver.delete(uri, null, null) }
                }
            }
        }

        val publicDir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), subfolder).apply { mkdirs() }
        val destFile = File(publicDir, targetFileName)
        runCatching {
            sourceFile.copyTo(destFile, overwrite = true)
            android.media.MediaScannerConnection.scanFile(context, arrayOf(destFile.absolutePath), null, null)
            return destFile
        }

        val fallbackDir = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.cacheDir, subfolder).apply { mkdirs() }
        val fallbackFile = File(fallbackDir, targetFileName)
        sourceFile.copyTo(fallbackFile, overwrite = true)
        return fallbackFile
    }

    companion object {
        const val CHANNEL_ID = "plexoh_karaoke_channel"
        const val TAG_KARAOKE_WORK = "plexoh_karaoke_work"
        const val KEY_INPUT_PATH = "key_input_path"
        const val KEY_OUTPUT_TYPE = "key_output_type"
        const val KEY_FORMAT = "key_format"
        const val KEY_TITLE = "key_title"
        const val KEY_OUTPUT_PATH = "key_output_path"
    }
}
