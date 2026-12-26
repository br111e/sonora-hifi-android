package com.sonora.hifi.data

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import com.sonora.hifi.model.Track
import com.sonora.hifi.model.TrackSourceType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class LocalAudioScanner(private val context: Context) {

    suspend fun scanDeviceAudio(): List<Track> = withContext(Dispatchers.IO) {
        val result = mutableListOf<Track>()
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI

        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.MIME_TYPE,
            MediaStore.Audio.Media.BITRATE
        )

        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0"
        val sortOrder = "${MediaStore.Audio.Media.DATE_ADDED} DESC"

        try {
            context.contentResolver.query(
                collection,
                projection,
                selection,
                null,
                sortOrder
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE)
                val bitrateCol = cursor.getColumnIndex(MediaStore.Audio.Media.BITRATE)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val title = cursor.getString(titleCol) ?: "Tanpa Judul"
                    val artist = cursor.getString(artistCol)?.takeIf { it != "<unknown>" } ?: "Artis Lokal"
                    val album = cursor.getString(albumCol) ?: "Lokal Perangkat"
                    val albumId = cursor.getLong(albumIdCol)
                    val durationMs = cursor.getLong(durationCol)
                    if (durationMs < 3000L) continue

                    val mime = cursor.getString(mimeCol) ?: "audio/mpeg"
                    val bitrateBps = if (bitrateCol >= 0) cursor.getInt(bitrateCol) else 320000
                    val bitrateKbps = (bitrateBps / 1000).coerceAtLeast(128)

                    val codec = when {
                        mime.contains("flac", true) -> "FLAC"
                        mime.contains("wav", true) -> "WAV"
                        mime.contains("alac", true) -> "ALAC"
                        mime.contains("opus", true) -> "OPUS"
                        mime.contains("mp4", true) || mime.contains("aac", true) -> "AAC"
                        else -> "MP3"
                    }
                    val isLossless = codec in setOf("FLAC", "WAV", "ALAC")
                    val contentUri = ContentUris.withAppendedId(collection, id)
                    val coverUri = ContentUris.withAppendedId(
                        Uri.parse("content://media/external/audio/albumart"),
                        albumId
                    )

                    result.add(
                        Track(
                            id = "local_$id",
                            title = title,
                            artist = artist,
                            album = album,
                            genre = if (isLossless) "Lossless Lokal" else "Audio Lokal",
                            durationMs = durationMs,
                            sourceType = TrackSourceType.LOCAL,
                            uri = contentUri.toString(),
                            coverUri = coverUri.toString(),
                            bitDepth = if (isLossless) 24 else 16,
                            sampleRateHz = if (isLossless) 48000 else 44100,
                            codec = codec,
                            bitrateKbps = bitrateKbps,
                            accentHex = if (isLossless) 0xFFF59E0BL else 0xFF38BDF8L,
                            secondaryHex = 0xFF1F2128L
                        )
                    )
                }
            }
        } catch (_: SecurityException) {
            // Permission not granted yet
        } catch (_: Throwable) {
        }

        result
    }
}
