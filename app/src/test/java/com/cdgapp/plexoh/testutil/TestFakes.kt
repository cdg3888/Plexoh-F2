package com.cdgapp.plexoh.testutil

import com.cdgapp.plexoh.data.local.WatchLaterDao
import com.cdgapp.plexoh.data.local.WatchLaterEntity
import com.cdgapp.plexoh.domain.contracts.LibraryRepository
import com.cdgapp.plexoh.domain.contracts.MediaExtractorEngine
import com.cdgapp.plexoh.domain.contracts.ShieldFilterProvider
import com.cdgapp.plexoh.domain.contracts.StreamSnifferEngine
import com.cdgapp.plexoh.domain.model.AudioQualityFormat
import com.cdgapp.plexoh.domain.model.BlockReason
import com.cdgapp.plexoh.domain.model.BulkBatchMediaType
import com.cdgapp.plexoh.domain.model.BulkBatchSummary
import com.cdgapp.plexoh.domain.model.BulkEnqueueResult
import com.cdgapp.plexoh.domain.model.BulkQualityOption
import com.cdgapp.plexoh.domain.model.DetectedStream
import com.cdgapp.plexoh.domain.model.DohStats
import com.cdgapp.plexoh.domain.model.DownloadProgress
import com.cdgapp.plexoh.domain.model.DuplicateMediaMatch
import com.cdgapp.plexoh.domain.model.EngineStatus
import com.cdgapp.plexoh.domain.model.FilterStats
import com.cdgapp.plexoh.domain.model.FilterUpdateResult
import com.cdgapp.plexoh.domain.model.LibraryItem
import com.cdgapp.plexoh.domain.model.MediaCategory
import com.cdgapp.plexoh.domain.model.MediaDownloadRequest
import com.cdgapp.plexoh.domain.model.MediaFormatOption
import com.cdgapp.plexoh.domain.model.MediaMetadata
import com.cdgapp.plexoh.domain.model.ShieldConfig
import com.cdgapp.plexoh.domain.model.ShieldDohMode
import com.cdgapp.plexoh.domain.model.ShieldEvaluation
import com.cdgapp.plexoh.domain.model.ShieldModule
import com.cdgapp.plexoh.domain.model.ShieldProtectionMode
import com.cdgapp.plexoh.domain.model.ShieldResourceType
import com.cdgapp.plexoh.domain.model.StorageSyncResult
import com.cdgapp.plexoh.domain.model.ThumbnailRegenerationResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import org.json.JSONObject

class FakeShieldFilterProvider : ShieldFilterProvider {
    private val _shieldConfig = MutableStateFlow(ShieldConfig.balanced())
    override val shieldConfig: StateFlow<ShieldConfig> = _shieldConfig.asStateFlow()

    private val _filterStats = MutableStateFlow(FilterStats())
    override val filterStats: StateFlow<FilterStats> = _filterStats.asStateFlow()

    private val _dohStats = MutableStateFlow(DohStats())
    override val dohStats: StateFlow<DohStats> = _dohStats.asStateFlow()

    private val _blockedCount = MutableStateFlow(0)
    override val blockedCount: StateFlow<Int> = _blockedCount.asStateFlow()

    private val _allowlistedHosts = MutableStateFlow<List<String>>(emptyList())
    override val allowlistedHosts: StateFlow<List<String>> = _allowlistedHosts.asStateFlow()

    private val _videoAdSiteOverrides = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    override val videoAdSiteOverrides: StateFlow<Map<String, Boolean>> = _videoAdSiteOverrides.asStateFlow()

    private val _siteModuleOverrides =
        MutableStateFlow<Map<String, Map<ShieldModule, Boolean>>>(emptyMap())
    override val siteModuleOverrides: StateFlow<Map<String, Map<ShieldModule, Boolean>>> = _siteModuleOverrides.asStateFlow()

    private val _allowedRedirectsBySite = MutableStateFlow<Map<String, Set<String>>>(emptyMap())
    override val allowedRedirectsBySite: StateFlow<Map<String, Set<String>>> = _allowedRedirectsBySite.asStateFlow()

