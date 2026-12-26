package com.sonora.hifi.data

import com.sonora.hifi.model.LyricLine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * Lyrics lookup for tracks without embedded lyrics (YouTube Music).
 *
 * Primary  : LRCLIB (lrclib.net) — synced LRC preferred, validated against title/artist/duration
 *            so we never attach another song's lyrics.
 * Fallback : lyrics.ovh (plain lyrics) when LRCLIB has nothing.
 */
class LyricsClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .callTimeout(10, TimeUnit.SECONDS)
        .build()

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

    // ---------- normalisation & validation ----------

    private val noise = Regex(
        """(?i)(\(|\[)\s*(official|lyric|audio|video|mv|music video|visualizer|hd|hq|4k|remaster\w*|live|acoustic|cover|full song|with lyrics|terjemahan).*?(\)|])"""
    )
    private val featRe = Regex("""(?i)\b(feat\.?|ft\.?|featuring)\s+[^,|(\[]+""")
    private val nonAlnum = Regex("""[^a-z0-9\s]""")
    private val spaces = Regex("""\s+""")

    private fun norm(s: String): String = s.lowercase()
        .replace(noise, " ")
        .replace(featRe, " ")
        .replace(nonAlnum, " ")
        .replace(spaces, " ")
        .trim()

    private fun cleanTitle(t: String): String {
        var s = t
        // "Artist - Title" / "Title | Artist" style YouTube titles
        if (s.contains(" - ")) s = s.substringAfter(" - ")
        if (s.contains(" | ")) s = s.substringBefore(" | ")
        return s.trim()
    }

    private fun cleanArtist(a: String): String =
        a.substringBefore(",").substringBefore("&").substringBefore(" x ").trim()

    private fun titleMatches(ourTitle: String, candidate: String): Boolean {
        val a = norm(ourTitle)
        val b = norm(candidate)
        if (a.isBlank() || b.isBlank()) return false
        if (a == b) return true
        if (b.contains(a) || a.contains(b)) return true
        // token overlap (>= 2/3 of tokens)
        val at = a.split(" ").filter { it.length > 2 }
        val bt = b.split(" ").toSet()
        if (at.isEmpty()) return false
        val hit = at.count { it in bt }
        return hit >= kotlin.math.ceil(at.size * 0.66).toInt()
    }

    private fun artistMatches(ourArtist: String, candidate: String): Boolean {
        val a = norm(cleanArtist(ourArtist))
        val b = norm(candidate)
        if (a.isBlank() || b.isBlank()) return false
        val at = a.split(" ").filter { it.length > 1 }
        val bt = b.split(" ").toSet()
        if (at.isEmpty()) return false
        return at.any { it in bt } || b.contains(a)
    }

    private fun getJson(url: String): String? = try {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "SonoraHiFi/1.1 (Android)")
            .header("Accept", "application/json")
            .build()
        client.newCall(req).execute().use { resp -> if (resp.isSuccessful) resp.body?.string() else null }
    } catch (_: Throwable) {
        null
    }

    private fun fromLrclibItem(item: JSONObject): List<LyricLine>? {
        val synced = item.optString("syncedLyrics").trim()
        if (synced.isNotBlank()) {
            val parsed = parseLrc(synced)
            if (parsed.isNotEmpty()) return parsed
        }
        val plain = item.optString("plainLyrics").trim()
        if (plain.isNotBlank()) {
            return plain.lines().map { it.trim() }.filter { it.isNotEmpty() }.take(150)
                .map { LyricLine(-1L, it) }
        }
        return null
    }

    suspend fun fetchLyrics(title: String, artist: String, durationMs: Long): List<LyricLine> =
        withContext(Dispatchers.IO) {
            val t = cleanTitle(title)
            val a = cleanArtist(artist)
            if (t.isBlank()) return@withContext emptyList()

            val durationSec = durationMs / 1000.0
            val q = URLEncoder.encode("$t $a".trim(), "UTF-8")
            val body = getJson("https://lrclib.net/api/search?q=$q")

            if (!body.isNullOrBlank()) {
                try {
                    val arr = JSONArray(body)
                    var best: List<LyricLine>? = null
                    var bestTier = 99
                    var bestScore = Double.MAX_VALUE

                    fun consider(line: JSONObject, tier: Int, score: Double, preferSynced: Boolean) {
                        if (tier > bestTier) return
                        val item = line
                        val synced = item.optString("syncedLyrics").trim()
                        val plain = item.optString("plainLyrics").trim()
                        val out: List<LyricLine>? = when {
                            preferSynced && synced.isNotBlank() -> parseLrc(synced).ifEmpty { null }
                            plain.isNotBlank() -> plain.lines().map { it.trim() }.filter { it.isNotEmpty() }.take(150)
                                .map { LyricLine(-1L, it) }
                            synced.isNotBlank() -> parseLrc(synced).ifEmpty { null }
                            else -> null
                        } ?: return
                        if (tier < bestTier || (tier == bestTier && score < bestScore)) {
                            bestTier = tier
                            bestScore = score
                            best = out
                        }
                    }

                    for (i in 0 until arr.length()) {
                        val item = arr.optJSONObject(i) ?: continue
                        if (item.optBoolean("instrumental", false)) continue
                        val candTitle = item.optString("trackName")
                        val candArtist = item.optString("artistName")
                        val candDuration = item.optDouble("duration", -1.0)

                        val nt = norm(t)
                        val nc = norm(candTitle)
                        val titleStrong = nt.isNotEmpty() && nc.isNotEmpty() && (nt == nc || nc.contains(nt) || nt.contains(nc))
                        val titleLoose = titleMatches(t, candTitle)
                        if (!titleStrong && !titleLoose) continue

                        val artistOk = artistMatches(a, candArtist)
                        val durOk = candDuration > 0 && durationSec > 0 && kotlin.math.abs(candDuration - durationSec) <= 6.0
                        val durDiff = if (candDuration > 0 && durationSec > 0) kotlin.math.abs(candDuration - durationSec) else 50.0

                        // tier 0: judul kuat + durasi cocok -> synced aman
                        // tier 1: judul longgar + artis cocok + durasi cocok -> synced aman
                        // tier 2: judul kuat tapi durasi beda -> plain (synced bakal meleset)
                        // tier 3: judul longgar + artis cocok -> plain
                        when {
                            durOk && titleStrong -> consider(item, 0, durDiff - (if (artistOk) 2.0 else 0.0), true)
                            durOk && titleLoose && artistOk -> consider(item, 1, durDiff, true)
                            titleStrong -> consider(item, 2, durDiff - (if (artistOk) 2.0 else 0.0), false)
                            titleLoose && artistOk -> consider(item, 3, durDiff, false)
                        }
                    }
                    val chosen = best
                    if (chosen != null) return@withContext chosen
                } catch (_: Throwable) {
                }
            }

            // 2) Fallback: lyrics.ovh (plain)
            val ovh = try {
                val url = "https://api.lyrics.ovh/v1/${URLEncoder.encode(a, "UTF-8")}/${URLEncoder.encode(t, "UTF-8")}"
                val b = getJson(url)
                if (b.isNullOrBlank()) null else {
                    val lyrics = JSONObject(b).optString("lyrics").trim()
                    if (lyrics.isBlank()) null else {
                        lyrics.lines().map { it.trim() }.filter { it.isNotEmpty() }.take(150)
                            .map { LyricLine(-1L, it) }
                    }
                }
            } catch (_: Throwable) {
                null
            }
            ovh ?: emptyList()
        }
}
