package com.sonora.hifi.ui.components

import android.graphics.BitmapFactory
import android.net.Uri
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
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
import kotlin.math.roundToInt

private val coverHttpClient = OkHttpClient.Builder()
    .connectTimeout(8, TimeUnit.SECONDS)
    .readTimeout(10, TimeUnit.SECONDS)
    .build()

@Composable
fun StudioCoverArt(
    track: Track,
    size: Dp,
    cornerRadius: Dp = 8.dp,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var loadedBitmap by remember(track.coverUri) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(track.coverUri) {
        loadedBitmap = null
        val uriStr = track.coverUri ?: return@LaunchedEffect
        loadedBitmap = withContext(Dispatchers.IO) {
            try {
                if (uriStr.startsWith("http")) {
                    val req = Request.Builder().url(uriStr).build()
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
            .background(Color(track.secondaryHex))
            .border(1.dp, SonoraColors.Hairline, RoundedCornerShape(cornerRadius))
    ) {
        val bmp = loadedBitmap
        if (bmp != null) {
            Image(
                bitmap = bmp,
                contentDescription = track.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            val accent = Color(track.accentHex)
            val base = Color(track.secondaryHex)
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(base, Color(0xFF0E0E12)),
                        start = Offset.Zero,
                        end = Offset(this.size.width, this.size.height)
                    )
                )
                val center = Offset(this.size.width * 0.5f, this.size.height * 0.5f)
                val maxR = this.size.minDimension * 0.38f
                drawCircle(
                    color = Color(0xFF09090B),
                    radius = maxR,
                    center = center
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.14f),
                    radius = maxR * 0.78f,
                    center = center,
                    style = Stroke(width = 1.2f)
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.10f),
                    radius = maxR * 0.56f,
                    center = center,
                    style = Stroke(width = 1.2f)
                )
                drawCircle(
                    color = accent,
                    radius = maxR * 0.30f,
                    center = center
                )
                drawCircle(
                    color = Color(0xFF09090B),
                    radius = maxR * 0.09f,
                    center = center
                )
            }
        }
    }
}

@Composable
fun HiResBadge(text: String, isHiRes: Boolean, modifier: Modifier = Modifier) {
    val fg = if (isHiRes) SonoraColors.HiResGold else SonoraColors.StoneMuted
    val bg = if (isHiRes) SonoraColors.HiResGold.copy(alpha = 0.12f) else SonoraColors.SurfaceElevated
    val border = if (isHiRes) SonoraColors.HiResGold.copy(alpha = 0.35f) else SonoraColors.Hairline

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(4.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(
            text = text,
            color = fg,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.SemiBold,
            fontSize = 10.sp,
            letterSpacing = 0.3.sp,
            maxLines = 1
        )
    }
}