    var blockedHosts: Set<String> = emptySet()
    var nextUrlResult: Result<FilterUpdateResult> = Result.success(
        FilterUpdateResult(120, 4, "custom", "120 reglas cargadas")
    )
    var nextAllListsResult: Result<FilterUpdateResult> = Result.success(
        FilterUpdateResult(500, 12, "community", "Filtros comunitarios actualizados")
    )
    var nextFileResult: Result<FilterUpdateResult> = Result.success(
        FilterUpdateResult(80, 2, "file", "Archivo cargado")
    )
    var nextResetResult: Result<FilterUpdateResult> = Result.success(
        FilterUpdateResult(50, 1, "default", "Lista base restaurada")
    )
    var lastLoadedUrl: String? = null

    override suspend fun setMasterShieldEnabled(enabled: Boolean) {
        _shieldConfig.update { current ->
            if (enabled) ShieldConfig.strict(current.dohMode) else ShieldConfig.disabled(current.dohMode)
        }
    }

    override suspend fun applyProtectionMode(mode: ShieldProtectionMode) {
        _shieldConfig.update { current ->
            when (mode) {
                ShieldProtectionMode.OFF -> ShieldConfig.disabled(current.dohMode)
                ShieldProtectionMode.BALANCED -> ShieldConfig.balanced(current.dohMode)
                ShieldProtectionMode.STRICT -> ShieldConfig.strict(current.dohMode)
                ShieldProtectionMode.CUSTOM -> current
            }
        }
    }

    override suspend fun setBlockAds(enabled: Boolean) {
        _shieldConfig.update { it.copy(blockAds = enabled) }
    }

    override suspend fun setAntiAdblockDefuserEnabled(enabled: Boolean) {
        _shieldConfig.update { it.copy(enableAntiAdblockDefuser = enabled) }
    }

    override suspend fun setDohMode(mode: ShieldDohMode) {
        _shieldConfig.update { it.copy(dohMode = mode) }
    }

    override suspend fun setBlockPopups(enabled: Boolean) {
        _shieldConfig.update { it.copy(blockPopups = enabled) }
    }

    override suspend fun setBlockBackgroundTabs(enabled: Boolean) {
        _shieldConfig.update { it.copy(blockBackgroundTabs = enabled) }
    }

    override suspend fun setBlockClickRedirects(enabled: Boolean) {
        _shieldConfig.update { it.copy(blockClickRedirects = enabled) }
    }

    override suspend fun setBlockVideoPlayAds(enabled: Boolean) {
        _shieldConfig.update { it.copy(blockVideoPlayAds = enabled) }
    }

    override suspend fun setBlockStrictNetwork(enabled: Boolean) {
        _shieldConfig.update { it.copy(blockStrictNetwork = enabled) }
    }

    override suspend fun setBlockTrackers(enabled: Boolean) {
        _shieldConfig.update { it.copy(blockTrackers = enabled) }
    }

    override suspend fun setBlockThirdPartyCookies(enabled: Boolean) {
        _shieldConfig.update { it.copy(blockThirdPartyCookies = enabled) }
    }

    override suspend fun setBlockFingerprinting(enabled: Boolean) {
        _shieldConfig.update { it.copy(blockFingerprinting = enabled) }
    }

    override suspend fun loadRulesFromUrl(sourceUrl: String): Result<FilterUpdateResult> {
        lastLoadedUrl = sourceUrl
        return nextUrlResult
    }

    override suspend fun loadRulesFromFile(filePath: String): Result<FilterUpdateResult> =
        nextFileResult

    override suspend fun updateAllFilterLists(): Result<FilterUpdateResult> = nextAllListsResult

    override suspend fun resetToDefaultRules(): Result<FilterUpdateResult> = nextResetResult

    override suspend fun addToAllowlist(hostOrUrl: String) {
        val clean = hostOrUrl.trim().lowercase().removePrefix("www.")
        if (clean.isNotEmpty()) {
            _allowlistedHosts.update { (it + clean).distinct() }
        }
    }

    override suspend fun removeFromAllowlist(hostOrUrl: String) {
        val clean = hostOrUrl.trim().lowercase().removePrefix("www.")
        _allowlistedHosts.update { it.filterNot { host -> host == clean } }
    }

    override fun isHostAllowlisted(hostOrUrl: String?): Boolean {
        val clean = hostOrUrl?.trim()?.lowercase()?.removePrefix("www.") ?: return false
        return clean in _allowlistedHosts.value
    }

    override suspend fun setSiteModuleBlocking(
        hostOrUrl: String,
        module: ShieldModule,
        enabled: Boolean
    ) {
        val clean = hostOrUrl.trim().lowercase().removePrefix("www.")
        _siteModuleOverrides.update { current ->
            val siteMap = current[clean].orEmpty() + (module to enabled)
            current + (clean to siteMap)
        }
    }

