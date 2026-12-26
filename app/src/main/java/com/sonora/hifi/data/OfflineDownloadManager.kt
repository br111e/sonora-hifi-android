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

class OfflineDownloadManager(private val context: Context) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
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
                IllegalStateException("Stream YouTube diblokir (403 / anti-bot). Coba matikan VPN atau pilih lagu Audius.")
            )
        }
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            return@withContext Result.failure(IllegalArgumentException("Bukan URL stream HTTP"))
        }

        val ext = track.codec.lowercase().takeIf { it in setOf("flac", "wav", "mp3", "m4a", "aac", "ogg", "opus") } ?: "audio"
        val safeId = track.id.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val destFile = File(offlineDir, "$safeId.$ext")
        val tmpFile = File(offlineDir, "$safeId.$ext.part")

        try {
            updateProgress(track.id, 0.02f)
            // UA harus cocok dgn client yang me-resolve URL (googlevideo 403 kalau UA lain) + headers YouTube.
            val uaCandidates = listOfNotNull(
                track.streamUserAgent?.takeIf { it.isNotBlank() },
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36",
                "com.google.android.apps.youtube.vr.oculus/1.60.19 (Linux; U; Android 12; en_US; Quest 3 Build/)"
            ).distinct()
            var response: okhttp3.Response? = null
            var lastCode = 0
            for (ua in uaCandidates) {
                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", ua)
                    .header("Referer", "https://www.youtube.com/")
                    .header("Origin", "https://www.youtube.com")
                    .header("Accept", "*/*")
                    .build()
                val r = client.newCall(request).execute()
                if (r.isSuccessful) { response = r; break }
                lastCode = r.code
                r.close()
                if (lastCode != 403) break
            }
            if (response == null) {
                clearProgress(track.id)
                val hint = if (lastCode == 403) "HTTP 403 (akses stream ditolak server/VPN)" else "HTTP $lastCode"
                return@withContext Result.failure(IllegalStateException(hint))
            }
            val resp = response!!

            val body = resp.body ?: run {
                clearProgress(track.id)
                return@withContext Result.failure(IllegalStateException("Response body kosong"))
            }

            val totalBytes = body.contentLength()
            body.byteStream().use { input ->
                FileOutputStream(tmpFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    var copied = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        copied += read
                        if (totalBytes > 0) {
                            updateProgress(track.id, (copied.toFloat() / totalBytes).coerceIn(0.02f, 0.99f))
                        } else {
                            updateProgress(track.id, 0.5f)
                        }
                    }
                }
            }

            if (destFile.exists()) destFile.delete()
            tmpFile.renameTo(destFile)
            clearProgress(track.id)
            Result.success(destFile.absolutePath)
        } catch (e: Throwable) {
            tmpFile.delete()
            clearProgress(track.id)
            Result.failure(e)
        }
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
