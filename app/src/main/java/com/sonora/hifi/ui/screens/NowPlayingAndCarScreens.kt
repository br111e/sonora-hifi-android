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
import androidx.compose.foundation.layout.width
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
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreHoriz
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
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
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
    var generatingTargetId by remember { mutableStateOf<String?>(null) }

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
                            text = { Text("Bagikan", color = SonoraColors.DeepInk) },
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
                        val barColor = if (normPos <= progress) SonoraColors.Clay else SonoraColors.WaveInactive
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

        // Minimal Icon-Only Share Sheet (WA, IG Story, TG, FB Story, More)
        if (showShareDialog) {
            val triggerShare: (String, List<String>, String?) -> Unit = { targetId, packages, storyAction ->
                if (!isGeneratingShare) {
                    isGeneratingShare = true
                    generatingTargetId = targetId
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
                        generatingTargetId = null
                        res.onSuccess { card ->
                            showShareDialog = false
                            onStatusMessage(
                                if (card.isVideo) "Video + suara siap dibagikan"
                                else "Gambar siap dibagikan (audio tidak tersedia)"
                            )
                            ShareCardGenerator.launchShareIntent(ctx, card, packages, storyAction)
                        }.onFailure {
                            onStatusMessage("Gagal menyiapkan file")
                        }
                    }
                }
            }

            Dialog(onDismissRequest = { if (!isGeneratingShare) showShareDialog = false }) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(28.dp))
                        .background(SonoraColors.CardCream)
                        .border(1.dp, SonoraColors.LineWarm, RoundedCornerShape(28.dp))
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    // Subtle handle
                    Box(
                        modifier = Modifier
                            .width(34.dp)
                            .height(4.dp)
                            .clip(RoundedCornerShape(99.dp))
                            .background(SonoraColors.LineWarm)
                    )

                    // Pure icon row: WhatsApp, Instagram Story, Telegram, Facebook Story, More
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ShareBrandIconCircle(
                            bg = SonoraColors.SageBg,
                            contentDescription = "WhatsApp",
                            busy = generatingTargetId == "wa",
                            enabled = !isGeneratingShare,
                            onClick = { triggerShare("wa", listOf("com.whatsapp", "com.whatsapp.w4b"), null) }
                        ) {
                            WhatsAppGlyph(color = SonoraColors.SageInk)
                        }

                        ShareBrandIconCircle(
                            bg = SonoraColors.RoseBg,
                            contentDescription = "Instagram Story",
                            busy = generatingTargetId == "ig",
                            enabled = !isGeneratingShare,
                            onClick = {
                                triggerShare(
                                    "ig",
                                    listOf("com.instagram.android"),
                                    "com.instagram.share.ADD_TO_STORY"
                                )
                            }
                        ) {
                            InstagramGlyph(color = SonoraColors.RoseInk)
                        }

                        ShareBrandIconCircle(
                            bg = SonoraColors.SkyBg,
                            contentDescription = "Telegram",
                            busy = generatingTargetId == "tg",
                            enabled = !isGeneratingShare,
                            onClick = { triggerShare("tg", listOf("org.telegram.messenger", "org.telegram.plus"), null) }
                        ) {
                            TelegramGlyph(color = SonoraColors.SkyInk)
                        }

                        ShareBrandIconCircle(
                            bg = SonoraColors.LavenderBg,
                            contentDescription = "Facebook Story",
                            busy = generatingTargetId == "fb",
                            enabled = !isGeneratingShare,
                            onClick = {
                                triggerShare(
                                    "fb",
                                    listOf("com.facebook.katana", "com.facebook.orca"),
                                    "com.facebook.stories.ADD_TO_STORY"
                                )
                            }
                        ) {
                            FacebookGlyph(color = SonoraColors.LavenderInk)
                        }

                        ShareBrandIconCircle(
                            bg = SonoraColors.SurfaceElevated,
                            contentDescription = "Lainnya",
                            busy = generatingTargetId == "more",
                            enabled = !isGeneratingShare,
                            onClick = { triggerShare("more", emptyList(), null) }
                        ) {
                            Icon(
                                Icons.Rounded.MoreHoriz,
                                contentDescription = "Lainnya",
                                tint = SonoraColors.DeepInk,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    // Compact ratio + lyric icon chips (no verbose labels)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(
                                ShareCardTemplate.STORY_9_16 to "9:16",
                                ShareCardTemplate.SQUARE_1_1 to "1:1",
                                ShareCardTemplate.LYRIC_4_5 to "4:5"
                            ).forEach { (tpl, label) ->
                                val active = selectedTemplate == tpl
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(99.dp))
                                        .background(if (active) SonoraColors.VelvetInk else SonoraColors.Linen)
                                        .clickable(enabled = !isGeneratingShare) { selectedTemplate = tpl }
                                        .padding(horizontal = 11.dp, vertical = 5.dp)
                                ) {
                                    Text(
                                        text = label,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (active) SonoraColors.CardCream else SonoraColors.StoneMuted
                                    )
                                }
                            }
                        }

                        val lyricActive = includeLyricsInShare && shownLyrics.isNotEmpty()
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(if (lyricActive) SonoraColors.Clay else SonoraColors.Linen)
                                .clickable(enabled = !isGeneratingShare && shownLyrics.isNotEmpty()) {
                                    includeLyricsInShare = !includeLyricsInShare
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Rounded.FormatQuote,
                                contentDescription = "Lirik",
                                tint = if (lyricActive) SonoraColors.CardCream else SonoraColors.StoneDim,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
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

@Composable
private fun ShareBrandIconCircle(
    bg: Color,
    contentDescription: String,
    busy: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(bg)
            .clickable(enabled = enabled) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        if (busy) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                color = SonoraColors.VelvetInk,
                strokeWidth = 2.dp
            )
        } else {
            content()
        }
    }
}