    override suspend fun clearSiteModuleOverrides(hostOrUrl: String) {
        val clean = hostOrUrl.trim().lowercase().removePrefix("www.")
        _siteModuleOverrides.update { it - clean }
    }

    override fun isModuleBlockingActiveForSite(hostOrUrl: String?, module: ShieldModule): Boolean {
        if (isHostAllowlisted(hostOrUrl)) return false
        val clean = hostOrUrl?.trim()?.lowercase()?.removePrefix("www.")
        if (clean != null) {
            _siteModuleOverrides.value[clean]?.get(module)?.let { return it }
        }
        return _shieldConfig.value.isEnabled(module)
    }

    override fun getEffectiveConfigForSite(hostOrUrl: String?): ShieldConfig = _shieldConfig.value

    override fun hasSiteOverrides(hostOrUrl: String?): Boolean {
        val clean = hostOrUrl?.trim()?.lowercase()?.removePrefix("www.") ?: return false
        return clean in _siteModuleOverrides.value
    }

    override suspend fun setVideoPlayAdBlockingForSite(hostOrUrl: String, enabled: Boolean) {
        val clean = hostOrUrl.trim().lowercase().removePrefix("www.")
        _videoAdSiteOverrides.update { it + (clean to enabled) }
    }

    override suspend fun clearVideoPlayAdBlockingOverrideForSite(hostOrUrl: String) {
        val clean = hostOrUrl.trim().lowercase().removePrefix("www.")
        _videoAdSiteOverrides.update { it - clean }
    }

    override fun isVideoPlayAdBlockingActiveForSite(hostOrUrl: String?): Boolean =
        _shieldConfig.value.blockVideoPlayAds

    override fun evaluateRequest(
        url: String,
        pageHost: String?,
        isThirdParty: Boolean,
        resourceType: ShieldResourceType
    ): ShieldEvaluation {
        if (!_shieldConfig.value.blockAds || isHostAllowlisted(pageHost)) {
            return ShieldEvaluation(shouldBlock = false)
        }
        val matched = blockedHosts.firstOrNull { host -> url.contains(host, ignoreCase = true) }
        return if (matched != null) {
            ShieldEvaluation(shouldBlock = true, reason = BlockReason.AD_HOST, matchedRule = matched)
        } else {
            ShieldEvaluation(shouldBlock = false)
        }
    }

    override fun evaluateTrackerRequest(
        url: String,
        pageHost: String?,
        isThirdParty: Boolean
    ): ShieldEvaluation = ShieldEvaluation(shouldBlock = false)

    override fun evaluateVideoAdRequest(
        url: String,
        pageHost: String?,
        isThirdParty: Boolean
    ): ShieldEvaluation = ShieldEvaluation(shouldBlock = false)

    override fun evaluateRedirect(
        sourceUrl: String,
        targetUrl: String,
        hasUserGesture: Boolean
    ): Boolean = !hasUserGesture && _shieldConfig.value.blockPopups

    override fun allowTemporaryRedirect(targetUrl: String) = Unit

    override fun consumeTemporaryRedirectIfAllowed(targetUrl: String): Boolean = false

    override fun allowPersistentRedirect(sourceUrl: String?, targetUrl: String) = Unit

    override fun isPersistentRedirectAllowed(sourceUrl: String?, targetUrl: String): Boolean = false

    override suspend fun clearPersistentRedirectsForSite(hostOrUrl: String) = Unit

    override fun recordBlockedEvent(reason: BlockReason, url: String) {
        if (reason != BlockReason.ALLOWED) {
            _blockedCount.update { it + 1 }
        }
    }

    override fun resetBlockedCount() {
        _blockedCount.value = 0
    }

    override suspend fun exportShieldBackupJson(): JSONObject = JSONObject()

    override suspend fun importShieldBackupJson(obj: JSONObject): Int = 0
}

class FakeStreamSnifferEngine : StreamSnifferEngine {
    private val _detectedStreams = MutableStateFlow<List<DetectedStream>>(emptyList())
    override val detectedStreams: StateFlow<List<DetectedStream>> = _detectedStreams.asStateFlow()

    fun setStreams(streams: List<DetectedStream>) {
        _detectedStreams.value = streams
    }

