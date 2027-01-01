package com.sonora.hifi.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sonora.hifi.R
import com.sonora.hifi.model.AudioDeviceStatus
import com.sonora.hifi.model.OutputDeviceCategory
import com.sonora.hifi.model.Track
import com.sonora.hifi.model.TrackSourceType
import com.sonora.hifi.ui.theme.SonoraColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.roundToInt

private val coverHttpClient = OkHttpClient.Builder()
    .connectTimeout(8, TimeUnit.SECONDS)
    .readTimeout(12, TimeUnit.SECONDS)
    .build()

/** Map legacy track ids/titles to bundled cover drawables when remote cover is absent. */
fun demoCoverDrawableRes(trackIdOrTitle: String): Int? {
    val key = trackIdOrTitle.lowercase()
    return when {
        key.contains("kemang") || key.contains("master") || key.contains("nocturne") -> R.drawable.cover_nocturne
        key.contains("neon") || key.contains("jakarta") || key.contains("drive") -> R.drawable.cover_synth
        key.contains("ubud") || key.contains("pagi") || key.contains("akustik") -> R.drawable.cover_acoustic
        key.contains("menteng") || key.contains("jazz") -> R.drawable.cover_jazz
        else -> null
    }
}

/** Shared downsampled cover cache — keeps RAM low on 4 GB devices. */
internal object CoverMemory {
    // 4 GB phones (Samsung A07, Redmi, dll.) often report isLowRamDevice=false with small heaps:
    // cap cache strictly at 6 MB on <=256 MB heaps / 4 GB devices, 10 MB otherwise.
    private val maxKb = if (Runtime.getRuntime().maxMemory() <= 256L * 1024L * 1024L) {
        6 * 1024
    } else {
        (Runtime.getRuntime().maxMemory() / 1024 / 24).toInt().coerceIn(6 * 1024, 10 * 1024)
    }
    private val cache = object : LruCache<String, ImageBitmap>(maxKb) {
        override fun sizeOf(key: String, value: ImageBitmap): Int {
            val bpp = if (value.config == androidx.compose.ui.graphics.ImageBitmapConfig.Rgb565) 2 else 4
            return (value.width * value.height * bpp / 1024).coerceAtLeast(1)
        }
    }

    fun get(key: String): ImageBitmap? = cache.get(key)
    fun put(key: String, bmp: ImageBitmap) { runCatching { cache.put(key, bmp) } }

    /** Dipanggil saat sistem minta memori (app pindah ke background / RAM sempit). */
    fun clear() { runCatching { cache.evictAll() } }

    fun decodeDownsampled(bytes: ByteArray, targetPx: Int): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            val maxDim = maxOf(bounds.outWidth, bounds.outHeight)
            val safeTarget = targetPx.coerceIn(96, 512)
            var sample = 1
            while (maxDim / (sample * 2) >= safeTarget) sample *= 2
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        } catch (_: OutOfMemoryError) {
            clear()
            null
        } catch (_: Throwable) {
            null
        }
    }

    fun decodeLocalUri(context: android.content.Context, uri: Uri, targetPx: Int): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            val maxDim = maxOf(bounds.outWidth, bounds.outHeight)
            val safeTarget = targetPx.coerceIn(96, 512)
            var sample = 1
            while (maxDim / (sample * 2) >= safeTarget) sample *= 2
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, opts)
            }
        } catch (_: OutOfMemoryError) {
            clear()
            null
        } catch (_: Throwable) {
            null
        }
    }
}

