package com.cdgapp.plexoh.karaoke.data.lyrics

import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class LyricLine(val timestampMs: Long, val text: String)

@Singleton
class LrclibLyricsRepository @Inject constructor(
    private val okHttpClient: OkHttpClient
) {
    suspend fun searchLyrics(trackName: String, artistName: String): List<LyricLine> = withContext(Dispatchers.IO) {
        try {
            val url = "https://lrclib.net/api/search".toHttpUrl().newBuilder()
                .addQueryParameter("q", "$trackName $artistName")
                .build()
            val request = Request.Builder().url(url).build()
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext emptyList()
                val jsonArray = JSONArray(response.body?.string().orEmpty())
                if (jsonArray.length() > 0) {
                    val obj = jsonArray.getJSONObject(0)
                    val syncedLyrics = obj.optString("syncedLyrics", "")
                    if (syncedLyrics.isNotBlank()) {
                        return@withContext parseLrc(syncedLyrics)
                    }
                }
            }
        } catch (_: Exception) {}
        emptyList()
    }

    fun parseLrc(lrcContent: String): List<LyricLine> {
        val lines = mutableListOf<LyricLine>()
        val regex = Regex("""\[(\d{2}):(\d{2})\.(\d{2,3})](.*)""")
        lrcContent.lineSequence().forEach { line ->
            val match = regex.find(line.trim())
            if (match != null) {
                val min = match.groupValues[1].toLong()
                val sec = match.groupValues[2].toLong()
                val millisPart = match.groupValues[3]
                val millis = if (millisPart.length == 2) millisPart.toLong() * 10L else millisPart.toLong()
                val text = match.groupValues[4].trim()
                val totalMs = (min * 60L + sec) * 1000L + millis
                lines.add(LyricLine(totalMs, text))
            }
        }
        return lines.sortedBy { it.timestampMs }
    }
}
