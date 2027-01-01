package com.sonora.hifi.ui.share

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.sonora.hifi.model.Track
import com.sonora.hifi.ui.components.CoverMemory
import com.sonora.hifi.ui.components.demoCoverDrawableRes
import com.sonora.hifi.ui.components.formatTimeMs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.util.concurrent.TimeUnit
import kotlin.math.abs

enum class ShareCardTemplate(
    val id: String,
    val title: String,
    val subtitle: String,
    val ratioLabel: String,
    val width: Int,
    val height: Int,
    val clipDurationMs: Long
) {
    STORY_9_16(
        id = "story",
        title = "Story / WA Status",
        subtitle = "Cover + lirik + audio",
        ratioLabel = "9:16 · 30s",
        width = 720,
        height = 1280,
        clipDurationMs = 30_000L
    ),
    SQUARE_1_1(
        id = "square",
        title = "Chat WA / Telegram",
        subtitle = "Ringkas & bersih",
        ratioLabel = "1:1 · 20s",
        width = 720,
        height = 720,
        clipDurationMs = 20_000L
    ),
    LYRIC_4_5(
        id = "lyric",
        title = "Kartu Lirik",
        subtitle = "Fokus kutipan & musik",
        ratioLabel = "4:5 · 15s",
        width = 720,
        height = 900,
        clipDurationMs = 15_000L
    )
}

data class ShareCardResult(
    val file: File,
    val mimeType: String,
    val isVideo: Boolean,
    val caption: String
)

private data class EncodedAudioPacket(
    val data: ByteArray,
    val ptsUs: Long,
    val flags: Int
)

private data class PreparedAudioClip(
    val format: MediaFormat,
    val packets: List<EncodedAudioPacket>,
    val durationUs: Long
)

object ShareCardGenerator {

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    // Soft Matte Atelier palette for share card renders
    private val LINEN = Color.parseColor("#F7F3EC")
    private val CREAM = Color.parseColor("#FDFBF7")
    private val LAVENDER = Color.parseColor("#E7E0F0")
    private val LAVENDER_INK = Color.parseColor("#34274A")
    private val PEACH = Color.parseColor("#F3E2D6")
    private val PEACH_INK = Color.parseColor("#543220")
    private val ROSE = Color.parseColor("#F1DFE4")
    private val SAGE = Color.parseColor("#DDE8DF")
    private val SAGE_INK = Color.parseColor("#2A4B34")
    private val SAGE_DOT = Color.parseColor("#5E916D")
    private val CLAY = Color.parseColor("#B86B5E")
    private val VELVET = Color.parseColor("#2C2633")
    private val INK = Color.parseColor("#232026")
    private val TAUPE = Color.parseColor("#7B7480")
    private val DIM = Color.parseColor("#CFC7BA")
    private val LINE = Color.parseColor("#EAE2D5")

    suspend fun generateAndShare(
        context: Context,
        track: Track,
        template: ShareCardTemplate,
        positionMs: Long,
        lyricSnippet: List<String>,
        includeLyrics: Boolean
    ): Result<ShareCardResult> = withContext(Dispatchers.IO) {
        runCatching {
            val cacheDir = File(context.cacheDir, "share_cards").apply { mkdirs() }
            cleanupOldFiles(cacheDir)

            val safeStartMs = positionMs.coerceAtLeast(0L)
            val endMs = (safeStartMs + template.clipDurationMs)
                .coerceAtMost(track.durationMs.coerceAtLeast(template.clipDurationMs))
            val timeRangeLabel = "${formatTimeMs(safeStartMs)} — ${formatTimeMs(endMs)}"
            val cleanLines = if (includeLyrics) {
                lyricSnippet.map { it.trim() }.filter { it.isNotBlank() }.take(4)
            } else emptyList()

            val coverBitmap = loadCoverBitmap(context, track, 520)
            val logoBitmap = runCatching {
                val opts = BitmapFactory.Options().apply {
                    inSampleSize = 4
                    inPreferredConfig = Bitmap.Config.RGB_565
                }
                BitmapFactory.decodeResource(context.resources, com.sonora.hifi.R.drawable.sonora_brand_logo, opts)
            }.getOrNull()
            val cardBitmap = renderCardBitmap(
                template = template,
                track = track,
                cover = coverBitmap,
                logo = logoBitmap,
                lyricLines = cleanLines,
                timeRangeLabel = timeRangeLabel
            )
            if (logoBitmap != null && !logoBitmap.isRecycled) {
                runCatching { logoBitmap.recycle() }
            }

            val mp4File = File(cacheDir, "symphonia_${template.id}_${System.currentTimeMillis()}.mp4")
            val audioTempFile = fetchAudioSourceFile(context, track, cacheDir)
            val muxedOk = try {
                if (audioTempFile != null) {
                    val clip = prepareAacAudioClip(
                        audioFile = audioTempFile,
                        startOffsetMs = safeStartMs,
                        clipDurationMs = template.clipDurationMs
                    )
                    if (clip != null && clip.packets.size >= 20 && clip.durationUs >= 2_000_000L) {
                        val wrote = encodeInterleavedMp4(
                            cardBitmap = cardBitmap,
                            audioClip = clip,
                            outputFile = mp4File
                        )
                        wrote && verifyMp4HasVideoAndAudio(mp4File)
                    } else {
                        false
                    }
                } else {
                    false
                }
            } catch (_: Throwable) {
                false
            } finally {
                if (audioTempFile != null && audioTempFile.parentFile?.absolutePath == cacheDir.absolutePath) {
                    runCatching { audioTempFile.delete() }
                }
            }

            // Clean caption — strictly NO YouTube Music URL or watermark
            val caption = buildString {
                append("${track.title} — ${track.artist}")
                if (track.album.isNotBlank() && !track.album.contains("youtube", ignoreCase = true)) {
                    append("\n${track.album}")
                }
                append("\nDiputar di Symphonia")
            }

            val result = if (muxedOk && mp4File.exists() && mp4File.length() > 8_192L) {
                ShareCardResult(
                    file = mp4File,
                    mimeType = "video/mp4",
                    isVideo = true,
                    caption = caption
                )
            } else {
                runCatching { mp4File.delete() }
                val pngFile = File(cacheDir, "symphonia_${template.id}_${System.currentTimeMillis()}.png")
                FileOutputStream(pngFile).use { fos ->
                    cardBitmap.compress(Bitmap.CompressFormat.PNG, 95, fos)
                }
                ShareCardResult(
                    file = pngFile,
                    mimeType = "image/png",
                    isVideo = false,
                    caption = caption
                )
            }

            runCatching { cardBitmap.recycle() }
            if (coverBitmap != null && !coverBitmap.isRecycled) {
                runCatching { coverBitmap.recycle() }
            }
            result
        }
    }

