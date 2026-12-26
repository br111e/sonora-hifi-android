package com.sonora.hifi.data

import com.sonora.hifi.model.Track
import com.sonora.hifi.model.TrackSourceType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request as NpeRequest
import org.schabi.newpipe.extractor.downloader.Response as NpeResponse
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.util.concurrent.TimeUnit

/**
 * YouTube Music extractor powered by NewPipeExtractor (TeamNewPipe, actively maintained).
 *
 * - Search uses the YouTube Music search endpoint (`music_songs` filter → YoutubeMusicSearchExtractor).
 * - Stream resolution uses NewPipeExtractor's YouTube stream extractor, which handles
 *   signature deciphering / player clients itself — far more reliable than raw InnerTube calls.
 */
private class NpeDownloader : Downloader() {

    private val client = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .callTimeout(15, TimeUnit.SECONDS)
        .build()

    override fun execute(request: NpeRequest): NpeResponse {
        val method = request.httpMethod().uppercase()
        val rb = Request.Builder().url(request.url())
        for ((k, v) in request.headers()) {
            // Let OkHttp handle encoding/compression + length itself
            if (k.equals("Accept-Encoding", true) || k.equals("Content-Length", true)) continue
            rb.header(k, v.joinToString(" "))
        }
        val data = request.dataToSend()
        when (method) {
            "POST" -> rb.post((data ?: ByteArray(0)).toRequestBody("application/json".toMediaType()))
            "HEAD" -> rb.head()
            "PUT" -> rb.put((data ?: ByteArray(0)).toRequestBody())
        }
        client.newCall(rb.build()).execute().use { resp ->
            val body = resp.body?.string() ?: ""
            return NpeResponse(
                resp.code,
                resp.message,
                resp.headers.toMultimap(),
                body,
                resp.request.url.toString()
            )
        }
    }
}

object NewPipeYouTube {

    @Volatile private var initialized = false

    private fun ensureInit() {
        if (initialized) return
        synchronized(this) {
            if (!initialized) {
                NewPipe.init(NpeDownloader(), Localization("id", "ID"))
                initialized = true
            }
        }
    }

    private fun codecLabel(formatName: String?): String {
        val n = (formatName ?: "").uppercase()
        return when {
            n.contains("OPUS") -> "OPUS"
            n.contains("M4A") || n.contains("MPEG_4") -> "M4A"
            n.contains("MP3") -> "MP3"
            n.contains("WEBM") -> "OPUS"
            n.contains("FLAC") -> "FLAC"
            n.contains("WAV") -> "WAV"
            else -> "AAC"
        }
    }

    private fun buildTrack(videoId: String, title: String, artist: String, thumb: String?, durMs: Long): Track =
        Track(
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

    /** Search YouTube Music (songs) through NewPipeExtractor. */
    suspend fun search(query: String): List<Track> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        try {
            ensureInit()
            val qh = ServiceList.YouTube.searchQHFactory.fromQuery(
                query.trim(),
                listOf(YoutubeSearchQueryHandlerFactory.MUSIC_SONGS),
                ""
            )
            val info = SearchInfo.getInfo(ServiceList.YouTube, qh)
            val out = mutableListOf<Track>()
            for (item in info.relatedItems) {
                if (item !is StreamInfoItem) continue
                val url = item.url ?: continue
                val vid = url.substringAfter("v=", "").substringBefore("&")
                if (vid.isBlank()) continue
                val thumb = item.thumbnails?.maxByOrNull { it.height }?.url
                    ?: item.thumbnails?.firstOrNull()?.url
                out.add(
                    buildTrack(
                        videoId = vid,
                        title = item.name ?: "YouTube Music Track",
                        artist = item.uploaderName ?: "YouTube Music",
                        thumb = thumb,
                        durMs = (item.duration.coerceAtLeast(1L)) * 1000L
                    )
                )
                if (out.size >= 25) break
            }
            out.distinctBy { it.id }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    /** Resolve the highest-bitrate audio stream for a YouTube video id via NewPipeExtractor. */
    suspend fun resolveAudio(
        videoId: String,
        verifier: (String, String) -> Boolean
    ): YtAudioStream? = withContext(Dispatchers.IO) {
        if (videoId.isBlank()) return@withContext null
        try {
            ensureInit()
            val info = StreamInfo.getInfo(ServiceList.YouTube, "https://www.youtube.com/watch?v=$videoId")
            val candidates = info.audioStreams
                .filter { !it.content.isNullOrBlank() }
                .sortedByDescending {
                    when {
                        it.averageBitrate > 0 -> it.averageBitrate
                        it.bitrate > 0 -> it.bitrate / 1000
                        else -> 128
                    }
                }
            val uas = listOf(
                "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.0 Safari/605.1.15",
                "com.google.android.apps.youtube.vr.oculus/1.61.48 (Linux; U; Android 12; en_US; Quest 3; Build/SQ3A.220605.009.A1; Cronet/132.0.6808.3)",
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0"
            )
            for (a in candidates) {
                val url = a.content ?: continue
                val kbps = when {
                    a.averageBitrate > 0 -> a.averageBitrate
                    a.bitrate > 0 -> a.bitrate / 1000
                    else -> 128
                }
                for (ua in uas) {
                    if (verifier(url, ua)) {
                        return@withContext YtAudioStream(
                            url = url,
                            bitrateKbps = kbps,
                            codec = codecLabel(a.format?.name),
                            mimeType = a.format?.name ?: "",
                            sampleRateHz = 48000,
                            bitDepth = 16,
                            userAgent = ua
                        )
                    }
                }
            }
            null
        } catch (_: Throwable) {
            null
        }
    }
}