/** Minimal geometric Symphonia waveform badge matching the approved Soft Matte Atelier mark. */
@Composable
fun SymphoniaBrandMark(
    size: Dp = 32.dp,
    containerColor: Color = SonoraColors.VelvetInk,
    barColor: Color = SonoraColors.CardCream,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.32f))
            .background(containerColor),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size * 0.56f)) {
            val heights = floatArrayOf(0.42f, 0.85f, 0.56f, 0.96f, 0.48f)
            val step = this.size.width / heights.size
            val stroke = (step * 0.46f).coerceAtLeast(1.8.dp.toPx())
            val cy = this.size.height * 0.5f
            heights.forEachIndexed { idx, frac ->
                val x = idx * step + step * 0.5f
                val half = this.size.height * frac * 0.46f
                drawLine(
                    color = barColor,
                    start = Offset(x, cy - half),
                    end = Offset(x, cy + half),
                    strokeWidth = stroke,
                    cap = androidx.compose.ui.graphics.StrokeCap.Round
                )
            }
        }
    }
}

@Composable
fun RemoteOrProceduralCover(
    title: String,
    coverUri: String?,
    accentHex: Long,
    secondaryHex: Long,
    size: Dp,
    cornerRadius: Dp = 12.dp,
    modifier: Modifier = Modifier,
    trackId: String? = null
) {
    val context = LocalContext.current
    val targetPx = with(LocalDensity.current) { size.roundToPx() }.coerceIn(96, 512)
    val cacheKey = "${coverUri ?: ""}|$targetPx"
    var loadedBitmap by remember(cacheKey) { mutableStateOf<ImageBitmap?>(null) }
    val localRes = remember(trackId, title, coverUri) {
        if (coverUri.isNullOrBlank()) demoCoverDrawableRes(trackId ?: title) else null
    }

    LaunchedEffect(cacheKey) {
        loadedBitmap = CoverMemory.get(cacheKey)
        if (loadedBitmap != null) return@LaunchedEffect
        val uriStr = coverUri ?: return@LaunchedEffect
        loadedBitmap = withContext(Dispatchers.IO) {
            try {
                if (uriStr.startsWith("http")) {
                    val req = Request.Builder()
                        .url(uriStr)
                        .header("User-Agent", "Symphonia/1.1")
                        .build()
                    coverHttpClient.newCall(req).execute().use { resp ->
                        if (resp.isSuccessful) {
                            val body = resp.body ?: return@use null
                            if (body.contentLength() > 4_000_000L) return@use null
                            val bytes = body.bytes()
                            if (bytes.size > 4_000_000) return@use null
                            CoverMemory.decodeDownsampled(bytes, targetPx)?.asImageBitmap()
                                ?.also { CoverMemory.put(cacheKey, it) }
                        } else null
                    }
                } else {
                    CoverMemory.decodeLocalUri(context, Uri.parse(uriStr), targetPx)?.asImageBitmap()
                        ?.also { CoverMemory.put(cacheKey, it) }
                }
            } catch (_: OutOfMemoryError) {
                CoverMemory.clear()
                null
            } catch (_: Throwable) {
                null
            }
        }
    }

    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(SonoraColors.SurfaceElevated)
            .border(1.dp, SonoraColors.LineWarm, shape)
    ) {
        val bmp = loadedBitmap
        when {
            bmp != null -> {
                Image(
                    bitmap = bmp,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            localRes != null -> {
                Image(
                    painter = painterResource(id = localRes),
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            else -> {
                val seed = abs(title.hashCode())
                val palettes = remember {
                    listOf(
                        SonoraColors.LavenderBg to SonoraColors.PeachBg,
                        SonoraColors.SkyBg to SonoraColors.SageBg,
                        SonoraColors.RoseBg to SonoraColors.LavenderBg,
                        SonoraColors.ButterBg to SonoraColors.PeachBg
                    )
                }
                val pair = palettes[seed % palettes.size]
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(pair.first, pair.second),
                            start = Offset.Zero,
                            end = Offset(this.size.width, this.size.height)
                        )
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.48f),
                        radius = this.size.minDimension * 0.40f,
                        center = Offset(this.size.width * 0.85f, this.size.height * 0.18f)
                    )
                }
                if (size >= 56.dp) {
                    Text(
                        text = title.take(2).uppercase(),
                        fontWeight = FontWeight.Bold,
                        fontSize = if (size >= 140.dp) 34.sp else 16.sp,
                        color = SonoraColors.LavenderInk.copy(alpha = 0.72f),
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(if (size >= 140.dp) 18.dp else 8.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun StudioCoverArt(
    track: Track,
    size: Dp,
    cornerRadius: Dp = 12.dp,
    modifier: Modifier = Modifier
) {
    RemoteOrProceduralCover(
        title = track.title,
        coverUri = track.coverUri,
        accentHex = track.accentHex,
        secondaryHex = track.secondaryHex,
        size = size,
        cornerRadius = cornerRadius,
        modifier = modifier,
        trackId = track.id
    )
}

@Composable
fun HiResBadge(text: String, isHiRes: Boolean, modifier: Modifier = Modifier) {
    val bg = if (isHiRes) SonoraColors.LavenderBg else SonoraColors.CardCream
    val fg = if (isHiRes) SonoraColors.LavenderInk else SonoraColors.StoneMuted

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(99.dp))
            .background(bg)
            .border(1.dp, if (isHiRes) SonoraColors.LavenderBg else SonoraColors.LineWarm, RoundedCornerShape(99.dp))
            .padding(horizontal = 9.dp, vertical = 3.dp)
    ) {
        Text(
            text = text,
            color = fg,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.SemiBold,
            fontSize = 9.5.sp,
            letterSpacing = 0.4.sp,
            maxLines = 1
        )
    }
}

@Composable
fun HardwareCompactPill(
    status: AudioDeviceStatus,
    onRefresh: () -> Unit,
    onToggleCarMode: () -> Unit,
    modifier: Modifier = Modifier
) {
    val icon = when (status.category) {
        OutputDeviceCategory.AIRPODS, OutputDeviceCategory.APPLE_EARPODS -> Icons.Rounded.Headphones
        OutputDeviceCategory.CAR_HEAD_UNIT, OutputDeviceCategory.ANDROID_AUTO -> Icons.Rounded.DirectionsCar
        OutputDeviceCategory.WIRED_DAC -> Icons.Rounded.Usb
        OutputDeviceCategory.BLUETOOTH_HEADSET -> Icons.Rounded.BluetoothAudio
        OutputDeviceCategory.SPEAKER -> Icons.Rounded.Speaker
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(SonoraColors.SkyBg)
            .clickable { onRefresh() }
            .padding(horizontal = 13.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(SonoraColors.CardCream.copy(alpha = 0.78f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = SonoraColors.SkyInk, modifier = Modifier.size(18.dp))
        }

        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(SonoraColors.SageDot)
                )
                Text(
                    text = when {
                        status.isAppleHardware -> status.deviceName
                        status.isCarAudio -> "Car · ${status.deviceName}"
                        else -> status.deviceName
                    },
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = SonoraColors.SkyInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            val batInfo = if (status.batteryLeft != null || status.batteryRight != null) {
                " • L ${status.batteryLeft ?: "-"}% R ${status.batteryRight ?: "-"}%"
            } else ""
            Text(
                text = "${status.encodingLabel} • ${status.maxSampleRateHz / 1000} kHz$batInfo",
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                color = SonoraColors.SkyInk.copy(alpha = 0.76f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(99.dp))
                .background(if (status.isCarAudio) SonoraColors.VelvetInk else SonoraColors.CardCream)
                .clickable { onToggleCarMode() }
                .padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Text(
                text = "Car UI",
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (status.isCarAudio) SonoraColors.CardCream else SonoraColors.SkyInk
            )
        }
    }
}

@Composable
fun TrackListItem(
    track: Track,
    isActive: Boolean,
    isPlaying: Boolean,
    isLiked: Boolean,
    downloadProgress: Float?,
    onPlay: () -> Unit,
    onToggleLike: () -> Unit,
    onDownloadOffline: (() -> Unit)? = null,
    onRemoveOffline: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(if (isActive) SonoraColors.PeachBg else Color.Transparent)
            .clickable { onPlay() }
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        StudioCoverArt(track = track, size = 48.dp, cornerRadius = 11.dp)

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (isActive) SonoraColors.PeachInk else SonoraColors.DeepInk,
                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (track.isHiRes) {
                    Text(
                        text = "${track.bitDepth}/${track.sampleRateHz / 1000}",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.sp,
                        color = SonoraColors.Clay
                    )
                }
            }

            val srcLabel = when (track.sourceType) {
                TrackSourceType.AUDIUS_STREAM -> "Audius"
                TrackSourceType.PIPED_STREAM -> "YouTube"
                TrackSourceType.LOCAL -> "Lokal"
                TrackSourceType.DEMO_HIRES -> "Master"
                TrackSourceType.NAVIDROME -> "Server"
                TrackSourceType.CUSTOM_STREAM -> "Stream"
            }
            val offTag = if (track.isOfflineAvailable) " • Offline" else ""
            Text(
                text = "${track.artist} • $srcLabel$offTag",
                fontSize = 11.5.sp,
                color = if (isActive) SonoraColors.PeachInk.copy(alpha = 0.78f) else SonoraColors.StoneMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (downloadProgress != null) {
            CircularProgressIndicator(
                progress = { downloadProgress },
                modifier = Modifier.size(18.dp),
                color = SonoraColors.Clay,
                strokeWidth = 2.dp
            )
        } else if (track.sourceType in setOf(
                TrackSourceType.AUDIUS_STREAM,
                TrackSourceType.PIPED_STREAM,
                TrackSourceType.NAVIDROME,
                TrackSourceType.CUSTOM_STREAM
            )
        ) {
            if (!track.localOfflinePath.isNullOrBlank()) {
                IconButton(onClick = { onRemoveOffline?.invoke() }, modifier = Modifier.size(32.dp)) {
                    Icon(
                        Icons.Rounded.CheckCircle,
                        contentDescription = "Tersedia Offline",
                        tint = SonoraColors.SageDot,
                        modifier = Modifier.size(18.dp)
                    )
                }
            } else {
                IconButton(onClick = { onDownloadOffline?.invoke() }, modifier = Modifier.size(32.dp)) {
                    Icon(
                        Icons.Rounded.Download,
                        contentDescription = "Unduh Offline",
                        tint = SonoraColors.StoneMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        IconButton(onClick = onToggleLike, modifier = Modifier.size(32.dp)) {
            Icon(
                imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                contentDescription = "Suka",
                tint = if (isLiked) SonoraColors.Clay else SonoraColors.StoneDim,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
fun MiniPlayerBar(
    track: Track,
    isPlaying: Boolean,
    isLiked: Boolean,
    progressFraction: Float,
    deviceName: String,
    repeatMode: Int = 1,
    onTogglePlay: () -> Unit,
    onToggleLike: () -> Unit,
    onNext: () -> Unit = {},
    onCycleRepeat: () -> Unit = {},
    onOpenNowPlaying: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 4.dp)
            .shadow(elevation = 6.dp, shape = RoundedCornerShape(18.dp), ambientColor = Color(0x182C2633), spotColor = Color(0x182C2633))
            .clip(RoundedCornerShape(18.dp))
            .background(SonoraColors.CardCream)
            .border(1.dp, SonoraColors.LineWarm, RoundedCornerShape(18.dp))
            .clickable { onOpenNowPlaying() }
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StudioCoverArt(track = track, size = 40.dp, cornerRadius = 10.dp)

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = SonoraColors.DeepInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(SonoraColors.Clay)
                        )
                        Text(
                            text = deviceName,
                            fontSize = 10.5.sp,
                            color = SonoraColors.StoneMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                IconButton(onClick = onCycleRepeat, modifier = Modifier.size(32.dp)) {
                    Icon(
                        imageVector = if (repeatMode == 1) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                        contentDescription = "Ulangi",
                        tint = if (repeatMode == 0) SonoraColors.StoneDim else SonoraColors.Clay,
                        modifier = Modifier.size(18.dp)
                    )
                }

                IconButton(onClick = onNext, modifier = Modifier.size(32.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = "Lanjut",
                        tint = SonoraColors.DeepInk,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(SonoraColors.VelvetInk)
                        .clickable { onTogglePlay() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = "Putar/Jeda",
                        tint = SonoraColors.CardCream,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Soft matte clay progress bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .height(2.5.dp)
                    .clip(CircleShape)
                    .background(SonoraColors.LineWarm)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(progressFraction.coerceIn(0f, 1f))
                        .background(SonoraColors.Clay)
                )
            }
            Spacer(modifier = Modifier.height(3.dp))
        }
    }
}

@Composable
fun AnalogEqFader(
    label: String,
    gainDb: Float,
    enabled: Boolean,
    onGainChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = if (gainDb > 0f) "+${gainDb.roundToInt()}" else "${gainDb.roundToInt()}",
            fontFamily = FontFamily.Monospace,
            fontSize = 9.sp,
            fontWeight = FontWeight.Medium,
            color = if (!enabled) SonoraColors.StoneDim else if (gainDb != 0f) SonoraColors.Clay else SonoraColors.StoneDim
        )

        Box(
            modifier = Modifier
                .width(28.dp)
                .height(168.dp)
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    detectVerticalDragGestures { change, _ ->
                        change.consume()
                        val y = change.position.y.coerceIn(0f, size.height.toFloat())
                        val norm = 1f - (y / size.height.toFloat())
                        val db = -12f + norm * 24f
                        val snapped = (db * 2f).roundToInt() / 2f
                        onGainChange(snapped.coerceIn(-12f, 12f))
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val centerX = size.width * 0.5f
                val trackTop = 10f
                val trackBottom = size.height - 10f
                val trackH = trackBottom - trackTop
                val centerY = trackTop + trackH * 0.5f

                // Center 0 dB hairline
                drawLine(
                    color = SonoraColors.LineWarm,
                    start = Offset(4f, centerY),
                    end = Offset(size.width - 4f, centerY),
                    strokeWidth = 1.2.dp.toPx()
                )

                // Soft sand groove
                drawRoundRect(
                    color = SonoraColors.LineWarm,
                    topLeft = Offset(centerX - 2.dp.toPx(), trackTop),
                    size = Size(4.dp.toPx(), trackH),
                    cornerRadius = CornerRadius(6f, 6f)
                )

                val norm = ((gainDb + 12f) / 24f).coerceIn(0f, 1f)
                val thumbY = trackBottom - norm * trackH

                val fillTop = minOf(centerY, thumbY)
                val fillH = abs(thumbY - centerY)
                drawRoundRect(
                    color = if (enabled) SonoraColors.Clay else SonoraColors.StoneDim,
                    topLeft = Offset(centerX - 2.dp.toPx(), fillTop),
                    size = Size(4.dp.toPx(), fillH),
                    cornerRadius = CornerRadius(6f, 6f)
                )

                // Velvet round knob with subtle cream halo
                drawCircle(
                    color = SonoraColors.CardCream,
                    radius = 7.5.dp.toPx(),
                    center = Offset(centerX, thumbY)
                )
                drawCircle(
                    color = if (enabled) SonoraColors.VelvetInk else SonoraColors.StoneDim,
                    radius = 5.5.dp.toPx(),
                    center = Offset(centerX, thumbY)
                )
            }
        }

        Text(
            text = label,
            fontFamily = FontFamily.Monospace,
            fontSize = 9.sp,
            color = SonoraColors.StoneMuted
        )
    }
}

fun formatTimeMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return String.format("%d:%02d", min, sec)
}
