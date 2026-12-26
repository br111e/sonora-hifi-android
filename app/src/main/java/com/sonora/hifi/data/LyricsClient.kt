package com.sonora.hifi.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * Fetches plain lyrics from LRCLIB (lrclib.net, free & no auth) for tracks that
 * don't carry embedded lyrics (e.g. YouTube Music search results).
 */
class LyricsClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .callTimeout(10, TimeUnit.SECONDS)
        .build()

    suspend fun fetchLyrics(title: String, artist: String, durationMs: Long): List<String> =
        withContext(Dispatchers.IO) {
            val cleanTitle = title.substringBefore("(").substringBefore("[").substringBefore("|").trim()
            val cleanArtist = artist.substringBefore(",").substringBefore("&").substringBefore("feat").trim()
            if (cleanTitle.isBlank()) return@withContext emptyList()

            val query = URLEncoder.encode("$cleanTitle $cleanArtist".trim(), "UTF-8")
            val url = "https://lrclib.net/api/search?q=$query"
            try {
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", "SonoraHiFi/1.0 (Android)")
                    .header("Accept", "application/json")
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@withContext emptyList()
                    val body = resp.body?.string().orEmpty()
                    if (body.isBlank()) return@withContext emptyList()
                    val arr: JSONArray = JSONArray(body)
                    if (arr.length() == 0) return@withContext emptyList()

                    val durationSec = durationMs / 1000.0
                    var best: String? = null
                    var bestScore = Double.MAX_VALUE
                    for (i in 0 until arr.length()) {
                        val item = arr.optJSONObject(i) ?: continue
                        val plain = item.optString("plainLyrics").trim()
                        if (plain.isBlank()) continue
                        val d = item.optDouble("duration", -1.0)
                        val score = if (d > 0 && durationSec > 0) kotlin.math.abs(d - durationSec) else 5.0
                        if (score < bestScore) {
                            bestScore = score
                            best = plain
                        }
                        if (score <= 2.0) break
                    }
                    if (best.isNullOrBlank()) return@withContext emptyList()
                    best.lines()
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                        .take(120)
                }
            } catch (_: Throwable) {
                emptyList()
            }
        }
}
