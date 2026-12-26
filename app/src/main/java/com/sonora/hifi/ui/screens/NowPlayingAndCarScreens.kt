package com.sonora.hifi.ui.screens

import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import com.sonora.hifi.audio.LiveDecoderFormat
import com.sonora.hifi.model.AudioDeviceStatus
import com.sonora.hifi.model.LyricLine
import com.sonora.hifi.model.EqState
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
    lyrics: List<LyricLine> = track.lyrics.map { LyricLine(-1L, it) },
    lyricOffsetMs: Long = 0L,
    onNudgeLyricOffset: (Long) -> Unit = {},
    playlists: List<Playlist> = emptyList(),
    onAddToPlaylist: (String) -> Unit = {}
) {
    var menuOpen by remember { mutableStateOf(false) }
    var showAddToPlaylist by remember { mutableStateOf(false) }
    var showPlaylistList by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    val safeDur = durationMs.coerceAtLeast(1L)
    val progress = (positionMs.toFloat() / safeDur.toFloat()).coerceIn(0f, 1f)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SonoraColors.Obsidian)
            .background(
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to Color(0xFF1A1A1F),
                        0.38f to SonoraColors.Obsidian,
                        1.0f to SonoraColors.Obsidian
                    )
                )
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {}
            .systemBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // Architectural Top Bar + Actions Menu
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onClose) {
                Icon(
                    Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "Tutup",
                    tint = SonoraColors.Alabaster,
                    modifier = Modifier.size(28.dp)
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                Text(
                    text = if (track.isOfflineAvailable) "OFFLINE MASTER" else "STREAMING BEBAS IKLAN",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.5.sp,
                    color = SonoraColors.StoneMuted,
                    letterSpacing = 1.1.sp
                )
                Text(
                    text = track.album,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = SonoraColors.Alabaster,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onOpenEqualizer) {
                    Icon(
                        Icons.Rounded.GraphicEq,
                        contentDescription = "Equalizer",
                        tint = SonoraColors.Alabaster,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "Menu", tint = SonoraColors.Alabaster)
                    }
                    DropdownMenu(
                        expanded = menuOpen,
                        onDismissRequest = { menuOpen = false },
                        containerColor = SonoraColors.SurfaceElevated
                    ) {
                        DropdownMenuItem(
                            text = { Text("Bagikan", color = SonoraColors.Alabaster) },
                            leadingIcon = { Icon(Icons.Rounded.Share, null, tint = SonoraColors.Alabaster) },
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
                            text = { Text("Masukkan ke playlist", color = SonoraColors.Alabaster) },
                            leadingIcon = { Icon(Icons.Rounded.PlaylistAdd, null, tint = SonoraColors.Alabaster) },
                            onClick = {
                                menuOpen = false
                                showAddToPlaylist = true
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Daftar playlist", color = SonoraColors.Alabaster) },
                            leadingIcon = { Icon(Icons.Rounded.QueueMusic, null, tint = SonoraColors.Alabaster) },
                            onClick = {
                                menuOpen = false
                                showPlaylistList = true
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    if (track.isOfflineAvailable) "Sudah diunduh" else "Download lagu",
                                    color = if (track.isOfflineAvailable) SonoraColors.HiResGold else SonoraColors.Alabaster
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    if (track.isOfflineAvailable) Icons.Rounded.CheckCircle else Icons.Rounded.Download,
                                    null,
                                    tint = if (track.isOfflineAvailable) SonoraColors.HiResGold else SonoraColors.Alabaster
                                )
                            },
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

        // Large Album Artwork
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            StudioCoverArt(track = track, size = 304.dp, cornerRadius = 18.dp)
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
                    fontSize = 21.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.4).sp,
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
                            tint = if (!track.localOfflinePath.isNullOrBlank()) SonoraColors.HiResGold else SonoraColors.StoneMuted,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                IconButton(onClick = onToggleLike) {
                    Icon(
                        imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = "Sukai",
                        tint = if (isLiked) SonoraColors.Alabaster else SonoraColors.StoneMuted,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }

        // Precision Seekbar + Champagne Brass Bitrate Pill
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(28.dp)
                    .pointerInput(safeDur) {
                        detectTapGestures { offset ->
                            val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                            onSeek((frac * safeDur).toLong())
                        }
                    }
                    .pointerInput(safeDur) {
                        detectHorizontalDragGestures { change, _ ->
                            change.consume()
                            val frac = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                            onSeek((frac * safeDur).toLong())
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val trackH = 3.dp.toPx()
                    val trackY = (size.height - trackH) * 0.5f
                    val radius = trackH * 0.5f
                    val activeW = (progress * size.width).coerceIn(0f, size.width)
                    drawRoundRect(
                        color = Color(0xFF28282E),
                        topLeft = Offset(0f, trackY),
                        size = Size(size.width, trackH),
                        cornerRadius = CornerRadius(radius, radius)
                    )
                    drawRoundRect(
                        color = SonoraColors.Alabaster,
                        topLeft = Offset(0f, trackY),
                        size = Size(activeW, trackH),
                        cornerRadius = CornerRadius(radius, radius)
                    )
                    drawCircle(
                        color = SonoraColors.Alabaster,
                        radius = 5.5.dp.toPx(),
                        center = Offset(activeW.coerceIn(5.5.dp.toPx(), size.width - 5.5.dp.toPx()), size.height * 0.5f)
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    formatTimeMs(positionMs),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.5.sp,
                    color = SonoraColors.StoneMuted
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(99.dp))
                        .border(1.dp, SonoraColors.HiResGold.copy(alpha = 0.30f), RoundedCornerShape(99.dp))
                        .padding(horizontal = 9.dp, vertical = 2.5.dp)
                ) {
                    Text(
                        text = "${liveFormat.bitDepth}-BIT · ${liveFormat.sampleRateHz / 1000} kHz",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = SonoraColors.HiResGold
                    )
                }
                Text(
                    formatTimeMs(safeDur),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.5.sp,
                    color = SonoraColors.StoneMuted
                )
            }
        }

        // Transport Controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onToggleShuffle) {
                Icon(
                    Icons.Rounded.Shuffle,
                    contentDescription = "Acak",
                    tint = if (shuffleEnabled) SonoraColors.Alabaster else SonoraColors.StoneDim,
                    modifier = Modifier.size(22.dp)
                )
            }
            IconButton(onClick = onPrev, modifier = Modifier.size(52.dp)) {
                Icon(
                    Icons.Rounded.SkipPrevious,
                    contentDescription = "Sebelumnya",
                    tint = SonoraColors.Alabaster,
                    modifier = Modifier.size(34.dp)
                )
            }
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(SonoraColors.Alabaster)
                    .clickable { onTogglePlay() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = "Putar/Jeda",
                    tint = SonoraColors.Obsidian,
                    modifier = Modifier.size(34.dp)
                )
            }
            IconButton(onClick = onNext, modifier = Modifier.size(52.dp)) {
                Icon(
                    Icons.Rounded.SkipNext,
                    contentDescription = "Berikutnya",
                    tint = SonoraColors.Alabaster,
                    modifier = Modifier.size(34.dp)
                )
            }
            IconButton(onClick = onCycleRepeat) {
                Icon(
                    imageVector = if (repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                    contentDescription = "Ulangi",
                    tint = if (repeatMode != Player.REPEAT_MODE_OFF) SonoraColors.Alabaster else SonoraColors.StoneDim,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        // Hardware & EQ Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(SonoraColors.SurfaceDark)
                .border(1.dp, SonoraColors.HairlineSoft, RoundedCornerShape(12.dp))
                .clickable { onOpenEqualizer() }
                .padding(horizontal = 13.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(SonoraColors.HardwareLive)
                )
                Text(
                    text = "${deviceStatus.deviceName} · ${if (eqState.enabled) eqState.presetName else "Bypass"}",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = SonoraColors.Alabaster,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            HiResBadge(
                text = if (track.isHiRes) track.codec else liveFormat.codec,
                isHiRes = track.isHiRes
            )
        }

        // Smoked Graphite Live Lyrics Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(SonoraColors.SurfaceDark)
                .border(1.dp, SonoraColors.HairlineSoft, RoundedCornerShape(14.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "LIRIK",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.5.sp,
                    letterSpacing = 1.sp,
                    color = SonoraColors.StoneMuted
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (lyricOffsetMs != 0L) {
                        Text(
                            text = String.format("%+.1fs", lyricOffsetMs / 1000f),
                            fontSize = 9.5.sp,
                            fontFamily = FontFamily.Monospace,
                            color = SonoraColors.HiResGold
                        )
                    }
                    TextButton(onClick = { onNudgeLyricOffset(-500L) }, contentPadding = PaddingValues(horizontal = 6.dp)) {
                        Text("−0.5s", fontSize = 10.5.sp, color = SonoraColors.StoneMuted)
                    }
                    TextButton(onClick = { onNudgeLyricOffset(500L) }, contentPadding = PaddingValues(horizontal = 6.dp)) {
                        Text("+0.5s", fontSize = 10.5.sp, color = SonoraColors.StoneMuted)
                    }
                }
            }
            val shownLyrics = if (lyrics.isNotEmpty()) lyrics else track.lyrics.map { LyricLine(-1L, it) }
            if (shownLyrics.isEmpty()) {
                Text(
                    text = "Lirik belum tersedia untuk lagu ini",
                    fontSize = 13.5.sp,
                    color = SonoraColors.StoneDim
                )
            } else {
                val synced = shownLyrics.any { it.timeMs >= 0L }
                val effPos = (positionMs - lyricOffsetMs).coerceAtLeast(0L)
                val activeIndex = if (synced) {
                    shownLyrics.indexOfLast { it.timeMs <= effPos }.coerceAtLeast(0)
                } else 0
                val lyricState = rememberLazyListState()
                LaunchedEffect(activeIndex, synced) {
                    if (synced && shownLyrics.isNotEmpty()) {
                        lyricState.animateScrollToItem((activeIndex - 2).coerceAtLeast(0))
                    }
                }
                LazyColumn(
                    state = lyricState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(if (synced) 200.dp else 180.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(shownLyrics) { idx, line ->
                        val isActive = synced && idx == activeIndex
                        Text(
                            text = line.text,
                            fontSize = 15.sp,
                            fontWeight = if (isActive || (!synced && idx == 0)) FontWeight.SemiBold else FontWeight.Medium,
                            color = when {
                                isActive -> SonoraColors.Alabaster
                                synced -> SonoraColors.StoneDim
                                idx == 0 -> SonoraColors.Alabaster
                                else -> SonoraColors.StoneMuted
                            },
                            lineHeight = 22.sp
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        if (showAddToPlaylist) {
            AlertDialog(
                onDismissRequest = { showAddToPlaylist = false },
                containerColor = SonoraColors.SurfaceElevated,
                title = { Text("Masukkan ke playlist", color = SonoraColors.Alabaster, fontWeight = FontWeight.Bold) },
                text = {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        if (playlists.isEmpty()) {
                            Text("Belum ada playlist", color = SonoraColors.StoneMuted)
                        }
                        playlists.forEach { pl ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        onAddToPlaylist(pl.id)
                                        showAddToPlaylist = false
                                    }
                                    .padding(vertical = 10.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.QueueMusic, null, tint = SonoraColors.HiResGold)
                                Spacer(modifier = Modifier.size(10.dp))
                                Column {
                                    Text(pl.name, color = SonoraColors.Alabaster, fontWeight = FontWeight.SemiBold)
                                    Text("${pl.trackIds.size} lagu", fontSize = 11.sp, color = SonoraColors.StoneMuted)
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showAddToPlaylist = false }) {
                        Text("Tutup", color = SonoraColors.Alabaster)
                    }
                }
            )
        }

        if (showPlaylistList) {
            AlertDialog(
                onDismissRequest = { showPlaylistList = false },
                containerColor = SonoraColors.SurfaceElevated,
                title = { Text("Daftar Playlist", color = SonoraColors.Alabaster, fontWeight = FontWeight.Bold) },
                text = {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        if (playlists.isEmpty()) {
                            Text("Belum ada playlist", color = SonoraColors.StoneMuted)
                        }
                        playlists.forEach { pl ->
                            Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                                Text(
                                    text = "${pl.name} • ${pl.trackIds.size} lagu",
                                    color = SonoraColors.Alabaster,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (pl.description.isNotBlank()) {
                                    Text(
                                        text = pl.description,
                                        fontSize = 11.sp,
                                        color = SonoraColors.StoneMuted,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showPlaylistList = false }) {
                        Text("Tutup", color = SonoraColors.Alabaster)
                    }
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
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {}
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
                        .clip(RoundedCornerShape(11.dp))
                        .background(SonoraColors.SurfaceDark)
                        .border(1.dp, SonoraColors.Hairline, RoundedCornerShape(11.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.DirectionsCar, contentDescription = null, tint = SonoraColors.Alabaster)
                }
                Column {
                    Text(
                        text = "CAR COCKPIT MODE",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        letterSpacing = 0.8.sp,
                        fontWeight = FontWeight.Bold,
                        color = SonoraColors.HiResGold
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
                    .clip(RoundedCornerShape(99.dp))
                    .background(SonoraColors.SurfaceDark)
                    .border(1.dp, SonoraColors.Hairline, RoundedCornerShape(99.dp))
                    .clickable { onExitCarMode() }
                    .padding(horizontal = 14.dp, vertical = 9.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = null, tint = SonoraColors.Alabaster, modifier = Modifier.size(16.dp))
                    Text("Keluar", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = SonoraColors.Alabaster)
                }
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            StudioCoverArt(track = track, size = 216.dp, cornerRadius = 18.dp)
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
                    fontSize = 16.sp,
                    color = SonoraColors.StoneMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            HiResBadge(text = "${track.technicalSpecLabel} · CAR AUDIO EQ", isHiRes = true)
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 14.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(76.dp)
                    .clip(CircleShape)
                    .background(SonoraColors.SurfaceDark)
                    .border(1.dp, SonoraColors.Hairline, CircleShape)
                    .clickable { onPrev() },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.SkipPrevious, contentDescription = "Sebelumnya", tint = SonoraColors.Alabaster, modifier = Modifier.size(38.dp))
            }

            Box(
                modifier = Modifier
                    .size(96.dp)
                    .clip(CircleShape)
                    .background(SonoraColors.Alabaster)
                    .clickable { onTogglePlay() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = "Putar/Jeda",
                    tint = SonoraColors.Obsidian,
                    modifier = Modifier.size(46.dp)
                )
            }

            Box(
                modifier = Modifier
                    .size(76.dp)
                    .clip(CircleShape)
                    .background(SonoraColors.SurfaceDark)
                    .border(1.dp, SonoraColors.Hairline, CircleShape)
                    .clickable { onNext() },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.SkipNext, contentDescription = "Berikutnya", tint = SonoraColors.Alabaster, modifier = Modifier.size(38.dp))
            }
        }
    }
}
