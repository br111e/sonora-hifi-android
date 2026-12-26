package com.sonora.hifi.data

import com.sonora.hifi.model.Track
import com.sonora.hifi.model.TrackSourceType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class YtAudioStream(
    val url: String,
    val bitrateKbps: Int,
    val codec: String,
    val mimeType: String,
    val sampleRateHz: Int = 48000,
    val bitDepth: Int = 16
)

/**
 * YouTube Music (ad-free) streaming client.
 *
 * Resolves audio streams through public Piped API instances first and falls back to
 * Invidious instances when Piped is down. No API key / no login / no ads.
 * The highest bitrate audio-only stream is always selected (AAC 256 kbps or Opus 160 kbps).
 */
class YouTubeMusicClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .callTimeout(15, TimeUnit.SECONDS)
        .build()

    companion object {
        /** Public Piped API instances (YouTube Music search + audio streams). */
        val DEFAULT_PIPED = listOf(
            "https://pipedapi.kavin.rocks",
            "https://pipedapi.adminforge.de",
            "https://api.piped.private.coffee",
            "https://pipedapi.leptons.xyz",
            "https://piped-api.lunar.icu",
            "https://pipedapi.drgns.space",
            "https://pipedapi.ducks.party",
            "https://pipedapi.reallyaweso.me"
        )

        /** Public Invidious API instances used as fallback. */
        val DEFAULT_INVIDIOUS = listOf(
            "https://inv.nadeko.net",
            "https://invidious.nerdvpn.de",
            "https://yewtu.be",
            "https://iv.melmac.space",
            "https://invidious.f5.si",
            "https://invidious.privacyredirect.com"
        )

        private fun codecFromMime(mime: String): String {
            val m = mime.lowercase()
            return when {
                m.contains("opus") -> "OPUS"
                m.contains("mp4a") || m.contains("audio/mp4") || m.contains("m4a") -> "M4A"
                m.contains("mpeg") || m.contains("mp3") -> "MP3"
                m.contains("webm") -> "OPUS"
                else -> "AAC"
            }
        }

        private fun sampleRateFromMime(mime: String): Int {
            // mp4a.40.2 (AAC-LC) is 44.1/48 kHz; Opus is always 48 kHz.
            return if (mime.lowercase().contains("opus")) 48000 else 48000
        }
    }

    @Volatile private var lastGoodPiped: String? = null
    @Volatile private var lastGoodInvidious: String? = null

    private fun getJson(url: String): String? {
        return try {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "SonoraHiFi/1.0 (Android)")
                .header("Accept", "application/json")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) null else resp.body?.string()
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun pipedCandidates(customBase: String): List<String> {
        val list = mutableListOf<String>()
        val custom = customBase.trim().trimEnd('/')
        if (custom.isNotBlank()) list += custom
        lastGoodPiped?.let { if (it !in list) list += it }
        for (b in DEFAULT_PIPED) if (b !in list) list += b
        return list
    }

    private fun invidiousCandidates(): List<String> {
        val list = mutableListOf<String>()
        lastGoodInvidious?.let { list += it }
        for (b in DEFAULT_INVIDIOUS) if (b !in list) list += b
        return list
    }

    /** Search YouTube Music (songs filter) across Piped instances, then Invidious fallback. */
    suspend fun search(query: String, customBase: String = ""): List<Track> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        val enc = URLEncoder.encode(query.trim(), "UTF-8")

        for (base in pipedCandidates(customBase)) {
            val body = getJson("$base/search?q=$enc&filter=music_songs") ?: continue
            val tracks = parsePipedSearch(body)
            if (tracks.isNotEmpty()) {
                lastGoodPiped = base
                return@withContext tracks
            }
        }

        for (base in invidiousCandidates()) {
            val body = getJson("$base/api/v1/search?q=$enc&type=video") ?: continue
            val tracks = parseInvidiousSearch(body)
            if (tracks.isNotEmpty()) {
                lastGoodInvidious = base
                return@withContext tracks
            }
        }
        emptyList()
    }

    private fun parsePipedSearch(body: String): List<Track> {
        return try {
            val items = JSONObject(body).optJSONArray("items") ?: return emptyList()
            val out = mutableListOf<Track>()
            for (i in 0 until items.length().coerceAtMost(15)) {
                val obj = items.optJSONObject(i) ?: continue
                val rawUrl = obj.optString("url")
                val vid = rawUrl.substringAfter("v=", "").substringBefore("&")
                if (vid.isBlank()) continue
                val title = obj.optString("title", "YouTube Music Track")
                val artist = obj.optString("uploaderName", "YouTube Music")
                val thumb = obj.optString("thumbnail").takeIf { it.isNotBlank() }
                val dur = obj.optLong("duration", 180L).coerceAtLeast(1L) * 1000L
                out.add(buildTrack(vid, title, artist, thumb, dur))
            }
            out
        } catch (_: Throwable) {
            emptyList()
        }
    }

    private fun parseInvidiousSearch(body: String): List<Track> {
        return try {
            val arr = JSONArray(body)
            val out = mutableListOf<Track>()
            for (i in 0 until arr.length().coerceAtMost(15)) {
                val obj = arr.optJSONObject(i) ?: continue
                if (obj.optString("type") != "video") continue
                val vid = obj.optString("videoId")
                if (vid.isBlank()) continue
                val title = obj.optString("title", "YouTube Music Track")
                val artist = obj.optString("author", "YouTube Music")
                val thumbs = obj.optJSONArray("videoThumbnails")
                val thumb = thumbs?.optJSONObject(0)?.optString("url")?.takeIf { it.isNotBlank() }
                val dur = obj.optLong("lengthSeconds", 180L).coerceAtLeast(1L) * 1000L
                out.add(buildTrack(vid, title, artist, thumb, dur))
            }
            out
        } catch (_: Throwable) {
            emptyList()
        }
    }

    private fun buildTrack(videoId: String, title: String, artist: String, thumb: String?, durMs: Long): Track {
        return Track(
            id = "yt_$videoId",
            title = title,
            artist = artist,
            album = "YouTube Music (Ad-Free)",
            genre = "YouTube Music",
            durationMs = durMs,
            sourceType = TrackSourceType.PIPED_STREAM,
            uri = "piped://$videoId",
            streamUrl = "piped://$videoId",
            coverUri = thumb,
            bitDepth = 16,
            sampleRateHz = 48000,
            codec = "AAC",
            bitrateKbps = 256,
            accentHex = 0xFFFF0033L,
            secondaryHex = 0xFF21171AL
        )
    }

    /** Resolve the best audio-only stream (highest bitrate) for a YouTube video id. */
    suspend fun resolveAudio(videoId: String, customBase: String = ""): YtAudioStream? = withContext(Dispatchers.IO) {
        if (videoId.isBlank()) return@withContext null

        for (base in pipedCandidates(customBase)) {
            val body = getJson("$base/streams/$videoId") ?: continue
            parsePipedStreams(body)?.let {
                lastGoodPiped = base
                return@withContext it
            }
        }

        for (base in invidiousCandidates()) {
            val body = getJson("$base/api/v1/videos/$videoId") ?: continue
            parseInvidiousStreams(body)?.let {
                lastGoodInvidious = base
                return@withContext it
            }
        }
        null
    }

    private fun parsePipedStreams(body: String): YtAudioStream? {
        return try {
            val json = JSONObject(body)
            val streams = json.optJSONArray("audioStreams") ?: return null
            var best: YtAudioStream? = null
            for (i in 0 until streams.length()) {
                val s = streams.optJSONObject(i) ?: continue
                val url = s.optString("url")
                if (url.isBlank()) continue
                val br = s.optInt("bitrate", 0)
                val mime = s.optString("mimeType", "").ifBlank {
                    if (s.optString("codec", "").lowercase().contains("opus")) "audio/webm; codecs=\"opus\"" else "audio/mp4"
                }
                val cand = YtAudioStream(
                    url = url,
                    bitrateKbps = ((br / 1000.0).toInt()).coerceAtLeast(1),
                    codec = codecFromMime(mime),
                    mimeType = mime,
                    sampleRateHz = sampleRateFromMime(mime),
                    bitDepth = 16
                )
                if (best == null || cand.bitrateKbps > best.bitrateKbps) best = cand
            }
            best
        } catch (_: Throwable) {
            null
        }
    }

    private fun parseInvidiousStreams(body: String): YtAudioStream? {
        return try {
            val json = JSONObject(body)
            val formats = json.optJSONArray("adaptiveFormats") ?: return null
            var best: YtAudioStream? = null
            for (i in 0 until formats.length()) {
                val f = formats.optJSONObject(i) ?: continue
                val type = f.optString("type", "")
                val url = f.optString("url")
                if (url.isBlank() || !type.lowercase().startsWith("audio")) continue
                val br = f.optInt("bitrate", 0)
                val cand = YtAudioStream(
                    url = url,
                    bitrateKbps = (br / 1000),
                    codec = codecFromMime(type),
                    mimeType = type,
                    sampleRateHz = sampleRateFromMime(type),
                    bitDepth = 16
                )
                if (best == null || cand.bitrateKbps > best.bitrateKbps) best = cand
            }
            best
        } catch (_: Throwable) {
            null
        }
    }
}
