package com.sonora.hifi.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.net.URLEncoder
import com.sonora.hifi.model.LyricLine
import java.util.concurrent.TimeUnit

/**
 * Fetches lyrics from LRCLIB (lrclib.net, free & no auth) for tracks that don't carry
 * embedded lyrics (YouTube Music search results). Prefers timestamped LRC (synced) lyrics.
 */
class LyricsClient {

    private val lrcTag = Regex("\\[(\\d{1,3}):(\\d{1,2})(?:[.:](\\d{1,3}))?]")

    private fun parseLrc(synced: String): List<LyricLine> {
        val out = mutableListOf<LyricLine>()
        for (raw in synced.lines()) {
            val line = raw.trim()
            if (line.isEmpty()) continue
            val tags = lrcTag.findAll(line).toList()
            if (tags.isEmpty()) continue
            val text = line.substring(tags.last().range.last + 1).trim()
            if (text.isEmpty()) continue
            for (t in tags) {
                val min = t.groupValues[1].toLongOrNull() ?: 0L
                val sec = t.groupValues[2].toLongOrNull() ?: 0L
                val frac = t.groupValues[3]
                val ms = when (frac.length) {
                    1 -> (frac.toLongOrNull() ?: 0L) * 100
                    2 -> (frac.toLongOrNull() ?: 0L) * 10
                    else -> frac.take(3).toLongOrNull() ?: 0L
                }
                out += LyricLine(timeMs = (min * 60 + sec) * 1000 + ms, text = text)
            }
        }
        return out.sortedBy { it.timeMs }
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .callTimeout(10, TimeUnit.SECONDS)
        .build()

    suspend fun fetchLyrics(title: String, artist: String, durationMs: Long): List<LyricLine> =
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
                    var bestSynced: List<LyricLine>? = null
                    var bestPlain: List<LyricLine>? = null
                    var scoreSynced = Double.MAX_VALUE
                    var scorePlain = Double.MAX_VALUE
                    for (i in 0 until arr.length()) {
                        val item = arr.optJSONObject(i) ?: continue
                        val d = item.optDouble("duration", -1.0)
                        val score = if (d > 0 && durationSec > 0) kotlin.math.abs(d - durationSec) else 5.0
                        val synced = item.optString("syncedLyrics").trim()
                        if (synced.isNotBlank() && score < scoreSynced) {
                            val parsed = parseLrc(synced)
                            if (parsed.isNotEmpty()) {
                                bestSynced = parsed
                                scoreSynced = score
                            }
                        }
                        val plain = item.optString("plainLyrics").trim()
                        if (plain.isNotBlank() && score < scorePlain) {
                            bestPlain = plain.lines().map { it.trim() }.filter { it.isNotEmpty() }.take(120)
                                .map { LyricLine(-1L, it) }
                            scorePlain = score
                        }
                        if (scoreSynced <= 2.0) break
                    }
                    bestSynced ?: bestPlain ?: emptyList()
                }
            } catch (_: Throwable) {
                emptyList()
            }
        }
}