    /**
     * Launch share intent directly to the chosen app or Story editor.
     * For Instagram & Facebook, uses official ADD_TO_STORY intent first so the card
     * opens directly inside Stories instead of DM-only share sheet.
     */
    fun launchShareIntent(
        context: Context,
        result: ShareCardResult,
        targetPackages: List<String> = emptyList(),
        storyAction: String? = null
    ) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            result.file
        )

        // 1) Try official Story intent first (Instagram / Facebook Stories)
        if (!storyAction.isNullOrBlank()) {
            for (pkg in targetPackages) {
                try {
                    context.grantUriPermission(pkg, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    val storyIntent = Intent(storyAction).apply {
                        setDataAndType(uri, result.mimeType)
                        setPackage(pkg)
                        putExtra("source_application", context.packageName)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(storyIntent)
                    return
                } catch (_: Throwable) {
                    // Fallback to direct ACTION_SEND below
                }
            }
        }

        // 2) Standard ACTION_SEND directly to target app (WhatsApp, Telegram, IG DM, etc.)
        val baseIntent = Intent(Intent.ACTION_SEND).apply {
            type = result.mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, result.caption)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        for (pkg in targetPackages) {
            try {
                context.grantUriPermission(pkg, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                val targeted = Intent(baseIntent).setPackage(pkg)
                context.startActivity(targeted)
                return
            } catch (_: Throwable) {
                // App not installed or rejects mimeType; try next
            }
        }

        // 3) System share sheet fallback
        val chooser = Intent.createChooser(baseIntent, "Bagikan").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    private fun cleanupOldFiles(dir: File) {
        runCatching {
            val files = dir.listFiles()?.sortedByDescending { it.lastModified() }.orEmpty()
            files.drop(4).forEach { it.delete() }
        }
    }

    private fun loadCoverBitmap(context: Context, track: Track, targetPx: Int): Bitmap? {
        val uriStr = track.coverUri
        if (!uriStr.isNullOrBlank()) {
            try {
                if (uriStr.startsWith("http")) {
                    val req = Request.Builder()
                        .url(uriStr)
                        .header("User-Agent", "Symphonia/1.2")
                        .build()
                    httpClient.newCall(req).execute().use { resp ->
                        if (resp.isSuccessful) {
                            val body = resp.body ?: return@use null
                            if (body.contentLength() > 4_000_000L) return@use null
                            val bytes = body.bytes()
                            if (bytes.size <= 4_000_000) {
                                return CoverMemory.decodeDownsampled(bytes, targetPx)
                            }
                        }
                    }
                } else {
                    return CoverMemory.decodeLocalUri(context, Uri.parse(uriStr), targetPx)
                }
            } catch (_: Throwable) {
            }
        }
        val resId = demoCoverDrawableRes(track.id) ?: demoCoverDrawableRes(track.title)
        if (resId != null) {
            return runCatching {
                val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.RGB_565 }
                BitmapFactory.decodeResource(context.resources, resId, opts)
            }.getOrNull()
        }
        return null
    }

    private fun fetchAudioSourceFile(context: Context, track: Track, cacheDir: File): File? {
        val offline = track.localOfflinePath
        if (!offline.isNullOrBlank()) {
            val f = File(offline)
            if (f.exists() && f.length() > 1024L) return f
        }
        val uriStr = track.uri
        if (uriStr.startsWith("file://")) {
            val path = Uri.parse(uriStr).path
            if (!path.isNullOrBlank()) {
                val f = File(path)
                if (f.exists() && f.length() > 1024L) return f
            }
        }
        if (uriStr.startsWith("content://")) {
            return runCatching {
                val tmp = File(cacheDir, "tmp_audio_${System.currentTimeMillis()}.m4a")
                context.contentResolver.openInputStream(Uri.parse(uriStr))?.use { input ->
                    FileOutputStream(tmp).use { output ->
                        val buf = ByteArray(16 * 1024)
                        var total = 0L
                        while (total < 6_000_000L) {
                            val r = input.read(buf)
                            if (r <= 0) break
                            output.write(buf, 0, r)
                            total += r
                        }
                    }
                }
                if (tmp.exists() && tmp.length() > 8192L) tmp else null
            }.getOrNull()
        }
        if (uriStr.startsWith("http")) {
            return runCatching {
                val tmp = File(cacheDir, "tmp_stream_${System.currentTimeMillis()}.m4a")
                val ua = track.streamUserAgent ?: "Symphonia/1.2"
                val req = Request.Builder()
                    .url(uriStr)
                    .header("User-Agent", ua)
                    .header("Range", "bytes=0-3145727")
                    .header("Accept", "*/*")
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful && resp.code != 206) return@runCatching null
                    val body = resp.body ?: return@runCatching null
                    body.byteStream().use { input ->
                        FileOutputStream(tmp).use { output ->
                            val buf = ByteArray(16 * 1024)
                            var total = 0L
                            while (total < 3_145_728L) {
                                val r = input.read(buf)
                                if (r <= 0) break
                                output.write(buf, 0, r)
                                total += r
                            }
                        }
                    }
                }
                if (tmp.exists() && tmp.length() > 16_384L) tmp else null
            }.getOrNull()
        }
        return null
    }

    /**
     * Prepares a guaranteed playable AAC-LC audio packet list for WhatsApp/Instagram/Telegram.
     * 1) Fast path: clean AAC passthrough (with retry from 0s if fMP4 seekTo hits EOF).
     * 2) Robust fallback: decode PCM via MediaCodec & re-encode clean AAC-LC (works for Opus/MP3/FLAC/fMP4).
     */
    private fun prepareAacAudioClip(
        audioFile: File,
        startOffsetMs: Long,
        clipDurationMs: Long
    ): PreparedAudioClip? {
        val clipDurationUs = clipDurationMs * 1_000L
        val requestedStartUs = startOffsetMs * 1_000L

        // Try direct AAC passthrough at requested position first
        extractAacPassthrough(audioFile, requestedStartUs, clipDurationUs)?.let { return it }
        // Retry from beginning without seekTo (handles YouTube fMP4 files where seek returns 0 samples)
        if (requestedStartUs > 0L) {
            extractAacPassthrough(audioFile, 0L, clipDurationUs)?.let { return it }
        }
        // Fallback: decode any audio codec -> fresh standard AAC-LC with valid csd-0
        transcodeClipToAacLc(audioFile, requestedStartUs, clipDurationUs)?.let { return it }
        if (requestedStartUs > 0L) {
            transcodeClipToAacLc(audioFile, 0L, clipDurationUs)?.let { return it }
        }
        return null
    }

    private fun extractAacPassthrough(
        audioFile: File,
        startUs: Long,
        clipDurationUs: Long
    ): PreparedAudioClip? {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(audioFile.absolutePath)
            var trackIdx = -1
            var srcFmt: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.equals(MediaFormat.MIMETYPE_AUDIO_AAC, ignoreCase = true)) {
                    trackIdx = i
                    srcFmt = fmt
                    break
                }
            }
            if (trackIdx < 0 || srcFmt == null) return null
            if (!srcFmt.containsKey("csd-0")) return null
            val sampleRate = if (srcFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                srcFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            } else 44100
            val channelCount = if (srcFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                srcFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            } else 2

            val totalDurUs = if (srcFmt.containsKey(MediaFormat.KEY_DURATION)) {
                srcFmt.getLong(MediaFormat.KEY_DURATION)
            } else 0L
            val safeStartUs = when {
                startUs <= 0L -> 0L
                totalDurUs > clipDurationUs && startUs + clipDurationUs <= totalDurUs -> startUs
                totalDurUs > clipDurationUs -> (totalDurUs - clipDurationUs).coerceAtLeast(0L)
                else -> 0L
            }

            extractor.selectTrack(trackIdx)
            if (safeStartUs > 0L) {
                extractor.seekTo(safeStartUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            }

            val maxInput = if (srcFmt.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                srcFmt.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE).coerceIn(64 * 1024, 512 * 1024)
            } else 256 * 1024
            val readBuf = ByteBuffer.allocateDirect(maxInput)
            val packets = mutableListOf<EncodedAudioPacket>()
            var firstPts = -1L
            var lastPts = 0L

            while (true) {
                readBuf.clear()
                val sampleSize = extractor.readSampleData(readBuf, 0)
                if (sampleSize < 0) break
                if (sampleSize == 0) {
                    extractor.advance()
                    continue
                }
                val rawPts = extractor.sampleTime
                if (rawPts < 0L) break
                if (firstPts < 0L) firstPts = rawPts
                val relPts = (rawPts - firstPts).coerceAtLeast(0L)
                if (relPts > clipDurationUs) break
                // Enforce strictly non-decreasing timestamps for WhatsApp/IG muxer compatibility
                val monoPts = if (packets.isNotEmpty() && relPts <= lastPts) lastPts + 1_000L else relPts
                lastPts = monoPts

                val bytes = ByteArray(sampleSize)
                readBuf.position(0)
                readBuf.limit(sampleSize)
                readBuf.get(bytes)

                val flags = if ((extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                    MediaCodec.BUFFER_FLAG_KEY_FRAME
                } else 0
                packets.add(EncodedAudioPacket(bytes, monoPts, flags))
                extractor.advance()
            }

            if (packets.size < 20 || lastPts < 2_000_000L) return null

            // Build a clean AAC MediaFormat carrying only essential MP4 keys + csd-0
            val cleanFmt = MediaFormat.createAudioFormat(
                MediaFormat.MIMETYPE_AUDIO_AAC,
                sampleRate,
                channelCount
            )
            val csd0 = srcFmt.getByteBuffer("csd-0")
            if (csd0 != null) {
                val csdCopy = ByteArray(csd0.remaining())
                val dup = csd0.duplicate()
                dup.get(csdCopy)
                cleanFmt.setByteBuffer("csd-0", ByteBuffer.wrap(csdCopy))
            }
            if (srcFmt.containsKey(MediaFormat.KEY_AAC_PROFILE)) {
                cleanFmt.setInteger(MediaFormat.KEY_AAC_PROFILE, srcFmt.getInteger(MediaFormat.KEY_AAC_PROFILE))
            } else {
                cleanFmt.setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            }
            PreparedAudioClip(cleanFmt, packets, lastPts)
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { extractor.release() }
        }
    }

    /**
     * Decodes any Android-supported audio file (AAC/fMP4, Opus, MP3, FLAC, WAV) into PCM
     * and encodes a clean standard AAC-LC stream guaranteed to play with sound on WhatsApp & Instagram.
     */
    private fun transcodeClipToAacLc(
        audioFile: File,
        startUs: Long,
        clipDurationUs: Long
    ): PreparedAudioClip? {
        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        var encoder: MediaCodec? = null
        return try {
            extractor.setDataSource(audioFile.absolutePath)
            var trackIdx = -1
            var srcFmt: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    trackIdx = i
                    srcFmt = fmt
                    break
                }
            }
            if (trackIdx < 0 || srcFmt == null) return null
            val srcMime = srcFmt.getString(MediaFormat.KEY_MIME) ?: return null
            val sampleRate = if (srcFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                srcFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            } else 44100
            val channelCount = if (srcFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                srcFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 2)
            } else 2
            val totalDurUs = if (srcFmt.containsKey(MediaFormat.KEY_DURATION)) {
                srcFmt.getLong(MediaFormat.KEY_DURATION)
            } else 0L
            val safeStartUs = when {
                startUs <= 0L -> 0L
                totalDurUs > clipDurationUs && startUs + clipDurationUs <= totalDurUs -> startUs
                totalDurUs > clipDurationUs -> (totalDurUs - clipDurationUs).coerceAtLeast(0L)
                else -> 0L
            }

            extractor.selectTrack(trackIdx)
            if (safeStartUs > 0L) {
                extractor.seekTo(safeStartUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            }

            decoder = MediaCodec.createDecoderByType(srcMime)
            decoder.configure(srcFmt, null, null, 0)
            decoder.start()

            val encFmt = MediaFormat.createAudioFormat(
                MediaFormat.MIMETYPE_AUDIO_AAC,
                sampleRate,
                channelCount
            ).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, 128_000)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 64 * 1024)
            }
            encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            encoder.configure(encFmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            encoder.start()

            val decInfo = MediaCodec.BufferInfo()
            val encInfo = MediaCodec.BufferInfo()
            val packets = mutableListOf<EncodedAudioPacket>()
            var outFormat: MediaFormat? = null
            var inputDone = false
            var decodeDone = false
            var encodeDone = false
            var firstDecodedPts = -1L
            var lastEncodedPts = 0L
            var safetySteps = 0

            val maxSteps = 20_000
            while (!encodeDone && safetySteps++ < maxSteps) {
                // Feed extractor -> decoder
                if (!inputDone) {
                    val inIdx = decoder.dequeueInputBuffer(5_000L)
                    if (inIdx >= 0) {
                        val inBuf = decoder.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            inBuf.clear()
                            val sz = extractor.readSampleData(inBuf, 0)
                            if (sz < 0) {
                                decoder.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                val pts = extractor.sampleTime.coerceAtLeast(0L)
                                decoder.queueInputBuffer(inIdx, 0, sz, pts, 0)
                                extractor.advance()
                            }
                        }
                    }
                }

                // Drain decoder -> feed encoder
                if (!decodeDone) {
                    val outIdx = decoder.dequeueOutputBuffer(decInfo, 5_000L)
                    if (outIdx >= 0) {
                        val pcmBuf = decoder.getOutputBuffer(outIdx)
                        val isEos = (decInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                        if (pcmBuf != null && decInfo.size > 0) {
                            if (firstDecodedPts < 0L) firstDecodedPts = decInfo.presentationTimeUs
                            val relPts = (decInfo.presentationTimeUs - firstDecodedPts).coerceAtLeast(0L)
                            if (relPts <= clipDurationUs) {
                                pcmBuf.position(decInfo.offset)
                                pcmBuf.limit(decInfo.offset + decInfo.size)
                                var remaining = pcmBuf.remaining()
                                var offsetPts = relPts
                                while (remaining > 0) {
                                    val encInIdx = encoder.dequeueInputBuffer(10_000L)
                                    if (encInIdx < 0) break
                                    val encInBuf = encoder.getInputBuffer(encInIdx) ?: break
                                    encInBuf.clear()
                                    val chunk = minOf(remaining, encInBuf.remaining())
                                    val oldLimit = pcmBuf.limit()
                                    pcmBuf.limit(pcmBuf.position() + chunk)
                                    encInBuf.put(pcmBuf)
                                    pcmBuf.limit(oldLimit)
                                    encoder.queueInputBuffer(encInIdx, 0, chunk, offsetPts, 0)
                                    remaining -= chunk
                                    offsetPts += (chunk.toLong() * 1_000_000L) / (sampleRate * channelCount * 2L).coerceAtLeast(1L)
                                }
                            } else {
                                decodeDone = true
                            }
                        }
                        decoder.releaseOutputBuffer(outIdx, false)
                        if (isEos || decodeDone) {
                            decodeDone = true
                            val eosIdx = encoder.dequeueInputBuffer(10_000L)
                            if (eosIdx >= 0) {
                                encoder.queueInputBuffer(eosIdx, 0, 0, lastEncodedPts, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            }
                        }
                    }
                }

                // Drain encoder -> collect clean AAC-LC packets
                val encOutIdx = encoder.dequeueOutputBuffer(encInfo, if (decodeDone) 10_000L else 2_000L)
                when {
                    encOutIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        outFormat = encoder.outputFormat
                    }
                    encOutIdx >= 0 -> {
                        val encBuf = encoder.getOutputBuffer(encOutIdx)
                        if (encBuf != null && encInfo.size > 0 &&
                            (encInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0
                        ) {
                            val bytes = ByteArray(encInfo.size)
                            encBuf.position(encInfo.offset)
                            encBuf.limit(encInfo.offset + encInfo.size)
                            encBuf.get(bytes)
                            val pts = if (packets.isNotEmpty() && encInfo.presentationTimeUs <= lastEncodedPts) {
                                lastEncodedPts + 1_000L
                            } else {
                                encInfo.presentationTimeUs.coerceAtLeast(0L)
                            }
                            lastEncodedPts = pts
                            val flags = if ((encInfo.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME) != 0) {
                                MediaCodec.BUFFER_FLAG_KEY_FRAME
                            } else 0
                            packets.add(EncodedAudioPacket(bytes, pts, flags))
                        }
                        encoder.releaseOutputBuffer(encOutIdx, false)
                        if ((encInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            encodeDone = true
                        }
                    }
                }
            }

            val finalFmt = outFormat ?: return null
            if (packets.size < 20 || lastEncodedPts < 2_000_000L) return null
            PreparedAudioClip(finalFmt, packets, lastEncodedPts)
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { decoder?.stop() }
            runCatching { decoder?.release() }
            runCatching { encoder?.stop() }
            runCatching { encoder?.release() }
            runCatching { extractor.release() }
        }
    }

    /**
     * Writes a strictly interleaved H.264 + AAC-LC MP4 so WhatsApp Status, Instagram Story,
     * Telegram, and Facebook always detect and play the audio track with sound ON.
     */
    private fun encodeInterleavedMp4(
        cardBitmap: Bitmap,
        audioClip: PreparedAudioClip,
        outputFile: File
    ): Boolean {
        val width = cardBitmap.width
        val height = cardBitmap.height
        val fps = 15
        val frameDurationUs = 1_000_000L / fps
        val effectiveDurationUs = audioClip.durationUs.coerceIn(3_000_000L, 30_500_000L)
        val totalFrames = ((effectiveDurationUs / 1_000_000.0) * fps).toInt().coerceIn(45, 460)

        val videoFormat = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, 1_000_000)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }

        var videoEncoder: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false

        return try {
            videoEncoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            videoEncoder.configure(videoFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val inputSurface = videoEncoder.createInputSurface()
            videoEncoder.start()

            muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val videoInfo = MediaCodec.BufferInfo()
            val audioInfo = MediaCodec.BufferInfo()
            val audioReusableBuf = ByteBuffer.allocateDirect(
                (audioClip.packets.maxOfOrNull { it.data.size } ?: 4096).coerceAtLeast(8192)
            )
            var videoMuxIdx = -1
            var audioMuxIdx = -1
            var emittedVideoFrames = 0
            var audioIdx = 0

            fun writeAudioUpTo(limitPtsUs: Long) {
                if (!muxerStarted || audioMuxIdx < 0) return
                while (audioIdx < audioClip.packets.size) {
                    val pkt = audioClip.packets[audioIdx]
                    if (pkt.ptsUs > limitPtsUs) break
                    audioReusableBuf.clear()
                    audioReusableBuf.put(pkt.data)
                    audioReusableBuf.flip()
                    audioInfo.offset = 0
                    audioInfo.size = pkt.data.size
                    audioInfo.presentationTimeUs = pkt.ptsUs
                    audioInfo.flags = pkt.flags
                    muxer.writeSampleData(audioMuxIdx, audioReusableBuf, audioInfo)
                    audioIdx++
                }
            }

            fun drainVideo(endOfStream: Boolean) {
                if (endOfStream) {
                    runCatching { videoEncoder.signalEndOfInputStream() }
                }
                while (true) {
                    val outIdx = videoEncoder.dequeueOutputBuffer(videoInfo, if (endOfStream) 10_000L else 2_000L)
                    when {
                        outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> if (!endOfStream) break
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            if (!muxerStarted) {
                                videoMuxIdx = muxer.addTrack(videoEncoder.outputFormat)
                                audioMuxIdx = muxer.addTrack(audioClip.format)
                                muxer.start()
                                muxerStarted = true
                            }
                        }
                        outIdx >= 0 -> {
                            val encoded = videoEncoder.getOutputBuffer(outIdx)
                            if (encoded != null && videoInfo.size > 0 && muxerStarted) {
                                if ((videoInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                                    val vPts = emittedVideoFrames * frameDurationUs
                                    encoded.position(videoInfo.offset)
                                    encoded.limit(videoInfo.offset + videoInfo.size)
                                    videoInfo.presentationTimeUs = vPts
                                    muxer.writeSampleData(videoMuxIdx, encoded, videoInfo)
                                    emittedVideoFrames++
                                    // Keep audio tightly interleaved with video timestamps
                                    writeAudioUpTo(vPts + frameDurationUs)
                                }
                            }
                            videoEncoder.releaseOutputBuffer(outIdx, false)
                            if ((videoInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                        }
                    }
                }
            }

            val srcRect = Rect(0, 0, width, height)
            val dstRect = Rect(0, 0, width, height)
            for (f in 0 until totalFrames) {
                val c = inputSurface.lockCanvas(null)
                try {
                    c.drawBitmap(cardBitmap, srcRect, dstRect, null)
                } finally {
                    inputSurface.unlockCanvasAndPost(c)
                }
                drainVideo(false)
            }
            drainVideo(true)
            inputSurface.release()

            // Flush any remaining audio packets within the video duration
            if (muxerStarted) {
                writeAudioUpTo(effectiveDurationUs + frameDurationUs)
            }
            muxerStarted && audioIdx >= 20 && outputFile.exists() && outputFile.length() > 8_192L
        } finally {
            runCatching { videoEncoder?.stop() }
            runCatching { videoEncoder?.release() }
            if (muxerStarted) {
                runCatching { muxer?.stop() }
            }
            runCatching { muxer?.release() }
        }
    }

    /** Sanity-checks that the generated MP4 contains BOTH a video track and an audio track. */
    private fun verifyMp4HasVideoAndAudio(file: File): Boolean {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(file.absolutePath)
            var hasVideo = false
            var hasAudio = false
            for (i in 0 until extractor.trackCount) {
                val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("video/")) hasVideo = true
                if (mime.startsWith("audio/")) hasAudio = true
            }
            hasVideo && hasAudio
        } catch (_: Throwable) {
            false
        } finally {
            runCatching { extractor.release() }
        }
    }

    private fun renderCardBitmap(
        template: ShareCardTemplate,
        track: Track,
        cover: Bitmap?,
        logo: Bitmap?,
        lyricLines: List<String>,
        timeRangeLabel: String
    ): Bitmap {
        val w = template.width
        val h = template.height
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        when (template) {
            ShareCardTemplate.STORY_9_16 -> drawStoryCard(c, w, h, track, cover, logo, lyricLines, timeRangeLabel)
            ShareCardTemplate.SQUARE_1_1 -> drawSquareCard(c, w, h, track, cover, logo, timeRangeLabel)
            ShareCardTemplate.LYRIC_4_5 -> drawLyricCard(c, w, h, track, cover, logo, lyricLines, timeRangeLabel)
        }
        return bmp
    }

    private fun drawBrandHeader(c: Canvas, w: Float, pad: Float, y: Float, pillText: String, logo: Bitmap?) {
        val badgeSize = 48f
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val badgeRect = RectF(pad, y, pad + badgeSize, y + badgeSize)
        if (logo != null && !logo.isRecycled) {
            val clipPath = Path().apply { addRoundRect(badgeRect, 14f, 14f, Path.Direction.CW) }
            c.save()
            c.clipPath(clipPath)
            c.drawBitmap(logo, null, badgeRect, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
            c.restore()
            p.style = Paint.Style.STROKE
            p.strokeWidth = 1.5f
            p.color = LINE
            c.drawRoundRect(badgeRect, 14f, 14f, p)
            p.style = Paint.Style.FILL
        } else {
            p.color = VELVET
            c.drawRoundRect(badgeRect, 14f, 14f, p)
        }

        p.color = INK
        p.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        p.textSize = 27f
        c.drawText("Symphonia", pad + badgeSize + 14f, y + 33f, p)

        p.textSize = 18f
        p.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        val tw = p.measureText(pillText)
        val pillW = tw + 46f
        val pillH = 38f
        val pillLeft = w - pad - pillW
        val pillTop = y + (badgeSize - pillH) / 2f
        p.color = SAGE
        c.drawRoundRect(RectF(pillLeft, pillTop, pillLeft + pillW, pillTop + pillH), 99f, 99f, p)
        p.color = SAGE_DOT
        c.drawCircle(pillLeft + 18f, pillTop + pillH / 2f, 5f, p)
        p.color = SAGE_INK
        c.drawText(pillText, pillLeft + 30f, pillTop + 25f, p)
    }

    private fun drawCoverOrFallback(
        c: Canvas,
        rect: RectF,
        radius: Float,
        cover: Bitmap?,
        title: String
    ) {
        val clipPath = Path().apply { addRoundRect(rect, radius, radius, Path.Direction.CW) }
        c.save()
        c.clipPath(clipPath)
        if (cover != null && !cover.isRecycled) {
            val scale = maxOf(rect.width() / cover.width.toFloat(), rect.height() / cover.height.toFloat())
            val sw = cover.width * scale
            val sh = cover.height * scale
            val left = rect.centerX() - sw / 2f
            val top = rect.centerY() - sh / 2f
            c.drawBitmap(cover, null, RectF(left, top, left + sw, top + sh), Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        } else {
            val grad = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(rect.left, rect.top, rect.right, rect.bottom, LAVENDER, PEACH, Shader.TileMode.CLAMP)
            }
            c.drawRect(rect, grad)
            val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = LAVENDER_INK
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                textSize = rect.width() * 0.28f
                textAlign = Paint.Align.CENTER
            }
            c.drawText(title.take(2).uppercase(), rect.centerX(), rect.centerY() + tp.textSize * 0.34f, tp)
        }
        c.restore()
    }

    private fun drawWaveform(c: Canvas, left: Float, right: Float, centerY: Float, seed: Int, activeFraction: Float = 0.42f) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
        val bars = 38
        val totalW = right - left
        val step = totalW / bars
        val bw = (step * 0.56f).coerceIn(5f, 10f)
        p.strokeWidth = bw
        for (i in 0 until bars) {
            val n = abs((seed * 31 + i * 17 + (i * i * 7)) % 100) / 100f
            val bh = 12f + n * 38f
            val x = left + i * step + step * 0.5f
            p.color = if (i.toFloat() / bars <= activeFraction) CLAY else DIM
            c.drawLine(x, centerY - bh / 2f, x, centerY + bh / 2f, p)
        }
    }

    private fun drawWrappedText(
        c: Canvas,
        text: String,
        x: Float,
        y: Float,
        width: Int,
        textSize: Float,
        color: Int,
        bold: Boolean,
        maxLines: Int = 3,
        lineMult: Float = 1.24f
    ): Float {
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            this.textSize = textSize
            this.typeface = Typeface.create(Typeface.SANS_SERIF, if (bold) Typeface.BOLD else Typeface.NORMAL)
        }
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, tp, width.coerceAtLeast(40))
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(0f, lineMult)
            .setMaxLines(maxLines)
            .setEllipsize(android.text.TextUtils.TruncateAt.END)
            .build()
        c.save()
        c.translate(x, y)
        layout.draw(c)
        c.restore()
        return y + layout.height
    }

    private fun drawStoryCard(
        c: Canvas,
        w: Int,
        h: Int,
        track: Track,
        cover: Bitmap?,
        logo: Bitmap?,
        lyricLines: List<String>,
        timeRangeLabel: String
    ) {
        val bg = Paint().apply {
            shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), intArrayOf(LAVENDER, LINEN, Color.parseColor("#F5ECE4")), null, Shader.TileMode.CLAMP)
        }
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bg)

        val dec = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(115, 255, 255, 255) }
        c.drawCircle(w - 40f, 200f, 220f, dec)
        c.drawCircle(80f, h - 180f, 200f, dec)

        val pad = 48f
        drawBrandHeader(c, w.toFloat(), pad, 56f, "AUDIO · 30s", logo)

        val frameSize = w - pad * 2f
        val frameTop = 148f
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = CREAM }
        c.drawRoundRect(RectF(pad, frameTop, pad + frameSize, frameTop + frameSize), 38f, 38f, p)
        val innerPad = 20f
        drawCoverOrFallback(
            c,
            RectF(pad + innerPad, frameTop + innerPad, pad + frameSize - innerPad, frameTop + frameSize - innerPad),
            26f,
            cover,
            track.title
        )

        var cursorY = frameTop + frameSize + 36f
        val quote = lyricLines.take(2).joinToString(" ").ifBlank {
            "${track.album.takeIf { it.isNotBlank() && !it.contains("youtube", true) } ?: "Koleksi Symphonia"} · ${track.bitDepth}-bit / ${track.sampleRateHz / 1000} kHz"
        }
        val quoteRect = RectF(pad, cursorY, w - pad, cursorY + 132f)
        p.color = Color.argb(238, 253, 251, 247)
        c.drawRoundRect(quoteRect, 28f, 28f, p)
        drawWrappedText(
            c,
            if (lyricLines.isNotEmpty()) "“$quote”" else quote,
            pad + 28f,
            cursorY + 26f,
            (w - pad * 2f - 56f).toInt(),
            26f,
            INK,
            bold = lyricLines.isNotEmpty(),
            maxLines = 2
        )
        cursorY = quoteRect.bottom + 42f

        cursorY = drawWrappedText(c, track.title, pad, cursorY, (w - pad * 2f).toInt(), 42f, INK, bold = true, maxLines = 1)
        val albumClean = track.album.takeIf { it.isNotBlank() && !it.contains("youtube", true) }
        val meta = listOfNotNull(track.artist, albumClean).joinToString(" · ")
        cursorY = drawWrappedText(c, meta, pad, cursorY + 6f, (w - pad * 2f).toInt(), 24f, TAUPE, bold = false, maxLines = 1)

        drawWaveform(c, pad, w - pad, cursorY + 54f, track.title.hashCode(), 0.45f)

        val fp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = TAUPE
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
            textSize = 20f
        }
        c.drawText(timeRangeLabel, pad, h - 58f, fp)
        val brandFoot = "Diputar di Symphonia"
        c.drawText(brandFoot, w - pad - fp.measureText(brandFoot), h - 58f, fp)
    }

    private fun drawSquareCard(
        c: Canvas,
        w: Int,
        h: Int,
        track: Track,
        cover: Bitmap?,
        logo: Bitmap?,
        timeRangeLabel: String
    ) {
        val bg = Paint().apply {
            shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), intArrayOf(Color.parseColor("#FAF6F0"), Color.parseColor("#F5EDE4"), Color.parseColor("#ECE8F2")), null, Shader.TileMode.CLAMP)
        }
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bg)

        val dec = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(115, 243, 226, 214) }
        c.drawCircle(w - 50f, 70f, 180f, dec)

        val pad = 48f
        drawBrandHeader(c, w.toFloat(), pad, 44f, "MP4 · 20s", logo)

        val covSize = 270f
        val covTop = 160f
        drawCoverOrFallback(c, RectF(pad, covTop, pad + covSize, covTop + covSize), 30f, cover, track.title)

        val rightX = pad + covSize + 36f
        val rightW = (w - pad - rightX).toInt()
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = PEACH }
        val pill = RectF(rightX, covTop + 18f, rightX + 168f, covTop + 56f)
        c.drawRoundRect(pill, 99f, 99f, p)
        p.color = PEACH_INK
        p.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        p.textSize = 18f
        c.drawText("NOW PLAYING", rightX + 20f, covTop + 43f, p)

        var ty = drawWrappedText(c, track.title, rightX, covTop + 82f, rightW, 38f, INK, bold = true, maxLines = 2)
        ty = drawWrappedText(c, track.artist, rightX, ty + 10f, rightW, 24f, TAUPE, bold = false, maxLines = 1)
        val spec = "${track.bitDepth}-BIT · ${track.sampleRateHz / 1000} kHz · ${track.codec}"
        drawWrappedText(c, spec, rightX, ty + 14f, rightW, 18f, CLAY, bold = true, maxLines = 1)

        val barTop = h - 196f
        val barRect = RectF(pad, barTop, w - pad, h - 48f)
        p.color = CREAM
        c.drawRoundRect(barRect, 30f, 30f, p)
        p.style = Paint.Style.STROKE
        p.strokeWidth = 2f
        p.color = LINE
        c.drawRoundRect(barRect, 30f, 30f, p)
        p.style = Paint.Style.FILL

        val btnCx = barRect.left + 58f
        val btnCy = barRect.top + 56f
        p.color = VELVET
        c.drawCircle(btnCx, btnCy, 28f, p)
        p.color = CREAM
        c.drawRect(btnCx - 8f, btnCy - 10f, btnCx - 3f, btnCy + 10f, p)
        c.drawRect(btnCx + 3f, btnCy - 10f, btnCx + 8f, btnCy + 10f, p)

        drawWaveform(c, barRect.left + 108f, barRect.right - 34f, btnCy, track.title.hashCode(), 0.36f)

        val fp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = TAUPE
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
            textSize = 18f
        }
        c.drawText(timeRangeLabel, barRect.left + 32f, barRect.bottom - 26f, fp)
        val foot = "symphonia player"
        c.drawText(foot, barRect.right - 32f - fp.measureText(foot), barRect.bottom - 26f, fp)
    }

    private fun drawLyricCard(
        c: Canvas,
        w: Int,
        h: Int,
        track: Track,
        cover: Bitmap?,
        logo: Bitmap?,
        lyricLines: List<String>,
        timeRangeLabel: String
    ) {
        val bg = Paint().apply {
            shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), intArrayOf(ROSE, Color.parseColor("#F5ECF1"), LAVENDER), null, Shader.TileMode.CLAMP)
        }
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bg)

        val dec = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(115, 255, 255, 255) }
        c.drawCircle(w - 30f, h - 160f, 210f, dec)

        val pad = 48f
        drawBrandHeader(c, w.toFloat(), pad, 48f, "KLIP · 15s", logo)

        val qp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = CLAY
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            textSize = 96f
        }
        c.drawText("“", pad, 198f, qp)

        val lines = lyricLines.ifEmpty {
            listOf(
                track.title,
                track.artist,
                "Diputar tanpa iklan di Symphonia."
            )
        }
        var ly = 228f
        lines.take(3).forEachIndexed { idx, line ->
            val highlight = (lines.size == 1) || (idx == 1) || (lines.size == 2 && idx == 0)
            ly = drawWrappedText(
                c,
                line,
                pad,
                ly,
                (w - pad * 2f).toInt(),
                if (highlight) 42f else 36f,
                if (highlight) INK else Color.parseColor("#8A7B84"),
                bold = highlight,
                maxLines = 2,
                lineMult = 1.18f
            ) + 18f
        }

        drawWaveform(c, pad, w - pad, h - 224f, track.title.hashCode(), 0.52f)

        val cardTop = h - 172f
        val cardRect = RectF(pad, cardTop, w - pad, h - 48f)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(242, 253, 251, 247) }
        c.drawRoundRect(cardRect, 28f, 28f, p)

        drawCoverOrFallback(c, RectF(cardRect.left + 20f, cardRect.top + 20f, cardRect.left + 104f, cardRect.top + 104f), 18f, cover, track.title)
        drawWrappedText(c, track.title, cardRect.left + 124f, cardRect.top + 28f, (cardRect.width() - 280f).toInt(), 28f, INK, bold = true, maxLines = 1)
        drawWrappedText(c, "${track.artist} · $timeRangeLabel", cardRect.left + 124f, cardRect.top + 66f, (cardRect.width() - 280f).toInt(), 19f, TAUPE, bold = false, maxLines = 1)

        val badgeW = 122f
        val badgeRect = RectF(cardRect.right - badgeW - 22f, cardRect.centerY() - 20f, cardRect.right - 22f, cardRect.centerY() + 20f)
        p.color = LAVENDER
        c.drawRoundRect(badgeRect, 99f, 99f, p)
        p.color = LAVENDER_INK
        p.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        p.textSize = 15f
        p.textAlign = Paint.Align.CENTER
        c.drawText("AUDIO ON", badgeRect.centerX(), badgeRect.centerY() + 5f, p)
    }
}
