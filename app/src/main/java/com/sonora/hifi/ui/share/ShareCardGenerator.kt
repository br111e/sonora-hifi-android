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

    private fun drawFourPointStar(c: Canvas, cx: Float, cy: Float, rOut: Float, rIn: Float, color: Int) {
        val path = Path()
        for (i in 0 until 8) {
            val ang = i * Math.PI / 4.0 - Math.PI / 2.0
            val r = if (i % 2 == 0) rOut else rIn
            val px = (cx + kotlin.math.cos(ang) * r).toFloat()
            val py = (cy + kotlin.math.sin(ang) * r).toFloat()
            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        path.close()
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
        c.drawPath(path, p)
    }

    private fun drawDiamond(c: Canvas, cx: Float, cy: Float, r: Float, color: Int) {
        val path = Path().apply {
            moveTo(cx, cy - r)
            lineTo(cx + r, cy)
            lineTo(cx, cy + r)
            lineTo(cx - r, cy)
            close()
        }
        c.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color })
    }

    private fun buildArchPath(rect: RectF, bottomRadius: Float): Path {
        val archRadius = rect.width() / 2f
        val r = bottomRadius.coerceAtMost(rect.width() / 2f)
        return Path().apply {
            moveTo(rect.left, rect.bottom - r)
            lineTo(rect.left, rect.top + archRadius)
            arcTo(
                RectF(rect.left, rect.top, rect.right, rect.top + rect.width()),
                180f,
                180f,
                false
            )
            lineTo(rect.right, rect.bottom - r)
            arcTo(
                RectF(rect.right - r * 2f, rect.bottom - r * 2f, rect.right, rect.bottom),
                0f,
                90f,
                false
            )
            lineTo(rect.left + r, rect.bottom)
            arcTo(
                RectF(rect.left, rect.bottom - r * 2f, rect.left + r * 2f, rect.bottom),
                90f,
                90f,
                false
            )
            close()
        }
    }

    private fun drawCenteredLogoFooter(c: Canvas, w: Float, y: Float, logoSize: Float, logo: Bitmap?) {
        val text = "Diputar di Symphonia"
        val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = TAUPE
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
            textSize = 19f
        }
        val tw = tp.measureText(text)
        val gap = 12f
        val totalW = logoSize + gap + tw
        val startX = (w - totalW) / 2f
        val badgeRect = RectF(startX, y, startX + logoSize, y + logoSize)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        if (logo != null && !logo.isRecycled) {
            val clipPath = Path().apply { addRoundRect(badgeRect, logoSize * 0.28f, logoSize * 0.28f, Path.Direction.CW) }
            c.save()
            c.clipPath(clipPath)
            c.drawBitmap(logo, null, badgeRect, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
            c.restore()
            p.style = Paint.Style.STROKE
            p.strokeWidth = 1.6f
            p.color = Color.parseColor("#DACFBF")
            c.drawRoundRect(badgeRect, logoSize * 0.28f, logoSize * 0.28f, p)
        } else {
            p.color = VELVET
            c.drawRoundRect(badgeRect, logoSize * 0.28f, logoSize * 0.28f, p)
        }
        c.drawText(text, startX + logoSize + gap, y + logoSize * 0.66f, tp)
    }

    private fun drawCoverInPath(
        c: Canvas,
        rect: RectF,
        clipPath: Path,
        cover: Bitmap?,
        title: String
    ) {
        c.save()
        c.clipPath(clipPath)
        if (cover != null && !cover.isRecycled) {
            val scale = maxOf(rect.width() / cover.width.toFloat(), rect.height() / cover.height.toFloat())
            val sw = cover.width * scale
            val sh = cover.height * scale
            val left = rect.centerX() - sw / 2f
            val top = rect.centerY() - sh / 2f
            c.drawBitmap(
                cover,
                null,
                RectF(left, top, left + sw, top + sh),
                Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
            )
        } else {
            val grad = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(rect.left, rect.top, rect.right, rect.bottom, LAVENDER, PEACH, Shader.TileMode.CLAMP)
            }
            c.drawRect(rect, grad)
            val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = LAVENDER_INK
                typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
                textSize = rect.width() * 0.28f
                textAlign = Paint.Align.CENTER
            }
            c.drawText(title.take(2).uppercase(), rect.centerX(), rect.centerY() + tp.textSize * 0.34f, tp)
        }
        c.restore()
    }

    private fun drawCenteredSerifTitle(
        c: Canvas,
        text: String,
        cx: Float,
        y: Float,
        maxWidth: Int,
        initialSize: Float,
        color: Int,
        maxLines: Int = 2
    ): Float {
        var textSize = initialSize
        while (textSize > 28f) {
            val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color
                this.textSize = textSize
                this.typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            }
            val layout = StaticLayout.Builder.obtain(text, 0, text.length, tp, maxWidth.coerceAtLeast(60))
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setLineSpacing(0f, 1.12f)
                .setMaxLines(maxLines)
                .setEllipsize(android.text.TextUtils.TruncateAt.END)
                .build()
            if (layout.lineCount <= 1 || textSize <= 38f) {
                c.save()
                c.translate(cx - maxWidth / 2f, y)
                layout.draw(c)
                c.restore()
                return y + layout.height
            }
            textSize -= 4f
        }
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            this.textSize = 28f
            this.typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, tp, maxWidth.coerceAtLeast(60))
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setMaxLines(maxLines)
            .setEllipsize(android.text.TextUtils.TruncateAt.END)
            .build()
        c.save()
        c.translate(cx - maxWidth / 2f, y)
        layout.draw(c)
        c.restore()
        return y + layout.height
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

    /**
     * Approved Design 03: Botanical Arch (9:16 Story / WA Status)
     * - Clean editorial arch double border (Velvet + Terracotta Clay) with crown star & corner trim
     * - No AUDIO pill, no lyric box, no artist/album line, no waveform, no timestamp
     * - Positioned safely inside Instagram Story UI safe zone
     */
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
        val wf = w.toFloat()
        val hf = h.toFloat()
        val bg = Paint().apply {
            shader = LinearGradient(
                0f, 0f, 0f, hf,
                intArrayOf(Color.parseColor("#F1DFE4"), Color.parseColor("#F7F1EC"), Color.parseColor("#E8E2F0")),
                floatArrayOf(0f, 0.45f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        c.drawRect(0f, 0f, wf, hf, bg)

        // Outer & inner arched double border inside IG Story safe zone
        val outerRect = RectF(56f, 152f, wf - 56f, hf - 196f)
        val innerRect = RectF(72f, 168f, wf - 72f, hf - 212f)
        val outerPath = buildArchPath(outerRect, 28f)
        val innerPath = buildArchPath(innerRect, 22f)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.4f
            color = VELVET
        }
        c.drawPath(outerPath, borderPaint)

        borderPaint.strokeWidth = 2f
        borderPaint.color = CLAY
        c.drawPath(innerPath, borderPaint)

        // Crown 4-point star breaking the top of the outer arch
        c.drawCircle(wf / 2f, outerRect.top, 17f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F1DFE4") })
        drawFourPointStar(c, wf / 2f, outerRect.top, 12f, 3.6f, CLAY)

        // Arched cream cover mat with soft shadow
        val aw = 420f
        val ah = 492f
        val ax0 = (wf - aw) / 2f
        val ay0 = 248f
        val matRect = RectF(ax0 - 12f, ay0 - 12f, ax0 + aw + 12f, ay0 + ah + 12f)
        val matPath = buildArchPath(matRect, 30f)

        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = CREAM
            setShadowLayer(24f, 0f, 10f, Color.argb(46, 44, 38, 51))
        }
        c.drawPath(matPath, shadowPaint)
        shadowPaint.clearShadowLayer()

        val covRect = RectF(ax0, ay0, ax0 + aw, ay0 + ah)
        val covPath = buildArchPath(covRect, 22f)
        drawCoverInPath(c, covRect, covPath, cover, track.title)

        // Fine clay corner dots & hairlines at bottom corners of inner frame
        val trimY = innerRect.bottom - 22f
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = CLAY }
        val trimLine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CE9286")
            strokeWidth = 2f
            strokeCap = Paint.Cap.ROUND
        }
        c.drawCircle(innerRect.left + 22f, trimY, 4f, dotPaint)
        c.drawLine(innerRect.left + 32f, trimY, innerRect.left + 58f, trimY, trimLine)
        c.drawCircle(innerRect.right - 22f, trimY, 4f, dotPaint)
        c.drawLine(innerRect.right - 32f, trimY, innerRect.right - 58f, trimY, trimLine)

        // Centered bold serif song title
        val titleBottom = drawCenteredSerifTitle(
            c,
            track.title,
            wf / 2f,
            790f,
            (innerRect.width() - 56f).toInt(),
            48f,
            INK,
            maxLines = 2
        )

        // Ornamental diamond hairline divider
        val divY = (titleBottom + 28f).coerceAtMost(902f)
        c.drawLine(204f, divY, wf / 2f - 22f, divY, trimLine)
        drawDiamond(c, wf / 2f, divY, 6f, CLAY)
        c.drawLine(wf / 2f + 22f, divY, wf - 204f, divY, trimLine)

        // Centered new Linen S logo + "Diputar di Symphonia"
        val footY = (divY + 34f).coerceAtMost(innerRect.bottom - 102f)
        drawCenteredLogoFooter(c, wf, footY, 42f, logo)
    }

    /** Clean matching Botanical double-border card for 1:1 Chat WA / Telegram. */
    private fun drawSquareCard(
        c: Canvas,
        w: Int,
        h: Int,
        track: Track,
        cover: Bitmap?,
        logo: Bitmap?,
        timeRangeLabel: String
    ) {
        val wf = w.toFloat()
        val hf = h.toFloat()
        val bg = Paint().apply {
            shader = LinearGradient(
                0f, 0f, 0f, hf,
                intArrayOf(Color.parseColor("#F1DFE4"), Color.parseColor("#F7F1EC"), Color.parseColor("#E8E2F0")),
                null,
                Shader.TileMode.CLAMP
            )
        }
        c.drawRect(0f, 0f, wf, hf, bg)

        val outer = RectF(32f, 32f, wf - 32f, hf - 32f)
        val inner = RectF(46f, 46f, wf - 46f, hf - 46f)
        val bp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.2f
            color = VELVET
        }
        c.drawRoundRect(outer, 30f, 30f, bp)
        bp.strokeWidth = 1.8f
        bp.color = CLAY
        c.drawRoundRect(inner, 22f, 22f, bp)

        // Tiny corner stars
        val corners = listOf(
            outer.left to outer.top,
            outer.right to outer.top,
            outer.left to outer.bottom,
            outer.right to outer.bottom
        )
        val maskFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F4ECE8") }
        for ((cx, cy) in corners) {
            c.drawCircle(cx, cy, 10f, maskFill)
            drawFourPointStar(c, cx, cy, 8f, 2.5f, CLAY)
        }

        // Cream mat + rounded square cover centered
        val covSz = 368f
        val matPad = 14f
        val matRect = RectF((wf - covSz) / 2f - matPad, 82f, (wf + covSz) / 2f + matPad, 82f + covSz + matPad * 2f)
        val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = CREAM
            setShadowLayer(20f, 0f, 10f, Color.argb(40, 44, 38, 51))
        }
        c.drawRoundRect(matRect, 26f, 26f, shadow)
        shadow.clearShadowLayer()

        val covRect = RectF((wf - covSz) / 2f, 82f + matPad, (wf + covSz) / 2f, 82f + matPad + covSz)
        val covPath = Path().apply { addRoundRect(covRect, 18f, 18f, Path.Direction.CW) }
        drawCoverInPath(c, covRect, covPath, cover, track.title)

        val tb = drawCenteredSerifTitle(c, track.title, wf / 2f, matRect.bottom + 26f, (inner.width() - 60f).toInt(), 40f, INK, maxLines = 1)
        val divY = tb + 18f
        val lineP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#CE9286"); strokeWidth = 2f }
        c.drawLine(210f, divY, wf / 2f - 18f, divY, lineP)
        drawDiamond(c, wf / 2f, divY, 5f, CLAY)
        c.drawLine(wf / 2f + 18f, divY, wf - 210f, divY, lineP)

        drawCenteredLogoFooter(c, wf, (divY + 20f).coerceAtMost(inner.bottom - 52f), 34f, logo)
    }

    /** Clean matching Botanical Arch card for 4:5 (with optional lyric quote when toggled ON). */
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
        val wf = w.toFloat()
        val hf = h.toFloat()
        val bg = Paint().apply {
            shader = LinearGradient(
                0f, 0f, 0f, hf,
                intArrayOf(Color.parseColor("#F1DFE4"), Color.parseColor("#F7F1EC"), Color.parseColor("#E8E2F0")),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        c.drawRect(0f, 0f, wf, hf, bg)

        val outerRect = RectF(42f, 44f, wf - 42f, hf - 44f)
        val innerRect = RectF(56f, 58f, wf - 56f, hf - 58f)
        val bp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.4f
            color = VELVET
        }
        c.drawPath(buildArchPath(outerRect, 26f), bp)
        bp.strokeWidth = 1.9f
        bp.color = CLAY
        c.drawPath(buildArchPath(innerRect, 20f), bp)

        c.drawCircle(wf / 2f, outerRect.top, 15f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F1DFE4") })
        drawFourPointStar(c, wf / 2f, outerRect.top, 11f, 3.3f, CLAY)

        if (lyricLines.isNotEmpty()) {
            val qp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = CLAY
                typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
                textSize = 84f
                textAlign = Paint.Align.CENTER
            }
            c.drawText("“", wf / 2f, 232f, qp)

            var ly = 264f
            lyricLines.take(3).forEachIndexed { idx, line ->
                val highlight = (lyricLines.size == 1) || (idx == 1) || (lyricLines.size == 2 && idx == 0)
                ly = drawCenteredSerifTitle(
                    c,
                    line,
                    wf / 2f,
                    ly,
                    (innerRect.width() - 88f).toInt(),
                    if (highlight) 38f else 32f,
                    if (highlight) INK else Color.parseColor("#8A7B84"),
                    maxLines = 2
                ) + 14f
            }

            val lineP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#CE9286"); strokeWidth = 2f }
            val divY = (ly + 24f).coerceAtMost(hf - 250f)
            c.drawLine(210f, divY, wf / 2f - 18f, divY, lineP)
            drawDiamond(c, wf / 2f, divY, 5f, CLAY)
            c.drawLine(wf / 2f + 18f, divY, wf - 210f, divY, lineP)

            val covSz = 64f
            val covRect = RectF(wf / 2f - covSz / 2f, divY + 28f, wf / 2f + covSz / 2f, divY + 28f + covSz)
            drawCoverInPath(c, covRect, Path().apply { addRoundRect(covRect, 14f, 14f, Path.Direction.CW) }, cover, track.title)
            val tb = drawCenteredSerifTitle(c, track.title, wf / 2f, covRect.bottom + 16f, (innerRect.width() - 80f).toInt(), 30f, INK, maxLines = 1)
            drawCenteredLogoFooter(c, wf, (tb + 22f).coerceAtMost(innerRect.bottom - 58f), 34f, logo)
        } else {
            // Pure Botanical Arch poster when lyric toggle is OFF
            val aw = 370f
            val ah = 434f
            val ax0 = (wf - aw) / 2f
            val ay0 = 136f
            val matPath = buildArchPath(RectF(ax0 - 12f, ay0 - 12f, ax0 + aw + 12f, ay0 + ah + 12f), 26f)
            val sh = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = CREAM
                setShadowLayer(22f, 0f, 10f, Color.argb(44, 44, 38, 51))
            }
            c.drawPath(matPath, sh)
            sh.clearShadowLayer()
            val covRect = RectF(ax0, ay0, ax0 + aw, ay0 + ah)
            drawCoverInPath(c, covRect, buildArchPath(covRect, 20f), cover, track.title)

            val tb = drawCenteredSerifTitle(c, track.title, wf / 2f, covRect.bottom + 42f, (innerRect.width() - 68f).toInt(), 44f, INK, maxLines = 2)
            val lineP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#CE9286"); strokeWidth = 2f }
            val divY = (tb + 24f).coerceAtMost(innerRect.bottom - 110f)
            c.drawLine(204f, divY, wf / 2f - 20f, divY, lineP)
            drawDiamond(c, wf / 2f, divY, 6f, CLAY)
            c.drawLine(wf / 2f + 20f, divY, wf - 204f, divY, lineP)
            drawCenteredLogoFooter(c, wf, (divY + 26f).coerceAtMost(innerRect.bottom - 62f), 38f, logo)
        }
    }
}