    override fun inspectNetworkRequest(
        url: String,
        mimeType: String?,
        headers: Map<String, String>,
        sourceTitle: String?
    ): DetectedStream? = null

    override suspend fun scanPageStreams(pageUrl: String): Result<List<DetectedStream>> =
        Result.success(_detectedStreams.value)

    override fun recordYouTubeShortVisit(
        pageUrl: String,
        title: String,
        headers: Map<String, String>
    ) = Unit

    override fun recordSocialPost(
        postUrl: String,
        title: String,
        author: String?,
        platform: String,
        headers: Map<String, String>
    ) = Unit

    override fun clearDetectedStreams(preserveYouTubeShorts: Boolean) {
        _detectedStreams.update { current ->
            if (preserveYouTubeShorts) current.filter { it.isYouTubeShort } else emptyList()
        }
    }
}

class FakeLibraryRepository : LibraryRepository {
    data class EnqueuedCall(
        val sourceUrl: String,
        val title: String,
        val format: MediaFormatOption,
        val isBatch: Boolean,
        val headers: Map<String, String>,
        val secondarySourceUrl: String?,
        val thumbnailUrl: String?
    )

    private val _activeDownloads = MutableStateFlow<List<DownloadProgress>>(emptyList())
    override val activeDownloads: StateFlow<List<DownloadProgress>> = _activeDownloads.asStateFlow()

    private val _completedItems = MutableStateFlow<List<LibraryItem>>(emptyList())
    override val completedItems: StateFlow<List<LibraryItem>> = _completedItems.asStateFlow()

    private val _bulkBatches = MutableStateFlow<List<BulkBatchSummary>>(emptyList())
    override val bulkBatches: StateFlow<List<BulkBatchSummary>> = _bulkBatches.asStateFlow()

    private val _needsDownloadsFolderAccess = MutableStateFlow(false)
    override val needsDownloadsFolderAccess: StateFlow<Boolean> = _needsDownloadsFolderAccess.asStateFlow()

    val enqueuedDownloads = mutableListOf<EnqueuedCall>()
    val pausedIds = mutableListOf<String>()
    val retriedIds = mutableListOf<String>()
    val canceledIds = mutableListOf<String>()

    fun setCompletedItems(items: List<LibraryItem>) {
        _completedItems.value = items
    }

    fun setActiveDownloads(items: List<DownloadProgress>) {
        _activeDownloads.value = items
    }

    override fun enqueueDownload(
        sourceUrl: String,
        title: String,
        format: MediaFormatOption,
        isBatch: Boolean,
        headers: Map<String, String>,
        secondarySourceUrl: String?,
        thumbnailUrl: String?
    ) {
        enqueuedDownloads += EnqueuedCall(
            sourceUrl = sourceUrl,
            title = title,
            format = format,
            isBatch = isBatch,
            headers = headers,
            secondarySourceUrl = secondarySourceUrl,
            thumbnailUrl = thumbnailUrl
        )
    }

    override suspend fun enqueueDownloadPersisted(
        sourceUrl: String,
        title: String,
        format: MediaFormatOption,
        isBatch: Boolean,
        headers: Map<String, String>,
        secondarySourceUrl: String?,
        thumbnailUrl: String?
    ): Result<Unit> {
        enqueueDownload(sourceUrl, title, format, isBatch, headers, secondarySourceUrl, thumbnailUrl)
        return Result.success(Unit)
    }

    override suspend fun saveLocalDownloadBytes(
        bytes: ByteArray,
        fileName: String,
        mimeType: String?,
        sourceUrl: String
    ): Result<LibraryItem> = Result.success(
        LibraryItem(
            id = "saved-$fileName",
            title = fileName,
            category = MediaCategory.OTHERS,
            resolutionOrCodec = "BIN",
            sizeLabel = "${bytes.size} B",
            sizeBytes = bytes.size.toLong(),
            filePath = "/tmp/$fileName",
            createdAtMillis = 1L,
            sourceUrl = sourceUrl
        )
    )

    override suspend fun enqueueBulkBatch(
        folderName: String,
        rawUrls: List<String>,
        quality: BulkQualityOption,
        mediaType: BulkBatchMediaType,
        audioFormat: AudioQualityFormat,
        itemTitles: Map<String, String>,
        itemThumbnails: Map<String, String?>
    ): BulkEnqueueResult = BulkEnqueueResult("batch-1", rawUrls.size, 0)

