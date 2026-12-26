package com.sonora.hifi.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import com.sonora.hifi.audio.LiveDecoderFormat
import com.sonora.hifi.model.AudioDeviceStatus
import com.sonora.hifi.model.EqState
import com.sonora.hifi.model.Track
import com.sonora.hifi.model.TrackSourceType
import com.sonora.hifi.ui.components.HiResBadge
import com.sonora.hifi.ui.components.StudioCoverArt
import com.sonora.hifi.ui.components.formatTimeMs
import com.sonora.hifi.ui.theme.SonoraColors

@Composable
fun NowPlayingScreen(
    track: Track,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    shuffleEnabled: Boolean,
    repeatMode: Int,
    isLiked: Boolean,
    eqState: EqState,
    deviceStatus: AudioDeviceStatus,
    liveFormat: LiveDecoderFormat,
    spectrumBars: List<Float>,
    onClose: () -> Unit,
    onTogglePlay: () -> Unit,
    onSeek: (Long) -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleLike: () -> Unit,
    onDownloadOffline: () -> Unit,
    onOpenEqualizer: () -> Unit
) {
    val safeDur = durationMs.coerceAtLeast(1L)
    val progress = (positionMs.toFloat() / safeDur.toFloat()).coerceIn(0f, 1f)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SonoraColors.Obsidian)
            .systemBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // Top Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onClose) {
                Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Tutup", tint = SonoraColors.Alabaster, modifier = Modifier.size(28.dp))
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "SIGNAL CHAIN MONITOR",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = SonoraColors.StoneMuted,
                    letterSpacing = 1.sp
                )
                Text(
                    text = track.album,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = SonoraColors.Alabaster,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(onClick = onOpenEqualizer) {
                Icon(Icons.Rounded.GraphicEq, contentDescription = "Equalizer", tint = SonoraColors.SignalCoral)
            }
        }

        // Cover Art + Studio Spectrum
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            StudioCoverArt(track = track, size = 276.dp, cornerRadius = 14.dp)
        }

        // Real-time Studio Spectrum Bar Graph
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .padding(horizontal = 8.dp)
        ) {
            val count = spectrumBars.size.coerceAtLeast(1)
            val gap = 4.dp.toPx()
            val barW = ((size.width - gap * (count - 1)) / count).coerceAtLeast(2f)
            spectrumBars.forEachIndexed { idx, amp ->
                val h = (amp * size.height).coerceAtLeast(3.dp.toPx())
                val x = idx * (barW + gap)
                val y = size.height - h
                drawRoundRect(
                    color = if (isPlaying) SonoraColors.SignalCoral.copy(alpha = 0.85f) else SonoraColors.Hairline,
                    topLeft = Offset(x, y),
                    size = Size(barW, h),
                    cornerRadius = CornerRadius(3f, 3f)
                )
            }
        }

        // Track Title & Like / Offline Actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.headlineMedium,
                    color = SonoraColors.Alabaster,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = track.artist,
                    fontSize = 14.sp,
                    color = SonoraColors.StoneMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (track.sourceType == TrackSourceType.NAVIDROME || track.sourceType == TrackSourceType.CUSTOM_STREAM) {
                    IconButton(onClick = onDownloadOffline) {
                        Icon(
                            imageVector = if (!track.localOfflinePath.isNullOrBlank()) Icons.Rounded.CheckCircle else Icons.Rounded.Download,
                            contentDescription = "Offline",
                            tint = if (!track.localOfflinePath.isNullOrBlank()) SonoraColors.HardwareLive else SonoraColors.StoneMuted
                        )
                    }
                }
                IconButton(onClick = onToggleLike) {
                    Icon(
                        imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = "Sukai",
                        tint = if (isLiked) SonoraColors.SignalCoral else SonoraColors.StoneMuted
                    )
                }
            }
        }

        // Technical Signal Chain Box
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(SonoraColors.SurfaceDark)
                .border(1.dp, SonoraColors.Hairline, RoundedCornerShape(10.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "${liveFormat.bitDepth}-BIT / ${liveFormat.sampleRateHz / 1000}kHz ${liveFormat.codec} → ${if (eqState.enabled) eqState.presetName else "Bypass"} → ${deviceStatus.deviceName}",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    color = SonoraColors.Alabaster,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (track.isOfflineAvailable) "Sumber: Offline Local / Cache" else "Sumber: Hi-Res Network Stream",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    color = if (track.isOfflineAvailable) SonoraColors.HardwareLive else SonoraColors.HiResGold
                )
            }
            HiResBadge(
                text = if (track.isHiRes) "HI-RES" else track.codec,
                isHiRes = track.isHiRes
            )
        }

        // Seekbar & Monospace Timecodes
        Column {
            Slider(
                value = progress,
                onValueChange = { frac -> onSeek((frac * safeDur).toLong()) },
                colors = SliderDefaults.colors(
                    thumbColor = SonoraColors.Alabaster,
                    activeTrackColor = SonoraColors.SignalCoral,
                    inactiveTrackColor = SonoraColors.Hairline
                )
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(formatTimeMs(positionMs), fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = SonoraColors.StoneMuted)
                Text(formatTimeMs(safeDur), fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = SonoraColors.StoneMuted)
            }
        }

        // Transport Controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onToggleShuffle) {
                Icon(
                    Icons.Rounded.Shuffle,
                    contentDescription = "Acak",
                    tint = if (shuffleEnabled) SonoraColors.SignalCoral else SonoraColors.StoneMuted
                )
            }
            IconButton(onClick = onPrev, modifier = Modifier.size(52.dp)) {
                Icon(Icons.Rounded.SkipPrevious, contentDescription = "Sebelumnya", tint = SonoraColors.Alabaster, modifier = Modifier.size(34.dp))
            }
            Box(
                modifier = Modifier
                    .size(68.dp)
                    .clip(CircleShape)
                    .background(SonoraColors.Alabaster)
                    .clickable { onTogglePlay() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = "Putar/Jeda",
                    tint = SonoraColors.Obsidian,
                    modifier = Modifier.size(36.dp)
                )
            }
            IconButton(onClick = onNext, modifier = Modifier.size(52.dp)) {
                Icon(Icons.Rounded.SkipNext, contentDescription = "Berikutnya", tint = SonoraColors.Alabaster, modifier = Modifier.size(34.dp))
            }
            IconButton(onClick = onCycleRepeat) {
                Icon(
                    imageVector = if (repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                    contentDescription = "Ulangi",
                    tint = if (repeatMode != Player.REPEAT_MODE_OFF) SonoraColors.SignalCoral else SonoraColors.StoneMuted
                )
            }
        }

        // Lyrics / Studio Notes Card
        if (track.lyrics.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(SonoraColors.SurfaceDark)
                    .border(1.dp, SonoraColors.Hairline, RoundedCornerShape(12.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "LIRIK & CATATAN STUDIO",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = SonoraColors.SignalCoral
                )
                track.lyrics.forEach { line ->
                    Text(
                        text = line,
                        fontSize = 14.sp,
                        color = SonoraColors.Alabaster.copy(alpha = 0.88f)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
fun CarCockpitScreen(
    track: Track,
    isPlaying: Boolean,
    deviceStatus: AudioDeviceStatus,
    onTogglePlay: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onExitCarMode: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SonoraColors.Obsidian)
            .systemBarsPadding()
            .padding(20.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Top Car Head Unit Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(SonoraColors.CarBlue.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.DirectionsCar, contentDescription = null, tint = SonoraColors.CarBlue)
                }
                Column {
                    Text(
                        text = "CAR COCKPIT MODE",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = SonoraColors.CarBlue
                    )
                    Text(
                        text = deviceStatus.deviceName,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = SonoraColors.Alabaster
                    )
                }
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(SonoraColors.SurfaceElevated)
                    .border(1.dp, SonoraColors.Hairline, RoundedCornerShape(10.dp))
                    .clickable { onExitCarMode() }
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = null, tint = SonoraColors.Alabaster, modifier = Modifier.size(16.dp))
                    Text("Keluar", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = SonoraColors.Alabaster)
                }
            }
        }

        // Large Distraction-Free Track Display
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            StudioCoverArt(track = track, size = 210.dp, cornerRadius = 18.dp)
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = track.title,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = SonoraColors.Alabaster,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = track.artist,
                    fontSize = 17.sp,
                    color = SonoraColors.StoneMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            HiResBadge(text = "${track.technicalSpecLabel} • CAR AUDIO EQ", isHiRes = true)
        }

        // Oversized Safe Driving Controls
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(76.dp)
                    .clip(CircleShape)
                    .background(SonoraColors.SurfaceElevated)
                    .border(1.dp, SonoraColors.Hairline, CircleShape)
                    .clickable { onPrev() },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.SkipPrevious, contentDescription = "Sebelumnya", tint = SonoraColors.Alabaster, modifier = Modifier.size(40.dp))
            }

            Box(
                modifier = Modifier
                    .size(98.dp)
                    .clip(CircleShape)
                    .background(SonoraColors.SignalCoral)
                    .clickable { onTogglePlay() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = "Putar/Jeda",
                    tint = SonoraColors.Obsidian,
                    modifier = Modifier.size(48.dp)
                )
            }

            Box(
                modifier = Modifier
                    .size(76.dp)
                    .clip(CircleShape)
                    .background(SonoraColors.SurfaceElevated)
                    .border(1.dp, SonoraColors.Hairline, CircleShape)
                    .clickable { onNext() },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.SkipNext, contentDescription = "Berikutnya", tint = SonoraColors.Alabaster, modifier = Modifier.size(40.dp))
            }
        }
    }
}