@Composable
private fun WhatsAppGlyph(color: Color) {
    Canvas(modifier = Modifier.size(22.dp)) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = 1.9.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        // Outer speech bubble
        val bubble = Path().apply {
            addOval(androidx.compose.ui.geometry.Rect(w * 0.12f, h * 0.08f, w * 0.90f, h * 0.86f))
        }
        drawPath(bubble, color = color, style = stroke)
        // Tiny tail notch at bottom-left
        val tail = Path().apply {
            moveTo(w * 0.23f, h * 0.72f)
            lineTo(w * 0.12f, h * 0.92f)
            lineTo(w * 0.36f, h * 0.83f)
        }
        drawPath(tail, color = color, style = stroke)
        // Minimal phone receiver curve inside
        val phone = Path().apply {
            moveTo(w * 0.39f, h * 0.31f)
            cubicTo(w * 0.36f, h * 0.48f, w * 0.50f, h * 0.62f, w * 0.66f, h * 0.60f)
        }
        drawPath(phone, color = color, style = Stroke(width = 2.1.dp.toPx(), cap = StrokeCap.Round))
    }
}

@Composable
private fun InstagramGlyph(color: Color) {
    Canvas(modifier = Modifier.size(21.dp)) {
        val stroke = Stroke(width = 1.9.dp.toPx())
        drawRoundRect(
            color = color,
            topLeft = Offset(size.width * 0.1f, size.height * 0.1f),
            size = Size(size.width * 0.8f, size.height * 0.8f),
            cornerRadius = CornerRadius(size.width * 0.24f, size.width * 0.24f),
            style = stroke
        )
        drawCircle(
            color = color,
            radius = size.minDimension * 0.19f,
            center = Offset(size.width * 0.5f, size.height * 0.5f),
            style = stroke
        )
        drawCircle(
            color = color,
            radius = size.minDimension * 0.055f,
            center = Offset(size.width * 0.73f, size.height * 0.27f)
        )
    }
}

@Composable
private fun TelegramGlyph(color: Color) {
    Canvas(modifier = Modifier.size(22.dp)) {
        val w = size.width
        val h = size.height
        val plane = Path().apply {
            moveTo(w * 0.90f, h * 0.14f)
            lineTo(w * 0.08f, h * 0.47f)
            lineTo(w * 0.39f, h * 0.58f)
            lineTo(w * 0.76f, h * 0.28f)
            lineTo(w * 0.48f, h * 0.64f)
            lineTo(w * 0.78f, h * 0.85f)
            close()
        }
        drawPath(
            path = plane,
            color = color,
            style = Stroke(width = 1.7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

@Composable
private fun FacebookGlyph(color: Color) {
    Text(
        text = "f",
        color = color,
        fontSize = 24.sp,
        fontWeight = FontWeight.ExtraBold,
        fontFamily = FontFamily.SansSerif
    )
}

