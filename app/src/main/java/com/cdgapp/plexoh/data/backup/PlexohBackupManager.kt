package com.cdgapp.plexoh.data.backup

import android.content.Context
import android.net.Uri
import com.cdgapp.plexoh.data.local.CapturedLinkDao
import com.cdgapp.plexoh.data.local.CapturedLinkEntity
import com.cdgapp.plexoh.data.local.FavoriteSiteDao
import com.cdgapp.plexoh.data.local.FavoriteSiteEntity
import com.cdgapp.plexoh.data.local.ShieldAllowlistDao
import com.cdgapp.plexoh.data.local.WatchLaterDao
import com.cdgapp.plexoh.data.local.WatchLaterEntity
import com.cdgapp.plexoh.data.preferences.PlexohPreferences
import com.cdgapp.plexoh.data.preferences.DefaultSearchEngine
import com.cdgapp.plexoh.domain.model.AudioQualityFormat
import com.cdgapp.plexoh.domain.model.AudioTrimEnginePreference
import com.cdgapp.plexoh.domain.model.BiometricLockMode
import com.cdgapp.plexoh.domain.model.BulkQualityOption
import com.cdgapp.plexoh.domain.model.CastProtocolPreference
import com.cdgapp.plexoh.domain.model.LibrarySortOrder
import com.cdgapp.plexoh.domain.model.ShieldDohMode
import com.cdgapp.plexoh.domain.model.ThemeAccentOption
import com.cdgapp.plexoh.domain.model.UpdateCheckInterval
import com.cdgapp.plexoh.domain.model.UserAgentMode
import com.cdgapp.plexoh.domain.model.VideoPlayerEngine
import com.cdgapp.plexoh.domain.model.VideoTrimEnginePreference
import com.cdgapp.plexoh.domain.model.YouTubeEnginePreference
import com.cdgapp.plexoh.data.url.SocialUrlNormalizer
import com.cdgapp.plexoh.domain.contracts.ShieldFilterProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import java.math.BigDecimal
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
internal fun shouldImportLegacyRootShieldAllowlist(shield: org.json.JSONObject?): Boolean =
    shield?.has("allowlist") != true


