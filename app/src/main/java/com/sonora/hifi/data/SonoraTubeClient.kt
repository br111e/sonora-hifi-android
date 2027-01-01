package com.sonora.hifi.data

import com.metrolist.innertube.YouTube
import com.metrolist.innertube.models.SongItem
import com.metrolist.innertube.models.WatchEndpoint
import com.metrolist.innertube.models.YouTubeClient
import com.metrolist.innertube.models.YouTubeLocale
import com.sonora.hifi.model.Track
import com.sonora.hifi.model.TrackSourceType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * YouTube Music engine adapted from the Sonora reference client (xvly0/Sonora):
 *  - Search : InnerTube `YouTube.search(FILTER_SONG)` (WEB_REMIX, YouTube Music catalog)
 *  - Stream : InnerTube hedged multi-client `YouTube.player` (ANDROID_VR / VISIONOS / IOS)
 *             exactly like Sonora's SonoraAudioResolver primary path.
 */
object SonoraTubeClient {

    @Volatile private var localeSet = false

    private fun ensureLocale() {
        if (localeSet) return
        synchronized(this) {
            if (!localeSet) {
                runCatching { YouTube.locale = YouTubeLocale(gl = "ID", hl = "id") }
                localeSet = true
            }
        }
    }

    // Dec 2026: ANDROID_VR requires a GVS PO token. VISIONOS/IOS/IPADOS and the VR clients still
    // return direct adaptive URLs that answer HTTP 206 past the 1.5 MB probe when visitorData is set.
    // Order: clients that gave 206 at the 1.5 MB probe first (see verifyStreamPlayable).
    private val playerClients = listOf(
        YouTubeClient.VISIONOS,
        YouTubeClient.IOS,
        YouTubeClient.IPADOS,
        YouTubeClient.ANDROID_VR_NO_AUTH,
        YouTubeClient.ANDROID_VR_1_61_48,
        YouTubeClient.ANDROID_VR_1_43_32,
        YouTubeClient.ANDROID_VR_1_65_10
    )

    /** VISIONOS needs a visitorData id to clear YouTube's bot check (as in upstream Sonora). */
    private suspend fun ensureVisitorData() {
        if (!YouTube.visitorData.isNullOrBlank()) return
        val vd = runCatching { YouTube.visitorData().getOrNull() }.getOrNull()
        if (!vd.isNullOrBlank()) YouTube.visitorData = vd
    }

    private fun codecFromMime(mime: String): String {
        val m = mime.lowercase()
        return when {
            m.contains("opus") -> "OPUS"
            m.contains("mp4") || m.contains("mp4a") || m.contains("aac") -> "M4A"
            m.contains("mpeg") -> "MP3"
            else -> "AAC"
        }
    }

    /** Search YouTube Music songs (InnerTube / WEB_REMIX with YT Music song filter). */
    suspend fun search(query: String, limit: Int = 60): List<Track> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        ensureLocale()
        ensureVisitorData()
        val first = runCatching {
            YouTube.search(query.trim(), YouTube.SearchFilter.FILTER_SONG).getOrNull()
        }.getOrNull() ?: return@withContext emptyList()

