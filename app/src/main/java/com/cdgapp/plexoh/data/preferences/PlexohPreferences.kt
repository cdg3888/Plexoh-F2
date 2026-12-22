package com.cdgapp.plexoh.data.preferences

import android.content.Context
import com.cdgapp.plexoh.domain.model.*
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject

enum class DefaultSearchEngine(val label: String, val queryPrefix: String) {
    DUCKDUCKGO("DuckDuckGo", "https://duckduckgo.com/?q="),
    GOOGLE("Google", "https://www.google.com/search?q=")
}

data class PlexohSettingsState(
    val firstRunCompleted: Boolean = false,
    val browserHomeUrl: String = "",
    val browserUseInternalPlayer: Boolean = false,
    val searchEngine: DefaultSearchEngine = DefaultSearchEngine.DUCKDUCKGO,
    val userAgentMode: UserAgentMode = UserAgentMode.MOBILE,
    val snifferFilter: SnifferFilterConfig = SnifferFilterConfig(),
    val defaultBulkQuality: BulkQualityOption = BulkQualityOption.BEST,
    val defaultMusicAudioFormat: AudioQualityFormat = AudioQualityFormat.MP3,
    val downloadSubfolder: String = "Plexoh",
    val maxConcurrentDownloads: Int = 2,
    val wifiOnlyDownloads: Boolean = false,
    val youtubeEngine: YouTubeEnginePreference = YouTubeEnginePreference.NEWPIPE,
    val videoPlayerEngine: VideoPlayerEngine = VideoPlayerEngine.AUTO,
    val ytdlpChannel: String = "NIGHTLY",
    val updateCheckInterval: UpdateCheckInterval = UpdateCheckInterval.DAYS_7,
    val lastUpdateCheckMillis: Long = 0L,
    val showClipboardCardOnHome: Boolean = true,
    val showShortcutsOnHome: Boolean = true,
    val themeAccent: ThemeAccentOption = ThemeAccentOption.CYAN,
    val importedCookiesCount: Int = 0,
    val turboThreadsPerDownload: Int = 6,
    val downloadSubtitles: Boolean = false,
    val subtitleLanguage: String = "es,en",
    val embedMediaTags: Boolean = true,
    val captureModeEnabled: Boolean = false,
    val biometricLockMode: BiometricLockMode = BiometricLockMode.OFF,
    val simpleCacheMaxMb: Int = 256,
    val librarySortOrder: LibrarySortOrder = LibrarySortOrder.RECENT,
    val sleepTimerMinutes: Int = 0,
    val preferAvcCompatibility: Boolean = true,
    val castProtocolPreference: CastProtocolPreference = CastProtocolPreference.ASK_ALWAYS,
    val useLanProxyForProtectedCast: Boolean = true,
    val enableGlobalPictureInPicture: Boolean = false,
    val downloadsTreeUri: String = "",
    val audioTrimEngine: AudioTrimEnginePreference = AudioTrimEnginePreference.AUTO,
    val videoTrimEngine: VideoTrimEnginePreference = VideoTrimEnginePreference.AUTO,
    val trimAutoFallbackEnabled: Boolean = true,
    val lastNotifiedAppVersion: String = "",
    val lastAppUpdateCheckMillis: Long = 0L,
    val pendingAppUpdateToastVersion: String = "",
    val githubDiagnosticToken: String = ""
)