@Singleton
class PlexohBackupManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val preferences: PlexohPreferences,
    private val watchLaterDao: WatchLaterDao,
    private val favoriteSiteDao: FavoriteSiteDao,
    private val capturedLinkDao: CapturedLinkDao,
    private val shieldAllowlistDao: ShieldAllowlistDao,
    private val shieldFilterProvider: ShieldFilterProvider
) {
    suspend fun exportBackupJson(uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val favorites = favoriteSiteDao.getAllFavoritesSnapshot()
            val watchLater = watchLaterDao.getAllSnapshot()
            val captured = capturedLinkDao.getAllSnapshot()
            val allowlist = shieldAllowlistDao.getAllHostsSnapshot()
            val searchHistory = preferences.getMusicSearchHistory()
            val shieldBackup = shieldFilterProvider.exportShieldBackupJson()
            val siteOverridesCount = shieldBackup.optJSONObject("siteOverrides")?.length() ?: 0

            val root = JSONObject().apply {
                put("version", 2)
                put("exportedAtMillis", System.currentTimeMillis())
                put("settings", preferences.exportSettingsJson())
                put("musicSearchHistory", JSONArray(searchHistory))
                put("shieldAllowlist", JSONArray(allowlist))
                put("shield", shieldBackup)
                put(
                    "favorites",
                    JSONArray().apply {
                        favorites.forEach { fav ->
                            put(
                                JSONObject().apply {
                                    put("id", fav.id)
                                    put("title", fav.title)
                                    put("url", fav.url)
                                    put("showOnHome", fav.showOnHome)
                                    put("createdAtMillis", fav.createdAtMillis)
                                }
                            )
                        }
                    }
                )
                put(
                    "watchLater",
                    JSONArray().apply {
                        watchLater.forEach { wl ->
                            put(
                                JSONObject().apply {
                                    put("id", wl.id)
                                    put("title", wl.title)
                                    put("streamUrl", wl.streamUrl)
                                    put("pageUrl", wl.pageUrl)
                                    put("headersJson", wl.headersJson)
                                    put("protocol", wl.protocol)
                                    put("resolution", wl.resolution)
                                    put("playlistName", wl.playlistName)
                                    put("addedAtMillis", wl.addedAtMillis)
                                    put("platform", wl.platform)
                                    put("durationSeconds", wl.durationSeconds)
                                }
                            )
                        }
                    }
                )
                put(
                    "capturedLinks",
                    JSONArray().apply {
                        captured.forEach { link ->
                            put(
                                JSONObject().apply {
                                    put("id", link.id)
                                    put("rawUrl", link.rawUrl)
                                    put("normalizedUrl", link.normalizedUrl)
                                    put("platform", link.platform)
                                    put("titleHint", link.titleHint)
                                    put("source", link.source)
                                    put("status", link.status)
                                    put("capturedAtMillis", link.capturedAtMillis)
                                    put("canonicalMediaKey", link.canonicalMediaKey)
                                }
                            )
                        }
                    }
                )
            }

            val backupBytes = root.toString(2).toByteArray(Charsets.UTF_8)
            PlexohBackupImportValidator.validateExportSize(backupBytes.size)

            context.contentResolver.openOutputStream(uri)?.use { stream ->
                stream.write(backupBytes)
                stream.flush()
            } ?: error("No se pudo abrir el archivo de respaldo para escritura")

            "Respaldo exportado (${favorites.size} favoritos, ${watchLater.size} Ver Después, ${captured.size} enlaces, $siteOverridesCount reglas por sitio)"
        }
    }

    suspend fun importBackupJson(uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val raw = context.contentResolver.openInputStream(uri)?.use {
                PlexohBackupImportValidator.readBoundedUtf8(it)
            } ?: error("No se pudo leer el archivo de respaldo")
            val root = JSONObject(raw)
            // Validate size, version and top-level structure before changing preferences or databases.
            PlexohBackupImportValidator.validate(root)

            root.optJSONObject("settings")?.let(preferences::importSettingsJson)

            root.optJSONArray("musicSearchHistory")?.let { arr ->
                val list = List(arr.length()) { idx -> arr.optString(idx) }.filter { it.isNotBlank() }
                preferences.replaceMusicSearchHistory(list)
            }

            var importedCount = 0

            root.optJSONObject("shield")?.let { shieldObj ->
                importedCount += shieldFilterProvider.importShieldBackupJson(shieldObj)
            }

            if (shouldImportLegacyRootShieldAllowlist(root.optJSONObject("shield"))) {
                root.optJSONArray("shieldAllowlist")?.let { arr ->
                    val items = List(arr.length()) { idx -> arr.optString(idx).trim().lowercase() }
                        .filter { it.isNotBlank() }
                    items.forEach { host -> shieldFilterProvider.addToAllowlist(host) }
                    importedCount += items.size
                }
            }

            root.optJSONArray("favorites")?.let { arr ->
                val favs = (0 until arr.length()).mapNotNull { idx ->
                    val obj = arr.optJSONObject(idx) ?: return@mapNotNull null
                    val url = obj.optString("url").trim()
                    if (url.isBlank()) return@mapNotNull null
                    FavoriteSiteEntity(
                        id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                        title = obj.optString("title").ifBlank { url },
                        url = url,
                        showOnHome = obj.optBoolean("showOnHome", true),
                        createdAtMillis = obj.optLong("createdAtMillis", System.currentTimeMillis())
                    )
                }
                if (favs.isNotEmpty()) {
                    favoriteSiteDao.upsertAll(favs)
                    importedCount += favs.size
                }
            }

            root.optJSONArray("watchLater")?.let { arr ->
                val items = (0 until arr.length()).mapNotNull { idx ->
                    val obj = arr.optJSONObject(idx) ?: return@mapNotNull null
                    val streamUrl = obj.optString("streamUrl").trim()
                    if (streamUrl.isBlank()) return@mapNotNull null
                    WatchLaterEntity(
                        id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                        title = obj.optString("title").ifBlank { "Multimedia" },
                        streamUrl = streamUrl,
                        pageUrl = obj.optString("pageUrl"),
                        headersJson = obj.optString("headersJson").takeIf { it.isNotBlank() && it != "null" },
                        protocol = obj.optString("protocol", "MP4"),
                        resolution = obj.optString("resolution").takeIf { it.isNotBlank() && it != "null" },
                        playlistName = obj.optString("playlistName", "Ver Después"),
                        addedAtMillis = obj.optLong("addedAtMillis", System.currentTimeMillis()),
                        platform = obj.optString("platform", "WEB"),
                        durationSeconds = obj.optLong("durationSeconds", 0L)
                    )
                }
                if (items.isNotEmpty()) {
                    watchLaterDao.upsertAll(items)
                    importedCount += items.size
                }
            }

            root.optJSONArray("capturedLinks")?.let { arr ->
                val links = (0 until arr.length()).mapNotNull { idx ->
                    val obj = arr.optJSONObject(idx) ?: return@mapNotNull null
                    val normalizedUrl = obj.optString("normalizedUrl").trim()
                    if (normalizedUrl.isBlank()) return@mapNotNull null
                    CapturedLinkEntity(
                        id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                        rawUrl = obj.optString("rawUrl").ifBlank { normalizedUrl },
                        normalizedUrl = normalizedUrl,
                        platform = obj.optString("platform", "WEB"),
                        titleHint = obj.optString("titleHint").takeIf { it.isNotBlank() && it != "null" },
                        source = obj.optString("source", "CLIPBOARD"),
                        status = obj.optString("status", "PENDING"),
                        capturedAtMillis = obj.optLong("capturedAtMillis", System.currentTimeMillis()),
                        canonicalMediaKey = obj.optString("canonicalMediaKey")
                            .takeIf { it.isNotBlank() && it != "null" }
                            ?: SocialUrlNormalizer.extractCanonicalMediaKey(normalizedUrl)
                    )
                }
                if (links.isNotEmpty()) {
                    capturedLinkDao.upsertAll(links)
                    importedCount += links.size
                }
            }

            "Respaldo restaurado ($importedCount elementos importados)"
        }
    }
}

