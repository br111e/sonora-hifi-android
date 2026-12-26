package com.sonora.hifi.ui.components

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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

@Composable
fun RemoteOrProceduralCover(
    title: String,
    coverUri: String?,
    accentHex: Long,
    secondaryHex: Long,
    size: Dp,
    cornerRadius: Dp = 8.dp,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var loadedBitmap by remember(coverUri) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(coverUri) {
        loadedBitmap = null
        val uriStr = coverUri ?: return@LaunchedEffect
        loadedBitmap = withContext(Dispatchers.IO) {
            try {
                if (uriStr.startsWith("http")) {
                    val req = Request.Builder()
                        .url(uriStr)
                        .header("User-Agent", "SonoraHiFi/1.0")
                        .build()
                    coverHttpClient.newCall(req).execute().use { resp ->
                        if (resp.isSuccessful) {
                            resp.body?.byteStream()?.use { stream ->
                                BitmapFactory.decodeStream(stream)?.asImageBitmap()
                            }
                        } else null
                    }
                } else {
                    context.contentResolver.openInputStream(Uri.parse(uriStr))?.use { stream ->
                        BitmapFactory.decodeStream(stream)?.asImageBitmap()
                    }
                }
            } catch (_: Throwable) {
                null
            }
        }
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(Color(secondaryHex))
    ) {
        val bmp = loadedBitmap
        if (bmp != null) {
            Image(
                bitmap = bmp,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            val accent = Color(accentHex)
            val base = Color(secondaryHex)
            val seed = abs(title.hashCode())
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(accent.copy(alpha = 0.85f), base, Color(0xFF141418)),
                        start = Offset.Zero,
                        end = Offset(this.size.width, this.size.height)
                    )
                )
                // Soft editorial abstract shapes (distinct per title, never repetitive vinyl circles)
                val cx = this.size.width * (0.25f + (seed % 50) / 100f)
                val cy = this.size.height * (0.25f + ((seed / 7) % 50) / 100f)
                drawCircle(
                    color = Color.White.copy(alpha = 0.12f),
                    radius = this.size.minDimension * 0.42f,
                    center = Offset(cx, cy)
                )
                drawCircle(
                    color = accent.copy(alpha = 0.35f),
                    radius = this.size.minDimension * 0.24f,
                    center = Offset(this.size.width - cx * 0.5f, this.size.height - cy * 0.5f)
                )
            }
            if (size >= 70.dp) {
                Text(
                    text = title.take(2).uppercase(),
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = if (size >= 140.dp) 28.sp else 18.sp,
                    color = Color.White.copy(alpha = 0.88f),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(10.dp)
                )
            }
        }
    }
}

@Composable
fun StudioCoverArt(
    track: Track,
    size: Dp,
    cornerRadius: Dp = 8.dp,
    modifier: Modifier = Modifier
) {
    RemoteOrProceduralCover(
        title = track.title,
        coverUri = track.coverUri,
        accentHex = track.accentHex,
        secondaryHex = track.secondaryHex,
        size = size,
        cornerRadius = cornerRadius,
        modifier = modifier
    )
}

