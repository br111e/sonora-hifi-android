package com.sonora.hifi.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speaker
import android.content.Intent
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import com.sonora.hifi.audio.LiveDecoderFormat
import com.sonora.hifi.model.AudioDeviceStatus
import com.sonora.hifi.model.EqState
import com.sonora.hifi.model.OutputDeviceCategory
import com.sonora.hifi.model.Playlist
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
    onOpenEqualizer: () -> Unit,
    lyrics: List<String> = track.lyrics,
    playlists: List<Playlist> = emptyList(),
    onAddToPlaylist: (String) -> Unit = {}
) {
    var menuOpen by remember { mutableStateOf(false) }
    var showAddToPlaylist by remember { mutableStateOf(false) }
    var showPlaylistList by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    val safeDur = durationMs.coerceAtLeast(1L)
    val progress = (positionMs.toFloat() / safeDur.toFloat()).coerceIn(0f, 1f)
    val topBg = lerp(Color(track.accentHex), SonoraColors.Obsidian, 0.52f)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to topBg,
                        0.65f to SonoraColors.Obsidian,
                        1.0f to SonoraColors.Obsidian
                    )
                )
            )
            .systemBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // Spotify-Style Top Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onClose) {
                Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Tutup", tint = Color.White, modifier = Modifier.size(30.dp))
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                Text(
                    text = if (track.isOfflineAvailable) "MEMUTAR OFFLINE" else "STREAMING BEBAS IKLAN",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White.copy(alpha = 0.72f),
                    letterSpacing = 1.sp
                )
                Text(
                    text = track.album,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onOpenEqualizer) {
                    Icon(Icons.Rounded.GraphicEq, contentDescription = "Equalizer", tint = SonoraColors.SignalCoral)
                }
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "Menu", tint = Color.White)
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("Bagikan") },
                            leadingIcon = { Icon(Icons.Rounded.Share, null) },
                            onClick = {
                                menuOpen = false
                                val vid = track.uri.removePrefix("piped://")
                                val link = if (track.uri.startsWith("piped://")) "https://music.youtube.com/watch?v=$vid" else ""
                                val text = listOf("${track.title} — ${track.artist}", link).filter { it.isNotBlank() }.joinToString("\n")
                                val send = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, text)
                                }
                                ctx.startActivity(Intent.createChooser(send, "Bagikan lagu"))
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Masukkan ke playlist") },
                            leadingIcon = { Icon(Icons.Rounded.PlaylistAdd, null) },
                            onClick = {
                                menuOpen = false
                                showAddToPlaylist = true
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Daftar playlist") },
                            leadingIcon = { Icon(Icons.Rounded.QueueMusic, null) },
                            onClick = {
                                menuOpen = false
                                showPlaylistList = true
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(if (track.isOfflineAvailable) "Sudah diunduh" else "Download lagu") },
                            leadingIcon = { Icon(if (track.isOfflineAvailable) Icons.Rounded.CheckCircle else Icons.Rounded.Download, null) },
                            enabled = !track.isOfflineAvailable,
                            onClick = {
                                menuOpen = false
                                onDownloadOffline()
                            }
                        )
                    }
                }
            }
        }

        // Large Album Cover
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            StudioCoverArt(track = track, size = 306.dp, cornerRadius = 10.dp)
        }

        // Track Title, Artist, Offline Download & Like
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = track.title,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = track.artist,
                    fontSize = 15.sp,
                    color = Color.White.copy(alpha = 0.75f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (track.sourceType in setOf(
                        TrackSourceType.AUDIUS_STREAM,
                        TrackSourceType.PIPED_STREAM,
                        TrackSourceType.NAVIDROME,
                        TrackSourceType.CUSTOM_STREAM
                    )
                ) {
                    IconButton(onClick = onDownloadOffline) {
                        Icon(
                            imageVector = if (!track.localOfflinePath.isNullOrBlank()) Icons.Rounded.CheckCircle else Icons.Rounded.Download,
                            contentDescription = "Unduh Offline",
                            tint = if (!track.localOfflinePath.isNullOrBlank()) SonoraColors.SignalCoral else Color.White
                        )
                    }
                }
                IconButton(onClick = onToggleLike) {
                    Icon(
                        imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = "Sukai",
                        tint = if (isLiked) SonoraColors.SignalCoral else Color.White,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
        }

        // Seekbar + Timecodes
        Column {
            Slider(
                value = progress,
                onValueChange = { frac -> onSeek((frac * safeDur).toLong()) },
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = Color.White,
                    inactiveTrackColor = Color.White.copy(alpha = 0.24f)
                )
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(formatTimeMs(positionMs), fontSize = 11.sp, color = SonoraColors.StoneMuted)
                Text(
                    text = "${liveFormat.bitDepth}-bit/${liveFormat.sampleRateHz / 1000}kHz ${liveFormat.codec}",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    color = SonoraColors.SignalCoral
                )
                Text(formatTimeMs(safeDur), fontSize = 11.sp, color = SonoraColors.StoneMuted)
            }
        }

        // Classic Spotify Transport Controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onToggleShuffle) {
                Icon(
                    Icons.Rounded.Shuffle,
                    contentDescription = "Acak",
                    tint = if (shuffleEnabled) SonoraColors.SignalCoral else Color.White.copy(alpha = 0.78f),
                    modifier = Modifier.size(24.dp)
                )
            }
            IconButton(onClick = onPrev, modifier = Modifier.size(54.dp)) {
                Icon(Icons.Rounded.SkipPrevious, contentDescription = "Sebelumnya", tint = Color.White, modifier = Modifier.size(38.dp))
            }
            Box(
                modifier = Modifier
                    .size(66.dp)
                    .clip(CircleShape)
                    .background(Color.White)
                    .clickable { onTogglePlay() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = "Putar/Jeda",
                    tint = Color.Black,
                    modifier = Modifier.size(36.dp)
                )
            }
            IconButton(onClick = onNext, modifier = Modifier.size(54.dp)) {
                Icon(Icons.Rounded.SkipNext, contentDescription = "Berikutnya", tint = Color.White, modifier = Modifier.size(38.dp))
            }
            IconButton(onClick = onCycleRepeat) {
                Icon(
                    imageVector = if (repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                    contentDescription = "Ulangi",
                    tint = if (repeatMode != Player.REPEAT_MODE_OFF) SonoraColors.SignalCoral else Color.White.copy(alpha = 0.78f),
                    modifier = Modifier.size(24.dp)
                )
            }
        }

        // Bottom Hardware & EQ Strip (Spotify Connect Style)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(SonoraColors.SurfaceElevated.copy(alpha = 0.75f))
                .clickable { onOpenEqualizer() }
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                val devIcon = when (deviceStatus.category) {
                    OutputDeviceCategory.AIRPODS, OutputDeviceCategory.APPLE_EARPODS -> Icons.Rounded.Headphones
                    OutputDeviceCategory.CAR_HEAD_UNIT, OutputDeviceCategory.ANDROID_AUTO -> Icons.Rounded.DirectionsCar
                    else -> Icons.Rounded.Speaker
                }
                Icon(devIcon, contentDescription = null, tint = SonoraColors.SignalCoral, modifier = Modifier.size(18.dp))
                Text(
                    text = "${deviceStatus.deviceName} • EQ ${if (eqState.enabled) eqState.presetName else "Off"}",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = SonoraColors.SignalCoral,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            HiResBadge(text = if (track.isHiRes) "HI-RES" else track.codec, isHiRes = track.isHiRes)
        }

        // Spotify-Style Colorful Lyrics Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(lerp(Color(track.accentHex), Color(0xFF1A1A1F), 0.45f))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Lirik",
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
            val shownLyrics = lyrics.ifEmpty { track.lyrics }
            if (shownLyrics.isEmpty()) {
                Text(
                    text = "Lirik belum tersedia untuk lagu ini",
                    fontSize = 14.sp,
                    color = Color.White.copy(alpha = 0.55f)
                )
            } else {
                shownLyrics.forEach { line ->
                    Text(
                        text = line,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White.copy(alpha = 0.92f),
                        lineHeight = 24.sp
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        if (showAddToPlaylist) {
            AlertDialog(
                onDismissRequest = { showAddToPlaylist = false },
                containerColor = SonoraColors.SurfaceElevated,
                title = { Text("Masukkan ke playlist", color = Color.White) },
                text = {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        if (playlists.isEmpty()) {
                            Text("Belum ada playlist", color = Color.White.copy(alpha = 0.6f))
                        }
                        playlists.forEach { pl ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onAddToPlaylist(pl.id)
                                        showAddToPlaylist = false
                                    }
                                    .padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.QueueMusic, null, tint = SonoraColors.SignalCoral)
                                Spacer(modifier = Modifier.size(10.dp))
                                Column {
                                    Text(pl.name, color = Color.White, fontWeight = FontWeight.SemiBold)
                                    Text("${pl.trackIds.size} lagu", fontSize = 11.sp, color = Color.White.copy(alpha = 0.6f))
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showAddToPlaylist = false }) { Text("Tutup") }
                }
            )
        }

        if (showPlaylistList) {
            AlertDialog(
                onDismissRequest = { showPlaylistList = false },
                containerColor = SonoraColors.SurfaceElevated,
                title = { Text("Daftar Playlist", color = Color.White) },
                text = {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        if (playlists.isEmpty()) {
                            Text("Belum ada playlist", color = Color.White.copy(alpha = 0.6f))
                        }
                        playlists.forEach { pl ->
                            Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                                Text(
                                    text = "${pl.name} • ${pl.trackIds.size} lagu",
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (pl.description.isNotBlank()) {
                                    Text(
                                        text = pl.description,
                                        fontSize = 11.sp,
                                        color = Color.White.copy(alpha = 0.6f),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showPlaylistList = false }) { Text("Tutup") }
                }
            )
        }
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
                    .clip(RoundedCornerShape(20.dp))
                    .background(SonoraColors.SurfaceElevated)
                    .clickable { onExitCarMode() }
                    .padding(horizontal = 14.dp, vertical = 9.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = null, tint = SonoraColors.Alabaster, modifier = Modifier.size(16.dp))
                    Text("Keluar", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = SonoraColors.Alabaster)
                }
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            StudioCoverArt(track = track, size = 210.dp, cornerRadius = 16.dp)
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
                    tint = Color.Black,
                    modifier = Modifier.size(48.dp)
                )
            }

            Box(
                modifier = Modifier
                    .size(76.dp)
                    .clip(CircleShape)
                    .background(SonoraColors.SurfaceElevated)
                    .clickable { onNext() },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.SkipNext, contentDescription = "Berikutnya", tint = SonoraColors.Alabaster, modifier = Modifier.size(40.dp))
            }
        }
    }
}
