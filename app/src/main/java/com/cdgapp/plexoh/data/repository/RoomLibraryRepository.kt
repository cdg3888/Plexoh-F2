package com.cdgapp.plexoh.data.repository

import android.content.ContentValues
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.util.Log
import android.webkit.MimeTypeMap
import androidx.room.withTransaction
import androidx.work.*
import coil.annotation.ExperimentalCoilApi
import coil.imageLoader
import coil.memory.MemoryCache
import com.cdgapp.plexoh.data.local.*
import com.cdgapp.plexoh.data.preferences.PlexohPreferences
import com.cdgapp.plexoh.data.url.SocialUrlNormalizer
import com.cdgapp.plexoh.data.worker.MediaDownloadWorker
import com.cdgapp.plexoh.data.worker.VideoThumbnailExtractor
import com.cdgapp.plexoh.domain.contracts.LibraryRepository
import com.cdgapp.plexoh.domain.model.*
import com.yausername.youtubedl_android.YoutubeDL
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.util.*
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@Singleton
class RoomLibraryRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: PlexohDatabase,
    private val downloadDao: DownloadDao,
    private val bulkBatchDao: BulkBatchDao,
    private val preferences: PlexohPreferences
) : LibraryRepository {

    private val repoExceptionHandler = CoroutineExceptionHandler { _, throwable ->
        if (throwable !is CancellationException) {
            Log.w("RoomLibraryRepository", "Error en operación en segundo plano", throwable)
        }
    }
    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO + repoExceptionHandler)
    private val workManager by lazy { WorkManager.getInstance(context) }
    private val folderScanMutex = Mutex()

    private val missingLocalIds = MutableStateFlow<Set<String>>(emptySet())
    private val _needsDownloadsFolderAccess = MutableStateFlow(false)
    override val needsDownloadsFolderAccess: StateFlow<Boolean> = _needsDownloadsFolderAccess.asStateFlow()

    init {
        repoScope.launch {
            runCatching { recoverInterruptedDownloads() }
            runCatching { scanAndImportDownloadsFolderInternal(treeUriString = null) }
        }
    }

    internal fun release() {
        repoScope.cancel()
    }

    internal suspend fun recoverInterruptedDownloads() = withContext(Dispatchers.IO) {
        val activeOrInterrupted = downloadDao.getActiveOrCompletedSnapshot().filter { item ->
            item.status == MediaDownloadWorker.STATUS_QUEUED ||
                item.status == MediaDownloadWorker.STATUS_DOWNLOADING ||
                item.status == MediaDownloadWorker.STATUS_PROCESSING ||
                (item.status == MediaDownloadWorker.STATUS_PAUSED &&
                    item.errorMessage != "Pausado")
        }
        if (activeOrInterrupted.isEmpty()) return@withContext
        for (item in activeOrInterrupted) {
            val isScheduledOrRunning = runCatching {
                workManager.getWorkInfosForUniqueWork("plexoh_dl_${item.id}").get().any { info ->
                    info.state == WorkInfo.State.RUNNING || info.state == WorkInfo.State.ENQUEUED
                }
            }.getOrDefault(false)
            if (!isScheduledOrRunning) {
                downloadDao.updateStatus(
                    id = item.id,
                    status = MediaDownloadWorker.STATUS_QUEUED,
                    errorMessage = null
                )
                enqueueWork(item.id, isBulk = item.batchId != null)
            }
        }
    }

    override val activeDownloads: StateFlow<List<DownloadProgress>> =
        downloadDao.observeActiveDownloads()
            .distinctUntilChanged()
            .map { entities ->
                entities
                    .map(::entityToProgress)
                    .distinctBy { it.downloadId }
            }
            .stateIn(repoScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    override val completedItems: StateFlow<List<LibraryItem>> =
        combine(
            downloadDao.observeCompletedDownloads().distinctUntilChanged(),
            missingLocalIds
        ) { entities, missingIds ->
            PlexohDownloadsFolderScanner.deduplicateLibraryRowsByLocation(entities)
                .map { entity -> entityToLibraryItem(entity, isAvailable = entity.id !in missingIds && !entity.localFilePath.isNullOrBlank()) }
                .distinctBy { it.id }
        }.stateIn(repoScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    override val bulkBatches: StateFlow<List<BulkBatchSummary>> =
        bulkBatchDao.observeAllBatches()
            .map { list -> list.map(::entityToBatchSummary).distinctBy { it.id } }
            .stateIn(repoScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    override fun enqueueDownload(
        sourceUrl: String,
        title: String,
        format: MediaFormatOption,
        isBatch: Boolean,
        headers: Map<String, String>,
        secondarySourceUrl: String?,
        thumbnailUrl: String?
    ) {
        repoScope.launch {
            enqueueDownloadPersisted(
                sourceUrl = sourceUrl,
                title = title,
                format = format,
                isBatch = isBatch,
                headers = headers,
                secondarySourceUrl = secondarySourceUrl,
                thumbnailUrl = thumbnailUrl
            ).onFailure { error ->
                Log.w("RoomLibraryRepository", "No se pudo persistir la descarga en cola", error)
            }
        }
    }

    override suspend fun enqueueDownloadPersisted(
        sourceUrl: String,
        title: String,
        format: MediaFormatOption,
        isBatch: Boolean,
        headers: Map<String, String>,
        secondarySourceUrl: String?,
        thumbnailUrl: String?
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val id = UUID.randomUUID().toString()
        try {
            val baseDir = resolvePlexohBaseDir()
            val normalizedUrl = SocialUrlNormalizer.normalize(sourceUrl)
            val entity = DownloadItemEntity(
                id = id,
                sourceUrl = normalizedUrl,
                title = title,
                localFilePath = null,
                format = format.extension,
                resolution = format.resolution ?: format.extension.uppercase(),
                sizeBytes = format.estimatedSizeBytes,
                category = if (format.category == MediaCategory.AUDIO) "MUSIC" else "VIDEO",
                status = MediaDownloadWorker.STATUS_QUEUED,
                progress = 0,
                batchId = if (isBatch) "manual_batch" else null,
                outputDirectory = baseDir.absolutePath,
                headersJson = HeaderJsonCodec.encode(headers),
                secondarySourceUrl = secondarySourceUrl,
                platform = SocialUrlNormalizer.detectPlatform(normalizedUrl),
                thumbnailPath = thumbnailUrl?.takeIf { it.isNotBlank() },
                canonicalMediaKey = SocialUrlNormalizer.extractCanonicalMediaKey(normalizedUrl)
            )
            downloadDao.upsert(entity)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            return@withContext Result.failure(error)
        }

        // The row is durable now. WorkManager enqueue is a separate asynchronous operation;
        // if requesting it throws, retain the row so startup recovery can schedule it again.
        try {
            enqueueWork(id)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.w("RoomLibraryRepository", "Descarga persistida; WorkManager deberá recuperarla", error)
        }
        Result.success(Unit)
    }

    override suspend fun saveLocalDownloadBytes(
        bytes: ByteArray,
        fileName: String,
        mimeType: String?,
        sourceUrl: String
    ): Result<LibraryItem> = withContext(Dispatchers.IO) {
        runCatching {
            require(bytes.isNotEmpty()) { "El archivo descargado está vacío" }

            val cleanMime = mimeType?.substringBefore(';')?.trim()?.lowercase(Locale.US).orEmpty()
            val mimeExt = cleanMime.takeIf { it.isNotBlank() }?.let {
                MimeTypeMap.getSingleton().getExtensionFromMimeType(it)?.lowercase(Locale.US)
            }.orEmpty()

            val sanitizedRaw = fileName.trim()
                .substringAfterLast('/')
                .replace(Regex("""[\\/:*?"<>|]"""), "_")
                .ifBlank { "descarga" }

            val rawExt = sanitizedRaw.substringAfterLast('.', "").lowercase(Locale.US)
            val resolvedExt = when {
                rawExt.isNotBlank() && rawExt != "bin" && rawExt.length <= 10 -> rawExt
                mimeExt.isNotBlank() -> mimeExt
                rawExt.isNotBlank() && rawExt.length <= 10 -> rawExt
                else -> "bin"
            }

            val baseTitle = if (sanitizedRaw.contains('.')) {
                sanitizedRaw.substringBeforeLast('.').ifBlank { "descarga" }
            } else {
                sanitizedRaw
            }.take(160)

            val baseDir = resolvePlexohBaseDir()
            var targetFile = File(baseDir, "$baseTitle.$resolvedExt")
            var suffix = 1
            while (targetFile.exists()) {
                targetFile = File(baseDir, "${baseTitle}_$suffix.$resolvedExt")
                suffix++
            }
            targetFile.writeBytes(bytes)

            val resolvedMime = cleanMime.ifBlank {
                MimeTypeMap.getSingleton().getMimeTypeFromExtension(resolvedExt) ?: "application/octet-stream"
            }
            val exportedUri = exportLocalFileToPublicDownloads(targetFile, resolvedMime)
            val finalLocation = exportedUri?.toString() ?: targetFile.absolutePath

            val category = when {
                resolvedMime.startsWith("audio/") || resolvedExt in AUDIO_EXTENSIONS -> "MUSIC"
                resolvedMime.startsWith("image/") || resolvedExt in IMAGE_EXTENSIONS -> "IMAGE"
                resolvedMime.startsWith("video/") || resolvedExt in setOf("mp4", "mkv", "webm", "avi", "mov", "flv") || PlexohDownloadsFolderScanner.isHlsPlaylist(resolvedExt) -> "VIDEO"
                else -> "OTHERS"
            }
            val id = UUID.randomUUID().toString()
            val safeSourceUrl = when {
                sourceUrl.startsWith("data:", ignoreCase = true) ->
                    "data:${resolvedMime.ifBlank { "application/octet-stream" }};id=$id"
                sourceUrl.isBlank() -> "local://$id/$baseTitle.$resolvedExt"
                else -> sourceUrl.take(512)
            }
            val entity = DownloadItemEntity(
                id = id,
                sourceUrl = safeSourceUrl,
                title = baseTitle,
                localFilePath = finalLocation,
                format = resolvedExt,
                resolution = when {
                    category == "IMAGE" -> "IMG"
                    PlexohDownloadsFolderScanner.isHlsPlaylist(resolvedExt) -> "HLS"
                    else -> resolvedExt.uppercase(Locale.US)
                },
                sizeBytes = bytes.size.toLong(),
                category = category,
                status = MediaDownloadWorker.STATUS_COMPLETED,
                progress = 100,
                speedLabel = "Completado",
                outputDirectory = baseDir.absolutePath,
                platform = "WEB",
                downloadedBytes = bytes.size.toLong(),
                thumbnailPath = if (category == "IMAGE") finalLocation else null
            )
            downloadDao.upsert(entity)
            entityToLibraryItem(entity, isAvailable = true)
        }
    }

    private fun exportLocalFileToPublicDownloads(file: File, mimeType: String): Uri? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        var inserted: Uri? = null
        return try {
            val baseFolder = preferences.state.value.downloadSubfolder
                .trim()
                .replace(Regex("""[\\/:*?"<>|]"""), "_")
                .ifBlank { "Plexoh" }
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, file.name)
                put(MediaStore.Downloads.MIME_TYPE, mimeType)
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/$baseFolder")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: return null
            inserted = uri
            val out = context.contentResolver.openOutputStream(uri)
                ?: error("No se pudo abrir flujo de salida MediaStore para ${file.name}")
            out.use { stream ->
                file.inputStream().use { input -> input.copyTo(stream, bufferSize = 64 * 1024) }
            }
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            context.contentResolver.update(uri, values, null, null)
            file.delete()
            uri
        } catch (_: Exception) {
            inserted?.let { runCatching { context.contentResolver.delete(it, null, null) } }
            null
        }
    }

    override suspend fun findAlreadyDownloadedUrls(urls: List<String>): Set<String> = withContext(Dispatchers.IO) {
        if (urls.isEmpty()) return@withContext emptySet()
        val normalizedInputs = urls.map { SocialUrlNormalizer.normalize(it) }.filter { it.isNotBlank() }
        if (normalizedInputs.isEmpty()) return@withContext emptySet()

        val matchedUrls = normalizedInputs.chunked(500)
            .flatMap { downloadDao.findExistingOrQueuedUrls(it) }
            .toHashSet()

        val inputKeyPairs = normalizedInputs.mapNotNull { url ->
            SocialUrlNormalizer.extractCanonicalMediaKey(url)?.let { key -> url to key }
        }
        val keys = inputKeyPairs.map { it.second }.distinct()
        val matchedKeys = if (keys.isNotEmpty()) {
            keys.chunked(500)
                .flatMap { downloadDao.findExistingOrQueuedCanonicalKeys(it) }
                .toHashSet()
        } else {
            hashSetOf()
        }

        // Legacy fallback for rows saved prior to canonicalMediaKey column
        if (keys.any { it !in matchedKeys } || normalizedInputs.any { it !in matchedUrls }) {
            val activeOrCompleted = downloadDao.getActiveOrCompletedSnapshot()
            for (entity in activeOrCompleted) {
                val entityNorm = SocialUrlNormalizer.normalize(entity.sourceUrl)
                if (entityNorm in normalizedInputs) {
                    matchedUrls.add(entityNorm)
                }
                val entityKey = entity.canonicalMediaKey
                    ?: SocialUrlNormalizer.extractCanonicalMediaKey(entity.sourceUrl)
                if (entityKey != null && entityKey in keys) {
                    matchedKeys.add(entityKey)
                }
            }
        }

        val result = HashSet<String>(matchedUrls)
        inputKeyPairs.forEach { (url, key) ->
            if (key in matchedKeys) result.add(url)
        }
        result
    }

    override suspend fun findExistingDownloadOrQueueMatch(rawUrl: String): DuplicateMediaMatch? = withContext(Dispatchers.IO) {
        val normalized = SocialUrlNormalizer.normalize(rawUrl)
        if (normalized.isBlank()) return@withContext null
        val canonicalKey = SocialUrlNormalizer.extractCanonicalMediaKey(normalized)
        val directMatch = downloadDao.findActiveOrCompletedMatch(normalized, canonicalKey)
        val matchedEntity = directMatch ?: downloadDao.getActiveOrCompletedSnapshot().firstOrNull { entity ->
            val entityNorm = SocialUrlNormalizer.normalizeForDeduplication(entity.sourceUrl)
            val inputDedup = SocialUrlNormalizer.normalizeForDeduplication(normalized)
            val entityKey = entity.canonicalMediaKey
                ?: SocialUrlNormalizer.extractCanonicalMediaKey(entity.sourceUrl)
            entityNorm == inputDedup || (canonicalKey != null && entityKey == canonicalKey)
        } ?: return@withContext null

        val location = if (matchedEntity.status == MediaDownloadWorker.STATUS_COMPLETED) {
            ExistingMediaLocation.LIBRARY_COMPLETED
        } else {
            ExistingMediaLocation.DOWNLOAD_QUEUE
        }
        DuplicateMediaMatch(
            location = location,
            title = matchedEntity.title,
            normalizedUrl = matchedEntity.sourceUrl
        )
    }

    override suspend fun enqueueBulkBatch(
        folderName: String,
        rawUrls: List<String>,
        quality: BulkQualityOption,
        mediaType: BulkBatchMediaType,
        audioFormat: AudioQualityFormat,
        itemTitles: Map<String, String>,
        itemThumbnails: Map<String, String?>
    ): BulkEnqueueResult = database.withTransaction {
        val normalizedUrls = rawUrls
            .map { SocialUrlNormalizer.normalize(it) }
            .filter { it.isNotBlank() }
            .distinctBy { SocialUrlNormalizer.extractCanonicalMediaKey(it) ?: SocialUrlNormalizer.normalizeForDeduplication(it) }
        val existingCompleted = findAlreadyDownloadedUrls(normalizedUrls)
        val newUrls = normalizedUrls.filterNot { it in existingCompleted }

        val safeFolder = folderName.trim().replace(Regex("""[\\/:*?"<>|]"""), "_").ifBlank { "Lote_${System.currentTimeMillis() / 1000}" }
        val batchDir = File(resolvePlexohBaseDir(), "Bulk/$safeFolder").apply { mkdirs() }
        val batchId = UUID.randomUUID().toString()
        
        val batchEntity = BulkBatchEntity(
            id = batchId,
            folderName = safeFolder,
            quality = if (mediaType == BulkBatchMediaType.AUDIO) audioFormat.label else quality.tag,
            totalLinks = normalizedUrls.size,
            downloadedCount = 0,
            skippedDuplicateCount = existingCompleted.size,
            failedCount = 0
        )
        bulkBatchDao.upsert(batchEntity)

        if (newUrls.isNotEmpty()) {
            val items = newUrls.mapIndexed { index, url ->
                val resolvedTitle = itemTitles[url]?.takeIf { it.isNotBlank() }
                    ?: "$safeFolder #${index + 1}"
                val resolvedThumb = itemThumbnails[url]?.takeIf { it.isNotBlank() }
                DownloadItemEntity(
                    id = UUID.randomUUID().toString(),
                    sourceUrl = url,
                    title = resolvedTitle,
                    localFilePath = null,
                    format = if (mediaType == BulkBatchMediaType.AUDIO) audioFormat.extension else "mp4",
                    resolution = if (mediaType == BulkBatchMediaType.AUDIO) audioFormat.bitrateHint else quality.tag,
                    sizeBytes = 0L,
                    category = if (mediaType == BulkBatchMediaType.AUDIO) "MUSIC" else "VIDEO",
                    status = MediaDownloadWorker.STATUS_QUEUED,
                    progress = 0,
                    batchId = batchId,
                    outputDirectory = batchDir.absolutePath,
                    platform = SocialUrlNormalizer.detectPlatform(url),
                    thumbnailPath = resolvedThumb,
                    canonicalMediaKey = SocialUrlNormalizer.extractCanonicalMediaKey(url)
                )
            }
            downloadDao.upsertAll(items)
            items.forEach { enqueueWork(it.id, isBulk = true) }
        }
        BulkEnqueueResult(batchId, newUrls.size, existingCompleted.size)
    }

    override fun retryBatchFailed(batchId: String) {
        repoScope.launch {
            val failed = downloadDao.getFailedItemsForBatch(batchId)
            failed.forEach { item ->
                downloadDao.updateStatus(item.id, MediaDownloadWorker.STATUS_QUEUED)
                enqueueWork(item.id, isBulk = true)
            }
        }
    }

    override fun pauseDownload(downloadId: String) {
        repoScope.launch {
            downloadDao.updateStatus(downloadId, MediaDownloadWorker.STATUS_PAUSED, "Pausado")
            workManager.cancelAllWorkByTag("plexoh_dl_$downloadId")
            runCatching { YoutubeDL.getInstance().destroyProcessById(downloadId) }
        }
    }

    override fun retryDownload(downloadId: String) {
        repoScope.launch {
            downloadDao.updateStatus(downloadId, MediaDownloadWorker.STATUS_QUEUED, null)
            enqueueWork(downloadId)
        }
    }

    override fun retryDownloadWithAlternateEngine(downloadId: String) {
        repoScope.launch {
            val existing = downloadDao.getById(downloadId) ?: return@launch
            val nextEngine = if (existing.enginePreference == YouTubeEnginePreference.NEWPIPE.name) 
                YouTubeEnginePreference.YTDLP.name else YouTubeEnginePreference.NEWPIPE.name
            downloadDao.updateEnginePreference(downloadId, nextEngine)
            downloadDao.updateStatus(downloadId, MediaDownloadWorker.STATUS_QUEUED)
            enqueueWork(downloadId)
        }
    }

    override fun cancelDownload(downloadId: String) {
        repoScope.launch {
            val existing = downloadDao.getById(downloadId)
            downloadDao.deleteById(downloadId)
            workManager.cancelAllWorkByTag("plexoh_dl_$downloadId")
            runCatching { YoutubeDL.getInstance().destroyProcessById(downloadId) }
            if (existing != null) {
                val baseDir = existing.outputDirectory?.let { File(it) } ?: resolvePlexohBaseDir()
                val targetFile = File(baseDir, "${existing.title}.${existing.format}")
                val partFile = File("${targetFile.absolutePath}.part")
                val metaFile = File("${targetFile.absolutePath}.part.json")
                if (partFile.exists()) runCatching { partFile.delete() }
                if (metaFile.exists()) runCatching { metaFile.delete() }
            }
        }
    }

    override suspend fun deleteCompletedItems(itemIds: List<String>): Int = withContext(Dispatchers.IO) {
        val ids = itemIds.distinct().filter { it.isNotBlank() }
        if (ids.isEmpty()) return@withContext 0
        val completed = downloadDao.getByIds(ids)
            .filter { it.status == MediaDownloadWorker.STATUS_COMPLETED }
        var deletedCount = 0
        for (entity in completed) {
            val path = entity.localFilePath?.trim().orEmpty()
            if (path.isNotBlank()) deleteOwnedLibraryFile(path)
            downloadDao.deleteById(entity.id)
            deletedCount++
        }
        deletedCount
    }

    override suspend fun renameLibraryItem(itemId: String, newTitle: String): Result<LibraryItem> = withContext(Dispatchers.IO) {
        runCatching {
            val entity = downloadDao.getById(itemId) ?: error("Elemento no encontrado en la biblioteca")
            val cleanTitle = newTitle.trim().replace(Regex("""[\\/:*?"<>|]"""), "_")
            require(cleanTitle.isNotBlank()) { "El nuevo título no puede estar vacío" }

            val oldPath = entity.localFilePath?.trim().orEmpty()
            var newPath = oldPath

            if (oldPath.isNotBlank()) {
                val uri = Uri.parse(oldPath)
                if (uri.scheme.equals("file", ignoreCase = true) || oldPath.startsWith("/")) {
                    val oldFile = resolveLibraryFilesystemFile(oldPath)
                    if (oldFile != null && oldFile.exists() && oldFile.isFile) {
                        val ext = oldFile.extension.takeIf { it.isNotBlank() } ?: "mp4"
                        val parent = oldFile.parentFile ?: File(Environment.getExternalStorageDirectory().path, "Download")
                        val newFile = File(parent, "$cleanTitle.$ext")
                        if (oldFile.renameTo(newFile)) {
                            newPath = newFile.absolutePath
                        }
                    }
                } else if (uri.scheme.equals("content", ignoreCase = true)) {
                    val ext = oldPath.substringAfterLast('.', "mp4")
                    val displayName = "$cleanTitle.$ext"
                    if (uri.authority == MediaStore.AUTHORITY) {
                        val values = android.content.ContentValues().apply {
                            put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
                            put(MediaStore.MediaColumns.TITLE, cleanTitle)
                        }
                        context.contentResolver.update(uri, values, null, null)
                    } else {
                        runCatching {
                            DocumentsContract.renameDocument(context.contentResolver, uri, displayName)
                        }
                    }
                }
            }

            val updatedEntity = entity.copy(
                title = cleanTitle,
                localFilePath = newPath
            )
            downloadDao.upsert(updatedEntity)
            entityToLibraryItem(updatedEntity, isAvailable = true)
        }
    }

    private fun deleteOwnedLibraryFile(path: String) {
        val uri = Uri.parse(path)
        if (uri.scheme.equals("content", ignoreCase = true)) {
            if (uri.authority == MediaStore.AUTHORITY) {
                val deleted = context.contentResolver.delete(uri, null, null)
                check(deleted > 0) { "MediaStore no pudo eliminar el archivo seleccionado" }
                return
            }
            val persistedTree = preferences.state.value.downloadsTreeUri
            val treeAuthority = persistedTree.takeIf { it.isNotBlank() }?.let { Uri.parse(it).authority }
            require(
                treeAuthority != null &&
                    uri.authority == treeAuthority &&
                    DocumentsContract.isDocumentUri(context, uri)
            ) {
                "No se eliminará una URI externa no administrada por Plexoh"
            }
            val deleted = DocumentsContract.deleteDocument(context.contentResolver, uri)
            check(deleted) { "No se pudo eliminar el archivo de la carpeta Plexoh" }
            return
        }

        val rawPath = if (uri.scheme.equals("file", ignoreCase = true)) uri.path.orEmpty() else path
        val file = File(rawPath).canonicalFile
        val cleanSubfolder = PlexohDownloadsFolderScanner.sanitizeSubfolderName(
            preferences.state.value.downloadSubfolder
        )
        val publicPlexohDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            ?.let { File(it, cleanSubfolder) }
        val ownedRoots = listOfNotNull(
            context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS),
            context.filesDir,
            publicPlexohDir
        ).map { it.canonicalFile.path.trimEnd(File.separatorChar) + File.separator }
        require(ownedRoots.any { file.path.startsWith(it) }) {
            "El archivo no está en una carpeta administrada por Plexoh"
        }
        check(!file.exists() || file.delete()) { "No se pudo eliminar ${file.name}" }
    }

    override suspend fun scanAndImportDownloadsFolder(treeUriString: String?): StorageSyncResult =
        withContext(Dispatchers.IO) {
            val scanStats = scanAndImportDownloadsFolderInternal(treeUriString)
            evaluateStorageSyncState(
                pruneMissing = false,
                importedCount = scanStats.importedCount,
                scannedFolderCount = scanStats.scannedFolderCount,
                needsFolderAccessGrant = scanStats.needsFolderAccessGrant
            )
        }

    override suspend fun verifyAndSyncLocalStorage(pruneMissing: Boolean): StorageSyncResult = withContext(Dispatchers.IO) {
        val scanStats = scanAndImportDownloadsFolderInternal(treeUriString = null)
        evaluateStorageSyncState(
            pruneMissing = pruneMissing,
            importedCount = scanStats.importedCount,
            scannedFolderCount = scanStats.scannedFolderCount,
            needsFolderAccessGrant = scanStats.needsFolderAccessGrant
        )
    }

    private data class FolderImportStats(
        val importedCount: Int,
        val scannedFolderCount: Int,
        val needsFolderAccessGrant: Boolean
    )

    /** Returns true when an active/completed library item still references this thumbnail. */
    private suspend fun isThumbnailPathReferenced(path: String): Boolean {
        val target = resolveLibraryFilesystemFile(path)?.path ?: path.trim()
        return downloadDao.getActiveOrCompletedSnapshot().any { item ->
            val raw = item.thumbnailPath?.trim().orEmpty()
            raw.isNotBlank() && (resolveLibraryFilesystemFile(raw)?.path ?: raw) == target
        }
    }

    private suspend fun repairThumbnailIfNeeded(
        entity: DownloadItemEntity,
        discoveredPath: String,
        thumbsDir: File
    ): String? {
        val category = entity.category.trim().uppercase(Locale.US)
        if (category != "MUSIC" && category != "AUDIO" && category != "VIDEO") return entity.thumbnailPath

        val currentThumb = entity.thumbnailPath?.trim()?.let { resolveLibraryFilesystemFile(it)?.path ?: it }
        val isRemoteThumb = currentThumb?.startsWith("http://", true) == true ||
            currentThumb?.startsWith("https://", true) == true ||
            currentThumb?.startsWith("content://", true) == true
        val isVolatileCacheThumb = !currentThumb.isNullOrBlank() &&
            currentThumb.startsWith(context.cacheDir.absolutePath + File.separator)
        val invalidLocalThumb = !currentThumb.isNullOrBlank() && !isRemoteThumb &&
            !VideoThumbnailExtractor.isImageFileReadable(currentThumb)
        val needsThumbnail = currentThumb.isNullOrBlank() ||
            (!isRemoteThumb && (isVolatileCacheThumb || invalidLocalThumb)) ||
            (category == "VIDEO" && !isRemoteThumb &&
                VideoThumbnailExtractor.isImageFileMostlyBlack(currentThumb))
        if (!needsThumbnail) return currentThumb

        val newThumb = when (category) {
            "MUSIC", "AUDIO" -> VideoThumbnailExtractor.extractEmbeddedAudioArtwork(
                context = context,
                audioPathOrUri = discoveredPath,
                thumbsDir = VideoThumbnailExtractor.audioThumbnailsDir(context),
                outputBaseName = "${entity.id}_repair_${System.currentTimeMillis()}"
            )
            "VIDEO" -> VideoThumbnailExtractor.extractBestThumbnailFromVideo(
                context = context,
                videoPathOrUri = discoveredPath,
                thumbsDir = VideoThumbnailExtractor.videoThumbnailsDir(context),
                outputBaseName = entity.id,
                versionSuffix = "_rescan_${System.currentTimeMillis()}"
            ).second
            else -> null
        }

        if (!newThumb.isNullOrBlank()) {
            downloadDao.updateThumbnailPath(entity.id, newThumb)
            if (!currentThumb.isNullOrBlank() && currentThumb != newThumb) {
                evictThumbnailCache(context.imageLoader, currentThumb)
                if (!isThumbnailPathReferenced(currentThumb)) {
                    runCatching {
                        val oldFile = File(currentThumb)
                        if (oldFile.isFile && VideoThumbnailExtractor.isThumbnailWithinRoot(oldFile, thumbsDir)) oldFile.delete()
                    }
                }
            }
            evictThumbnailCache(context.imageLoader, newThumb)
        }
        return newThumb ?: currentThumb
    }

    private suspend fun scanAndImportDownloadsFolderInternal(treeUriString: String?): FolderImportStats =
        folderScanMutex.withLock {
            val cleanIncomingTree = treeUriString?.trim()?.takeIf { it.isNotBlank() }
            if (cleanIncomingTree != null) {
                preferences.setDownloadsTreeUri(cleanIncomingTree)
            }
            val effectiveTreeUri = cleanIncomingTree ?: preferences.state.value.downloadsTreeUri
            val cleanSubfolder = PlexohDownloadsFolderScanner.sanitizeSubfolderName(
                preferences.state.value.downloadSubfolder
            )

            val outcome = PlexohDownloadsFolderScanner.scanAllSources(
                context = context,
                subfolder = cleanSubfolder,
                persistedTreeUri = effectiveTreeUri
            )

            val existingCompleted = downloadDao.getCompletedDownloadsSnapshot()
            val existingPaths = HashSet<String>(existingCompleted.size)
            // Exact path identity must win over legacy name+size matching. This also lets
            // rescans repair a missing thumbnail when another file shares the same signature.
            val existingByPath = HashMap<String, DownloadItemEntity>(existingCompleted.size * 2)
            val existingBySignature = HashMap<String, MutableList<DownloadItemEntity>>(existingCompleted.size * 2)

            fun addSignatureCandidate(signature: String, entity: DownloadItemEntity) {
                val candidates = existingBySignature.getOrPut(signature) { mutableListOf() }
                if (candidates.none { it.id == entity.id }) candidates += entity
            }

            existingCompleted.forEach { entity ->
                val rawPath = entity.localFilePath?.trim().orEmpty()
                if (rawPath.isNotBlank()) {
                    val pathIdentity = PlexohDownloadsFolderScanner.buildPathIdentity(rawPath)
                    existingPaths.add(pathIdentity)
                    existingByPath.putIfAbsent(pathIdentity, entity)
                    val fileName = if (rawPath.startsWith("content://", ignoreCase = true)) {
                        resolveDisplayNameFromContentUri(rawPath) ?: "${entity.title}.${entity.format}"
                    } else {
                        (resolveLibraryFilesystemFile(rawPath) ?: File(rawPath)).name
                    }
                    addSignatureCandidate(
                        PlexohDownloadsFolderScanner.buildFileSignature(fileName, entity.sizeBytes),
                        entity
                    )
                }
                val titleBasedName = "${entity.title}.${entity.format}"
                addSignatureCandidate(
                    PlexohDownloadsFolderScanner.buildFileSignature(titleBasedName, entity.sizeBytes),
                    entity
                )
            }

            val discoveredSignatureCounts = outcome.files
                .groupingBy {
                    PlexohDownloadsFolderScanner.buildFileSignature(it.displayName, it.sizeBytes)
                }
                .eachCount()
            val thumbsDir = File(context.filesDir, "thumbnails").apply { mkdirs() }
            val toUpsert = mutableListOf<DownloadItemEntity>()
            var newlyImportedCount = 0

            for (discovered in outcome.files) {
                val normalizedPath = PlexohDownloadsFolderScanner.buildPathIdentity(discovered.pathOrUri, discovered.physicalPathHint)
                val signature = PlexohDownloadsFolderScanner.buildFileSignature(
                    discovered.displayName,
                    discovered.sizeBytes
                )
                // Prefer exact path identity. Legacy name+size matching is safe only
                // when both sides are unambiguous.
                val matchedByPath = existingByPath[normalizedPath]
                val matchedExisting = matchedByPath ?: existingBySignature[signature]
                    ?.distinctBy { it.id }
                    ?.singleOrNull()
                    ?.takeIf { discoveredSignatureCounts[signature] == 1 }

                if (normalizedPath in existingPaths) {
                    matchedByPath?.let { repairThumbnailIfNeeded(it, discovered.pathOrUri, thumbsDir) }
                    continue
                }

                if (matchedExisting != null) {
                    if (!checkLocalFileExists(matchedExisting.localFilePath) && checkLocalFileExists(discovered.pathOrUri)) {
                        val repairedThumbnail = repairThumbnailIfNeeded(
                            matchedExisting,
                            discovered.pathOrUri,
                            thumbsDir
                        )
                        val recoveredEntity = matchedExisting.copy(
                            localFilePath = discovered.pathOrUri,
                            thumbnailPath = repairedThumbnail ?: matchedExisting.thumbnailPath
                        )
                        toUpsert += recoveredEntity
                        existingPaths.add(normalizedPath)
                        existingByPath[normalizedPath] = recoveredEntity
                        newlyImportedCount++
                    } else {
                        repairThumbnailIfNeeded(matchedExisting, discovered.pathOrUri, thumbsDir)
                    }
                    continue
                }

                val importedEntity = PlexohDownloadsFolderScanner.buildImportedEntity(
                    context = context,
                    discovered = discovered,
                    thumbsDir = thumbsDir
                )
                toUpsert += importedEntity
                existingPaths.add(normalizedPath)
                existingByPath[normalizedPath] = importedEntity
                addSignatureCandidate(signature, importedEntity)
                newlyImportedCount++
            }

            if (toUpsert.isNotEmpty()) {
                database.withTransaction {
                    toUpsert.chunked(50).forEach { chunk ->
                        downloadDao.upsertAll(chunk)
                    }
                }
            }

            val needsGrant = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                !outcome.hasValidSafGrant &&
                outcome.files.isEmpty() &&
                existingCompleted.isEmpty()
            _needsDownloadsFolderAccess.value = needsGrant

            FolderImportStats(
                importedCount = newlyImportedCount,
                scannedFolderCount = outcome.files.size,
                needsFolderAccessGrant = needsGrant
            )
        }

    private fun resolveDisplayNameFromContentUri(rawUri: String): String? = runCatching {
        val uri = Uri.parse(rawUri)
        context.contentResolver.query(
            uri,
            arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null
        )?.use { cursor ->
            val idx = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx)?.takeIf { it.isNotBlank() } else null
        }
    }.getOrNull()

    private suspend fun evaluateStorageSyncState(
        pruneMissing: Boolean,
        importedCount: Int,
        scannedFolderCount: Int,
        needsFolderAccessGrant: Boolean
    ): StorageSyncResult {
        val completed = downloadDao.getCompletedDownloadsSnapshot()
        val missingIds = mutableListOf<String>()
        var missingCount = 0

        completed.forEach { entity ->
            if (!checkLocalFileExists(entity.localFilePath)) {
                missingCount++
                missingIds.add(entity.id)
            }
        }

        if (pruneMissing && missingIds.isNotEmpty()) {
            database.withTransaction {
                missingIds.chunked(100).forEach { chunk ->
                    downloadDao.deleteByIds(chunk)
                }
            }
            missingLocalIds.value = emptySet()
        } else {
            missingLocalIds.value = missingIds.toSet()
        }

        val freeSpaceBytes = runCatching {
            val stat = StatFs(Environment.getExternalStorageDirectory().path)
            stat.availableBlocksLong * stat.blockSizeLong
        }.getOrDefault(-1L)

        val isLowSpace = freeSpaceBytes in 0..(500 * 1024 * 1024L) // < 500MB

        return StorageSyncResult(
            verifiedCount = completed.size - missingCount,
            missingItemsCount = missingCount,
            prunedCount = if (pruneMissing) missingCount else 0,
            isLowSpaceWarning = isLowSpace,
            freeSpaceBytes = freeSpaceBytes,
            importedCount = importedCount,
            scannedFolderCount = scannedFolderCount,
            needsFolderAccessGrant = needsFolderAccessGrant
        )
    }

    @OptIn(ExperimentalCoilApi::class)
    override suspend fun regenerateThumbnails(onlyMissingOrBlack: Boolean): ThumbnailRegenerationResult =
        withContext(Dispatchers.IO) {
            val completed = downloadDao.getCompletedDownloadsSnapshot()
            val thumbsDir = File(context.filesDir, "thumbnails").apply { mkdirs() }
            val imageLoader = context.imageLoader

            var scannedCount = 0
            var regeneratedCount = 0
            var skippedValidCount = 0
            var failedCount = 0

            val activeOrCompletedThumbs = downloadDao.getActiveOrCompletedSnapshot()
                .mapNotNull { it.thumbnailPath?.let { raw -> resolveLibraryFilesystemFile(raw)?.path ?: raw.trim() }?.takeIf { path -> path.isNotBlank() } }
                .toHashSet()

            for (entity in completed) {
                val category = resolveCategory(entity)
                if (category != MediaCategory.AUDIO && category != MediaCategory.VIDEO) continue

                val localPath = entity.localFilePath?.trim().orEmpty()
                val isHls = category == MediaCategory.VIDEO && (
                    PlexohDownloadsFolderScanner.isHlsPlaylist(entity.format) ||
                        entity.resolution.equals("HLS", ignoreCase = true) ||
                        PlexohDownloadsFolderScanner.isHlsPlaylist(localPath)
                    )
                // A playlist is not a video container: never send .m3u8 to frame extraction.
                if (isHls || !checkLocalFileExists(localPath)) continue

                scannedCount++
                val currentThumbClean = entity.thumbnailPath?.trim()?.let { resolveLibraryFilesystemFile(it)?.path ?: it }
                val isRemoteThumb = currentThumbClean?.startsWith("http://", true) == true ||
                    currentThumbClean?.startsWith("https://", true) == true ||
                    currentThumbClean?.startsWith("content://", true) == true
                val isVolatileCacheThumb = !currentThumbClean.isNullOrBlank() &&
                    currentThumbClean.startsWith(context.cacheDir.absolutePath + File.separator)
                val invalidLocalThumb = !currentThumbClean.isNullOrBlank() && !isRemoteThumb &&
                    !VideoThumbnailExtractor.isImageFileReadable(currentThumbClean)
                val isLegacySharedThumb = !currentThumbClean.isNullOrBlank() &&
                    File(currentThumbClean).parentFile?.absolutePath == thumbsDir.absolutePath
                val needsRegen = if (!onlyMissingOrBlack) {
                    true
                } else {
                    currentThumbClean.isNullOrBlank() || isLegacySharedThumb ||
                        (!isRemoteThumb && (isVolatileCacheThumb || invalidLocalThumb)) ||
                        (category == MediaCategory.VIDEO && !isRemoteThumb &&
                            VideoThumbnailExtractor.isImageFileMostlyBlack(currentThumbClean))
                }

                if (!needsRegen) {
                    skippedValidCount++
                    continue
                }

                val versionSuffix = "_r${System.currentTimeMillis()}"
                val newThumbPath = when (category) {
                    MediaCategory.AUDIO -> VideoThumbnailExtractor.extractEmbeddedAudioArtwork(
                        context = context,
                        audioPathOrUri = localPath,
                        thumbsDir = VideoThumbnailExtractor.audioThumbnailsDir(context),
                        outputBaseName = "${entity.id}_regen_${System.currentTimeMillis()}"
                    )
                    MediaCategory.VIDEO -> VideoThumbnailExtractor.extractBestThumbnailFromVideo(
                        context = context,
                        videoPathOrUri = localPath,
                        thumbsDir = VideoThumbnailExtractor.videoThumbnailsDir(context),
                        outputBaseName = entity.id,
                        versionSuffix = versionSuffix
                    ).second
                    else -> null
                }

                if (!newThumbPath.isNullOrBlank()) {
                    if (!currentThumbClean.isNullOrBlank() && currentThumbClean != newThumbPath) {
                        evictThumbnailCache(imageLoader, currentThumbClean)
                    }
                    downloadDao.updateThumbnailPath(entity.id, newThumbPath)
                    if (!currentThumbClean.isNullOrBlank() && currentThumbClean != newThumbPath) {
                        if (!isThumbnailPathReferenced(currentThumbClean)) {
                            runCatching {
                                val oldFile = File(currentThumbClean)
                                if (oldFile.isFile && VideoThumbnailExtractor.isThumbnailWithinRoot(oldFile, thumbsDir)) {
                                    oldFile.delete()
                                }
                            }
                            activeOrCompletedThumbs.remove(currentThumbClean)
                        }
                    }
                    activeOrCompletedThumbs.add(newThumbPath)
                    evictThumbnailCache(imageLoader, newThumbPath)
                    regeneratedCount++
                } else {
                    failedCount++
                }
            }

            // Clean orphaned generated thumbnails recursively, preserving every path still referenced by the library.
            thumbsDir.walkTopDown()
                .filter { it.isFile && it.absolutePath !in activeOrCompletedThumbs }
                .forEach { file -> runCatching { file.delete() } }

            ThumbnailRegenerationResult(
                scannedCount = scannedCount,
                regeneratedCount = regeneratedCount,
                skippedValidCount = skippedValidCount,
                failedCount = failedCount
            )
        }

    @OptIn(ExperimentalCoilApi::class)
    override suspend fun commitTrimmedMedia(
        sourceItem: LibraryItem,
        trimmedTempFile: File,
        outputTitle: String,
        outputExtension: String,
        extractAudioOnly: Boolean,
        replaceOriginal: Boolean
    ): Result<LibraryItem> = withContext(Dispatchers.IO) {
        runCatching {
            require(trimmedTempFile.isFile && trimmedTempFile.length() > 0L) {
                "El archivo recortado está vacío o no se generó correctamente"
            }

            val existing = downloadDao.getById(sourceItem.id)
            val cleanTitle = outputTitle.trim()
                .replace(Regex("""[\\/:*?"<>|]"""), "_")
                .ifBlank { "${sourceItem.title}_recorte" }
                .take(160)
            val cleanExt = outputExtension.trim()
                .removePrefix(".")
                .lowercase(Locale.US)
                .ifBlank { if (extractAudioOnly) "m4a" else "mp4" }

            val targetCategory = if (extractAudioOnly || cleanExt in AUDIO_EXTENSIONS) {
                "MUSIC"
            } else {
                "VIDEO"
            }
            val fileSizeBytes = trimmedTempFile.length().coerceAtLeast(0L)
            val probedMeta = probeTrimmedFileMetadata(trimmedTempFile, cleanExt, targetCategory, existing)

            val targetEntityId = if (replaceOriginal && existing != null) {
                existing.id
            } else {
                UUID.randomUUID().toString()
            }

            val thumbsDir = File(context.filesDir, "thumbnails").apply { mkdirs() }
            val newThumbPath = if (targetCategory == "VIDEO") {
                val (_, extractedThumb) = VideoThumbnailExtractor.extractBestThumbnailFromVideo(
                    context = context,
                    videoPathOrUri = trimmedTempFile.absolutePath,
                    thumbsDir = VideoThumbnailExtractor.videoThumbnailsDir(context),
                    outputBaseName = targetEntityId,
                    versionSuffix = "_t${System.currentTimeMillis()}"
                )
                extractedThumb
            } else {
                existing?.thumbnailPath ?: sourceItem.thumbnailPath
            }

            val resolvedDurationSec = if (probedMeta.durationSeconds > 0L) {
                probedMeta.durationSeconds
            } else if (targetCategory == "VIDEO") {
                VideoThumbnailExtractor.extractBestThumbnailFromVideo(
                    context = context,
                    videoPathOrUri = trimmedTempFile.absolutePath,
                    thumbsDir = VideoThumbnailExtractor.videoThumbnailsDir(context),
                    outputBaseName = targetEntityId,
                    versionSuffix = "_d${System.currentTimeMillis()}"
                ).first
            } else {
                0L
            }

            val resolvedMime = resolveTrimMimeType(cleanExt)
            val finalLocation = persistTrimmedPhysicalFile(
                sourceItem = sourceItem,
                existing = existing,
                trimmedTempFile = trimmedTempFile,
                cleanTitle = cleanTitle,
                cleanExt = cleanExt,
                resolvedMime = resolvedMime,
                replaceOriginal = replaceOriginal
            )

            val imageLoader = context.imageLoader
            if (replaceOriginal && existing != null) {
                val oldThumb = existing.thumbnailPath?.trim()?.let { resolveLibraryFilesystemFile(it)?.path ?: it }
                if (!oldThumb.isNullOrBlank() && oldThumb != newThumbPath) {
                    evictThumbnailCache(imageLoader, oldThumb)
                    runCatching {
                        val oldThumbFile = File(oldThumb)
                        if (oldThumbFile.isFile && VideoThumbnailExtractor.isThumbnailWithinRoot(oldThumbFile, thumbsDir)) {
                            oldThumbFile.delete()
                        }
                    }
                }
            }
            if (!newThumbPath.isNullOrBlank()) {
                evictThumbnailCache(imageLoader, newThumbPath)
            }

            val baseDir = existing?.outputDirectory?.let { File(it) } ?: resolvePlexohBaseDir()
            val savedEntity = if (replaceOriginal && existing != null) {
                existing.copy(
                    title = cleanTitle,
                    localFilePath = finalLocation,
                    format = cleanExt,
                    resolution = probedMeta.resolutionOrCodec,
                    sizeBytes = fileSizeBytes,
                    downloadedBytes = fileSizeBytes,
                    category = targetCategory,
                    status = MediaDownloadWorker.STATUS_COMPLETED,
                    progress = 100,
                    speedLabel = "Recortado",
                    errorMessage = null,
                    durationSeconds = resolvedDurationSec,
                    thumbnailPath = newThumbPath
                )
            } else {
                DownloadItemEntity(
                    id = targetEntityId,
                    sourceUrl = "local://trim/$targetEntityId",
                    title = cleanTitle,
                    localFilePath = finalLocation,
                    format = cleanExt,
                    resolution = probedMeta.resolutionOrCodec,
                    sizeBytes = fileSizeBytes,
                    category = targetCategory,
                    status = MediaDownloadWorker.STATUS_COMPLETED,
                    progress = 100,
                    speedLabel = "Recortado",
                    outputDirectory = baseDir.absolutePath,
                    platform = sourceItem.platform.ifBlank { "LOCAL" },
                    durationSeconds = resolvedDurationSec,
                    downloadedBytes = fileSizeBytes,
                    thumbnailPath = newThumbPath
                )
            }

            downloadDao.upsert(savedEntity)
            missingLocalIds.update { it - savedEntity.id }
            entityToLibraryItem(savedEntity, isAvailable = true)
        }.also {
            if (trimmedTempFile.exists()) {
                runCatching { trimmedTempFile.delete() }
            }
        }
    }

    private data class TrimmedFileMetadata(
        val durationSeconds: Long,
        val resolutionOrCodec: String
    )

    private fun probeTrimmedFileMetadata(
        file: File,
        ext: String,
        targetCategory: String,
        existing: DownloadItemEntity?
    ): TrimmedFileMetadata {
        val retriever = MediaMetadataRetriever()
        var durationSec = 0L
        var width = 0
        var height = 0
        var bitrate = 0L
        try {
            retriever.setDataSource(file.absolutePath)
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
            durationSec = (durationMs + 500L) / 1000L
            width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            bitrate = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toLongOrNull() ?: 0L
        } catch (_: Exception) {
        } finally {
            runCatching { retriever.release() }
        }

        val resolutionOrCodec = if (targetCategory == "MUSIC") {
            when (ext) {
                "flac" -> "FLAC Lossless"
                "wav" -> "WAV Lossless"
                "alac" -> "ALAC Lossless"
                "opus" -> "OPUS"
                "ogg" -> "OGG"
                "aac", "m4a" -> if (bitrate > 0L) "M4A ${bitrate / 1000L}kbps" else "AAC / M4A"
                "mp3" -> if (bitrate > 0L) "MP3 ${bitrate / 1000L}kbps" else "MP3"
                else -> ext.uppercase(Locale.US)
            }
        } else {
            val shortSide = minOf(width, height).takeIf { it > 0 } ?: maxOf(width, height)
            when {
                shortSide >= 2160 -> "2160p"
                shortSide >= 1440 -> "1440p"
                shortSide >= 1080 -> "1080p"
                shortSide >= 720 -> "720p"
                shortSide >= 480 -> "480p"
                shortSide >= 360 -> "360p"
                shortSide > 0 -> "${shortSide}p"
                else -> existing?.resolution?.takeIf { it.isNotBlank() } ?: ext.uppercase(Locale.US)
            }
        }
        return TrimmedFileMetadata(
            durationSeconds = durationSec,
            resolutionOrCodec = resolutionOrCodec
        )
    }

    private fun persistTrimmedPhysicalFile(
        sourceItem: LibraryItem,
        existing: DownloadItemEntity?,
        trimmedTempFile: File,
        cleanTitle: String,
        cleanExt: String,
        resolvedMime: String,
        replaceOriginal: Boolean
    ): String {
        val targetFileName = "$cleanTitle.$cleanExt"
        val oldPath = (existing?.localFilePath ?: sourceItem.filePath).trim()

        if (replaceOriginal && oldPath.isNotBlank()) {
            if (oldPath.startsWith("content://", ignoreCase = true)) {
                val oldUri = Uri.parse(oldPath)
                val oldDisplayName = resolveDisplayNameFromContentUri(oldPath).orEmpty()
                val sameNameAndExt = oldDisplayName.equals(targetFileName, ignoreCase = true)
                if (oldUri.authority == MediaStore.AUTHORITY && sameNameAndExt) {
                    val overwritten = runCatching {
                        val out = context.contentResolver.openOutputStream(oldUri, "wt")
                            ?: error("No se pudo sobrescribir el destino MediaStore")
                        out.use { stream ->
                            trimmedTempFile.inputStream().use { input ->
                                input.copyTo(stream, bufferSize = 64 * 1024)
                            }
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            val sizeValues = ContentValues().apply {
                                put(MediaStore.MediaColumns.SIZE, trimmedTempFile.length())
                            }
                            runCatching { context.contentResolver.update(oldUri, sizeValues, null, null) }
                        }
                        checkLocalFileExists(oldPath)
                    }.getOrDefault(false)
                    if (overwritten) {
                        return oldPath
                    }
                }
            } else {
                val oldFile = resolveLibraryFilesystemFile(oldPath) ?: File(oldPath)
                val targetDir = oldFile.parentFile?.takeIf { it.isDirectory && it.canWrite() }
                    ?: resolvePlexohBaseDir()
                val destFile = File(targetDir, targetFileName)
                val stageFile = File(targetDir, ".trim_stage_${UUID.randomUUID()}.$cleanExt")
                trimmedTempFile.inputStream().use { input ->
                    stageFile.outputStream().use { output -> input.copyTo(output, bufferSize = 64 * 1024) }
                }
                if (oldFile.exists() && oldFile.canonicalPath == destFile.canonicalPath) {
                    oldFile.delete()
                }
                val moved = stageFile.renameTo(destFile) || run {
                    stageFile.copyTo(destFile, overwrite = true)
                    stageFile.delete()
                    true
                }
                if (moved && destFile.exists() && destFile.length() > 0L) {
                    if (oldFile.exists() && oldFile.canonicalPath != destFile.canonicalPath) {
                        runCatching { deleteOwnedLibraryFile(oldPath) }
                    }
                    return destFile.absolutePath
                }
            }
        }

        val baseDir = resolvePlexohBaseDir()
        var privateCopy = File(baseDir, targetFileName)
        var suffix = 1
        while (privateCopy.exists()) {
            privateCopy = File(baseDir, "${cleanTitle}_$suffix.$cleanExt")
            suffix++
        }
        trimmedTempFile.inputStream().use { input ->
            privateCopy.outputStream().use { output -> input.copyTo(output, bufferSize = 64 * 1024) }
        }

        if (replaceOriginal && oldPath.isNotBlank()) {
            runCatching { deleteOwnedLibraryFile(oldPath) }
        }

        val namedForPublic = if (privateCopy.name != targetFileName) {
            val desired = File(baseDir, targetFileName)
            if (!desired.exists() && privateCopy.renameTo(desired)) desired else privateCopy
        } else {
            privateCopy
        }

        val exportedUri = exportLocalFileToPublicDownloads(namedForPublic, resolvedMime)
        return exportedUri?.toString() ?: namedForPublic.absolutePath
    }

    private fun resolveTrimMimeType(ext: String): String = when (ext.lowercase(Locale.US)) {
        "mp4", "m4v" -> "video/mp4"
        "webm" -> "video/webm"
        "mkv" -> "video/x-matroska"
        "mov" -> "video/quicktime"
        "mp3" -> "audio/mpeg"
        "m4a" -> "audio/mp4"
        "aac" -> "audio/aac"
        "flac" -> "audio/flac"
        "wav" -> "audio/wav"
        "ogg", "opus" -> "audio/ogg"
        else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
    }

    @OptIn(ExperimentalCoilApi::class)
    private fun evictThumbnailCache(imageLoader: coil.ImageLoader, rawPath: String) {
        val candidates = listOf(rawPath, "file://$rawPath")
        candidates.forEach { key ->
            runCatching { imageLoader.memoryCache?.remove(MemoryCache.Key(key)) }
            runCatching { imageLoader.diskCache?.remove(key) }
        }
    }

    private fun checkLocalFileExists(path: String?): Boolean {
        if (path.isNullOrBlank()) return false
        return if (path.startsWith("content://")) {
            runCatching {
                context.contentResolver.openAssetFileDescriptor(Uri.parse(path), "r")?.use { true } ?: false
            }.getOrDefault(false)
        } else {
            val f = resolveLibraryFilesystemFile(path) ?: return false
            f.exists() && f.length() > 0L
        }
    }

    private fun enqueueWork(downloadId: String, isBulk: Boolean = false) {
        val networkType = if (preferences.state.value.wifiOnlyDownloads) {
            NetworkType.UNMETERED
        } else {
            NetworkType.CONNECTED
        }
        val request = OneTimeWorkRequestBuilder<MediaDownloadWorker>()
            .setInputData(workDataOf(MediaDownloadWorker.KEY_DOWNLOAD_ID to downloadId))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(networkType).build())
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10L, TimeUnit.SECONDS)
            .addTag("plexoh_dl_$downloadId")
            .addTag(if (isBulk) "plexoh_bulk_lane" else "plexoh_priority_lane")
            .build()

        workManager.enqueueUniqueWork(
            "plexoh_dl_$downloadId",
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    private fun resolvePlexohBaseDir(): File {
        val appDownloads = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
        return File(appDownloads ?: context.filesDir, preferences.state.value.downloadSubfolder.ifBlank { "Plexoh" }).apply { mkdirs() }
    }

    private fun entityToProgress(entity: DownloadItemEntity): DownloadProgress {
        val status = when (entity.status) {
            MediaDownloadWorker.STATUS_QUEUED -> DownloadStatus.QUEUED
            MediaDownloadWorker.STATUS_DOWNLOADING -> DownloadStatus.DOWNLOADING
            MediaDownloadWorker.STATUS_PROCESSING -> DownloadStatus.PROCESSING
            MediaDownloadWorker.STATUS_PAUSED -> DownloadStatus.PAUSED
            MediaDownloadWorker.STATUS_COMPLETED -> DownloadStatus.COMPLETED
            MediaDownloadWorker.STATUS_FAILED -> DownloadStatus.FAILED
            else -> DownloadStatus.QUEUED
        }
        return DownloadProgress(
            downloadId = entity.id,
            title = entity.title,
            sourceUrl = entity.sourceUrl,
            category = resolveCategory(entity),
            resolutionOrCodec = entity.resolution,
            totalBytes = entity.sizeBytes,
            downloadedBytes = entity.downloadedBytes,
            progress = entity.progress / 100f,
            status = status,
            speedLabel = entity.speedLabel,
            errorMessage = entity.errorMessage,
            outputFilePath = entity.localFilePath,
            platform = entity.platform
        )
    }

    private fun entityToLibraryItem(entity: DownloadItemEntity, isAvailable: Boolean): LibraryItem {
        return LibraryItem(
            id = entity.id,
            title = entity.title,
            category = resolveCategory(entity),
            resolutionOrCodec = entity.resolution,
            sizeLabel = "${String.format(Locale.US, "%.1f", entity.sizeBytes / 1048576.0)} MB",
            sizeBytes = entity.sizeBytes,
            filePath = entity.localFilePath ?: "",
            createdAtMillis = entity.createdAtMillis,
            sourceUrl = entity.sourceUrl,
            isBatchItem = entity.batchId != null,
            platform = entity.platform,
            durationSeconds = entity.durationSeconds,
            subtitlePath = entity.subtitlePath,
            thumbnailPath = entity.thumbnailPath,
            isFileAvailable = isAvailable
        )
    }

    private fun resolveCategory(entity: DownloadItemEntity): MediaCategory {
        val rawCat = entity.category.trim().uppercase(Locale.US)
        val ext = entity.format.trim().lowercase(Locale.US)
        val fileExt = entity.localFilePath
            ?.substringAfterLast('.', "")
            ?.lowercase(Locale.US)
            .orEmpty()
        return when {
            rawCat == "MUSIC" || rawCat == "AUDIO" ||
                ext in AUDIO_EXTENSIONS || fileExt in AUDIO_EXTENSIONS -> MediaCategory.AUDIO
            rawCat == "IMAGE" || ext in IMAGE_EXTENSIONS || fileExt in IMAGE_EXTENSIONS -> MediaCategory.IMAGE
            rawCat == "OTHERS" || rawCat == "OTHER" -> MediaCategory.OTHERS
            rawCat == "BATCH" -> MediaCategory.BATCH
            else -> MediaCategory.VIDEO
        }
    }

    private companion object {
        val AUDIO_EXTENSIONS = setOf("mp3", "m4a", "aac", "flac", "wav", "ogg", "opus", "weba")
        val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "svg")
    }

    private fun entityToBatchSummary(entity: BulkBatchEntity): BulkBatchSummary {
        val resolvedQuality = BulkQualityOption.entries.firstOrNull {
            it.tag.equals(entity.quality, ignoreCase = true) ||
                it.label.equals(entity.quality, ignoreCase = true)
        } ?: BulkQualityOption.BEST
        return BulkBatchSummary(
            id = entity.id,
            folderName = entity.folderName,
            quality = resolvedQuality,
            totalLinks = entity.totalLinks,
            downloadedCount = entity.downloadedCount,
            skippedDuplicateCount = entity.skippedDuplicateCount,
            failedCount = entity.failedCount,
            createdAtMillis = entity.createdAtMillis
        )
    }
}

/**
 * Resolves only local filesystem paths and file:// URIs. Content URIs are deliberately
 * excluded because they must be handled through ContentResolver/SAF instead of java.io.File.
 */
internal fun resolveLibraryFilesystemFile(value: String): File? {
    val path = value.trim()
    if (path.isBlank()) return null
    if (path.startsWith("/")) return File(path)

    val uri = runCatching { java.net.URI(path) }.getOrNull() ?: return null
    if (!uri.scheme.equals("file", ignoreCase = true)) return null
    val authority = uri.authority
    if (!authority.isNullOrBlank() && !authority.equals("localhost", ignoreCase = true)) {
        return null
    }
    val decodedPath = uri.path?.takeIf { it.startsWith("/") && it.isNotBlank() } ?: return null
    return File(decodedPath)
}
