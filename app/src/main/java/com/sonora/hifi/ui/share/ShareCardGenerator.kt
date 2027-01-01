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

object ShareCardGenerator {

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    // Soft Matte Atelier palette matching approved share card previews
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
            val endMs = (safeStartMs + template.clipDurationMs).coerceAtMost(track.durationMs.coerceAtLeast(template.clipDurationMs))
            val timeRangeLabel = "${formatTimeMs(safeStartMs)} — ${formatTimeMs(endMs)}"
            val cleanLines = if (includeLyrics) lyricSnippet.map { it.trim() }.filter { it.isNotBlank() }.take(4) else emptyList()

            val coverBitmap = loadCoverBitmap(context, track, 520)
            val cardBitmap = renderCardBitmap(
                template = template,
                track = track,
                cover = coverBitmap,
                lyricLines = cleanLines,
                timeRangeLabel = timeRangeLabel
            )

            // Try producing MP4 (video/avc + AAC audio passthrough); fallback seamlessly to PNG.
            val mp4File = File(cacheDir, "symphonia_${template.id}_${System.currentTimeMillis()}.mp4")
            val audioTempFile = fetchAudioSourceFile(context, track, cacheDir)
            val muxedOk = try {
                if (audioTempFile != null && hasAacAudioTrack(audioTempFile)) {
                    encodeMp4WithAudio(
                        cardBitmap = cardBitmap,
                        audioFile = audioTempFile,
                        outputFile = mp4File,
                        startOffsetMs = safeStartMs,
                        clipDurationMs = template.clipDurationMs
                    )
                } else {
                    false
                }
            } catch (_: Throwable) {
                false
            } finally {
                // Only remove temporary downloads created inside share_cards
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

    fun launchShareIntent(
        context: Context,
        result: ShareCardResult,
        targetPackages: List<String> = emptyList()
    ) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            result.file
        )
        val baseIntent = Intent(Intent.ACTION_SEND).apply {
            type = result.mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, result.caption)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        for (pkg in targetPackages) {
            try {
                val targeted = Intent(baseIntent).setPackage(pkg)
                context.startActivity(targeted)
                return
            } catch (_: Throwable) {
                // App not installed or doesn't accept this mimeType; try next or chooser
            }
        }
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
                        .header("User-Agent", "Symphonia/1.1")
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
                val ua = track.streamUserAgent ?: "Symphonia/1.1"
                val req = Request.Builder()
                    .url(uriStr)
                    .header("User-Agent", ua)
                    .header("Range", "bytes=0-2621439")
                    .header("Accept", "*/*")
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful && resp.code != 206) return@runCatching null
                    val body = resp.body ?: return@runCatching null
                    body.byteStream().use { input ->
                        FileOutputStream(tmp).use { output ->
                            val buf = ByteArray(16 * 1024)
                            var total = 0L
                            while (total < 2_621_440L) {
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

    private fun hasAacAudioTrack(file: File): Boolean {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(file.absolutePath)
            for (i in 0 until extractor.trackCount) {
                val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.equals(MediaFormat.MIMETYPE_AUDIO_AAC, ignoreCase = true)) {
                    return true
                }
            }
            false
        } catch (_: Throwable) {
            false
        } finally {
            runCatching { extractor.release() }
        }
    }

    private fun encodeMp4WithAudio(
        cardBitmap: Bitmap,
        audioFile: File,
        outputFile: File,
        startOffsetMs: Long,
        clipDurationMs: Long
    ): Boolean {
        val width = cardBitmap.width
        val height = cardBitmap.height
        val fps = 10
        val clipDurationUs = clipDurationMs * 1_000L

        val videoFormat = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, 900_000)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2)
        }

        val audioExtractor = MediaExtractor()
        var videoEncoder: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false

        try {
            audioExtractor.setDataSource(audioFile.absolutePath)
            var audioTrackIdx = -1
            var audioFormat: MediaFormat? = null
            for (i in 0 until audioExtractor.trackCount) {
                val fmt = audioExtractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.equals(MediaFormat.MIMETYPE_AUDIO_AAC, ignoreCase = true)) {
                    audioTrackIdx = i
                    audioFormat = fmt
                    break
                }
            }
            if (audioTrackIdx < 0 || audioFormat == null) return false

            val audioDurationUs = if (audioFormat.containsKey(MediaFormat.KEY_DURATION)) {
                audioFormat.getLong(MediaFormat.KEY_DURATION)
            } else 0L
            val requestedStartUs = startOffsetMs * 1_000L
            val safeStartUs = when {
                audioDurationUs <= 0L -> 0L
                requestedStartUs + clipDurationUs <= audioDurationUs -> requestedStartUs
                audioDurationUs > clipDurationUs -> (audioDurationUs - clipDurationUs).coerceAtLeast(0L)
                else -> 0L
            }
            val effectiveDurationUs = if (audioDurationUs > 0L) {
                minOf(clipDurationUs, (audioDurationUs - safeStartUs).coerceAtLeast(3_000_000L))
            } else {
                clipDurationUs
            }

            audioExtractor.selectTrack(audioTrackIdx)
            if (safeStartUs > 0L) {
                audioExtractor.seekTo(safeStartUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            }

            videoEncoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            videoEncoder.configure(videoFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val inputSurface = videoEncoder.createInputSurface()
            videoEncoder.start()

            muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val bufferInfo = MediaCodec.BufferInfo()
            var videoMuxIdx = -1
            var audioMuxIdx = -1
            val totalFrames = ((effectiveDurationUs / 1_000_000.0) * fps).toInt().coerceIn(30, 320)
            val frameDurationUs = 1_000_000L / fps
            var emittedVideoFrames = 0

            fun drainVideo(endOfStream: Boolean) {
                if (endOfStream) {
                    runCatching { videoEncoder.signalEndOfInputStream() }
                }
                while (true) {
                    val outIdx = videoEncoder.dequeueOutputBuffer(bufferInfo, if (endOfStream) 10_000L else 2_000L)
                    when {
                        outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> if (!endOfStream) break
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            if (!muxerStarted) {
                                videoMuxIdx = muxer.addTrack(videoEncoder.outputFormat)
                                audioMuxIdx = muxer.addTrack(audioFormat)
                                muxer.start()
                                muxerStarted = true
                            }
                        }
                        outIdx >= 0 -> {
                            val encoded = videoEncoder.getOutputBuffer(outIdx)
                            if (encoded != null && bufferInfo.size > 0 && muxerStarted) {
                                if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                                    encoded.position(bufferInfo.offset)
                                    encoded.limit(bufferInfo.offset + bufferInfo.size)
                                    bufferInfo.presentationTimeUs = emittedVideoFrames * frameDurationUs
                                    muxer.writeSampleData(videoMuxIdx, encoded, bufferInfo)
                                    emittedVideoFrames++
                                }
                            }
                            videoEncoder.releaseOutputBuffer(outIdx, false)
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                        }
                    }
                }
            }

            // Render static Soft Matte Atelier card frames to the encoder surface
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

            if (!muxerStarted || audioMuxIdx < 0) return false

            // Passthrough AAC audio clip with rebased timestamps starting at 0
            val audioBuf = ByteBuffer.allocate(128 * 1024)
            val audioInfo = MediaCodec.BufferInfo()
            var firstSampleUs = -1L
            while (true) {
                val sampleSize = audioExtractor.readSampleData(audioBuf, 0)
                if (sampleSize < 0) break
                val sampleTimeUs = audioExtractor.sampleTime
                if (sampleTimeUs < 0L) break
                if (firstSampleUs < 0L) firstSampleUs = sampleTimeUs
                val relPts = (sampleTimeUs - firstSampleUs).coerceAtLeast(0L)
                if (relPts > effectiveDurationUs) break
                audioInfo.offset = 0
                audioInfo.size = sampleSize
                audioInfo.presentationTimeUs = relPts
                audioInfo.flags = audioExtractor.sampleFlags
                muxer.writeSampleData(audioMuxIdx, audioBuf, audioInfo)
                audioExtractor.advance()
            }
            return outputFile.exists() && outputFile.length() > 8_192L
        } finally {
            runCatching { videoEncoder?.stop() }
            runCatching { videoEncoder?.release() }
            runCatching { audioExtractor.release() }
            if (muxerStarted) {
                runCatching { muxer?.stop() }
            }
            runCatching { muxer?.release() }
        }
    }

    private fun renderCardBitmap(
        template: ShareCardTemplate,
        track: Track,
        cover: Bitmap?,
        lyricLines: List<String>,
        timeRangeLabel: String
    ): Bitmap {
        val w = template.width
        val h = template.height
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        when (template) {
            ShareCardTemplate.STORY_9_16 -> drawStoryCard(c, w, h, track, cover, lyricLines, timeRangeLabel)
            ShareCardTemplate.SQUARE_1_1 -> drawSquareCard(c, w, h, track, cover, timeRangeLabel)
            ShareCardTemplate.LYRIC_4_5 -> drawLyricCard(c, w, h, track, cover, lyricLines, timeRangeLabel)
        }
        return bmp
    }

    private fun drawBrandHeader(c: Canvas, w: Float, pad: Float, y: Float, pillText: String) {
        val badgeSize = 48f
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        // Velvet rounded square logo mark
        p.color = VELVET
        c.drawRoundRect(RectF(pad, y, pad + badgeSize, y + badgeSize), 14f, 14f, p)
        // Simple waveform bars inside mark
        p.color = Color.parseColor("#FDFBF7")
        p.strokeCap = Paint.Cap.ROUND
        p.strokeWidth = 4f
        val barHeights = floatArrayOf(10f, 20f, 14f, 24f, 12f)
        val barStart = pad + 11f
        val cy = y + badgeSize / 2f
        barHeights.forEachIndexed { idx, bh ->
            val bx = barStart + idx * 6.5f
            c.drawLine(bx, cy - bh / 2f, bx, cy + bh / 2f, p)
        }

        // Brand title
        p.color = INK
        p.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        p.textSize = 27f
        c.drawText("Symphonia", pad + badgeSize + 14f, y + 33f, p)

        // Top-right badge pill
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
        drawBrandHeader(c, w.toFloat(), pad, 56f, "AUDIO · 30s")

        // Cream framed album cover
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
        // Quote card if lyrics available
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

        // Track title + artist
        cursorY = drawWrappedText(c, track.title, pad, cursorY, (w - pad * 2f).toInt(), 42f, INK, bold = true, maxLines = 1)
        val albumClean = track.album.takeIf { it.isNotBlank() && !it.contains("youtube", true) }
        val meta = listOfNotNull(track.artist, albumClean).joinToString(" · ")
        cursorY = drawWrappedText(c, meta, pad, cursorY + 6f, (w - pad * 2f).toInt(), 24f, TAUPE, bold = false, maxLines = 1)

        // Waveform
        drawWaveform(c, pad, w - pad, cursorY + 54f, track.title.hashCode(), 0.45f)

        // Footer row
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
        timeRangeLabel: String
    ) {
        val bg = Paint().apply {
            shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), intArrayOf(Color.parseColor("#FAF6F0"), Color.parseColor("#F5EDE4"), Color.parseColor("#ECE8F2")), null, Shader.TileMode.CLAMP)
        }
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bg)

        val dec = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(115, 243, 226, 214) }
        c.drawCircle(w - 50f, 70f, 180f, dec)

        val pad = 48f
        drawBrandHeader(c, w.toFloat(), pad, 44f, "MP4 · 20s")

        // Left square cover
        val covSize = 270f
        val covTop = 160f
        drawCoverOrFallback(c, RectF(pad, covTop, pad + covSize, covTop + covSize), 30f, cover, track.title)

        // Right metadata block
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

        // Bottom cream audio player bar
        val barTop = h - 196f
        val barRect = RectF(pad, barTop, w - pad, h - 48f)
        p.color = CREAM
        c.drawRoundRect(barRect, 30f, 30f, p)
        p.style = Paint.Style.STROKE
        p.strokeWidth = 2f
        p.color = LINE
        c.drawRoundRect(barRect, 30f, 30f, p)
        p.style = Paint.Style.FILL

        // Velvet play/pause circle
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
        drawBrandHeader(c, w.toFloat(), pad, 48f, "KLIP · 15s")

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

        // Waveform above mini card
        drawWaveform(c, pad, w - pad, h - 224f, track.title.hashCode(), 0.52f)

        // Bottom mini track card
        val cardTop = h - 172f
        val cardRect = RectF(pad, cardTop, w - pad, h - 48f)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(242, 253, 251, 247) }
        c.drawRoundRect(cardRect, 28f, 28f, p)

        drawCoverOrFallback(c, RectF(cardRect.left + 20f, cardRect.top + 20f, cardRect.left + 104f, cardRect.top + 104f), 18f, cover, track.title)
        drawWrappedText(c, track.title, cardRect.left + 124f, cardRect.top + 28f, (cardRect.width() - 280f).toInt(), 28f, INK, bold = true, maxLines = 1)
        drawWrappedText(c, "${track.artist} · $timeRangeLabel", cardRect.left + 124f, cardRect.top + 66f, (cardRect.width() - 280f).toInt(), 19f, TAUPE, bold = false, maxLines = 1)

        // AUDIO ON badge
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