/**
 * Defensive validation for user-selected backup files. This is deliberately performed before
 * importing any settings or database rows to avoid unbounded reads and obvious partial restores.
 */
internal object PlexohBackupImportValidator {
    const val MAX_BACKUP_BYTES = 10 * 1024 * 1024

    fun validateExportSize(sizeBytes: Int) {
        if (sizeBytes !in 1..MAX_BACKUP_BYTES) {
            throw IllegalArgumentException(
                "El respaldo supera el límite compatible de 10 MiB o está vacío."
            )
        }
    }

    private val objectArrays = setOf("favorites", "watchLater", "capturedLinks")
    private val stringArrays = setOf("musicSearchHistory", "shieldAllowlist")
    private val objectFields = setOf("settings", "shield")
    private val recognizedDataFields = objectArrays + stringArrays + objectFields

    private val stringFieldsByArray = mapOf(
        "favorites" to setOf("id", "title", "url"),
        "watchLater" to setOf(
            "id", "title", "streamUrl", "pageUrl", "headersJson", "protocol",
            "resolution", "playlistName", "platform"
        ),
        "capturedLinks" to setOf(
            "id", "rawUrl", "normalizedUrl", "platform", "titleHint", "source",
            "status", "canonicalMediaKey"
        )
    )
    private val booleanFieldsByArray = mapOf("favorites" to setOf("showOnHome"))
    private val numberFieldsByArray = mapOf(
        "favorites" to setOf("createdAtMillis"),
        "watchLater" to setOf("addedAtMillis", "durationSeconds"),
        "capturedLinks" to setOf("capturedAtMillis")
    )