@Singleton
class PlexohPreferences @Inject constructor(
    @ApplicationContext context: Context
) {
    private val prefs = context.getSharedPreferences("plexoh_app_settings", Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(loadState())
    val state: StateFlow<PlexohSettingsState> = _state.asStateFlow()

    fun setFirstRunCompleted(completed: Boolean) = update {
        prefs.edit().putBoolean(KEY_FIRST_RUN_COMPLETED, completed).apply()
        it.copy(firstRunCompleted = completed)
    }

    fun setBrowserHomeUrl(url: String) = update {
        val clean = url.trim()
        prefs.edit().putString(KEY_BROWSER_HOME_URL, clean).apply()
        it.copy(browserHomeUrl = clean)
    }

    fun setSearchEngine(engine: DefaultSearchEngine) = update {
        prefs.edit().putString(KEY_SEARCH_ENGINE, engine.name).apply()
        it.copy(searchEngine = engine)
    }

    fun setBrowserUseInternalPlayer(enabled: Boolean) = update {
        prefs.edit().putBoolean(KEY_BROWSER_INTERNAL_PLAYER, enabled).apply()
        it.copy(browserUseInternalPlayer = enabled)
    }

    fun setUserAgentMode(mode: UserAgentMode) = update {
        prefs.edit().putString(KEY_USER_AGENT_MODE, mode.name).apply()
        it.copy(userAgentMode = mode)
    }

    fun setSnifferFilter(filter: SnifferFilterConfig) = update {
        prefs.edit()
            .putString(KEY_SNIFFER_TYPE, filter.mediaType.name)
            .putString(KEY_SNIFFER_AUDIO_FORMAT, filter.audioFormat.name)
            .putString(KEY_SNIFFER_QUALITY, filter.minQuality.name)
            .putString(KEY_SNIFFER_MIN_DURATION, filter.minDuration.name)
            .putBoolean(KEY_SNIFFER_HIDE_AUDIO_HLS, filter.hideAudioOnlyHls)
            .apply()
        it.copy(snifferFilter = filter)
    }

    fun setDefaultBulkQuality(quality: BulkQualityOption) = update {
        prefs.edit().putString(KEY_BULK_QUALITY, quality.name).apply()
        it.copy(defaultBulkQuality = quality)
    }

    fun setDefaultMusicAudioFormat(format: AudioQualityFormat) = update {
        prefs.edit().putString(KEY_MUSIC_AUDIO_FORMAT, format.name).apply()
        it.copy(defaultMusicAudioFormat = format)
    }

    fun setDownloadSubfolder(folder: String) = update {
        val clean = folder.trim().replace(Regex("""[\\/:*?"<>|]"""), "_").ifBlank { "Plexoh" }
        prefs.edit().putString(KEY_DOWNLOAD_SUBFOLDER, clean).apply()
        it.copy(downloadSubfolder = clean)
    }

    fun setMaxConcurrentDownloads(limit: Int) = update {
        val clamped = limit.coerceIn(1, 3)
        prefs.edit().putInt(KEY_MAX_CONCURRENT, clamped).apply()
        it.copy(maxConcurrentDownloads = clamped)
    }

    fun setThemeAccent(accent: ThemeAccentOption) = update {
        prefs.edit().putString(KEY_THEME_ACCENT, accent.name).apply()
        it.copy(themeAccent = accent)
    }

    fun setWifiOnlyDownloads(enabled: Boolean) = update {
        prefs.edit().putBoolean(KEY_WIFI_ONLY, enabled).apply()
        it.copy(wifiOnlyDownloads = enabled)
    }

    fun setYouTubeEngine(pref: YouTubeEnginePreference) = update {
        prefs.edit().putString(KEY_YOUTUBE_ENGINE, pref.name).apply()
        it.copy(youtubeEngine = pref)
    }

    fun setVideoPlayerEngine(engine: VideoPlayerEngine) = update {
        prefs.edit().putString(KEY_VIDEO_PLAYER_ENGINE, engine.name).apply()
        it.copy(videoPlayerEngine = engine)
    }

    fun setYtdlpChannel(channel: String) = update {
        prefs.edit().putString(KEY_YTDLP_CHANNEL, channel).apply()
        it.copy(ytdlpChannel = channel)
    }

    fun setUpdateCheckInterval(interval: UpdateCheckInterval) = update {
        prefs.edit().putString(KEY_UPDATE_INTERVAL, interval.name).apply()
        it.copy(updateCheckInterval = interval)
    }

    fun recordUpdateCheckTimestamp(timestampMillis: Long = System.currentTimeMillis()) = update {
        prefs.edit().putLong(KEY_LAST_UPDATE_CHECK, timestampMillis).apply()
        it.copy(lastUpdateCheckMillis = timestampMillis)
    }

    fun setShowClipboardCardOnHome(show: Boolean) = update {
        prefs.edit().putBoolean(KEY_SHOW_CLIPBOARD_HOME, show).apply()
        it.copy(showClipboardCardOnHome = show)
    }

    fun setShowShortcutsOnHome(show: Boolean) = update {
        prefs.edit().putBoolean(KEY_SHOW_SHORTCUTS_HOME, show).apply()
        it.copy(showShortcutsOnHome = show)
    }

    fun setImportedCookiesCount(count: Int) = update {
        prefs.edit().putInt(KEY_COOKIES_COUNT, count).apply()
        it.copy(importedCookiesCount = count)
    }

    fun setTurboThreadsPerDownload(threads: Int) = update {
        val clamped = threads.coerceIn(4, 8)
        prefs.edit().putInt(KEY_TURBO_THREADS, clamped).apply()
        it.copy(turboThreadsPerDownload = clamped)
    }

    fun setDownloadSubtitles(enabled: Boolean) = update {
        prefs.edit().putBoolean(KEY_DOWNLOAD_SUBTITLES, enabled).apply()
        it.copy(downloadSubtitles = enabled)
    }

    fun setSubtitleLanguage(lang: String) = update {
        val clean = lang.trim().ifBlank { "es,en" }
        prefs.edit().putString(KEY_SUBTITLE_LANGUAGE, clean).apply()
        it.copy(subtitleLanguage = clean)
    }

    fun setEmbedMediaTags(enabled: Boolean) = update {
        prefs.edit().putBoolean(KEY_EMBED_MEDIA_TAGS, enabled).apply()
        it.copy(embedMediaTags = enabled)
    }

    fun setCaptureModeEnabled(enabled: Boolean) = update {
        prefs.edit().putBoolean(KEY_CAPTURE_MODE_ENABLED, enabled).apply()
        it.copy(captureModeEnabled = enabled)
    }

    fun setBiometricLockMode(mode: BiometricLockMode) = update {
        prefs.edit().putString(KEY_BIOMETRIC_LOCK_MODE, mode.name).apply()
        it.copy(biometricLockMode = mode)
    }

    fun setSimpleCacheMaxMb(maxMb: Int) = update {
        val clamped = maxMb.coerceIn(64, 1024)
        prefs.edit().putInt(KEY_SIMPLE_CACHE_MAX_MB, clamped).apply()
        it.copy(simpleCacheMaxMb = clamped)
    }

    fun setLibrarySortOrder(order: LibrarySortOrder) = update {
        prefs.edit().putString(KEY_LIBRARY_SORT_ORDER, order.name).apply()
        it.copy(librarySortOrder = order)
    }

    fun setSleepTimerMinutes(minutes: Int) = update {
        val clamped = minutes.coerceAtLeast(0)
        prefs.edit().putInt(KEY_SLEEP_TIMER_MINUTES, clamped).apply()
        it.copy(sleepTimerMinutes = clamped)
    }

    fun setPreferAvcCompatibility(enabled: Boolean) = update {
        prefs.edit().putBoolean(KEY_PREFER_AVC_COMPATIBILITY, enabled).apply()
        it.copy(preferAvcCompatibility = enabled)
    }

    fun setCastProtocolPreference(pref: CastProtocolPreference) = update {
        prefs.edit().putString(KEY_CAST_PROTOCOL_PREF, pref.name).apply()
        it.copy(castProtocolPreference = pref)
    }

    fun setUseLanProxyForProtectedCast(enabled: Boolean) = update {
        prefs.edit().putBoolean(KEY_USE_LAN_PROXY_CAST, enabled).apply()
        it.copy(useLanProxyForProtectedCast = enabled)
    }

    fun setEnableGlobalPictureInPicture(enabled: Boolean) = update {
        prefs.edit().putBoolean(KEY_ENABLE_GLOBAL_PIP, enabled).apply()
        it.copy(enableGlobalPictureInPicture = enabled)
    }

    fun setDownloadsTreeUri(uriString: String) = update {
        val clean = uriString.trim()
        prefs.edit().putString(KEY_DOWNLOADS_TREE_URI, clean).apply()
        it.copy(downloadsTreeUri = clean)
    }

    fun setAudioTrimEngine(pref: AudioTrimEnginePreference) = update {
        prefs.edit().putString(KEY_AUDIO_TRIM_ENGINE, pref.name).apply()
        it.copy(audioTrimEngine = pref)
    }

    fun setVideoTrimEngine(pref: VideoTrimEnginePreference) = update {
        prefs.edit().putString(KEY_VIDEO_TRIM_ENGINE, pref.name).apply()
        it.copy(videoTrimEngine = pref)
    }

    fun setTrimAutoFallbackEnabled(enabled: Boolean) = update {
        prefs.edit().putBoolean(KEY_TRIM_AUTO_FALLBACK, enabled).apply()
        it.copy(trimAutoFallbackEnabled = enabled)
    }

    fun setLastNotifiedAppVersion(version: String) = update {
        val clean = version.trim()
        prefs.edit().putString(KEY_LAST_NOTIFIED_APP_VERSION, clean).apply()
        it.copy(lastNotifiedAppVersion = clean)
    }

    fun recordAppUpdateCheckTimestamp(timestampMillis: Long = System.currentTimeMillis()) = update {
        prefs.edit().putLong(KEY_LAST_APP_UPDATE_CHECK_MILLIS, timestampMillis).apply()
        it.copy(lastAppUpdateCheckMillis = timestampMillis)
    }

    fun setPendingAppUpdateToastVersion(version: String) = update {
        val clean = version.trim()
        prefs.edit().putString(KEY_PENDING_APP_UPDATE_TOAST_VERSION, clean).apply()
        it.copy(pendingAppUpdateToastVersion = clean)
    }

    fun setGithubDiagnosticToken(token: String) = update {
        val clean = token.trim()
        prefs.edit().putString(KEY_GITHUB_DIAGNOSTIC_TOKEN, clean).apply()
        it.copy(githubDiagnosticToken = clean)
    }

    fun getMusicSearchHistory(): List<String> = runCatching {
        val raw = prefs.getString(KEY_MUSIC_SEARCH_HISTORY, null) ?: return@runCatching emptyList()
        val json = JSONArray(raw)
        List(json.length()) { index -> json.getString(index) }
    }.getOrDefault(emptyList())

    fun addMusicSearchHistory(query: String) {
        val clean = query.trim()
        if (clean.isBlank()) return
        val updated = (listOf(clean) + getMusicSearchHistory()).distinct().take(12)
        prefs.edit()
            .putString(KEY_MUSIC_SEARCH_HISTORY, JSONArray(updated).toString())
            .apply()
    }

    fun replaceMusicSearchHistory(queries: List<String>) {
        val clean = queries.map { it.trim() }.filter { it.isNotBlank() }.distinct().take(12)
        prefs.edit()
            .putString(KEY_MUSIC_SEARCH_HISTORY, JSONArray(clean).toString())
            .apply()
    }

    fun getDomainDirectDownload(domain: String): Boolean? {
        val clean = domain.trim().lowercase()
        if (clean.isBlank()) return null
        if (!prefs.contains("$KEY_DOMAIN_PREFIX$clean")) return null
        return prefs.getBoolean("$KEY_DOMAIN_PREFIX$clean", false)
    }

    fun setDomainDirectDownload(domain: String, direct: Boolean) {
        val clean = domain.trim().lowercase()
        if (clean.isBlank()) return
        prefs.edit().putBoolean("$KEY_DOMAIN_PREFIX$clean", direct).apply()
    }

    fun clearRememberedDomains() {
        val editor = prefs.edit()
        prefs.all.keys.filter { it.startsWith(KEY_DOMAIN_PREFIX) }.forEach { editor.remove(it) }
        editor.apply()
    }

    fun exportSettingsJson(): JSONObject {
        val current = state.value
        return JSONObject().apply {
            put("browserHomeUrl", current.browserHomeUrl)
            put("browserUseInternalPlayer", current.browserUseInternalPlayer)
            put("searchEngine", current.searchEngine.name)
            put("userAgentMode", current.userAgentMode.name)
            put("defaultBulkQuality", current.defaultBulkQuality.name)
            put("defaultMusicAudioFormat", current.defaultMusicAudioFormat.name)
            put("downloadSubfolder", current.downloadSubfolder)
            put("maxConcurrentDownloads", current.maxConcurrentDownloads)
            put("wifiOnlyDownloads", current.wifiOnlyDownloads)
            put("youtubeEngine", current.youtubeEngine.name)
            put("videoPlayerEngine", current.videoPlayerEngine.name)
            put("ytdlpChannel", current.ytdlpChannel)
            put("updateCheckInterval", current.updateCheckInterval.name)
            put("showClipboardCardOnHome", current.showClipboardCardOnHome)
            put("showShortcutsOnHome", current.showShortcutsOnHome)
            put("themeAccent", current.themeAccent.name)
            put("turboThreadsPerDownload", current.turboThreadsPerDownload)
            put("downloadSubtitles", current.downloadSubtitles)
            put("subtitleLanguage", current.subtitleLanguage)
            put("embedMediaTags", current.embedMediaTags)
            put("biometricLockMode", current.biometricLockMode.name)
            put("simpleCacheMaxMb", current.simpleCacheMaxMb)
            put("librarySortOrder", current.librarySortOrder.name)
            put("preferAvcCompatibility", current.preferAvcCompatibility)
            put("castProtocolPreference", current.castProtocolPreference.name)
            put("useLanProxyForProtectedCast", current.useLanProxyForProtectedCast)
            put("enableGlobalPictureInPicture", current.enableGlobalPictureInPicture)
            put("audioTrimEngine", current.audioTrimEngine.name)
            put("videoTrimEngine", current.videoTrimEngine.name)
            put("trimAutoFallbackEnabled", current.trimAutoFallbackEnabled)
        }
    }

    fun importSettingsJson(obj: JSONObject) {
        if (obj.has("browserHomeUrl")) setBrowserHomeUrl(obj.optString("browserHomeUrl"))
        if (obj.has("browserUseInternalPlayer")) setBrowserUseInternalPlayer(obj.optBoolean("browserUseInternalPlayer", false))
        enumOrDefaultOrNull<DefaultSearchEngine>(obj.optString("searchEngine"))?.let(::setSearchEngine)
        enumOrDefaultOrNull<UserAgentMode>(obj.optString("userAgentMode"))?.let(::setUserAgentMode)
        enumOrDefaultOrNull<BulkQualityOption>(obj.optString("defaultBulkQuality"))?.let(::setDefaultBulkQuality)
        enumOrDefaultOrNull<AudioQualityFormat>(obj.optString("defaultMusicAudioFormat"))?.let(::setDefaultMusicAudioFormat)
        if (obj.has("downloadSubfolder")) setDownloadSubfolder(obj.optString("downloadSubfolder", "Plexoh"))
        if (obj.has("maxConcurrentDownloads")) setMaxConcurrentDownloads(obj.optInt("maxConcurrentDownloads", 2))
        if (obj.has("wifiOnlyDownloads")) setWifiOnlyDownloads(obj.optBoolean("wifiOnlyDownloads", false))
        enumOrDefaultOrNull<YouTubeEnginePreference>(obj.optString("youtubeEngine"))?.let(::setYouTubeEngine)
        enumOrDefaultOrNull<VideoPlayerEngine>(obj.optString("videoPlayerEngine"))?.let(::setVideoPlayerEngine)
        if (obj.has("ytdlpChannel")) setYtdlpChannel(obj.optString("ytdlpChannel", "NIGHTLY"))
        enumOrDefaultOrNull<UpdateCheckInterval>(obj.optString("updateCheckInterval"))?.let(::setUpdateCheckInterval)
        if (obj.has("showClipboardCardOnHome")) setShowClipboardCardOnHome(obj.optBoolean("showClipboardCardOnHome", true))
        if (obj.has("showShortcutsOnHome")) setShowShortcutsOnHome(obj.optBoolean("showShortcutsOnHome", true))
        enumOrDefaultOrNull<ThemeAccentOption>(obj.optString("themeAccent"))?.let(::setThemeAccent)
        if (obj.has("turboThreadsPerDownload")) setTurboThreadsPerDownload(obj.optInt("turboThreadsPerDownload", 6))
        if (obj.has("downloadSubtitles")) setDownloadSubtitles(obj.optBoolean("downloadSubtitles", false))
        if (obj.has("subtitleLanguage")) setSubtitleLanguage(obj.optString("subtitleLanguage", "es,en"))
        if (obj.has("embedMediaTags")) setEmbedMediaTags(obj.optBoolean("embedMediaTags", true))
        enumOrDefaultOrNull<BiometricLockMode>(obj.optString("biometricLockMode"))?.let(::setBiometricLockMode)
        if (obj.has("simpleCacheMaxMb")) setSimpleCacheMaxMb(obj.optInt("simpleCacheMaxMb", 256))
        enumOrDefaultOrNull<LibrarySortOrder>(obj.optString("librarySortOrder"))?.let(::setLibrarySortOrder)
        if (obj.has("preferAvcCompatibility")) setPreferAvcCompatibility(obj.optBoolean("preferAvcCompatibility", true))
        enumOrDefaultOrNull<CastProtocolPreference>(obj.optString("castProtocolPreference"))?.let(::setCastProtocolPreference)
        if (obj.has("useLanProxyForProtectedCast")) setUseLanProxyForProtectedCast(obj.optBoolean("useLanProxyForProtectedCast", true))
        if (obj.has("enableGlobalPictureInPicture")) setEnableGlobalPictureInPicture(obj.optBoolean("enableGlobalPictureInPicture", false))
        enumOrDefaultOrNull<AudioTrimEnginePreference>(obj.optString("audioTrimEngine"))?.let(::setAudioTrimEngine)
        enumOrDefaultOrNull<VideoTrimEnginePreference>(obj.optString("videoTrimEngine"))?.let(::setVideoTrimEngine)
        if (obj.has("trimAutoFallbackEnabled")) setTrimAutoFallbackEnabled(obj.optBoolean("trimAutoFallbackEnabled", true))
    }

    private fun update(block: (PlexohSettingsState) -> PlexohSettingsState) {
        _state.update(block)
    }

    private fun loadState(): PlexohSettingsState {
        val search =
            enumOrDefault(prefs.getString(KEY_SEARCH_ENGINE, null), DefaultSearchEngine.DUCKDUCKGO)
        val ua = enumOrDefault(prefs.getString(KEY_USER_AGENT_MODE, null), UserAgentMode.MOBILE)
        val snifferType =
            enumOrDefault(prefs.getString(KEY_SNIFFER_TYPE, null), SnifferMediaTypeFilter.ALL)
        val snifferAudioFormat =
            enumOrDefault(prefs.getString(KEY_SNIFFER_AUDIO_FORMAT, null), SnifferAudioFormatFilter.ALL)
        val snifferQual =
            enumOrDefault(prefs.getString(KEY_SNIFFER_QUALITY, null), SnifferQualityFilter.ALL)
        val snifferMinDuration =
            enumOrDefault(prefs.getString(KEY_SNIFFER_MIN_DURATION, null), SnifferDurationFilter.ALL)
        val snifferHideAudioHls = prefs.getBoolean(KEY_SNIFFER_HIDE_AUDIO_HLS, true)
        val bulkQual =
            enumOrDefault(prefs.getString(KEY_BULK_QUALITY, null), BulkQualityOption.BEST)
        val musicFormat =
            enumOrDefault(prefs.getString(KEY_MUSIC_AUDIO_FORMAT, null), AudioQualityFormat.MP3)
        val ytEngine =
            enumOrDefault(prefs.getString(KEY_YOUTUBE_ENGINE, null), YouTubeEnginePreference.NEWPIPE)
        val vpEngine =
            enumOrDefault(prefs.getString(KEY_VIDEO_PLAYER_ENGINE, null), VideoPlayerEngine.AUTO)
        val interval =
            enumOrDefault(prefs.getString(KEY_UPDATE_INTERVAL, null), UpdateCheckInterval.DAYS_7)
        val accent = enumOrDefault(prefs.getString(KEY_THEME_ACCENT, null), ThemeAccentOption.CYAN)
        val lockMode = enumOrDefault(prefs.getString(KEY_BIOMETRIC_LOCK_MODE, null), BiometricLockMode.OFF)
        val sortOrder = enumOrDefault(prefs.getString(KEY_LIBRARY_SORT_ORDER, null), LibrarySortOrder.RECENT)
        val castProto = enumOrDefault(prefs.getString(KEY_CAST_PROTOCOL_PREF, null), CastProtocolPreference.ASK_ALWAYS)
        val audioTrimEngine = enumOrDefault(prefs.getString(KEY_AUDIO_TRIM_ENGINE, null), AudioTrimEnginePreference.AUTO)
        val videoTrimEngine = enumOrDefault(prefs.getString(KEY_VIDEO_TRIM_ENGINE, null), VideoTrimEnginePreference.AUTO)

        return PlexohSettingsState(
            firstRunCompleted = prefs.getBoolean(KEY_FIRST_RUN_COMPLETED, false),
            browserHomeUrl = prefs.getString(KEY_BROWSER_HOME_URL, "") ?: "",
            browserUseInternalPlayer = prefs.getBoolean(KEY_BROWSER_INTERNAL_PLAYER, false),
            searchEngine = search,
            userAgentMode = ua,
            snifferFilter = SnifferFilterConfig(
                mediaType = snifferType,
                audioFormat = snifferAudioFormat,
                minQuality = snifferQual,
                minDuration = snifferMinDuration,
                hideAudioOnlyHls = snifferHideAudioHls
            ),
            defaultBulkQuality = bulkQual,
            defaultMusicAudioFormat = musicFormat,
            downloadSubfolder = prefs.getString(KEY_DOWNLOAD_SUBFOLDER, "Plexoh") ?: "Plexoh",
            maxConcurrentDownloads = prefs.getInt(KEY_MAX_CONCURRENT, 2).coerceIn(1, 3),
            wifiOnlyDownloads = prefs.getBoolean(KEY_WIFI_ONLY, false),
            youtubeEngine = ytEngine,
            videoPlayerEngine = vpEngine,
            ytdlpChannel = prefs.getString(KEY_YTDLP_CHANNEL, "NIGHTLY") ?: "NIGHTLY",
            updateCheckInterval = interval,
            lastUpdateCheckMillis = prefs.getLong(KEY_LAST_UPDATE_CHECK, 0L),
            showClipboardCardOnHome = prefs.getBoolean(KEY_SHOW_CLIPBOARD_HOME, true),
            showShortcutsOnHome = prefs.getBoolean(KEY_SHOW_SHORTCUTS_HOME, true),
            themeAccent = accent,
            importedCookiesCount = prefs.getInt(KEY_COOKIES_COUNT, 0),
            turboThreadsPerDownload = prefs.getInt(KEY_TURBO_THREADS, 6).coerceIn(4, 8),
            downloadSubtitles = prefs.getBoolean(KEY_DOWNLOAD_SUBTITLES, false),
            subtitleLanguage = prefs.getString(KEY_SUBTITLE_LANGUAGE, "es,en") ?: "es,en",
            embedMediaTags = prefs.getBoolean(KEY_EMBED_MEDIA_TAGS, true),
            captureModeEnabled = prefs.getBoolean(KEY_CAPTURE_MODE_ENABLED, false),
            biometricLockMode = lockMode,
            simpleCacheMaxMb = prefs.getInt(KEY_SIMPLE_CACHE_MAX_MB, 256).coerceIn(64, 1024),
            librarySortOrder = sortOrder,
            sleepTimerMinutes = prefs.getInt(KEY_SLEEP_TIMER_MINUTES, 0).coerceAtLeast(0),
            preferAvcCompatibility = prefs.getBoolean(KEY_PREFER_AVC_COMPATIBILITY, true),
            castProtocolPreference = castProto,
            useLanProxyForProtectedCast = prefs.getBoolean(KEY_USE_LAN_PROXY_CAST, true),
            enableGlobalPictureInPicture = prefs.getBoolean(KEY_ENABLE_GLOBAL_PIP, false),
            downloadsTreeUri = prefs.getString(KEY_DOWNLOADS_TREE_URI, "") ?: "",
            audioTrimEngine = audioTrimEngine,
            videoTrimEngine = videoTrimEngine,
            trimAutoFallbackEnabled = prefs.getBoolean(KEY_TRIM_AUTO_FALLBACK, true),
            lastNotifiedAppVersion = prefs.getString(KEY_LAST_NOTIFIED_APP_VERSION, "") ?: "",
            lastAppUpdateCheckMillis = prefs.getLong(KEY_LAST_APP_UPDATE_CHECK_MILLIS, 0L),
            pendingAppUpdateToastVersion = prefs.getString(KEY_PENDING_APP_UPDATE_TOAST_VERSION, "") ?: "",
            githubDiagnosticToken = prefs.getString(KEY_GITHUB_DIAGNOSTIC_TOKEN, "") ?: ""
        )
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(raw: String?, default: T): T =
        raw?.let { runCatching { enumValueOf<T>(it) }.getOrNull() } ?: default

    private inline fun <reified T : Enum<T>> enumOrDefaultOrNull(raw: String?): T? =
        raw?.takeIf { it.isNotBlank() }?.let { runCatching { enumValueOf<T>(it) }.getOrNull() }

    companion object {
        private const val KEY_FIRST_RUN_COMPLETED = "first_run_completed"
        private const val KEY_BROWSER_HOME_URL = "browser_home_url"
        private const val KEY_BROWSER_INTERNAL_PLAYER = "browser_use_internal_player"
        private const val KEY_SEARCH_ENGINE = "search_engine"
        private const val KEY_USER_AGENT_MODE = "user_agent_mode"
        private const val KEY_SNIFFER_TYPE = "sniffer_type"
        private const val KEY_SNIFFER_AUDIO_FORMAT = "sniffer_audio_format"
        private const val KEY_SNIFFER_QUALITY = "sniffer_quality"
        private const val KEY_SNIFFER_MIN_DURATION = "sniffer_min_duration"
        private const val KEY_SNIFFER_HIDE_AUDIO_HLS = "sniffer_hide_audio_hls"
        private const val KEY_BULK_QUALITY = "bulk_quality"
        private const val KEY_MUSIC_AUDIO_FORMAT = "music_audio_format"
        private const val KEY_DOWNLOAD_SUBFOLDER = "download_subfolder"
        private const val KEY_MAX_CONCURRENT = "max_concurrent_downloads"
        private const val KEY_WIFI_ONLY = "wifi_only"
        private const val KEY_THEME_ACCENT = "theme_accent"
        private const val KEY_YOUTUBE_ENGINE = "youtube_engine"
        private const val KEY_VIDEO_PLAYER_ENGINE = "video_player_engine"
        private const val KEY_YTDLP_CHANNEL = "ytdlp_channel"
        private const val KEY_UPDATE_INTERVAL = "update_interval"
        private const val KEY_LAST_UPDATE_CHECK = "last_update_check"
        private const val KEY_SHOW_CLIPBOARD_HOME = "show_clipboard_home"
        private const val KEY_SHOW_SHORTCUTS_HOME = "show_shortcuts_home"
        private const val KEY_COOKIES_COUNT = "cookies_count"
        private const val KEY_MUSIC_SEARCH_HISTORY = "music_search_history"
        private const val KEY_TURBO_THREADS = "turbo_threads_per_download"
        private const val KEY_DOWNLOAD_SUBTITLES = "download_subtitles"
        private const val KEY_SUBTITLE_LANGUAGE = "subtitle_language"
        private const val KEY_EMBED_MEDIA_TAGS = "embed_media_tags"
        private const val KEY_CAPTURE_MODE_ENABLED = "capture_mode_enabled"
        private const val KEY_BIOMETRIC_LOCK_MODE = "biometric_lock_mode"
        private const val KEY_SIMPLE_CACHE_MAX_MB = "simple_cache_max_mb"
        private const val KEY_LIBRARY_SORT_ORDER = "library_sort_order"
        private const val KEY_SLEEP_TIMER_MINUTES = "sleep_timer_minutes"
        private const val KEY_PREFER_AVC_COMPATIBILITY = "prefer_avc_compatibility"
        private const val KEY_CAST_PROTOCOL_PREF = "cast_protocol_preference"
        private const val KEY_USE_LAN_PROXY_CAST = "use_lan_proxy_for_protected_cast"
        private const val KEY_ENABLE_GLOBAL_PIP = "enable_global_picture_in_picture"
        private const val KEY_DOWNLOADS_TREE_URI = "downloads_tree_uri"
        private const val KEY_AUDIO_TRIM_ENGINE = "audio_trim_engine"
        private const val KEY_VIDEO_TRIM_ENGINE = "video_trim_engine"
        private const val KEY_TRIM_AUTO_FALLBACK = "trim_auto_fallback"
        private const val KEY_LAST_NOTIFIED_APP_VERSION = "last_notified_app_version"
        private const val KEY_LAST_APP_UPDATE_CHECK_MILLIS = "last_app_update_check_millis"
        private const val KEY_PENDING_APP_UPDATE_TOAST_VERSION = "pending_app_update_toast_version"
        private const val KEY_GITHUB_DIAGNOSTIC_TOKEN = "github_diagnostic_token"
        private const val KEY_DOMAIN_PREFIX = "domain_direct_download_"
    }
}