@Composable
fun HiResBadge(text: String, isHiRes: Boolean, modifier: Modifier = Modifier) {
    val fg = if (isHiRes) SonoraColors.SignalCoral else SonoraColors.StoneMuted
    val bg = if (isHiRes) SonoraColors.SignalCoral.copy(alpha = 0.14f) else SonoraColors.SurfaceElevated

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .background(bg)
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(
            text = text,
            color = fg,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.SemiBold,
            fontSize = 10.sp,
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
    val tint = when {
        status.isCarAudio -> SonoraColors.CarBlue
        status.isAppleHardware -> SonoraColors.AppleSilver
        status.isHiResCapable -> SonoraColors.HiResGold
        else -> SonoraColors.SignalCoral
    }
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
            .clip(RoundedCornerShape(10.dp))
            .background(SonoraColors.SurfaceElevated.copy(alpha = 0.72f))
            .clickable { onRefresh() }
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = when {
                    status.isAppleHardware -> "Apple Audio: ${status.deviceName}"
                    status.isCarAudio -> "Car Audio: ${status.deviceName}"
                    else -> status.deviceName
                },
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = SonoraColors.Alabaster,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val batInfo = if (status.batteryLeft != null || status.batteryRight != null) {
                " • L:${status.batteryLeft ?: "-"}% R:${status.batteryRight ?: "-"}%"
            } else ""
            Text(
                text = "${status.encodingLabel} • ${status.maxSampleRateHz / 1000} kHz$batInfo",
                fontSize = 11.sp,
                color = SonoraColors.StoneMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(20.dp))
                .background(if (status.isCarAudio) SonoraColors.CarBlue else Color(0xFF38383E))
                .clickable { onToggleCarMode() }
                .padding(horizontal = 11.dp, vertical = 5.dp)
        ) {
            Text(
                text = "Car UI",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = if (status.isCarAudio) Color.Black else SonoraColors.Alabaster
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
            .clip(RoundedCornerShape(8.dp))
            .clickable { onPlay() }
            .padding(horizontal = 8.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        StudioCoverArt(track = track, size = 48.dp, cornerRadius = 5.dp)

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleMedium,
                color = if (isActive) SonoraColors.SignalCoral else SonoraColors.Alabaster,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (track.isOfflineAvailable) {
                    Icon(
                        Icons.Rounded.CheckCircle,
                        contentDescription = "Offline",
                        tint = SonoraColors.SignalCoral,
                        modifier = Modifier.size(12.dp)
                    )
                }
                val srcLabel = when (track.sourceType) {
                    TrackSourceType.AUDIUS_STREAM -> "Audius"
                    TrackSourceType.PIPED_STREAM -> "YouTube"
                    TrackSourceType.LOCAL -> "Lokal"
                    TrackSourceType.DEMO_HIRES -> "Master"
                    TrackSourceType.NAVIDROME -> "Server"
                    TrackSourceType.CUSTOM_STREAM -> "Stream"
                }
                Text(
                    text = "${track.artist} • $srcLabel • ${track.codec}",
                    fontSize = 12.sp,
                    color = SonoraColors.StoneMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (downloadProgress != null) {
            CircularProgressIndicator(
                progress = { downloadProgress },
                modifier = Modifier.size(20.dp),
                color = SonoraColors.SignalCoral,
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
                IconButton(onClick = { onRemoveOffline?.invoke() }, modifier = Modifier.size(34.dp)) {
                    Icon(
                        Icons.Rounded.CheckCircle,
                        contentDescription = "Tersedia Offline",
                        tint = SonoraColors.SignalCoral,
                        modifier = Modifier.size(18.dp)
                    )
                }
            } else {
                IconButton(onClick = { onDownloadOffline?.invoke() }, modifier = Modifier.size(34.dp)) {
                    Icon(
                        Icons.Rounded.Download,
                        contentDescription = "Unduh Offline",
                        tint = SonoraColors.StoneMuted,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }

        IconButton(onClick = onToggleLike, modifier = Modifier.size(34.dp)) {
            Icon(
                imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                contentDescription = "Suka",
                tint = if (isLiked) SonoraColors.SignalCoral else SonoraColors.StoneMuted,
                modifier = Modifier.size(19.dp)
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
    onTogglePlay: () -> Unit,
    onToggleLike: () -> Unit,
    onOpenNowPlaying: () -> Unit
) {
    val pillBg = lerp(Color(track.accentHex), Color(0xFF1F1F23), 0.78f)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(pillBg)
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
                StudioCoverArt(track = track, size = 42.dp, cornerRadius = 6.dp)

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = SonoraColors.Alabaster,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${track.artist} • $deviceName",
                        fontSize = 11.sp,
                        color = SonoraColors.SignalCoral,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(onClick = onToggleLike, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = "Suka",
                        tint = if (isLiked) SonoraColors.SignalCoral else SonoraColors.Alabaster,
                        modifier = Modifier.size(20.dp)
                    )
                }

                IconButton(onClick = onTogglePlay, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = "Putar/Jeda",
                        tint = SonoraColors.Alabaster,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }

            // Thin flush progress bar at bottom of Spotify floating pill
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp)
                    .height(2.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.22f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(progressFraction.coerceIn(0f, 1f))
                        .background(Color.White)
                )
            }
            Box(modifier = Modifier.height(2.dp))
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
            fontSize = 10.sp,
            color = if (!enabled) SonoraColors.StoneDim else if (gainDb != 0f) SonoraColors.SignalCoral else SonoraColors.StoneMuted
        )

        Box(
            modifier = Modifier
                .width(30.dp)
                .height(172.dp)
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

                for (i in 0..4) {
                    val ty = trackTop + (trackH / 4f) * i
                    drawLine(
                        color = SonoraColors.Hairline,
                        start = Offset(2f, ty),
                        end = Offset(size.width - 2f, ty),
                        strokeWidth = if (i == 2) 2.2f else 1f
                    )
                }

                drawRoundRect(
                    color = Color(0xFF0B0B0D),
                    topLeft = Offset(centerX - 3.dp.toPx(), trackTop),
                    size = Size(6.dp.toPx(), trackH),
                    cornerRadius = CornerRadius(6f, 6f)
                )

                val norm = ((gainDb + 12f) / 24f).coerceIn(0f, 1f)
                val thumbY = trackBottom - norm * trackH

                val fillTop = minOf(centerY, thumbY)
                val fillH = abs(thumbY - centerY)
                drawRoundRect(
                    color = if (enabled) SonoraColors.SignalCoral else SonoraColors.StoneDim,
                    topLeft = Offset(centerX - 2.dp.toPx(), fillTop),
                    size = Size(4.dp.toPx(), fillH),
                    cornerRadius = CornerRadius(4f, 4f)
                )

                val capW = 24.dp.toPx()
                val capH = 14.dp.toPx()
                drawRoundRect(
                    color = if (enabled) SonoraColors.Alabaster else SonoraColors.StoneDim,
                    topLeft = Offset(centerX - capW / 2f, thumbY - capH / 2f),
                    size = Size(capW, capH),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                )
            }
        }

        Text(
            text = label,
            fontFamily = FontFamily.Monospace,
            fontSize = 10.sp,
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