    fun readBoundedUtf8(input: java.io.InputStream): String {
        val output = java.io.ByteArrayOutputStream(8 * 1024)
        val buffer = ByteArray(8 * 1024)
        var total = 0
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            if (count == 0) continue
            if (count > MAX_BACKUP_BYTES - total) {
                throw IllegalArgumentException("El archivo de respaldo supera el límite de 10 MiB.")
            }
            output.write(buffer, 0, count)
            total += count
        }
        if (total == 0) throw IllegalArgumentException("El archivo de respaldo está vacío.")
        return output.toString(Charsets.UTF_8.name())
    }

    fun validate(root: JSONObject) {
        if (root.has("version")) {
            val rawVersion = root.opt("version") as? Number
                ?: throw IllegalArgumentException("La versión del respaldo no es válida.")
            val version = rawVersion.toInt()
            if (rawVersion.toDouble() != version.toDouble() || version !in 1..2) {
                throw IllegalArgumentException("Versión de respaldo no compatible.")
            }
        }
        if (recognizedDataFields.none(root::has)) {
            throw IllegalArgumentException("El archivo no contiene datos de respaldo reconocidos.")
        }

        objectFields.forEach { key ->
            if (root.has(key) && root.opt(key) !is JSONObject) {
                throw IllegalArgumentException("La sección '$key' del respaldo no es válida.")
            }
        }
        objectArrays.forEach { key ->
            val value = root.opt(key)
            if (value != null && value !== JSONObject.NULL && value !is JSONArray) {
                throw IllegalArgumentException("La lista '$key' del respaldo no es válida.")
            }
            if (value is JSONArray) {
                for (index in 0 until value.length()) {
                    val item = value.optJSONObject(index)
                        ?: throw IllegalArgumentException("La entrada $index de '$key' no es válida.")
                    validateObjectFields(
                        section = key,
                        index = index,
                        item = item,
                        stringFields = stringFieldsByArray[key].orEmpty(),
                        booleanFields = booleanFieldsByArray[key].orEmpty(),
                        numberFields = numberFieldsByArray[key].orEmpty()
                    )
                }
            }
        }
        stringArrays.forEach { key ->
            val value = root.opt(key)
            if (value != null && value !== JSONObject.NULL && value !is JSONArray) {
                throw IllegalArgumentException("La lista '$key' del respaldo no es válida.")
            }
            if (value is JSONArray) {
                for (index in 0 until value.length()) {
                    if (value.opt(index) !is String) {
                        throw IllegalArgumentException("La entrada $index de '$key' no es válida.")
                    }
                }
            }
        }
        root.optJSONObject("settings")?.let(::validateSettings)
        root.optJSONObject("shield")?.let(::validateShieldSection)
    }


    private fun validateSettings(settings: JSONObject) {
        val stringFields = setOf(
            "browserHomeUrl", "searchEngine", "userAgentMode", "defaultBulkQuality",
            "defaultMusicAudioFormat", "downloadSubfolder", "youtubeEngine",
            "videoPlayerEngine", "ytdlpChannel", "updateCheckInterval", "themeAccent",
            "subtitleLanguage", "biometricLockMode", "librarySortOrder",
            "castProtocolPreference", "audioTrimEngine", "videoTrimEngine"
        )
        val booleanFields = setOf(
            "browserUseInternalPlayer", "wifiOnlyDownloads", "showClipboardCardOnHome",
            "showShortcutsOnHome", "downloadSubtitles", "embedMediaTags",
            "preferAvcCompatibility", "useLanProxyForProtectedCast",
            "enableGlobalPictureInPicture", "trimAutoFallbackEnabled"
        )
        val numberFields = setOf(
            "maxConcurrentDownloads", "turboThreadsPerDownload", "simpleCacheMaxMb"
        )

        stringFields.forEach { field ->
            if (settings.has(field) && settings.opt(field) !is String) {
                throw IllegalArgumentException("El ajuste '$field' del respaldo debe ser texto.")
            }
        }
        validateEnumField<DefaultSearchEngine>(settings, "searchEngine")
        validateEnumField<UserAgentMode>(settings, "userAgentMode")
        validateEnumField<BulkQualityOption>(settings, "defaultBulkQuality")
        validateEnumField<AudioQualityFormat>(settings, "defaultMusicAudioFormat")
        validateEnumField<YouTubeEnginePreference>(settings, "youtubeEngine")
        validateEnumField<VideoPlayerEngine>(settings, "videoPlayerEngine")
        validateEnumField<UpdateCheckInterval>(settings, "updateCheckInterval")
        validateEnumField<ThemeAccentOption>(settings, "themeAccent")
        validateEnumField<BiometricLockMode>(settings, "biometricLockMode")
        validateEnumField<LibrarySortOrder>(settings, "librarySortOrder")
        validateEnumField<CastProtocolPreference>(settings, "castProtocolPreference")
        validateEnumField<AudioTrimEnginePreference>(settings, "audioTrimEngine")
        validateEnumField<VideoTrimEnginePreference>(settings, "videoTrimEngine")
        booleanFields.forEach { field ->
            if (settings.has(field) && settings.opt(field) !is Boolean) {
                throw IllegalArgumentException("El ajuste '$field' del respaldo debe ser booleano.")
            }
        }
        numberFields.forEach { field ->
            val value = settings.opt(field)
            if (settings.has(field) &&
                (value !is Number || !isIntegerWithinIntRange(value))
            ) {
                throw IllegalArgumentException("El ajuste '$field' del respaldo debe ser un entero.")
            }
        }
    }

    private fun isIntegerWithinIntRange(value: Number): Boolean = runCatching {
        val decimal = BigDecimal(value.toString()).stripTrailingZeros()
        decimal.scale() <= 0 &&
            decimal >= BigDecimal.valueOf(Int.MIN_VALUE.toLong()) &&
            decimal <= BigDecimal.valueOf(Int.MAX_VALUE.toLong())
    }.getOrDefault(false)

    private inline fun <reified T : Enum<T>> validateEnumField(
        settings: JSONObject,
        field: String
    ) {
        if (!settings.has(field)) return
        val raw = settings.opt(field) as? String
            ?: throw IllegalArgumentException("El ajuste '$field' del respaldo debe ser texto.")
        if (runCatching { enumValueOf<T>(raw) }.isFailure) {
            throw IllegalArgumentException("El valor '$raw' del ajuste '$field' no es compatible.")
        }
    }

    private fun validateShieldSection(shield: JSONObject) {
        setOf("globalConfig", "siteOverrides", "siteRedirectAllowlist").forEach { field ->
            val value = shield.opt(field)
            if (value != null && value !== JSONObject.NULL && value !is JSONObject) {
                throw IllegalArgumentException("La sección 'shield.$field' del respaldo no es válida.")
            }
        }
        shield.optJSONObject("globalConfig")?.let { config ->
            val booleanFields = setOf(
                "blockAds", "blockPopups", "blockBackgroundTabs", "blockClickRedirects",
                "blockVideoPlayAds", "blockStrictNetwork", "blockTrackers",
                "blockThirdPartyCookies", "blockFingerprinting", "enableAntiAdblockDefuser"
            )
            booleanFields.forEach { field ->
                val value = config.opt(field)
                if (value != null && value !== JSONObject.NULL && value !is Boolean) {
                    throw IllegalArgumentException("El campo '$field' de 'shield.globalConfig' no es válido.")
                }
            }
            val dohMode = config.opt("dohMode")
            if (dohMode != null && dohMode !== JSONObject.NULL && dohMode !is String) {
                throw IllegalArgumentException("El campo 'dohMode' de 'shield.globalConfig' no es válido.")
            }
            if (dohMode is String && runCatching { enumValueOf<ShieldDohMode>(dohMode) }.isFailure) {
                throw IllegalArgumentException("El valor '$dohMode' de 'shield.globalConfig.dohMode' no es compatible.")
            }
        }

        val allowlist = shield.opt("allowlist")
        if (allowlist != null && allowlist !== JSONObject.NULL) {
            validateStringArray("shield.allowlist", allowlist)
        }
        shield.optJSONObject("siteOverrides")?.let { sites ->
            val keys = sites.keys()
            while (keys.hasNext()) {
                val host = keys.next()
                val modules = sites.opt(host)
                if (modules !is JSONObject) {
                    throw IllegalArgumentException("La entrada '$host' de 'shield.siteOverrides' no es válida.")
                }
                val moduleKeys = modules.keys()
                while (moduleKeys.hasNext()) {
                    val module = moduleKeys.next()
                    if (modules.opt(module) !is Boolean) {
                        throw IllegalArgumentException("El módulo '$module' del sitio '$host' en 'shield.siteOverrides' no es válido.")
                    }
                }
            }
        }
        shield.optJSONObject("siteRedirectAllowlist")?.let { sites ->
            val keys = sites.keys()
            while (keys.hasNext()) {
                val source = keys.next()
                validateStringArray("shield.siteRedirectAllowlist.$source", sites.opt(source))
            }
        }
        setOf("activeSourceLabel", "lastUpdatedLabel", "customRulesContent").forEach { field ->
            val value = shield.opt(field)
            if (value != null && value !== JSONObject.NULL && value !is String) {
                throw IllegalArgumentException("El campo '$field' de 'shield' no es válido.")
            }
        }
    }

    private fun validateStringArray(path: String, value: Any?) {
        if (value !is JSONArray) {
            throw IllegalArgumentException("La lista '$path' del respaldo no es válida.")
        }
        for (index in 0 until value.length()) {
            if (value.opt(index) !is String) {
                throw IllegalArgumentException("La entrada $index de '$path' no es válida.")
            }
        }
    }

    private fun isNonNegativeLong(value: Number): Boolean = runCatching {
        val decimal = BigDecimal(value.toString()).stripTrailingZeros()
        decimal.scale() <= 0 &&
            decimal >= BigDecimal.ZERO &&
            decimal <= BigDecimal.valueOf(Long.MAX_VALUE)
    }.getOrDefault(false)

    private fun validateObjectFields(
        section: String,
        index: Int,
        item: JSONObject,
        stringFields: Set<String>,
        booleanFields: Set<String>,
        numberFields: Set<String>
    ) {
        stringFields.forEach { field ->
            val value = item.opt(field)
            if (value != null && value !== JSONObject.NULL && value !is String) {
                throw IllegalArgumentException(
                    "El campo '$field' de la entrada $index en '$section' no es válido."
                )
            }
        }
        booleanFields.forEach { field ->
            val value = item.opt(field)
            if (value != null && value !== JSONObject.NULL && value !is Boolean) {
                throw IllegalArgumentException(
                    "El campo '$field' de la entrada $index en '$section' no es válido."
                )
            }
        }
        numberFields.forEach { field ->
            val value = item.opt(field)
            if (value != null && value !== JSONObject.NULL &&
                (value !is Number || !isNonNegativeLong(value))
            ) {
                throw IllegalArgumentException(
                    "El campo '$field' de la entrada $index en '$section' debe ser un entero no negativo."
                )
            }
        }
    }
}