    override suspend fun findAlreadyDownloadedUrls(urls: List<String>): Set<String> = emptySet()

    override suspend fun findExistingDownloadOrQueueMatch(rawUrl: String): DuplicateMediaMatch? = null

    override fun retryBatchFailed(batchId: String) = Unit

    override fun pauseDownload(downloadId: String) {
        pausedIds += downloadId
    }

    override fun retryDownload(downloadId: String) {
        retriedIds += downloadId
    }

    override fun retryDownloadWithAlternateEngine(downloadId: String) = Unit

    override fun cancelDownload(downloadId: String) {
        canceledIds += downloadId
    }

    override suspend fun deleteCompletedItems(itemIds: List<String>): Int {
        val before = _completedItems.value.size
        _completedItems.update { list -> list.filterNot { it.id in itemIds } }
        return before - _completedItems.value.size
    }

    override suspend fun verifyAndSyncLocalStorage(pruneMissing: Boolean): StorageSyncResult =
        StorageSyncResult(verifiedCount = _completedItems.value.size, missingItemsCount = 0, prunedCount = 0)

    override suspend fun scanAndImportDownloadsFolder(treeUriString: String?): StorageSyncResult =
        StorageSyncResult(verifiedCount = _completedItems.value.size, missingItemsCount = 0, prunedCount = 0)

    override suspend fun regenerateThumbnails(
        onlyMissingOrBlack: Boolean
    ): ThumbnailRegenerationResult =
        ThumbnailRegenerationResult(0, 0, 0, 0)

    override suspend fun commitTrimmedMedia(
        sourceItem: LibraryItem,
        trimmedTempFile: java.io.File,
        outputTitle: String,
        outputExtension: String,
        extractAudioOnly: Boolean,
        replaceOriginal: Boolean
    ): Result<LibraryItem> = Result.success(
        sourceItem.copy(
            id = if (replaceOriginal) sourceItem.id else "trim-${sourceItem.id}",
            title = outputTitle,
            category = if (extractAudioOnly) MediaCategory.AUDIO else sourceItem.category,
            filePath = trimmedTempFile.absolutePath
        )
    )

    override suspend fun renameLibraryItem(itemId: String, newTitle: String): Result<LibraryItem> {
        val item = _completedItems.value.firstOrNull { it.id == itemId }
            ?: return Result.failure(IllegalArgumentException("Item not found"))
        val updated = item.copy(title = newTitle)
        _completedItems.update { list ->
            list.map { if (it.id == itemId) updated else it }
        }
        return Result.success(updated)
    }
}

class FakeMediaExtractorEngine : MediaExtractorEngine {
    private val _engineStatus = MutableStateFlow(
        EngineStatus(name = "TestEngine", version = "1.0.0", lastUpdatedLabel = "Hoy")
    )
    override val engineStatus: StateFlow<EngineStatus> = _engineStatus.asStateFlow()

    var updateResult: Result<String> = Result.success("Motor actualizado")

    override suspend fun extractMetadata(url: String): Result<MediaMetadata> =
        Result.failure(UnsupportedOperationException("Not configured"))

    override suspend fun search(
        query: String,
        filterAudioOnly: Boolean
    ): Result<List<MediaMetadata>> =
        Result.success(emptyList())

    override fun downloadMedia(request: MediaDownloadRequest): Flow<DownloadProgress> = emptyFlow()

    override suspend fun updateEngine(): Result<String> = updateResult
}

class FakeWatchLaterDao : WatchLaterDao {
    private val itemsFlow = MutableStateFlow<List<WatchLaterEntity>>(emptyList())

    override fun observeAll(): Flow<List<WatchLaterEntity>> = itemsFlow

    override fun observePlaylistNames(): Flow<List<String>> = itemsFlow.map { items ->
        items.map { it.playlistName }.distinct().sorted()
    }

    override suspend fun getAllSnapshot(): List<WatchLaterEntity> = itemsFlow.value

    override suspend fun upsert(item: WatchLaterEntity) {
        itemsFlow.update { current ->
            listOf(item) + current.filterNot { it.id == item.id }
        }
    }

    override suspend fun upsertAll(items: List<WatchLaterEntity>) {
        itemsFlow.update { current ->
            val newIds = items.map { it.id }.toSet()
            items + current.filterNot { it.id in newIds }
        }
    }

    override suspend fun deleteById(id: String) {
        itemsFlow.update { current -> current.filterNot { it.id == id } }
    }
}
