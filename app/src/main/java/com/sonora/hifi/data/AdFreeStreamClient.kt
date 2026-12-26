package com.sonora.hifi.data

import com.sonora.hifi.model.Playlist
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

data class StreamDiscoveryBundle(
    val trendingTracks: List<Track> = emptyList(),
    val featuredPlaylists: List<Playlist> = emptyList()
)

/**
 * Ad-free streaming client powered by Audius Open Music API (no ads, no API key required,
 * high-res album artwork) plus optional Piped YouTube Music API when configured by the user.
 */
class AdFreeStreamClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    private val appName = "SonoraHiFi"
    private val baseApi = "https://api.audius.co/v1"

    private val genreAccents = mapOf(
        "electronic" to 0xFF1DB954L,
        "hip-hop/rap" to 0xFFE13300L,
        "pop" to 0xFF8D67ABL,
        "rock" to 0xFFBA5D07L,
        "r&b/soul" to 0xFFDC148CL,
        "jazz" to 0xFF477D95L,
        "ambient" to 0xFF0D73ECL,
        "acoustic" to 0xFF148A08L,
        "lo-fi" to 0xFF2D46B9L
    )

    suspend fun fetchHomeDiscovery(): StreamDiscoveryBundle = withContext(Dispatchers.IO) {
        val trending = fetchTracksFromEndpoint("$baseApi/tracks/trending?app_name=$appName&limit=20")
        val playlists = fetchTrendingPlaylists()
        StreamDiscoveryBundle(trendingTracks = trending, featuredPlaylists = playlists)
    }

    suspend fun searchTracks(query: String, genre: String? = null, pipedBaseUrl: String = ""): List<Track> =
        withContext(Dispatchers.IO) {
            val results = mutableListOf<Track>()

            if (pipedBaseUrl.isNotBlank() && query.isNotBlank()) {
                results += searchPiped(pipedBaseUrl, query)
            }

            val audiusUrl = if (!genre.isNullOrBlank()) {
                val encGenre = URLEncoder.encode(genre, "UTF-8")
                "$baseApi/tracks/trending?app_name=$appName&genre=$encGenre&limit=25"
            } else {
                val encQuery = URLEncoder.encode(query.trim(), "UTF-8")
                "$baseApi/tracks/search?query=$encQuery&app_name=$appName&limit=25"
            }
            results += fetchTracksFromEndpoint(audiusUrl)
            results.distinctBy { it.id }
        }

    suspend fun resolvePipedStreamUri(pipedBaseUrl: String, videoId: String): String? =
        withContext(Dispatchers.IO) {
            if (pipedBaseUrl.isBlank()) return@withContext null
            val base = pipedBaseUrl.trim().trimEnd('/')
            try {
                val req = Request.Builder()
                    .url("$base/streams/$videoId")
                    .header("User-Agent", "SonoraHiFi/1.0")
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@withContext null
                    val json = JSONObject(resp.body?.string().orEmpty())
                    val streams = json.optJSONArray("audioStreams") ?: return@withContext null
                    var bestUrl: String? = null
                    var bestBitrate = -1
                    for (i in 0 until streams.length()) {
                        val s = streams.optJSONObject(i) ?: continue
                        val url = s.optString("url")
                        val br = s.optInt("bitrate", 0)
                        if (url.isNotBlank() && br > bestBitrate) {
                            bestBitrate = br
                            bestUrl = url
                        }
                    }
                    bestUrl
                }
            } catch (_: Throwable) {
                null
            }
        }

    private fun searchPiped(pipedBaseUrl: String, query: String): List<Track> {
        val base = pipedBaseUrl.trim().trimEnd('/')
        val enc = URLEncoder.encode(query.trim(), "UTF-8")
        return try {
            val req = Request.Builder()
                .url("$base/search?q=$enc&filter=music_songs")
                .header("User-Agent", "SonoraHiFi/1.0")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                val items = JSONObject(resp.body?.string().orEmpty()).optJSONArray("items") ?: return emptyList()
                val out = mutableListOf<Track>()
                for (i in 0 until items.length().coerceAtMost(15)) {
                    val obj = items.optJSONObject(i) ?: continue
                    val rawUrl = obj.optString("url") // e.g. /watch?v=xxxx
                    val vid = rawUrl.substringAfter("v=", "").substringBefore("&")
                    if (vid.isBlank()) continue
                    val title = obj.optString("title", "YouTube Music Track")
                    val artist = obj.optString("uploaderName", "YouTube Music")
                    val thumb = obj.optString("thumbnail").takeIf { it.isNotBlank() }
                    val dur = obj.optLong("duration", 180L) * 1000L
                    out.add(
                        Track(
                            id = "yt_$vid",
                            title = title,
                            artist = artist,
                            album = "YouTube Music (Ad-Free)",
                            genre = "YouTube Music",
                            durationMs = dur,
                            sourceType = TrackSourceType.PIPED_STREAM,
                            uri = "piped://$vid",
                            streamUrl = "piped://$vid",
                            coverUri = thumb,
                            bitDepth = 24,
                            sampleRateHz = 48000,
                            codec = "OPUS",
                            bitrateKbps = 256,
                            accentHex = 0xFFFF0033L,
                            secondaryHex = 0xFF21171AL
                        )
                    )
                }
                out
            }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    private fun fetchTracksFromEndpoint(url: String): List<Track> {
        return try {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "SonoraHiFi/1.0")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                val data = JSONObject(resp.body?.string().orEmpty()).optJSONArray("data") ?: return emptyList()
                parseTrackArray(data)
            }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    private fun parseTrackArray(arr: JSONArray): List<Track> {
        val list = mutableListOf<Track>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val id = obj.optString("id")
            if (id.isBlank()) continue
            val title = obj.optString("title", "Untitled")
            val user = obj.optJSONObject("user")
            val artist = user?.optString("name")?.takeIf { it.isNotBlank() } ?: "Independent Artist"
            val genre = obj.optString("genre", "Electronic").ifBlank { "Music" }
            val durationSec = obj.optLong("duration", 180L).coerceAtLeast(10L)
            val artObj = obj.optJSONObject("artwork")
            val coverUrl = artObj?.optString("480x480")?.takeIf { it.isNotBlank() }
                ?: artObj?.optString("150x150")?.takeIf { it.isNotBlank() }
            val hasOrig = !obj.isNull("orig_file_cid")
            val streamUrl = "$baseApi/tracks/$id/stream?app_name=$appName"
            val accent = genreAccents[genre.lowercase()] ?: 0xFF1DB954L

            list.add(
                Track(
                    id = "aud_$id",
                    title = title,
                    artist = artist,
                    album = genre,
                    genre = genre,
                    durationMs = durationSec * 1000L,
                    sourceType = TrackSourceType.AUDIUS_STREAM,
                    uri = streamUrl,
                    streamUrl = streamUrl,
                    coverUri = coverUrl,
                    bitDepth = if (hasOrig) 24 else 16,
                    sampleRateHz = 48000,
                    codec = if (hasOrig) "HI-RES STREAM" else "AAC/MP3",
                    bitrateKbps = 320,
                    accentHex = accent,
                    secondaryHex = 0xFF1C1F26L
                )
            )
        }
        return list
    }

    private fun fetchTrendingPlaylists(): List<Playlist> {
        return try {
            val req = Request.Builder()
                .url("$baseApi/playlists/trending?app_name=$appName&limit=6")
                .header("User-Agent", "SonoraHiFi/1.0")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                val arr = JSONObject(resp.body?.string().orEmpty()).optJSONArray("data") ?: return emptyList()
                val out = mutableListOf<Playlist>()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id")
                    val name = obj.optString("playlist_name", "Trending Mix")
                    val owner = obj.optJSONObject("user")?.optString("name") ?: "Curated"
                    val artObj = obj.optJSONObject("artwork")
                    val cover = artObj?.optString("480x480")?.takeIf { it.isNotBlank() }
                        ?: artObj?.optString("150x150")?.takeIf { it.isNotBlank() }
                    val contents = obj.optJSONArray("playlist_contents")
                    val trackIds = mutableListOf<String>()
                    if (contents != null) {
                        for (j in 0 until contents.length()) {
                            val tid = contents.optJSONObject(j)?.optString("track_id")
                            if (!tid.isNullOrBlank()) trackIds.add("aud_$tid")
                        }
                    }
                    out.add(
                        Playlist(
                            id = "aud_pl_$id",
                            name = name,
                            description = "Oleh $owner • Bebas Iklan",
                            trackIds = trackIds,
                            coverUri = cover,
                            accentHex = 0xFF1DB954L
                        )
                    )
                }
                out
            }
        } catch (_: Throwable) {
            emptyList()
        }
    }
}