        val songs = mutableListOf<SongItem>()
        songs += first.items.filterIsInstance<SongItem>()
        var cont = first.continuation
        var pages = 0
        while (cont != null && songs.size < limit && pages < 3) {
            val next = runCatching { YouTube.searchContinuation(cont).getOrNull() }.getOrNull() ?: break
            val fresh = next.items.filterIsInstance<SongItem>().filter { s -> songs.none { it.id == s.id } }
            if (fresh.isEmpty()) break
            songs += fresh
            cont = next.continuation
            pages++
        }
        songs.take(limit).map(::songToTrack).distinctBy { it.id }
    }

    private fun songToTrack(song: SongItem): Track = Track(
        id = "yt_${song.id}",
        title = song.title,
        artist = song.artists.joinToString(", ") { it.name }.ifBlank { "YouTube Music" },
        album = song.album?.name ?: "YouTube Music (Ad-Free)",
        genre = "YouTube Music",
        durationMs = ((song.duration ?: 180).coerceAtLeast(1) * 1000L),
        sourceType = TrackSourceType.PIPED_STREAM,
        uri = "piped://${song.id}",
        streamUrl = "piped://${song.id}",
        coverUri = song.thumbnail,
        bitDepth = 16,
        sampleRateHz = 48000,
        codec = "AAC",
        bitrateKbps = 256,
        accentHex = 0xFFFF0033L,
        secondaryHex = 0xFF21171AL
    )

    /** Rekomendasi lanjutan ("Up next"/radio) dari YouTube Music untuk sebuah video. */
    suspend fun relatedTracks(videoId: String, limit: Int = 25): List<Track> = withContext(Dispatchers.IO) {
        if (videoId.isBlank()) return@withContext emptyList()
        ensureLocale()
        ensureVisitorData()
        val res = runCatching {
            YouTube.next(WatchEndpoint(videoId = videoId)).getOrNull()
        }.getOrNull() ?: return@withContext emptyList()
        res.items
            .filter { it.id != videoId }
            .take(limit)
            .map(::songToTrack)
            .distinctBy { it.id }
    }

    /** Home page feed scraped from YouTube Music (browse FEmusic_home), falling back to charts. */
    suspend fun homeTracks(limit: Int = 40): List<Track> = withContext(Dispatchers.IO) {
        ensureLocale()
        ensureVisitorData()
        val page = runCatching { YouTube.home().getOrNull() }.getOrNull()
        var songs = page?.sections?.flatMap { it.items }?.filterIsInstance<SongItem>().orEmpty()
        if (songs.size < 10) {
            val charts = runCatching { YouTube.getChartsPage().getOrNull() }.getOrNull()
            songs = songs + charts?.sections?.flatMap { it.items }?.filterIsInstance<SongItem>().orEmpty()
        }
        songs.distinctBy { it.id }.take(limit).map(::songToTrack)
    }

    /** Scrape live YouTube Music Moods & Genres + Charts entry for Search discovery. */
    suspend fun moodAndGenres(limit: Int = 18): List<com.sonora.hifi.model.SearchCategory> = withContext(Dispatchers.IO) {
        ensureLocale()
        ensureVisitorData()
        val sections = runCatching { YouTube.moodAndGenres().getOrNull() }.getOrNull().orEmpty()
        val out = mutableListOf<com.sonora.hifi.model.SearchCategory>()
        out += com.sonora.hifi.model.SearchCategory(
            title = "Tangga Lagu",
            subtitle = "Terpopuler minggu ini",
            isChart = true
        )
        for (sec in sections) {
            for (item in sec.items) {
                val bid = item.endpoint.browseId
                if (item.title.isNotBlank() && bid.isNotBlank()) {
                    out += com.sonora.hifi.model.SearchCategory(
                        title = item.title,
                        browseId = bid,
                        params = item.endpoint.params,
                        subtitle = sec.title
                    )
                }
            }
        }
        out.distinctBy { it.title.lowercase() }.take(limit)
    }

    /** Browse a YouTube Music mood/genre page or fallback to song search by title. */
    suspend fun browseCategory(
        category: com.sonora.hifi.model.SearchCategory,
        limit: Int = 35
    ): List<Track> = withContext(Dispatchers.IO) {
        ensureLocale()
        ensureVisitorData()
        if (category.isChart) {
            val charts = chartTracks(limit)
            if (charts.isNotEmpty()) return@withContext charts
        }
        val bid = category.browseId
        if (!bid.isNullOrBlank()) {
            val page = runCatching { YouTube.browse(bid, category.params).getOrNull() }.getOrNull()
            val songs = page?.items?.flatMap { it.items }?.filterIsInstance<SongItem>().orEmpty()
            if (songs.isNotEmpty()) {
                return@withContext songs.distinctBy { it.id }.take(limit).map(::songToTrack)
            }
        }
        search(category.title, limit)
    }

    /** Scrape YouTube Music chart songs directly (FEmusic_charts). */
    suspend fun chartTracks(limit: Int = 35): List<Track> = withContext(Dispatchers.IO) {
        ensureLocale()
        ensureVisitorData()
        val charts = runCatching { YouTube.getChartsPage().getOrNull() }.getOrNull()
        val songs = charts?.sections?.flatMap { it.items }?.filterIsInstance<SongItem>().orEmpty()
        songs.distinctBy { it.id }.take(limit).map(::songToTrack)
    }

    /**
     * Resolve highest-quality audio stream with Sonora's multi-client player call:
     * verifies the returned CDN URL responds with HTTP 200/206 (skipping 403 PO-token blocks)
     * and preserves the matching User-Agent for ExoPlayer and OfflineDownloadManager.
     */
    suspend fun resolveAudio(
        videoId: String,
        verifier: (String, String) -> Boolean,
        diag: MutableList<String>? = null,
        maxKbps: Int = 0,
        skipClients: Set<String> = emptySet()
    ): YtAudioStream? = withContext(Dispatchers.IO) {
        if (videoId.isBlank()) return@withContext null
        ensureLocale()
        ensureVisitorData()
        for (client in playerClients) {
            if (client.clientName in skipClients) continue
            val pr = runCatching {
                YouTube.player(videoId = videoId, client = client).getOrNull()
            }.getOrNull()
            if (pr == null) { diag?.add("${client.clientName}: player-call-fail"); continue }
            val status = pr.playabilityStatus?.status
            val formats = pr.streamingData?.adaptiveFormats ?: emptyList()
            var tried = 0
            val allCandidates = formats
                .filter { it.isAudio && !it.url.isNullOrEmpty() }
                .sortedWith(
                    compareByDescending<com.metrolist.innertube.models.response.PlayerResponse.StreamingData.Format> {
                        it.mimeType.startsWith("audio/mp4")
                    }.thenByDescending { it.bitrate }
                )
            val capped = if (maxKbps > 0) allCandidates.filter { it.bitrate / 1000 <= maxKbps } else allCandidates
            val candidates = capped.ifEmpty { allCandidates }
            for (audio in candidates) {
                if (tried >= 2) break
                val url = audio.url ?: continue
                tried++
                if (verifier(url, client.userAgent)) {
                    diag?.add("${client.clientName}: OK")
                    return@withContext YtAudioStream(
                        url = url,
                        bitrateKbps = (audio.bitrate / 1000).coerceAtLeast(64),
                        codec = codecFromMime(audio.mimeType),
                        mimeType = audio.mimeType,
                        sampleRateHz = audio.audioSampleRate ?: 48000,
                        bitDepth = 16,
                        userAgent = client.userAgent,
                        clientName = client.clientName
                    )
                }
            }
            diag?.add("${client.clientName}: $status fmt=${candidates.size} probe=403")
        }
        null
    }
}
