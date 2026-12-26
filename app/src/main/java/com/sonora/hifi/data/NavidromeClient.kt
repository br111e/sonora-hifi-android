package com.sonora.hifi.data

import com.sonora.hifi.model.NavidromeConfig
import com.sonora.hifi.model.Track
import com.sonora.hifi.model.TrackSourceType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.TimeUnit

data class NavidromeSyncResult(
    val success: Boolean,
    val message: String,
    val serverVersion: String? = null,
    val tracks: List<Track> = emptyList()
)

/**
 * Standard Subsonic / Navidrome REST client (v1.16.1) for streaming Hi-Res FLAC/raw
 * music from a personal server and fetching cover art.
 */
class NavidromeClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    private fun md5(input: String): String {
        val bytes = MessageDigest.getInstance("MD5").digest(input.toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun authQuery(config: NavidromeConfig): String {
        val salt = UUID.randomUUID().toString().take(8)
        val token = md5(config.password + salt)
        val user = URLEncoder.encode(config.username.trim(), "UTF-8")
        return "u=$user&t=$token&s=$salt&v=1.16.1&c=SonoraHiFi&f=json"
    }

    private fun normalizeBaseUrl(raw: String): String {
        val trimmed = raw.trim().trimEnd('/')
        return if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            trimmed
        } else {
            "https://$trimmed"
        }
    }

    suspend fun syncServerTracks(config: NavidromeConfig): NavidromeSyncResult = withContext(Dispatchers.IO) {
        if (config.serverUrl.isBlank() || config.username.isBlank()) {
            return@withContext NavidromeSyncResult(false, "URL server dan username wajib diisi.")
        }

        val base = normalizeBaseUrl(config.serverUrl)
        try {
            val pingUrl = "$base/rest/ping.view?${authQuery(config)}"
            val pingReq = Request.Builder().url(pingUrl).build()
            val pingResp = client.newCall(pingReq).execute()
            val pingBody = pingResp.body?.string().orEmpty()
            if (!pingResp.isSuccessful) {
                return@withContext NavidromeSyncResult(false, "HTTP ${pingResp.code}: gagal terhubung ke server.")
            }

            val pingJson = JSONObject(pingBody).optJSONObject("subsonic-response")
            if (pingJson?.optString("status") != "ok") {
                val errMsg = pingJson?.optJSONObject("error")?.optString("message") ?: "Autentikasi gagal."
                return@withContext NavidromeSyncResult(false, errMsg)
            }
            val version = pingJson.optString("serverVersion", "Subsonic")

            // Search all songs (up to 60) via search3
            val searchUrl = "$base/rest/search3.view?${authQuery(config)}&query=&songCount=60&albumCount=0&artistCount=0"
            val searchResp = client.newCall(Request.Builder().url(searchUrl).build()).execute()
            val searchJson = JSONObject(searchResp.body?.string().orEmpty())
                .optJSONObject("subsonic-response")
                ?.optJSONObject("searchResult3")
            val songArr = searchJson?.optJSONArray("song")

            val tracks = mutableListOf<Track>()
            if (songArr != null) {
                for (i in 0 until songArr.length()) {
                    val s = songArr.getJSONObject(i)
                    val id = s.optString("id")
                    val suffix = s.optString("suffix", "flac").uppercase()
                    val bitRate = s.optInt("bitRate", 1411)
                    val samplingRate = s.optInt("samplingRate", if (suffix == "FLAC") 96000 else 44100)
                    val bitDepth = s.optInt("bitDepth", if (suffix in setOf("FLAC", "ALAC", "WAV")) 24 else 16)
                    val coverId = s.optString("coverArt", id)

                    val streamFormat = if (config.preferRawHiRes) "&format=raw" else "&maxBitRate=320"
                    val streamUrl = "$base/rest/stream.view?${authQuery(config)}&id=$id$streamFormat"
                    val coverUrl = "$base/rest/getCoverArt.view?${authQuery(config)}&id=$coverId&size=500"

                    tracks.add(
                        Track(
                            id = "nd_$id",
                            title = s.optString("title", "Track $i"),
                            artist = s.optString("artist", "Unknown Artist"),
                            album = s.optString("album", "Navidrome Library"),
                            genre = s.optString("genre", "Hi-Res Stream"),
                            durationMs = s.optLong("duration", 180L) * 1000L,
                            sourceType = TrackSourceType.NAVIDROME,
                            uri = streamUrl,
                            streamUrl = streamUrl,
                            coverUri = coverUrl,
                            bitDepth = bitDepth,
                            sampleRateHz = samplingRate,
                            codec = suffix,
                            bitrateKbps = bitRate,
                            accentHex = 0xFFE85D2AL,
                            secondaryHex = 0xFF20222CL
                        )
                    )
                }
            }

            NavidromeSyncResult(
                success = true,
                message = "Terhubung ke $version • ${tracks.size} lagu dimuat",
                serverVersion = version,
                tracks = tracks
            )
        } catch (e: Throwable) {
            NavidromeSyncResult(false, "Koneksi error: ${e.localizedMessage ?: "Periksa URL server"}")
        }
    }
}