@Composable
fun HardwareTelemetryCard(
    status: AudioDeviceStatus,
    onRefresh: () -> Unit,
    onToggleCarMode: () -> Unit,
    modifier: Modifier = Modifier
) {
    val badgeColor = when {
        status.isCarAudio -> SonoraColors.CarBlue
        status.isAppleHardware -> SonoraColors.AppleSilver
        status.isHiResCapable -> SonoraColors.HiResGold
        else -> SonoraColors.HardwareLive
    }

    val icon = when (status.category) {
        OutputDeviceCategory.AIRPODS, OutputDeviceCategory.APPLE_EARPODS -> Icons.Rounded.Headphones
        OutputDeviceCategory.CAR_HEAD_UNIT, OutputDeviceCategory.ANDROID_AUTO -> Icons.Rounded.DirectionsCar
        OutputDeviceCategory.WIRED_DAC -> Icons.Rounded.Usb
        OutputDeviceCategory.BLUETOOTH_HEADSET -> Icons.Rounded.BluetoothAudio
        OutputDeviceCategory.SPEAKER -> Icons.Rounded.Speaker
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(SonoraColors.SurfaceDark)
            .border(1.dp, SonoraColors.Hairline, RoundedCornerShape(12.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(badgeColor.copy(alpha = 0.14f))
                        .border(1.dp, badgeColor.copy(alpha = 0.3f), RoundedCornerShape(9.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = null, tint = badgeColor, modifier = Modifier.size(20.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(SonoraColors.HardwareLive)
                        )
                        Text(
                            text = when {
                                status.isAppleHardware -> "APPLE AUDIO TERDETEKSI"
                                status.isCarAudio -> "CAR AUDIO / HEAD UNIT"
                                status.isHiResCapable -> "HI-RES OUTPUT AKTIF"
                                else -> "OUTPUT AUDIO AKTIF"
                            },
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = badgeColor,
                            letterSpacing = 0.6.sp
                        )
                    }
                    Text(
                        text = status.deviceName,
                        style = MaterialTheme.typography.titleMedium,
                        color = SonoraColors.Alabaster,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(SonoraColors.SurfaceElevated)
                        .border(1.dp, SonoraColors.Hairline, RoundedCornerShape(8.dp))
                        .clickable { onRefresh() }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "Deteksi",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = SonoraColors.Alabaster
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            if (status.isCarAudio) SonoraColors.CarBlue.copy(alpha = 0.18f)
                            else SonoraColors.SurfaceElevated
                        )
                        .border(
                            1.dp,
                            if (status.isCarAudio) SonoraColors.CarBlue.copy(alpha = 0.4f) else SonoraColors.Hairline,
                            RoundedCornerShape(8.dp)
                        )
                        .clickable { onToggleCarMode() }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "Car UI",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (status.isCarAudio) SonoraColors.CarBlue else SonoraColors.Alabaster
                    )
                }
            }
        }

        // Technical line & AirPods battery if available
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${status.encodingLabel} • Max ${status.maxSampleRateHz / 1000} kHz (${status.detectionMethod})",
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                color = SonoraColors.StoneMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (status.batteryLeft != null || status.batteryRight != null) {
                Text(
                    text = "L:${status.batteryLeft ?: "-"}% R:${status.batteryRight ?: "-"}% C:${status.batteryCase ?: "-"}%",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    color = SonoraColors.AppleSilver
                )
            }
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
            .clip(RoundedCornerShape(10.dp))
            .background(if (isActive) SonoraColors.SurfaceElevated else Color.Transparent)
            .clickable { onPlay() }
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        StudioCoverArt(track = track, size = 48.dp, cornerRadius = 7.dp)

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (isActive) SonoraColors.SignalCoral else SonoraColors.Alabaster,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (isActive && isPlaying) {
                    Text(
                        text = "PLAYING",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = SonoraColors.SignalCoral
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = track.artist,
                    fontSize = 12.sp,
                    color = SonoraColors.StoneMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Text("•", fontSize = 11.sp, color = SonoraColors.StoneDim)
                Text(
                    text = track.technicalSpecLabel,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    color = if (track.isHiRes) SonoraColors.HiResGold else SonoraColors.StoneMuted,
                    maxLines = 1
                )
            }
        }

        // Offline / Download indicator
        if (downloadProgress != null) {
            CircularProgressIndicator(
                progress = { downloadProgress },
                modifier = Modifier.size(20.dp),
                color = SonoraColors.SignalCoral,
                strokeWidth = 2.dp
            )
        } else if (track.sourceType == TrackSourceType.NAVIDROME || track.sourceType == TrackSourceType.CUSTOM_STREAM) {
            if (!track.localOfflinePath.isNullOrBlank()) {
                IconButton(onClick = { onRemoveOffline?.invoke() }, modifier = Modifier.size(34.dp)) {
                    Icon(
                        Icons.Rounded.CheckCircle,
                        contentDescription = "Tersedia Offline",
                        tint = SonoraColors.HardwareLive,
                        modifier = Modifier.size(18.dp)
                    )
                }
            } else {
                IconButton(onClick = { onDownloadOffline?.invoke() }, modifier = Modifier.size(34.dp)) {
                    Icon(
                        Icons.Rounded.Download,
                        contentDescription = "Unduh Offline",
                        tint = SonoraColors.StoneMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        } else if (track.isOfflineAvailable) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(SonoraColors.HardwareLive)
            )
        }

        IconButton(onClick = onToggleLike, modifier = Modifier.size(34.dp)) {
            Icon(
                imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                contentDescription = "Suka",
                tint = if (isLiked) SonoraColors.SignalCoral else SonoraColors.StoneMuted,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
fun MiniPlayerBar(
    track: Track,
    isPlaying: Boolean,
    progressFraction: Float,
    deviceName: String,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    onOpenNowPlaying: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(SonoraColors.SurfaceDark)
            .clickable { onOpenNowPlaying() }
    ) {
        // Hairline Progress Bar at top
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(SonoraColors.Hairline)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(progressFraction.coerceIn(0f, 1f))
                    .background(SonoraColors.SignalCoral)
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            StudioCoverArt(track = track, size = 44.dp, cornerRadius = 6.dp)

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = SonoraColors.Alabaster,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${track.artist} • $deviceName",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    color = SonoraColors.StoneMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(
                onClick = onTogglePlay,
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(SonoraColors.Alabaster)
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = "Putar/Jeda",
                    tint = SonoraColors.Obsidian,
                    modifier = Modifier.size(22.dp)
                )
            }

            IconButton(onClick = onNext, modifier = Modifier.size(36.dp)) {
                Icon(
                    imageVector = Icons.Rounded.SkipNext,
                    contentDescription = "Berikutnya",
                    tint = SonoraColors.Alabaster
                )
            }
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

                // Tick marks
                for (i in 0..4) {
                    val ty = trackTop + (trackH / 4f) * i
                    drawLine(
                        color = SonoraColors.Hairline,
                        start = Offset(2f, ty),
                        end = Offset(size.width - 2f, ty),
                        strokeWidth = if (i == 2) 2.2f else 1f
                    )
                }

                // Vertical groove
                drawRoundRect(
                    color = Color(0xFF070709),
                    topLeft = Offset(centerX - 3.dp.toPx(), trackTop),
                    size = Size(6.dp.toPx(), trackH),
                    cornerRadius = CornerRadius(6f, 6f)
                )

                val norm = ((gainDb + 12f) / 24f).coerceIn(0f, 1f)
                val thumbY = trackBottom - norm * trackH

                // Active signal fill from 0 dB center
                val fillTop = minOf(centerY, thumbY)
                val fillH = kotlin.math.abs(thumbY - centerY)
                drawRoundRect(
                    color = if (enabled) SonoraColors.SignalCoral else SonoraColors.StoneDim,
                    topLeft = Offset(centerX - 2.dp.toPx(), fillTop),
                    size = Size(4.dp.toPx(), fillH),
                    cornerRadius = CornerRadius(4f, 4f)
                )

                // Hardware fader cap
                val capW = 24.dp.toPx()
                val capH = 14.dp.toPx()
                drawRoundRect(
                    color = if (enabled) SonoraColors.Alabaster else SonoraColors.StoneDim,
                    topLeft = Offset(centerX - capW / 2f, thumbY - capH / 2f),
                    size = Size(capW, capH),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                )
                drawLine(
                    color = SonoraColors.Obsidian,
                    start = Offset(centerX - capW * 0.32f, thumbY),
                    end = Offset(centerX + capW * 0.32f, thumbY),
                    strokeWidth = 2f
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
    return String.format("%02d:%02d", min, sec)
}
