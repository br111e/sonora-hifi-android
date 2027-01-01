package com.sonora.hifi.data

import com.sonora.hifi.model.Track
import com.sonora.hifi.model.TrackSourceType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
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
    val bitDepth: Int = 16,
    val userAgent: String = "SonoraHiFi/1.0 (Android)",
    val clientName: String = ""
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
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .callTimeout(8, TimeUnit.SECONDS)
        .build()

    companion object {
        @Volatile
        var lastDiagnostics: String = ""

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

    /** Invidious/Piped instance list hasil refresh dari direktori publik (30 menit TTL). */
    @Volatile private var dynamicInvidious: List<String> = emptyList()
    @Volatile private var instancesFetchedAt: Long = 0L
    private val instancesLock = Any()

    /** Ambil daftar instance Invidious yang masih hidup dari api.invidious.io (best-effort). */
    private fun refreshInstancesIfStale() {
        val now = System.currentTimeMillis()
        if (now - instancesFetchedAt < 30 * 60 * 1000L) return
        synchronized(instancesLock) {
            if (now - instancesFetchedAt < 30 * 60 * 1000L) return
            instancesFetchedAt = now
            runCatching {
                val body = getJson("https://api.invidious.io/instances.json?sort_by=type,users")
                    ?: return@runCatching
                val arr = JSONArray(body)
                val out = mutableListOf<String>()
                for (i in 0 until arr.length()) {
                    val entry = arr.optJSONArray(i) ?: continue
                    val info = entry.optJSONObject(1) ?: continue
                    if (!info.optString("type").equals("https", ignoreCase = true)) continue
                    val monitor = info.optJSONObject("monitor")
                    if (monitor != null && monitor.optBoolean("down", false)) continue
                    val uri = info.optString("uri").trimEnd('/')
                    if (uri.startsWith("https://") && uri !in out) out += uri
                }
                if (out.isNotEmpty()) dynamicInvidious = out.take(12)
            }
        }
    }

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

    // ── Direct YouTube InnerTube fallback (no third-party instance needed) ──

    private val innerTubeBase = "https://www.youtube.com/youtubei/v1"

    private data class InnerTubeClient(
        val name: String,
        val version: String,
        val apiKey: String,
        val userAgent: String,
        val extra: Map<String, Any>
    )

    private val webClient = InnerTubeClient(
        "WEB", "2.20241104.00.00", "AIzaSyAO_FJ2SlqU8Q4STEHLGCilw_Y9_11qcW8",
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36",
        mapOf("hl" to "en", "gl" to "US")
    )

    // Player clients that commonly return direct audio URLs without n-sig deciphering.
    private val playerClients = listOf(
        InnerTubeClient(
            "ANDROID_VR", "1.60.19", "AIzaSyA8eiZmM1FaDVjRy-df2KTyQ_vz_yYM39w",
            "com.google.android.apps.youtube.vr.oculus/1.60.19 (Linux; U; Android 12; en_US; Quest 3 Build/)",
            mapOf(
                "androidSdkVersion" to 32, "osName" to "Android", "osVersion" to "12",
                "deviceMake" to "Oculus", "deviceModel" to "Quest 3", "hl" to "en", "gl" to "US"
            )
        ),
        InnerTubeClient(
            "IOS", "20.10.4", "AIzaSyB-63vPrdThhKuerbB2N_l7Kwwcxj6yUAc",
            "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_1_0 like Mac OS X;)",
            mapOf(
                "deviceMake" to "Apple", "deviceModel" to "iPhone16,2", "osName" to "iPhone",
                "osVersion" to "18.1.0.22B83", "hl" to "en", "gl" to "US"
            )
        ),
        InnerTubeClient(
            "ANDROID", "19.44.38", "AIzaSyA8eiZmM1FaDVjRy-df2KTyQ_vz_yYM39w",
            "com.google.android.youtube/19.44.38 (Linux; U; Android 14; en_US) gzip",
            mapOf(
                "androidSdkVersion" to 34, "osName" to "Android", "osVersion" to "14",
                "deviceMake" to "Google", "deviceModel" to "Pixel 8", "hl" to "en", "gl" to "US"
            )
        )
    )

    private fun postJson(
        url: String,
        body: String,
        userAgent: String,
        extraHeaders: Map<String, String> = emptyMap()
    ): String? {
        return try {
            val rb = Request.Builder()
                .url(url)
                .header("User-Agent", userAgent)
                .header("Content-Type", "application/json")
                .header("Accept-Language", "id-ID,id;q=0.9,en;q=0.8")
            for ((k, v) in extraHeaders) rb.header(k, v)
            val req = rb.post(body.toRequestBody("application/json".toMediaType())).build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) null else resp.body?.string()
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun clientContextJson(c: InnerTubeClient): JSONObject {
        val client = JSONObject()
        client.put("clientName", c.name)
        client.put("clientVersion", c.version)
        for ((k, v) in c.extra) client.put(k, v)
        return JSONObject().put("client", client)
    }

    private fun collectObjects(root: Any?, key: String, out: MutableList<JSONObject>) {
        when (root) {
            is JSONObject -> {
                val it = root.keys()
                while (it.hasNext()) {
                    val k = it.next()
                    val v = root.opt(k)
                    if (k == key && v is JSONObject) out.add(v) else collectObjects(v, key, out)
                }
            }
            is JSONArray -> {
                for (i in 0 until root.length()) collectObjects(root.opt(i), key, out)
            }
        }
    }

    private fun parseClock(text: String): Long {
        val parts = text.trim().split(":").mapNotNull { it.toIntOrNull() }
        return when (parts.size) {
            2 -> (parts[0] * 60L + parts[1]) * 1000L
            3 -> (parts[0] * 3600L + parts[1] * 60L + parts[2]) * 1000L
            else -> 180_000L
        }
    }

    private val ytMusicClient = InnerTubeClient(
        "WEB_REMIX", "1.20241104.03.00", "AIzaSyAO_FJ2SlqU8Q4STEHLGCilw_Y9_11qcW8",
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36",
        mapOf("hl" to "id", "gl" to "ID")
    )

    private fun findFirstString(root: Any?, key: String): String? {
        val hits = mutableListOf<String>()
        fun walk(o: Any?) {
            when (o) {
                is JSONObject -> {
                    val it = o.keys()
                    while (it.hasNext()) {
                        val k = it.next()
                        val v = o.opt(k)
                        if (k == key && v is String && v.isNotBlank()) hits.add(v)
                        else walk(v)
                    }
                }
                is JSONArray -> for (i in 0 until o.length()) walk(o.opt(i))
            }
        }
        walk(root)
        return hits.firstOrNull()
    }

    private fun runTexts(runs: JSONArray?): List<String> {
        if (runs == null) return emptyList()
        val out = mutableListOf<String>()
        for (i in 0 until runs.length()) {
            val t = runs.optJSONObject(i)?.optString("text") ?: ""
            if (t.isNotBlank()) out.add(t)
        }
        return out
    }

    /**
     * YouTube Music search (music.youtube.com InnerTube, client WEB_REMIX).
     * Returns real songs (title, artist, duration) instead of long video mixes.
     */
    private fun ytMusicSearch(query: String): List<Track> {
        val body = JSONObject()
            .put("context", clientContextJson(ytMusicClient))
            .put("query", query)
            .toString()
        val resp = postJson(
            "https://music.youtube.com/youtubei/v1/search?prettyPrint=false",
            body, ytMusicClient.userAgent,
            mapOf("X-Youtube-Client-Name" to "67", "X-Youtube-Client-Version" to "1.20241104.03.00")
        ) ?: return emptyList()
        return try {
            val root = JSONObject(resp)
            val items = mutableListOf<JSONObject>()
            collectObjects(root, "musicResponsiveListItemRenderer", items)
            val out = mutableListOf<Track>()
            val durRe = Regex("^\\d{1,2}:\\d{2}(:\\d{2})?$")
            for (it in items) {
                if (out.size >= 25) break
                val vid = findFirstString(it, "videoId") ?: continue
                val cols = it.optJSONArray("flexColumns") ?: continue
                val t0 = cols.optJSONObject(0)
                    ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
                    ?.optJSONObject("text")?.optJSONArray("runs")
                val title = runTexts(t0).joinToString(" ").trim()
                if (title.isBlank()) continue
                val t1 = cols.optJSONObject(1)
                    ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
                    ?.optJSONObject("text")?.optJSONArray("runs")
                val meta = runTexts(t1).map { it.trim() }.filter { it.isNotBlank() && it != "•" }
                val kind = meta.firstOrNull()?.lowercase() ?: ""
                if (kind in setOf("artis", "artist", "playlist", "album", "podcast", "acara")) continue
                val artist = meta.getOrNull(1) ?: "YouTube Music"
                val durText = meta.lastOrNull { durRe.matches(it) }
                val durMs = if (durText != null) parseClock(durText) else 180_000L
                val thumb = it.optJSONObject("thumbnail")
                    ?.optJSONObject("musicThumbnailRenderer")
                    ?.optJSONObject("thumbnail")
                    ?.optJSONArray("thumbnails")
                    ?.optJSONObject(0)?.optString("url")
                    ?.takeIf { url -> url.isNotBlank() }
                out.add(buildTrack(vid, title, artist, thumb, durMs))
            }
            out
        } catch (_: Throwable) {
            emptyList()
        }
    }

    /** Direct YouTube search via InnerTube (WEB) — works even when all public instances are down. */
    private fun innerTubeSearch(query: String): List<Track> {
        val body = JSONObject()
            .put("context", clientContextJson(webClient))
            .put("query", query)
            .toString()
        val resp = postJson(
            "$innerTubeBase/search?key=${webClient.apiKey}&prettyPrint=false",
            body, webClient.userAgent
        ) ?: return emptyList()
        return try {
            val root = JSONObject(resp)
            val vids = mutableListOf<JSONObject>()
            collectObjects(root, "videoRenderer", vids)
            val out = mutableListOf<Track>()
            for (v in vids.take(15)) {
                val vid = v.optString("videoId")
                if (vid.isBlank()) continue
                val title = v.optJSONObject("title")?.optJSONArray("runs")?.optJSONObject(0)?.optString("text")
                    ?: v.optJSONObject("title")?.optString("simpleText")
                    ?: "YouTube Music Track"
                val artist = v.optJSONObject("ownerText")?.optJSONArray("runs")?.optJSONObject(0)?.optString("text")
                    ?: v.optJSONObject("longBylineText")?.optJSONArray("runs")?.optJSONObject(0)?.optString("text")
                    ?: "YouTube"
                val lengthText = v.optJSONObject("lengthText")?.optString("simpleText") ?: ""
                val thumbs = v.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
                val thumb = if (thumbs != null && thumbs.length() > 0) thumbs.optJSONObject(thumbs.length() - 1)?.optString("url") else null
                out.add(buildTrack(vid, title, artist, thumb, parseClock(lengthText)))
            }
            out
        } catch (_: Throwable) {
            emptyList()
        }
    }

    /** Direct YouTube player call via InnerTube — returns highest bitrate audio-only stream. */
    private fun innerTubePlayer(videoId: String): YtAudioStream? {
        for (c in playerClients) {
            val payload = JSONObject()
                .put("context", clientContextJson(c))
                .put("videoId", videoId)
                .put("contentCheckOk", true)
                .put("racyCheckOk", true)
                .toString()
            val resp = postJson(
                "$innerTubeBase/player?key=${c.apiKey}&prettyPrint=false",
                payload, c.userAgent
            ) ?: continue
            try {
                val root = JSONObject(resp)
                val streaming = mutableListOf<JSONObject>()
                collectObjects(root, "streamingData", streaming)
                val data = streaming.firstOrNull() ?: continue
                val formats = data.optJSONArray("adaptiveFormats") ?: continue
                var best: YtAudioStream? = null
                for (i in 0 until formats.length()) {
                    val f = formats.optJSONObject(i) ?: continue
                    val mime = f.optString("mimeType", "")
                    val url = f.optString("url")
                    if (url.isBlank() || !mime.lowercase().startsWith("audio/")) continue
                    val br = f.optInt("bitrate", 0)
                    val cand = YtAudioStream(
                        url = url,
                        bitrateKbps = (br / 1000).coerceAtLeast(1),
                        codec = codecFromMime(mime),
                        mimeType = mime,
                        sampleRateHz = sampleRateFromMime(mime),
                        bitDepth = 16,
                        userAgent = c.userAgent
                    )
                    if (best == null || cand.bitrateKbps > best.bitrateKbps) best = cand
                }
                if (best != null) return best
            } catch (_: Throwable) {
                continue
            }
        }
        return null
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
        refreshInstancesIfStale()
        val list = mutableListOf<String>()
        lastGoodInvidious?.let { list += it }
        for (b in DEFAULT_INVIDIOUS) if (b !in list) list += b
        for (b in dynamicInvidious) if (b !in list) list += b
        return list
    }

    /** Search YouTube Music (songs filter) across Piped instances, then Invidious fallback. */
    suspend fun search(query: String, customBase: String = ""): List<Track> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        val enc = URLEncoder.encode(query.trim(), "UTF-8")

        // -1) Sonora engine (InnerTube module: YouTube.search FILTER_SONG) — disamakan dgn xvly0/Sonora
        runCatching { SonoraTubeClient.search(query.trim()) }.getOrNull()?.let { songs ->
            if (songs.isNotEmpty()) return@withContext songs
        }
        // 0) NewPipeExtractor (YouTube Music songs) — extractor aktif, handle signature sendiri
        runCatching { NewPipeYouTube.search(query.trim()) }.getOrNull()?.let { songs ->
            if (songs.isNotEmpty()) return@withContext songs
        }
        // 1) YouTube Music (WEB_REMIX) — hasil lagu asli (judul + artis + durasi)
        runCatching { ytMusicSearch(query.trim()) }.getOrNull()?.let { songs ->
            if (songs.isNotEmpty()) return@withContext songs
        }
        // 2) YouTube search langsung (WEB)
        runCatching { innerTubeSearch(query.trim()) }.getOrNull()?.let { direct ->
            if (direct.isNotEmpty()) return@withContext direct
        }

        // 3) Piped instances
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

    /** Probes CDN URL with a tiny byte-range request so HTTP 403 PO-token URLs are skipped immediately. */
    /**
     * Probe past YouTube's ~1 MB cold-start allowance: tokenless clients (ANDROID_VR/IOS)
     * answer 200/206 at byte 0 and then 403 for everything past ~1 MB.
     */
    private fun verifyStreamPlayable(url: String, userAgent: String): Boolean {
        return try {
            fun probe(range: String): Int {
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", userAgent)
                    .header("Range", range)
                    .header("Accept", "*/*")
                    .build()
                client.newCall(req).execute().use { return it.code }
            }
            val code = probe("bytes=1500000-1501023")
            when (code) {
                200, 206 -> true
                416 -> probe("bytes=0-1023").let { it == 200 || it == 206 } // track smaller than 1.5 MB
                else -> false
            }
        } catch (_: Throwable) {
            false
        }
    }

    /** Rekomendasi lagu terkait (radio) untuk video id. */
    suspend fun related(videoId: String, limit: Int = 25): List<Track> = withContext(Dispatchers.IO) {
        runCatching { SonoraTubeClient.relatedTracks(videoId, limit) }.getOrNull().orEmpty()
    }

    /** Front page discovery straight from YouTube Music home feed. */
    suspend fun homeFeed(limit: Int = 40): List<Track> = withContext(Dispatchers.IO) {
        runCatching { SonoraTubeClient.homeTracks(limit) }.getOrNull().orEmpty()
    }

    /** Scrape live YouTube Music Moods & Genres + Charts categories for Search. */
    suspend fun fetchMoodAndGenres(limit: Int = 18): List<com.sonora.hifi.model.SearchCategory> =
        withContext(Dispatchers.IO) {
            runCatching { SonoraTubeClient.moodAndGenres(limit) }.getOrNull().orEmpty()
        }

    /** Browse tracks inside a scraped YouTube Music mood/genre or chart category. */
    suspend fun browseCategory(
        category: com.sonora.hifi.model.SearchCategory,
        limit: Int = 35
    ): List<Track> = withContext(Dispatchers.IO) {
        runCatching { SonoraTubeClient.browseCategory(category, limit) }.getOrNull().orEmpty()
    }

    /** Resolve the best playable audio-only stream (verified HTTP 200/206) for a YouTube video id. */
    suspend fun resolveAudio(
        videoId: String,
        customBase: String = "",
        maxKbps: Int = 0,
        skipClients: Set<String> = emptySet()
    ): YtAudioStream? = withContext(Dispatchers.IO) {
        if (videoId.isBlank()) return@withContext null

        // 1) Sonora InnerTube multi-client (VISIONOS first, then IOS/IPADOS/ANDROID_VR) with live HTTP 200/206 check
        val diag = mutableListOf<String>()
        SonoraTubeClient.resolveAudio(videoId, ::verifyStreamPlayable, diag, maxKbps, skipClients)?.let {
            lastDiagnostics = diag.joinToString(" | ")
            return@withContext it
        }
        lastDiagnostics = diag.joinToString(" | ")

        // 2) NewPipeExtractor with live HTTP 200/206 check
        if ("NEWPIPE" !in skipClients) {
            NewPipeYouTube.resolveAudio(videoId, ::verifyStreamPlayable)?.let {
                return@withContext it.copy(clientName = "NEWPIPE")
            }
        }

        // 3) Custom or public Piped instances
        for (base in pipedCandidates(customBase)) {
            val body = getJson("$base/streams/$videoId") ?: continue
            val cand = parsePipedStreams(body) ?: continue
            if (verifyStreamPlayable(cand.url, cand.userAgent)) {
                lastGoodPiped = base
                return@withContext cand.copy(clientName = "PIPED")
            }
        }

        // 4) Public Invidious instances (direct or ?local=true proxy)
        for (base in invidiousCandidates()) {
            val body = getJson("$base/api/v1/videos/$videoId") ?: continue
            val cand = parseInvidiousStreams(body) ?: continue
            if (verifyStreamPlayable(cand.url, cand.userAgent)) {
                lastGoodInvidious = base
                return@withContext cand.copy(clientName = "INVIDIOUS")
            }
        }

        // 5) Direct InnerTube fallback
        val direct = innerTubePlayer(videoId)
        if (direct != null && verifyStreamPlayable(direct.url, direct.userAgent)) {
            return@withContext direct.copy(clientName = "INNERTUBE_DIRECT")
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
