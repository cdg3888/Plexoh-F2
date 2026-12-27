package com.cdgapp.plexoh.karaoke.data.worker

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.Environment
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.cdgapp.plexoh.karaoke.data.ai.OnnxStemSeparatorEngine
import com.cdgapp.plexoh.karaoke.data.ai.sanitizeKaraokeDiagnosticText
import com.cdgapp.plexoh.karaoke.domain.contracts.FfmpegBridge
import com.cdgapp.plexoh.karaoke.domain.contracts.LibraryIndexerBridge
import com.cdgapp.plexoh.karaoke.domain.contracts.MediaDownloaderBridge
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.io.File
import java.security.MessageDigest
import java.util.Locale
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.ensureActive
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
        fun mediaDownloaderBridge(): MediaDownloaderBridge
        fun ffmpegBridge(): FfmpegBridge
    }

    private val notifId: Int by lazy {
        (id.hashCode() and 0x7fffffff).coerceAtLeast(4001)
    }

    override suspend fun getForegroundInfo(): ForegroundInfo {
        val outputType = inputData.getString(KEY_OUTPUT_TYPE) ?: "instrumental"
        val format = inputData.getString(KEY_FORMAT) ?: "wav"
        val title = inputData.getString(KEY_TITLE)?.trim()?.ifBlank { "Audio Local" } ?: "Audio Local"
        val notificationTitle = if (outputType == "karaoke_video") {
            "Creando Video Karaoke"
        } else {
            "Extrayendo Instrumental (${format.uppercase()})"
        }
        return createForegroundInfo(notifId, notificationTitle, "Procesando: $title", progress = 0)
    }

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val outputType = inputData.getString(KEY_OUTPUT_TYPE) ?: "instrumental"
        val format = inputData.getString(KEY_FORMAT) ?: "wav"
        val title = inputData.getString(KEY_TITLE)?.trim()?.ifBlank { "Audio Local" } ?: "Audio Local"
        val rawInputPath = inputData.getString(KEY_INPUT_PATH)?.trim()
        if (rawInputPath.isNullOrBlank()) {
            return@withContext Result.failure(
                workDataOf(KEY_ERROR to "Ruta de entrada inválida.", KEY_TITLE to title)
            )
        }

        val entryPoint = (applicationContext as? KaraokeWorkerEntryPoint)
            ?: EntryPointAccessors.fromApplication(
                applicationContext,
                KaraokeWorkerEntryPoint::class.java
            )
        val engine = entryPoint.stemSeparatorEngine()
        val indexer = entryPoint.libraryIndexerBridge()
        val downloader = entryPoint.mediaDownloaderBridge()
        val ffmpegBridge = entryPoint.ffmpegBridge()

        if (runAttemptCount >= 1) {
            val msg = "El proceso anterior se interrumpió al cerrarse la aplicación. Puedes iniciarlo nuevamente."
            android.util.Log.w("KaraokeWorker", "Abortando re-ejecución automática (attempt=$runAttemptCount, type=$outputType, fmt=$format)")
            ffmpegBridge.reportDiagnosticError(
                "KaraokeWorker",
                "Trabajo interrumpido previamente por cierre del proceso (type=$outputType, fmt=$format, attempt=$runAttemptCount)",
                null
            )
            showProgressNotification(
                notifId = notifId,
                title = "Proceso de Karaoke interrumpido",
                text = msg,
                indeterminate = false,
                ongoing = false
            )
            return@withContext Result.failure(workDataOf(KEY_ERROR to msg, KEY_TITLE to title))
        }

        val notificationTitle = if (outputType == "karaoke_video") {
            "Creando Video Karaoke"
        } else {
            "Extrayendo Instrumental (${format.uppercase()})"
        }
        val notificationText = "Procesando: $title"

        var lastStage = "Iniciando..."
        var lastProgressReported = -1
        var lastProgressNotifyMs = 0L
        var lastDiagnosticPublishMs = 0L
        fun applyStageNotification(pct: Int, stage: String): Boolean {
            val clamped = pct.coerceIn(0, 100)
            val now = System.currentTimeMillis()
            val stageChanged = stage != lastStage
            if ((clamped != lastProgressReported || stageChanged) &&
                (clamped - lastProgressReported >= 4 || stageChanged || now - lastProgressNotifyMs >= 1_200L || clamped >= 95)
            ) {
                lastProgressReported = clamped
                lastStage = stage
                lastProgressNotifyMs = now
                showProgressNotification(
                    notifId = notifId,
                    title = notificationTitle,
                    text = "$title • $stage",
                    indeterminate = clamped <= 0,
                    ongoing = true,
                    progress = clamped
                )
                return true
            }
            return false
        }

        suspend fun reportStage(pct: Int, stage: String) {
            val clamped = pct.coerceIn(0, 100)
            if (applyStageNotification(clamped, stage)) {
                setProgress(
                    workDataOf(
                        KEY_PROGRESS to clamped,
                        KEY_STAGE to stage,
                        KEY_TITLE to title
                    )
                )
            }
        }

        fun reportStageAsync(pct: Int, stage: String) {
            val clamped = pct.coerceIn(0, 100)
            if (applyStageNotification(clamped, stage)) {
                setProgressAsync(
                    workDataOf(
                        KEY_PROGRESS to clamped,
                        KEY_STAGE to stage,
                        KEY_TITLE to title
                    )
                )
            }
        }

        // Publish snapshots while ONNX is still running; otherwise a multi-hour job
        // would leave the report invisible in public Downloads until it finishes.
        fun maybePublishDiagnosticReport() {
            val now = System.currentTimeMillis()
            if (lastDiagnosticPublishMs == 0L || now - lastDiagnosticPublishMs >= 30_000L) {
                lastDiagnosticPublishMs = now
                runCatching { publishDiagnosticReport() }
            }
        }

        var tempCopiedInput: File? = null
        var tempOutputFile: File? = null
        var tempInst: File? = null

        try {
            try {
                val foregroundInfo = createForegroundInfo(notifId, notificationTitle, notificationText, progress = 0)
                setForeground(foregroundInfo)
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                val msg = "No se pudo iniciar el servicio en primer plano; se canceló el procesamiento para evitar interrupciones."
                android.util.Log.e(
                    "KaraokeWorker",
                    "No se pudo iniciar ForegroundService; se cancela el procesamiento (${t.javaClass.simpleName})"
                )
                runCatching {
                    ffmpegBridge.reportDiagnosticError(
                        "KaraokeWorker",
                        "setForeground falló; procesamiento cancelado (${t.javaClass.simpleName})",
                        null
                    )
                }
                runCatching {
                    showProgressNotification(
                        notifId = notifId,
                        title = "No se pudo iniciar Karaoke",
                        text = msg,
                        indeterminate = false,
                        ongoing = false
                    )
                }
                return@withContext Result.failure(workDataOf(KEY_ERROR to msg, KEY_TITLE to title))
            }

            if (isStopped) {
                throw CancellationException("Trabajo detenido antes de iniciar")
            }

            reportStage(2, "Preparando archivo...")
            val uniqueSuffix = "${System.currentTimeMillis()}_${id.toString().take(8)}"
            val srcExt = rawInputPath.substringBefore('?').substringAfterLast('.', "")
                .takeIf { it.isNotBlank() && it.length <= 8 && it.all(Char::isLetterOrDigit) } ?: "dat"
            val tempIn = File(applicationContext.cacheDir, "karaoke_in_$uniqueSuffix.$srcExt")
            tempCopiedInput = tempIn
            val isRemoteInput = rawInputPath.startsWith("http://", ignoreCase = true) ||
                rawInputPath.startsWith("https://", ignoreCase = true)

            when {
                rawInputPath.startsWith("content://", ignoreCase = true) -> {
                    val uri = Uri.parse(rawInputPath)
                    applicationContext.contentResolver.openInputStream(uri)?.use { input ->
                        tempIn.outputStream().use { output -> input.copyTo(output) }
                    }
                }
                isRemoteInput -> {
                    reportStage(5, "Descargando pista para estudio...")
                    val downloaded = downloader.downloadUrlTo(rawInputPath, tempIn)
                    if (!downloaded) {
                        runCatching { tempIn.delete() }
                    }
                }
                else -> {
                    val srcFile = File(rawInputPath.removePrefix("file://"))
                    if (srcFile.exists()) {
                        srcFile.copyTo(tempIn, overwrite = true)
                    }
                }
            }

            coroutineContext.ensureActive()
            if (isStopped) throw CancellationException("Cancelado durante preparación")

            if (!tempIn.exists() || tempIn.length() == 0L) {
                val msg = if (isRemoteInput) {
                    "No se pudo descargar la pista remota para Karaoke."
                } else {
                    "No se pudo leer el archivo seleccionado."
                }
                ffmpegBridge.reportDiagnosticError(
                    "KaraokeWorker",
                    "Entrada inválida o descarga fallida (remote=$isRemoteInput, type=$outputType, fmt=$format)",
                    null
                )
                showProgressNotification(notifId, "Error en Estudio Karaoke", msg, false, false)
                return@withContext Result.failure(workDataOf(KEY_ERROR to msg, KEY_TITLE to title))
            }

            val resolvedInputPath = tempIn.absolutePath
            val subfolderName = if (outputType == "karaoke_video") "Plexoh/Karaoke" else "Plexoh/Instrumental"
            val safeTitle = title.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().ifBlank { "Audio" }
            val ext = if (outputType == "karaoke_video") "mp4" else format.lowercase(Locale.ROOT)
            val finalFileName = if (outputType == "karaoke_video") {
                "$safeTitle + karaoke.$ext"
            } else {
                "$safeTitle + instr.$ext"
            }
            tempOutputFile = File(applicationContext.cacheDir, "karaoke_proc_$uniqueSuffix.$ext")

            var lastErrorOutput = ""
            val success = if (outputType == "karaoke_video") {
                val instFile = File(applicationContext.cacheDir, "temp_inst_$uniqueSuffix.wav")
                tempInst = instFile
                val sepRes = engine.separateStems(
                    inputFilePath = resolvedInputPath,
                    outputInstrumentalFile = instFile,
                    exportFormat = "wav",
                    shouldStop = { isStopped },
                    onProgress = { pct, stage ->
                        val scaled = (pct * 0.8f).toInt().coerceIn(5, 80)
                        reportStageAsync(scaled, stage)
                        maybePublishDiagnosticReport()
                    }
                )
                publishDiagnosticReport()
                lastErrorOutput = sepRes.output
                if (sepRes.success && !isStopped) {
                    reportStage(85, "Combinando video karaoke...")
                    val vidRes = engine.createKaraokeVideo(
                        videoInputPath = resolvedInputPath,
                        instrumentalAudioPath = instFile.absolutePath,
                        outputVideoFile = tempOutputFile,
                        shouldStop = { isStopped }
                    )
                    lastErrorOutput = vidRes.output
                    vidRes.success
                } else {
                    false
                }
            } else {
                val sepRes = engine.separateStems(
                    inputFilePath = resolvedInputPath,
                    outputInstrumentalFile = tempOutputFile,
                    exportFormat = format,
                    shouldStop = { isStopped },
                    onProgress = { pct, stage ->
                        reportStageAsync(pct, stage)
                        maybePublishDiagnosticReport()
                    }
                )
                publishDiagnosticReport()
                lastErrorOutput = sepRes.output
                sepRes.success
            }

            coroutineContext.ensureActive()
            if (isStopped) throw CancellationException("Cancelado tras procesamiento")

            if (success && tempOutputFile.exists() && tempOutputFile.length() > 0L) {
                reportStage(95, "Guardando en Descargas...")
                val publishedPathOrUri = publishToPublicDownloads(applicationContext, tempOutputFile, subfolderName, finalFileName)
                tempOutputFile.delete()

                val displayTitle = if (outputType == "karaoke_video") {
                    "$safeTitle + karaoke"
                } else {
                    "$safeTitle + instr"
                }
                indexer.indexNewFile(
                    filePath = publishedPathOrUri,
                    title = displayTitle,
                    isInstrumental = outputType != "karaoke_video",
                    isKaraoke = outputType == "karaoke_video"
                )
                setProgress(workDataOf(KEY_PROGRESS to 100, KEY_STAGE to "Completado", KEY_TITLE to title))
                showProgressNotification(
                    notifId = notifId,
                    title = if (outputType == "karaoke_video") "Video Karaoke listo" else "Instrumental listo",
                    text = "Listo (${sanitizeKaraokeDiagnosticText(lastErrorOutput).take(60)}): $title",
                    indeterminate = false,
                    ongoing = false
                )
                Result.success(workDataOf(KEY_OUTPUT_PATH to publishedPathOrUri, KEY_TITLE to title))
            } else {
                val errorDetail = sanitizeKaraokeDiagnosticText(
                    lastErrorOutput.trim().lines()
                        .filter { it.isNotBlank() }
                        .takeLast(2)
                        .joinToString(" | ")
                        .ifBlank { "Verifique FFmpeg/códec." }
                )
                android.util.Log.e("KaraokeWorker", "Falló procesamiento (type=$outputType, fmt=$format, attempts=$runAttemptCount): $errorDetail")
                ffmpegBridge.reportDiagnosticError(
                    "KaraokeWorker",
                    "Falló procesamiento (type=$outputType, fmt=$format): $errorDetail",
                    null
                )
                showProgressNotification(
                    notifId = notifId,
                    title = "Falló el proceso de Karaoke",
                    text = errorDetail,
                    indeterminate = false,
                    ongoing = false
                )
                Result.failure(workDataOf(KEY_ERROR to errorDetail, KEY_TITLE to title))
            }
        } catch (ce: CancellationException) {
            val stopReasonCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) stopReason else -1
            android.util.Log.w(
                "KaraokeWorker",
                "Trabajo cancelado (isStopped=$isStopped, stopReason=$stopReasonCode, stage=$lastStage, progress=$lastProgressReported%, attempt=$runAttemptCount)"
            )
            withContext(NonCancellable) {
                if (isStopped) {
                    ffmpegBridge.reportDiagnosticError(
                        "KaraokeWorker",
                        "Trabajo detenido en '$lastStage' ($lastProgressReported%) [stopReason=$stopReasonCode, attempt=$runAttemptCount]",
                        null
                    )
                }
                cancelNotificationSafely()
                runCatching { tempOutputFile?.delete() }
                runCatching { tempCopiedInput?.delete() }
                runCatching { tempInst?.delete() }
            }
            throw ce
        } catch (t: Throwable) {
            runCatching { publishDiagnosticReport() }
            val safeError = sanitizeKaraokeDiagnosticText(t.message?.takeIf { it.isNotBlank() } ?: t.javaClass.simpleName)
            android.util.Log.e("KaraokeWorker", "Error crítico en KaraokeStudioWorker (${t.javaClass.simpleName})")
            ffmpegBridge.reportDiagnosticError(
                "KaraokeWorker",
                "Excepción crítica en KaraokeStudioWorker (type=$outputType, fmt=$format): ${t.javaClass.simpleName}",
                null
            )
            withContext(NonCancellable) {
                runCatching { tempOutputFile?.delete() }
                showProgressNotification(
                    notifId = notifId,
                    title = "Error en Estudio Karaoke",
                    text = safeError,
                    indeterminate = false,
                    ongoing = false
                )
            }
            Result.failure(workDataOf(KEY_ERROR to safeError, KEY_TITLE to title))
        } finally {
            withContext(NonCancellable) {
                runCatching { tempCopiedInput?.delete() }
                runCatching { tempInst?.delete() }
                runCatching { tempOutputFile?.delete() }
            }
        }
    }

    private fun cancelNotificationSafely() {
        runCatching {
            val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            manager?.cancel(notifId)
        }
    }

    private fun buildContentPendingIntent(): PendingIntent? {
        val launchIntent = applicationContext.packageManager
            .getLaunchIntentForPackage(applicationContext.packageName)
            ?.apply {
                putExtra("plexoh_target_route", "home")
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            } ?: return null

        return PendingIntent.getActivity(
            applicationContext,
            notifId,
            launchIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    private fun createForegroundInfo(
        notifId: Int,
        title: String,
        text: String,
        progress: Int = 0
    ): ForegroundInfo {
        createChannelIfNeeded()
        val builder = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(title)
            .setContentText(text)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setProgress(100, progress.coerceIn(0, 100), progress <= 0)
        buildContentPendingIntent()?.let { builder.setContentIntent(it) }

        val notification = builder.build()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(notifId, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(notifId, notification)
        }
    }

    private fun createChannelIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Estudio Karaoke e Instrumental",
                NotificationManager.IMPORTANCE_LOW
            )
            manager.createNotificationChannel(channel)
        }
    }

    private fun showProgressNotification(
        notifId: Int,
        title: String,
        text: String,
        indeterminate: Boolean,
        ongoing: Boolean,
        progress: Int = 0
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        createChannelIfNeeded()
        val builder = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setOnlyAlertOnce(true)
            .setOngoing(ongoing)
            .setAutoCancel(!ongoing)
        buildContentPendingIntent()?.let { builder.setContentIntent(it) }
        if (ongoing) {
            builder.setProgress(100, progress.coerceIn(0, 100), indeterminate)
        }
        manager.notify(notifId, builder.build())
    }

    /**
     * Publishes the latest performance report to the user's public Downloads folder.
     * No broad storage permission is required on Android 10+.
     */
    private fun publishDiagnosticReport(): String? {
        val reportDirectory = File(
            applicationContext.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS)
                ?: applicationContext.filesDir,
            "Plexoh/Diagnosticos"
        )
        val report = File(reportDirectory, "diagnostico_karaoke.txt")
        if (!report.isFile || report.length() == 0L) return null
        return runCatching {
            publishToPublicDownloads(
                applicationContext,
                report,
                "Plexoh/Diagnosticos",
                "diagnostico_karaoke.txt"
            ).also { path ->
                android.util.Log.i("KaraokeWorker", "Informe de diagnóstico guardado en Descargas/Plexoh/Diagnosticos/diagnostico_karaoke.txt")
            }
        }.onFailure {
            android.util.Log.e("KaraokeWorker", "No se pudo exportar el informe de diagnóstico (${it.javaClass.simpleName})")
        }.getOrNull()
    }

    private fun publishToPublicDownloads(
        context: Context,
        sourceFile: File,
        subfolder: String,
        targetFileName: String
    ): String {
        val mimeType = when (targetFileName.substringAfterLast('.').lowercase(Locale.ROOT)) {
            "txt" -> "text/plain"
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
            if (subfolder == "Plexoh/Diagnosticos") {
                // Keep one predictable report instead of accumulating duplicates after each run.
                runCatching {
                    resolver.query(
                        android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                        arrayOf(android.provider.MediaStore.Downloads._ID),
                        "${android.provider.MediaStore.Downloads.DISPLAY_NAME}=? AND ${android.provider.MediaStore.Downloads.RELATIVE_PATH}=?",
                        arrayOf(targetFileName, "${Environment.DIRECTORY_DOWNLOADS}/$subfolder/"),
                        null
                    )?.use { cursor ->
                        val idColumn = cursor.getColumnIndexOrThrow(android.provider.MediaStore.Downloads._ID)
                        while (cursor.moveToNext()) {
                            val oldUri = android.content.ContentUris.withAppendedId(
                                android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                                cursor.getLong(idColumn)
                            )
                            resolver.delete(oldUri, null, null)
                        }
                    }
                }
            }
            val uri = resolver.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            if (uri != null) {
                runCatching {
                    val outStream = resolver.openOutputStream(uri)
                        ?: error("No se pudo abrir flujo público en MediaStore")
                    val copiedBytes = outStream.use { out ->
                        sourceFile.inputStream().use { input -> input.copyTo(out, bufferSize = 64 * 1024) }
                    }
                    check(copiedBytes > 0L) { "Escritura vacía en MediaStore" }
                    values.clear()
                    values.put(android.provider.MediaStore.Downloads.IS_PENDING, 0)
                    check(resolver.update(uri, values, null, null) > 0) {
                        "No se pudo finalizar publicación en MediaStore"
                    }
                    return uri.toString()
                }.onFailure { err ->
                    android.util.Log.w("KaraokeWorker", "Fallo publicando en MediaStore: ${err.javaClass.simpleName}")
                    runCatching { resolver.delete(uri, null, null) }
                }
            }
        }

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            val publicDir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), subfolder).apply { mkdirs() }
            val destFile = File(publicDir, targetFileName)
            runCatching {
                sourceFile.copyTo(destFile, overwrite = true)
                check(destFile.exists() && destFile.length() > 0L) { "Archivo público vacío" }
                android.media.MediaScannerConnection.scanFile(context, arrayOf(destFile.absolutePath), null, null)
                return destFile.absolutePath
            }
        }

        val fallbackDir = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.cacheDir, subfolder).apply { mkdirs() }
        val fallbackFile = File(fallbackDir, targetFileName)
        sourceFile.copyTo(fallbackFile, overwrite = true)
        check(fallbackFile.exists() && fallbackFile.length() > 0L) { "No se pudo guardar el archivo de salida" }
        return fallbackFile.absolutePath
    }

    companion object {
        const val CHANNEL_ID = "plexoh_karaoke_channel"
        const val TAG_KARAOKE_WORK = "plexoh_karaoke_work"
        const val KEY_INPUT_PATH = "key_input_path"
        const val KEY_OUTPUT_TYPE = "key_output_type"
        const val KEY_FORMAT = "key_format"
        const val KEY_TITLE = "key_title"
        const val KEY_OUTPUT_PATH = "key_output_path"
        const val KEY_PROGRESS = "key_progress"
        const val KEY_STAGE = "key_stage"
        const val KEY_ERROR = "key_error"

        fun buildUniqueWorkName(inputPath: String, outputType: String, format: String): String {
            val normalizedType = outputType.trim().lowercase(Locale.ROOT)
            val normalizedFormat = if (normalizedType == "karaoke_video") "mp4" else format.trim().lowercase(Locale.ROOT)
            val rawKey = "${inputPath.trim()}|$normalizedType|$normalizedFormat"
            val digest = MessageDigest.getInstance("SHA-256").digest(rawKey.toByteArray(Charsets.UTF_8))
            val hex = digest.joinToString("") { "%02x".format(Locale.ROOT, it.toInt() and 0xff) }.take(24)
            return "karaoke_job_${normalizedType}_$hex"
        }
    }
}
