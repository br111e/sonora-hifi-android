package com.sonora.hifi.data

import android.content.Context
import com.sonora.hifi.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

class HttpStatusException(val code: Int, override val message: String) : IllegalStateException(message)

class OfflineDownloadManager(private val context: Context) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private val offlineDir: File by lazy {
        File(context.filesDir, "offline_tracks").apply { mkdirs() }
    }

    private val _downloadProgress = MutableStateFlow<Map<String, Float>>(emptyMap())
    val downloadProgress: StateFlow<Map<String, Float>> = _downloadProgress.asStateFlow()

    suspend fun downloadTrack(track: Track): Result<String> = withContext(Dispatchers.IO) {
        val url = track.streamUrl ?: track.uri
        if (url.startsWith("piped://")) {
            return@withContext Result.failure(
                HttpStatusException(403, "Stream YouTube diblokir (403 / anti-bot). Coba matikan VPN atau pilih lagu Audius.")
            )
        }
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            return@withContext Result.failure(IllegalArgumentException("Bukan URL stream HTTP"))
        }

        val ext = track.codec.lowercase().takeIf { it in setOf("flac", "wav", "mp3", "m4a", "aac", "ogg", "opus") } ?: "m4a"
        val safeId = track.id.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val destFile = File(offlineDir, "$safeId.$ext")
        val tmpFile = File(offlineDir, "$safeId.$ext.part")

        val isGoogleVideo = url.contains("googlevideo.com", ignoreCase = true)

        // Match the exact User-Agent used by the InnerTube/NewPipe client that resolved this URL.
        val uaCandidates = listOfNotNull(
            track.streamUserAgent?.takeIf { it.isNotBlank() },
            "com.google.ios.youtube/21.03.1 (iPhone16,2; U; CPU iOS 18_2 like Mac OS X;)",
            "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.0 Safari/605.1.15"
        ).distinct()

        // Native YouTube mobile clients reject unexpected Origin/Referer headers with HTTP 403.
        // Try bare headers first (matching ExoPlayer & verifyStreamPlayable), then web headers only as fallback.
        val headerProfiles = if (isGoogleVideo) {
            listOf(false, true)
        } else {
            listOf(false, true)
        }

        try {
            updateProgress(track.id, 0.02f)
            var lastCode = 0
            var downloaded = false

            // 1) For googlevideo.com: always download in 512 KB HTTP Range chunks (avoids single-GET 403 throttling).
            //    For non-googlevideo hosts: try direct streaming first, falling back to chunked Range on 403.
            if (isGoogleVideo) {
                for (useWebHeaders in headerProfiles) {
                    for (ua in uaCandidates) {
                        tmpFile.delete()
                        val result = downloadChunked(track.id, url, ua, useWebHeaders, tmpFile)
                        if (result == 200 || result == 206) {
                            downloaded = true
                            break
                        }
                        lastCode = result
                        if (result != 403 && result != 416) break
                    }
                    if (downloaded) break
                }
            } else {
                for (useWebHeaders in headerProfiles) {
                    for (ua in uaCandidates) {
                        tmpFile.delete()
                        val result = downloadDirect(track.id, url, ua, useWebHeaders, tmpFile)
                        if (result == 200 || result == 206) {
                            downloaded = true
                            break
                        }
                        lastCode = result
                        if (result != 403) break
                    }
                    if (downloaded) break
                }
                if (!downloaded && lastCode == 403) {
                    for (ua in uaCandidates) {
                        tmpFile.delete()
                        val result = downloadChunked(track.id, url, ua, false, tmpFile)
                        if (result == 200 || result == 206) {
                            downloaded = true
                            break
                        }
                        lastCode = result
                    }
                }
            }

            if (!downloaded || !tmpFile.exists() || tmpFile.length() < 8_192L) {
                tmpFile.delete()
                clearProgress(track.id)
                val hint = when {
                    lastCode == 403 -> "HTTP 403 (akses stream ditolak server/VPN)"
                    lastCode > 0 -> "HTTP $lastCode"
                    else -> "File audio kosong/terpotong"
                }
                return@withContext Result.failure(HttpStatusException(if (lastCode > 0) lastCode else 500, hint))
            }

            if (destFile.exists()) destFile.delete()
            if (!tmpFile.renameTo(destFile)) {
                tmpFile.copyTo(destFile, overwrite = true)
                tmpFile.delete()
            }
            clearProgress(track.id)
            Result.success(destFile.absolutePath)
        } catch (e: Throwable) {
            tmpFile.delete()
            clearProgress(track.id)
            Result.failure(e)
        }
    }

    private fun buildRequest(url: String, ua: String, useWebHeaders: Boolean, rangeHeader: String? = null): Request {
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", ua)
            .header("Accept", "*/*")
        if (useWebHeaders) {
            builder.header("Referer", "https://www.youtube.com/")
            builder.header("Origin", "https://www.youtube.com")
        }
        if (rangeHeader != null) {
            builder.header("Range", rangeHeader)
        }
        return builder.build()
    }

    private fun downloadDirect(
        trackId: String,
        url: String,
        ua: String,
        useWebHeaders: Boolean,
        tmpFile: File
    ): Int {
        val req = buildRequest(url, ua, useWebHeaders)
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return resp.code
            val contentType = resp.header("Content-Type").orEmpty()
            if (contentType.startsWith("text/html", ignoreCase = true)) return 403
            val body = resp.body ?: return 500
            val totalBytes = body.contentLength()
            body.byteStream().use { input ->
                FileOutputStream(tmpFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    var copied = 0L
                    var lastReported = -1
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        copied += read
                        val pct = if (totalBytes > 0) ((copied * 100L) / totalBytes).toInt() else 50
                        if (pct != lastReported) {
                            lastReported = pct
                            updateProgress(trackId, (pct / 100f).coerceIn(0.02f, 0.99f))
                        }
                    }
                }
            }
            return resp.code
        }
    }

    /**
     * Fetches audio in 512 KB HTTP Range chunks — matches ExoPlayer's access pattern so
     * YouTube's googlevideo CDN doesn't return HTTP 403 on full-file GET requests.
     */
    private fun downloadChunked(
        trackId: String,
        url: String,
        ua: String,
        useWebHeaders: Boolean,
        tmpFile: File
    ): Int {
        val chunkSize = 512L * 1024L
        var offset = 0L
        var totalSize = -1L
        var lastReported = -1

        FileOutputStream(tmpFile).use { output ->
            val buffer = ByteArray(16 * 1024)
            while (totalSize < 0 || offset < totalSize) {
                val end = if (totalSize > 0) {
                    minOf(offset + chunkSize - 1L, totalSize - 1L)
                } else {
                    offset + chunkSize - 1L
                }
                val req = buildRequest(url, ua, useWebHeaders, "bytes=$offset-$end")
                var chunkCode = 0
                var chunkBytes = 0L

                client.newCall(req).execute().use { resp ->
                    chunkCode = resp.code
                    if (chunkCode == 416 && offset > 0L) {
                        return 206
                    }
                    if (!resp.isSuccessful) {
                        return chunkCode
                    }
                    val contentType = resp.header("Content-Type").orEmpty()
                    if (contentType.startsWith("text/html", ignoreCase = true)) return 403

                    val contentRange = resp.header("Content-Range")
                    if (contentRange != null) {
                        val totalPart = contentRange.substringAfter("/", "").trim()
                        val parsedTotal = totalPart.toLongOrNull()
                        if (parsedTotal != null && parsedTotal > 0L) totalSize = parsedTotal
                    } else if (chunkCode == 200) {
                        val cl = resp.body?.contentLength() ?: -1L
                        if (cl > 0L) totalSize = cl
                    }

                    val body = resp.body ?: return 500
                    body.byteStream().use { input ->
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            chunkBytes += read
                        }
                    }

                    if (chunkCode == 200 && totalSize <= 0L) {
                        totalSize = offset + chunkBytes
                    }
                }

                if (chunkBytes <= 0L) {
                    return if (offset > 0L) 206 else 500
                }
                offset += chunkBytes

                if (totalSize > 0L) {
                    val pct = ((offset * 100L) / totalSize).toInt().coerceIn(2, 99)
                    if (pct != lastReported) {
                        lastReported = pct
                        updateProgress(trackId, pct / 100f)
                    }
                } else if (chunkBytes < chunkSize) {
                    // Server returned fewer bytes than requested with no Content-Range → EOF.
                    break
                }
            }
        }
        return if (offset > 0L) 206 else 500
    }

    fun deleteOfflineFile(path: String?) {
        if (path.isNullOrBlank()) return
        try {
            File(path).delete()
        } catch (_: Throwable) {
        }
    }

    private fun updateProgress(trackId: String, progress: Float) {
        _downloadProgress.value = _downloadProgress.value + (trackId to progress)
    }

    private fun clearProgress(trackId: String) {
        _downloadProgress.value = _downloadProgress.value - trackId
    }
}
