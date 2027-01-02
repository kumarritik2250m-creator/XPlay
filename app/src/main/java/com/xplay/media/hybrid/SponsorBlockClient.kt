package com.xplay.media.hybrid

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class SponsorSegment(
    val uuid: String,
    val category: String,
    val startMs: Long,
    val endMs: Long,
) {
    val label: String
        get() = when (category.lowercase()) {
            "sponsor" -> "Skipped sponsor"
            "intro" -> "Skipped intro"
            "outro" -> "Skipped outro"
            "selfpromo" -> "Skipped self-promo"
            else -> "Skipped segment"
        }
}

/**
 * Lightweight, non-blocking SponsorBlock API client.
 * Fails silently and returns an empty list on any error or timeout so playback is never delayed.
 */
object SponsorBlockClient {
    private const val BASE_URL = "https://sponsor.ajay.app/api/skipSegments"
    private const val CATEGORIES_JSON = "[\"sponsor\",\"intro\",\"outro\",\"selfpromo\"]"
    private const val TIMEOUT_MS = 3_500

    suspend fun fetchSegments(videoId: String): List<SponsorSegment> = withContext(Dispatchers.IO) {
        if (videoId.isBlank()) return@withContext emptyList()
        var conn: HttpURLConnection? = null
        try {
            val encodedId = URLEncoder.encode(videoId, "UTF-8")
            val encodedCats = URLEncoder.encode(CATEGORIES_JSON, "UTF-8")
            val url = URL("$BASE_URL?videoID=$encodedId&categories=$encodedCats")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                useCaches = true
                setRequestProperty("Accept", "application/json")
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                return@withContext emptyList()
            }
            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            if (body.isBlank()) return@withContext emptyList()
            val arr = JSONArray(body)
            val result = ArrayList<SponsorSegment>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val segArr = obj.optJSONArray("segment") ?: continue
                if (segArr.length() < 2) continue
                val startSec = segArr.optDouble(0, -1.0)
                val endSec = segArr.optDouble(1, -1.0)
                if (!startSec.isFinite() || !endSec.isFinite() || startSec < 0.0 || endSec <= startSec + 0.5) {
                    continue
                }
                result.add(
                    SponsorSegment(
                        uuid = obj.optString("UUID", "${videoId}_$i"),
                        category = obj.optString("category", "sponsor"),
                        startMs = (startSec * 1000.0).toLong(),
                        endMs = (endSec * 1000.0).toLong(),
                    ),
                )
            }
            result.sortedBy { it.startMs }
        } catch (_: Throwable) {
            emptyList()
        } finally {
            runCatching { conn?.disconnect() }
        }
    }
}
