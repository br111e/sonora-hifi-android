package com.sonora.hifi.ui.screens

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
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
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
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
import com.sonora.hifi.model.EqState
import com.sonora.hifi.model.LyricLine
import com.sonora.hifi.model.Playlist
import com.sonora.hifi.model.Track
import com.sonora.hifi.model.TrackSourceType
import com.sonora.hifi.ui.components.HiResBadge
import com.sonora.hifi.ui.components.StudioCoverArt
import com.sonora.hifi.ui.components.formatTimeMs
import com.sonora.hifi.ui.share.ShareCardGenerator
import com.sonora.hifi.ui.share.ShareCardTemplate
import com.sonora.hifi.ui.theme.SonoraColors
import kotlinx.coroutines.launch
import kotlin.math.abs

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
    onAddToPlaylist: (String) -> Unit = {},
    onResolveTrackForShare: suspend (Track) -> Track = { it },
    onStatusMessage: (String) -> Unit = {}
) {
    var menuOpen by remember { mutableStateOf(false) }
    var showAddToPlaylist by remember { mutableStateOf(false) }
    var showPlaylistList by remember { mutableStateOf(false) }
    var showShareDialog by remember { mutableStateOf(false) }
    var selectedTemplate by remember { mutableStateOf(ShareCardTemplate.STORY_9_16) }
    var includeLyricsInShare by remember { mutableStateOf(true) }
    var isGeneratingShare by remember { mutableStateOf(false) }

    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val safeDur = durationMs.coerceAtLeast(1L)
    val progress = (positionMs.toFloat() / safeDur.toFloat()).coerceIn(0f, 1f)
    val shownLyrics = if (lyrics.isNotEmpty()) lyrics else track.lyrics.map { LyricLine(-1L, it) }
    val synced = shownLyrics.any { it.timeMs >= 0L }
    val effPos = (positionMs - lyricOffsetMs).coerceAtLeast(0L)
    val activeLyricIndex = if (synced) {
        shownLyrics.indexOfLast { it.timeMs <= effPos }.coerceAtLeast(0)
    } else 0

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to SonoraColors.LavenderWash,
                        0.42f to SonoraColors.Linen,
                        1.0f to SonoraColors.Linen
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
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Top Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onClose) {
                Icon(
                    Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "Tutup",
                    tint = SonoraColors.DeepInk,
                    modifier = Modifier.size(28.dp)
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                Text(
                    text = if (track.isOfflineAvailable) "OFFLINE MASTER" else "STREAMING BEBAS IKLAN",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = SonoraColors.Clay,
                    letterSpacing = 1.sp
                )
                Text(
                    text = track.album.takeIf { it.isNotBlank() && !it.contains("youtube", true) } ?: "Symphonia",
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = SonoraColors.DeepInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onOpenEqualizer) {
                    Icon(
                        Icons.Rounded.GraphicEq,
                        contentDescription = "Equalizer",
                        tint = SonoraColors.DeepInk,
                        modifier = Modifier.size(21.dp)
                    )
                }
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "Menu", tint = SonoraColors.DeepInk)
                    }
                    DropdownMenu(
                        expanded = menuOpen,
                        onDismissRequest = { menuOpen = false },
                        containerColor = SonoraColors.CardCream
                    ) {
                        DropdownMenuItem(
                            text = { Text("Bagikan Kartu (MP4)", color = SonoraColors.DeepInk) },
                            leadingIcon = { Icon(Icons.Rounded.Share, null, tint = SonoraColors.Clay) },
                            onClick = {
                                menuOpen = false
                                showShareDialog = true
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Masukkan ke playlist", color = SonoraColors.DeepInk) },
                            leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, null, tint = SonoraColors.DeepInk) },
                            onClick = {
                                menuOpen = false
                                showAddToPlaylist = true
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Daftar playlist", color = SonoraColors.DeepInk) },
                            leadingIcon = { Icon(Icons.AutoMirrored.Rounded.QueueMusic, null, tint = SonoraColors.DeepInk) },
                            onClick = {
                                menuOpen = false
                                showPlaylistList = true
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    if (track.isOfflineAvailable) "Sudah diunduh" else "Download lagu",
                                    color = if (track.isOfflineAvailable) SonoraColors.SageInk else SonoraColors.DeepInk
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    if (track.isOfflineAvailable) Icons.Rounded.CheckCircle else Icons.Rounded.Download,
                                    null,
                                    tint = if (track.isOfflineAvailable) SonoraColors.SageDot else SonoraColors.DeepInk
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

        // Large Album Artwork with Soft Shadow
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            StudioCoverArt(
                track = track,
                size = 292.dp,
                cornerRadius = 26.dp,
                modifier = Modifier.shadow(
                    elevation = 16.dp,
                    shape = RoundedCornerShape(26.dp),
                    ambientColor = Color(0x282C2633),
                    spotColor = Color(0x282C2633)
                )
            )
        }

        // Title, Artist, Offline Download, Share & Like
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
                    color = SonoraColors.DeepInk,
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
                IconButton(onClick = { showShareDialog = true }, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = "Bagikan Kartu",
                        tint = SonoraColors.StoneMuted,
                        modifier = Modifier.size(20.dp)
                    )
                }
                if (track.sourceType in setOf(
                        TrackSourceType.AUDIUS_STREAM,
                        TrackSourceType.PIPED_STREAM,
                        TrackSourceType.NAVIDROME,
                        TrackSourceType.CUSTOM_STREAM
                    )
                ) {
                    IconButton(onClick = onDownloadOffline, modifier = Modifier.size(36.dp)) {
                        Icon(
                            imageVector = if (!track.localOfflinePath.isNullOrBlank()) Icons.Rounded.CheckCircle else Icons.Rounded.Download,
                            contentDescription = "Unduh Offline",
                            tint = if (!track.localOfflinePath.isNullOrBlank()) SonoraColors.SageDot else SonoraColors.StoneMuted,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }
                IconButton(onClick = onToggleLike, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = "Sukai",
                        tint = if (isLiked) SonoraColors.Clay else SonoraColors.StoneMuted,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }

        // Lavender Format Pill
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Start
        ) {
            HiResBadge(
                text = "${liveFormat.bitDepth}-BIT · ${liveFormat.sampleRateHz / 1000} kHz · ${if (track.isHiRes) track.codec else liveFormat.codec}",
                isHiRes = true
            )
        }

        // Soft Clay Waveform Seekbar
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            val waveSeed = remember(track.id) { track.title.hashCode() }
            val barCount = 46
            val barHeights = remember(waveSeed) {
                List(barCount) { idx ->
                    val n = abs((waveSeed * 31 + idx * 17 + idx * idx * 5) % 100) / 100f
                    0.26f + n * 0.70f
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp)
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
                    val step = size.width / barCount
                    val stroke = (step * 0.52f).coerceIn(2.2.dp.toPx(), 4.dp.toPx())
                    val cy = size.height * 0.5f
                    barHeights.forEachIndexed { idx, frac ->
                        val x = idx * step + step * 0.5f
                        val half = (size.height * frac) * 0.44f
                        val normPos = idx.toFloat() / (barCount - 1)
                        val barColor = if (normPos <= progress) SonoraColors.Clay else Color(0xFFDFD6C8)
                        drawLine(
                            color = barColor,
                            start = Offset(x, cy - half),
                            end = Offset(x, cy + half),
                            strokeWidth = stroke,
                            cap = StrokeCap.Round
                        )
                    }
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
                Text(
                    formatTimeMs(safeDur),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.5.sp,
                    color = SonoraColors.StoneMuted
                )
            }
        }

        // Transport Controls — Velvet Squircle Play/Pause
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onToggleShuffle) {
                Icon(
                    Icons.Rounded.Shuffle,
                    contentDescription = "Acak",
                    tint = if (shuffleEnabled) SonoraColors.Clay else SonoraColors.StoneDim,
                    modifier = Modifier.size(22.dp)
                )
            }
            IconButton(onClick = onPrev, modifier = Modifier.size(50.dp)) {
                Icon(
                    Icons.Rounded.SkipPrevious,
                    contentDescription = "Sebelumnya",
                    tint = SonoraColors.DeepInk,
                    modifier = Modifier.size(34.dp)
                )
            }
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .shadow(8.dp, RoundedCornerShape(22.dp), ambientColor = Color(0x302C2633), spotColor = Color(0x302C2633))
                    .clip(RoundedCornerShape(22.dp))
                    .background(SonoraColors.VelvetInk)
                    .clickable { onTogglePlay() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = "Putar/Jeda",
                    tint = SonoraColors.CardCream,
                    modifier = Modifier.size(34.dp)
                )
            }
            IconButton(onClick = onNext, modifier = Modifier.size(50.dp)) {
                Icon(
                    Icons.Rounded.SkipNext,
                    contentDescription = "Berikutnya",
                    tint = SonoraColors.DeepInk,
                    modifier = Modifier.size(34.dp)
                )
            }
            IconButton(onClick = onCycleRepeat) {
                Icon(
                    imageVector = if (repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                    contentDescription = "Ulangi",
                    tint = if (repeatMode != Player.REPEAT_MODE_OFF) SonoraColors.Clay else SonoraColors.StoneDim,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        // Sky Hardware & EQ Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(SonoraColors.SkyBg)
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
                        .background(SonoraColors.SageDot)
                )
                Text(
                    text = "${deviceStatus.deviceName} · ${if (eqState.enabled) eqState.presetName else "Bypass"}",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = SonoraColors.SkyInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(99.dp))
                    .background(SonoraColors.CardCream)
                    .padding(horizontal = 9.dp, vertical = 3.dp)
            ) {
                Text(
                    text = if (track.isHiRes) track.codec else liveFormat.codec,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = SonoraColors.SkyInk
                )
            }
        }

        // Rose Quartz Synced Lyrics Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(SonoraColors.RoseBg)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (synced) "LIRIK SINKRON" else "LIRIK",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                    color = SonoraColors.RoseInk.copy(alpha = 0.72f)
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (lyricOffsetMs != 0L) {
                        Text(
                            text = String.format("%+.1fs", lyricOffsetMs / 1000f),
                            fontSize = 9.5.sp,
                            fontFamily = FontFamily.Monospace,
                            color = SonoraColors.Clay
                        )
                    }
                    TextButton(onClick = { onNudgeLyricOffset(-500L) }, contentPadding = PaddingValues(horizontal = 6.dp)) {
                        Text("−0.5s", fontSize = 10.5.sp, color = SonoraColors.RoseInk.copy(alpha = 0.8f))
                    }
                    TextButton(onClick = { onNudgeLyricOffset(500L) }, contentPadding = PaddingValues(horizontal = 6.dp)) {
                        Text("+0.5s", fontSize = 10.5.sp, color = SonoraColors.RoseInk.copy(alpha = 0.8f))
                    }
                }
            }
            if (shownLyrics.isEmpty()) {
                Text(
                    text = "Lirik belum tersedia untuk lagu ini",
                    fontSize = 13.5.sp,
                    color = SonoraColors.RoseInk.copy(alpha = 0.6f)
                )
            } else {
                val lyricState = rememberLazyListState()
                LaunchedEffect(activeLyricIndex, synced) {
                    if (synced && shownLyrics.isNotEmpty()) {
                        lyricState.animateScrollToItem((activeLyricIndex - 2).coerceAtLeast(0))
                    }
                }
                LazyColumn(
                    state = lyricState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(if (synced) 190.dp else 170.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(shownLyrics) { idx, line ->
                        val isActive = synced && idx == activeLyricIndex
                        Text(
                            text = line.text,
                            fontSize = 15.sp,
                            fontWeight = if (isActive || (!synced && idx == 0)) FontWeight.Bold else FontWeight.Medium,
                            color = when {
                                isActive -> SonoraColors.DeepInk
                                synced -> SonoraColors.RoseInk.copy(alpha = 0.56f)
                                idx == 0 -> SonoraColors.DeepInk
                                else -> SonoraColors.RoseInk.copy(alpha = 0.72f)
                            },
                            lineHeight = 22.sp
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Share Card Picker Dialog (3 Soft Matte Atelier Templates -> MP4 + Audio / PNG fallback)
        if (showShareDialog) {
            AlertDialog(
                onDismissRequest = { if (!isGeneratingShare) showShareDialog = false },
                containerColor = SonoraColors.CardCream,
                title = {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            "Bagikan Kartu Symphonia",
                            color = SonoraColors.DeepInk,
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp
                        )
                        Text(
                            "Video MP4 + klip audio (tanpa link YouTube)",
                            color = SonoraColors.StoneMuted,
                            fontSize = 11.5.sp
                        )
                    }
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        ShareCardTemplate.entries.forEachIndexed { idx, tpl ->
                            val selected = selectedTemplate == tpl
                            val pastelBg = when (idx) {
                                0 -> SonoraColors.LavenderBg
                                1 -> SonoraColors.PeachBg
                                else -> SonoraColors.RoseBg
                            }
                            val pastelInk = when (idx) {
                                0 -> SonoraColors.LavenderInk
                                1 -> SonoraColors.PeachInk
                                else -> SonoraColors.RoseInk
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(if (selected) pastelBg else SonoraColors.Linen)
                                    .border(
                                        width = if (selected) 1.5.dp else 1.dp,
                                        color = if (selected) SonoraColors.Clay else SonoraColors.LineWarm,
                                        shape = RoundedCornerShape(16.dp)
                                    )
                                    .clickable(enabled = !isGeneratingShare) { selectedTemplate = tpl }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "0${idx + 1} · ${tpl.title}",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = if (selected) pastelInk else SonoraColors.DeepInk
                                    )
                                    Text(
                                        text = tpl.subtitle,
                                        fontSize = 11.sp,
                                        color = SonoraColors.StoneMuted
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(99.dp))
                                        .background(SonoraColors.CardCream)
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = tpl.ratioLabel,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = SonoraColors.DeepInk
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Sertakan kutipan lirik",
                                fontSize = 12.5.sp,
                                color = SonoraColors.DeepInk,
                                modifier = Modifier.weight(1f)
                            )
                            Switch(
                                checked = includeLyricsInShare,
                                onCheckedChange = { includeLyricsInShare = it },
                                enabled = !isGeneratingShare && shownLyrics.isNotEmpty(),
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = SonoraColors.CardCream,
                                    checkedTrackColor = SonoraColors.VelvetInk,
                                    uncheckedThumbColor = SonoraColors.CardCream,
                                    uncheckedTrackColor = SonoraColors.LineWarm
                                )
                            )
                        }

                        if (isGeneratingShare) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = SonoraColors.Clay,
                                    strokeWidth = 2.dp
                                )
                                Text(
                                    "Merender kartu & klip audio...",
                                    fontSize = 12.sp,
                                    color = SonoraColors.StoneMuted
                                )
                            }
                        }
                    }
                },
                confirmButton = {
                    Button(
                        enabled = !isGeneratingShare,
                        onClick = {
                            isGeneratingShare = true
                            val startIdx = (activeLyricIndex - 1).coerceAtLeast(0)
                            val snippet = shownLyrics.drop(startIdx).take(3).map { it.text }
                            scope.launch {
                                val resolvedTrack = runCatching { onResolveTrackForShare(track) }.getOrDefault(track)
                                val res = ShareCardGenerator.generateAndShare(
                                    context = ctx,
                                    track = resolvedTrack,
                                    template = selectedTemplate,
                                    positionMs = positionMs,
                                    lyricSnippet = snippet,
                                    includeLyrics = includeLyricsInShare
                                )
                                isGeneratingShare = false
                                res.onSuccess { card ->
                                    showShareDialog = false
                                    onStatusMessage(
                                        if (card.isVideo) "Kartu video MP4 siap dibagikan"
                                        else "Kartu gambar PNG siap dibagikan"
                                    )
                                    ShareCardGenerator.launchShareIntent(ctx, card)
                                }.onFailure {
                                    onStatusMessage("Gagal membuat kartu share")
                                }
                            }
                        },
                        shape = RoundedCornerShape(99.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SonoraColors.VelvetInk,
                            contentColor = SonoraColors.CardCream
                        )
                    ) {
                        Text(if (isGeneratingShare) "Memproses..." else "Buat & Bagikan", fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(
                        enabled = !isGeneratingShare,
                        onClick = { showShareDialog = false }
                    ) {
                        Text("Batal", color = SonoraColors.StoneMuted)
                    }
                }
            )
        }

        if (showAddToPlaylist) {
            AlertDialog(
                onDismissRequest = { showAddToPlaylist = false },
                containerColor = SonoraColors.CardCream,
                title = { Text("Masukkan ke playlist", color = SonoraColors.DeepInk, fontWeight = FontWeight.Bold) },
                text = {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        if (playlists.isEmpty()) {
                            Text("Belum ada playlist", color = SonoraColors.StoneMuted)
                        }
                        playlists.forEach { pl ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        onAddToPlaylist(pl.id)
                                        showAddToPlaylist = false
                                    }
                                    .padding(vertical = 10.dp, horizontal = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.QueueMusic, null, tint = SonoraColors.Clay)
                                Spacer(modifier = Modifier.size(10.dp))
                                Column {
                                    Text(pl.name, color = SonoraColors.DeepInk, fontWeight = FontWeight.SemiBold)
                                    Text("${pl.trackIds.size} lagu", fontSize = 11.sp, color = SonoraColors.StoneMuted)
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showAddToPlaylist = false }) {
                        Text("Tutup", color = SonoraColors.VelvetInk)
                    }
                }
            )
        }

        if (showPlaylistList) {
            AlertDialog(
                onDismissRequest = { showPlaylistList = false },
                containerColor = SonoraColors.CardCream,
                title = { Text("Daftar Playlist", color = SonoraColors.DeepInk, fontWeight = FontWeight.Bold) },
                text = {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        if (playlists.isEmpty()) {
                            Text("Belum ada playlist", color = SonoraColors.StoneMuted)
                        }
                        playlists.forEach { pl ->
                            Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                                Text(
                                    text = "${pl.name} • ${pl.trackIds.size} lagu",
                                    color = SonoraColors.DeepInk,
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
                        Text("Tutup", color = SonoraColors.VelvetInk)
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
            .background(SonoraColors.Linen)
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
                        .size(42.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(SonoraColors.SkyBg),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.DirectionsCar, contentDescription = null, tint = SonoraColors.SkyInk)
                }
                Column {
                    Text(
                        text = "CAR COCKPIT MODE",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        letterSpacing = 0.8.sp,
                        fontWeight = FontWeight.Bold,
                        color = SonoraColors.Clay
                    )
                    Text(
                        text = deviceStatus.deviceName,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = SonoraColors.DeepInk
                    )
                }
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(99.dp))
                    .background(SonoraColors.CardCream)
                    .border(1.dp, SonoraColors.LineWarm, RoundedCornerShape(99.dp))
                    .clickable { onExitCarMode() }
                    .padding(horizontal = 14.dp, vertical = 9.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = null, tint = SonoraColors.DeepInk, modifier = Modifier.size(16.dp))
                    Text("Keluar", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = SonoraColors.DeepInk)
                }
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            StudioCoverArt(
                track = track,
                size = 224.dp,
                cornerRadius = 26.dp,
                modifier = Modifier.shadow(14.dp, RoundedCornerShape(26.dp), ambientColor = Color(0x282C2633))
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = track.title,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = SonoraColors.DeepInk,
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
                    .background(SonoraColors.CardCream)
                    .border(1.dp, SonoraColors.LineWarm, CircleShape)
                    .clickable { onPrev() },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.SkipPrevious, contentDescription = "Sebelumnya", tint = SonoraColors.DeepInk, modifier = Modifier.size(38.dp))
            }

            Box(
                modifier = Modifier
                    .size(96.dp)
                    .shadow(10.dp, RoundedCornerShape(30.dp), ambientColor = Color(0x302C2633))
                    .clip(RoundedCornerShape(30.dp))
                    .background(SonoraColors.VelvetInk)
                    .clickable { onTogglePlay() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = "Putar/Jeda",
                    tint = SonoraColors.CardCream,
                    modifier = Modifier.size(46.dp)
                )
            }

            Box(
                modifier = Modifier
                    .size(76.dp)
                    .clip(CircleShape)
                    .background(SonoraColors.CardCream)
                    .border(1.dp, SonoraColors.LineWarm, CircleShape)
                    .clickable { onNext() },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.SkipNext, contentDescription = "Berikutnya", tint = SonoraColors.DeepInk, modifier = Modifier.size(38.dp))
            }
        }
    }
}
