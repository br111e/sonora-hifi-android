package com.sonora.hifi.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sonora.hifi.R
import com.sonora.hifi.model.AudioDeviceStatus
import com.sonora.hifi.model.Playlist
import com.sonora.hifi.model.SearchCategory
import com.sonora.hifi.model.Track
import com.sonora.hifi.model.TrackSourceType
import com.sonora.hifi.ui.LibraryFilter
import com.sonora.hifi.ui.components.HardwareCompactPill
import com.sonora.hifi.ui.components.StudioCoverArt
import com.sonora.hifi.ui.components.SymphoniaBrandMark
import com.sonora.hifi.ui.components.TrackListItem
import com.sonora.hifi.ui.theme.SonoraColors

private enum class HomeChip(val label: String) {
    ALL("Semua"),
    STREAM("Musik"),
    OFFLINE("Offline"),
    HIRES("Hi-Res")
}

@Composable
fun HomeScreen(
    tracks: List<Track>,
    playlists: List<Playlist>,
    playlistTracks: Map<String, List<Track>> = emptyMap(),
    onOpenPlaylist: (String) -> Unit = {},
    currentTrack: Track?,
    isPlaying: Boolean,
    likedIds: Set<String>,
    downloadProgress: Map<String, Float>,
    deviceStatus: AudioDeviceStatus,
    offlineOnlyMode: Boolean,
    onToggleOfflineOnly: () -> Unit,
    onRefreshStreams: () -> Unit,
    onRefreshHardware: () -> Unit,
    onToggleCarMode: () -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onToggleLike: (String) -> Unit,
    onDownloadOffline: (Track) -> Unit,
    onRemoveOffline: (Track) -> Unit,
    onOpenEqualizer: () -> Unit,
    darkMode: Boolean = false,
    onToggleDarkMode: () -> Unit = {}
) {
    var selectedChip by remember { mutableStateOf(if (offlineOnlyMode) HomeChip.OFFLINE else HomeChip.ALL) }

    val displayTracks = remember(tracks, selectedChip, offlineOnlyMode) {
        tracks.filter { track ->
            when {
                offlineOnlyMode || selectedChip == HomeChip.OFFLINE -> track.isOfflineAvailable
                selectedChip == HomeChip.STREAM -> track.sourceType == TrackSourceType.AUDIUS_STREAM || track.sourceType == TrackSourceType.PIPED_STREAM
                selectedChip == HomeChip.HIRES -> track.isHiRes
                else -> true
            }
        }
    }

    val heroTrack = currentTrack ?: displayTracks.firstOrNull()
    val likedTracks = remember(tracks, likedIds) { tracks.filter { it.id in likedIds } }
    val offlineTracks = remember(tracks) { tracks.filter { it.isOfflineAvailable } }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(SonoraColors.Linen),
        contentPadding = PaddingValues(bottom = 22.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Brand Header + Dark/Light + Refresh + Filter Pills
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onOpenEqualizer() }
                            .padding(end = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SymphoniaBrandMark(size = 32.dp)
                        Text(
                            text = stringResource(id = R.string.app_name),
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.5).sp,
                            color = SonoraColors.DeepInk
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(SonoraColors.CardCream)
                                .border(1.dp, SonoraColors.LineWarm, CircleShape)
                                .clickable { onToggleDarkMode() },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (darkMode) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                                contentDescription = if (darkMode) "Mode Terang" else "Mode Gelap",
                                tint = SonoraColors.DeepInk,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(SonoraColors.CardCream)
                                .border(1.dp, SonoraColors.LineWarm, CircleShape)
                                .clickable { onRefreshStreams() },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Rounded.Refresh,
                                contentDescription = "Muat ulang stream",
                                tint = SonoraColors.DeepInk,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HomeChip.entries.forEach { chip ->
                        val active = selectedChip == chip
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(99.dp))
                                .background(if (active) SonoraColors.VelvetInk else SonoraColors.CardCream)
                                .border(
                                    width = 1.dp,
                                    color = if (active) SonoraColors.VelvetInk else SonoraColors.LineWarm,
                                    shape = RoundedCornerShape(99.dp)
                                )
                                .clickable {
                                    selectedChip = chip
                                    if ((chip == HomeChip.OFFLINE) != offlineOnlyMode) {
                                        onToggleOfflineOnly()
                                    }
                                }
                                .padding(horizontal = 15.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = chip.label,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (active) SonoraColors.CardCream else SonoraColors.StoneMuted,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // Lavender Hero Card
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(SonoraColors.LavenderBg)
                    .clickable(enabled = heroTrack != null) {
                        heroTrack?.let { onPlayTrack(it, displayTracks.ifEmpty { listOf(it) }) }
                    }
            ) {
                Canvas(modifier = Modifier.matchParentSize()) {
                    drawCircle(
                        color = SonoraColors.DecorativeCircle,
                        radius = size.height * 0.85f,
                        center = Offset(size.width * 0.92f, size.height * 0.14f)
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(99.dp))
                                .background(SonoraColors.CardCream.copy(alpha = 0.86f))
                                .padding(horizontal = 9.dp, vertical = 3.5.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(if (heroTrack?.isOfflineAvailable == true) SonoraColors.SageDot else SonoraColors.Clay)
                                )
                                Text(
                                    text = when {
                                        heroTrack == null -> "SIAP MEMUTAR"
                                        heroTrack.isOfflineAvailable -> "OFFLINE SIAP"
                                        else -> "STREAMING"
                                    },
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.6.sp,
                                    color = SonoraColors.LavenderInk
                                )
                            }
                        }

                        Text(
                            text = heroTrack?.title ?: "Mulai Jelajahi Musik",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.3).sp,
                            color = SonoraColors.DeepInk,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            lineHeight = 22.sp
                        )
                        Text(
                            text = if (heroTrack != null) {
                                "${heroTrack.artist} · ${heroTrack.bitDepth}-bit/${heroTrack.sampleRateHz / 1000} kHz"
                            } else {
                                "Cari lagu di menu Cari atau pindai file lokal HP"
                            },
                            fontSize = 11.5.sp,
                            color = SonoraColors.LavenderInk.copy(alpha = 0.78f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        if (heroTrack != null) {
                            Box(
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .clip(RoundedCornerShape(99.dp))
                                    .background(SonoraColors.VelvetInk)
                                    .clickable { onPlayTrack(heroTrack, displayTracks.ifEmpty { listOf(heroTrack) }) }
                                    .padding(horizontal = 16.dp, vertical = 7.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isPlaying && currentTrack?.id == heroTrack.id) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        contentDescription = null,
                                        tint = SonoraColors.CardCream,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = if (isPlaying && currentTrack?.id == heroTrack.id) "Jeda" else "Putar",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = SonoraColors.CardCream
                                    )
                                }
                            }
                        }
                    }

                    if (heroTrack != null) {
                        StudioCoverArt(
                            track = heroTrack,
                            size = 92.dp,
                            cornerRadius = 18.dp
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(86.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(SonoraColors.CardCream.copy(alpha = 0.72f)),
                            contentAlignment = Alignment.Center
                        ) {
                            SymphoniaBrandMark(size = 44.dp)
                        }
                    }
                }
            }
        }

        // 2-Column Rose & Sage Quick Cards
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(18.dp))
                            .background(SonoraColors.RoseBg)
                            .clickable {
                                val target = likedTracks.ifEmpty { displayTracks }
                                target.firstOrNull()?.let { onPlayTrack(it, target) }
                            }
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(SonoraColors.CardCream.copy(alpha = 0.8f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Rounded.Favorite,
                                contentDescription = null,
                                tint = SonoraColors.Clay,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Disukai",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = SonoraColors.RoseInk,
                                maxLines = 1
                            )
                            Text(
                                text = "${likedTracks.size} lagu",
                                fontSize = 11.sp,
                                color = SonoraColors.RoseInk.copy(alpha = 0.72f)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(18.dp))
                            .background(SonoraColors.SageBg)
                            .clickable {
                                val target = offlineTracks.ifEmpty { displayTracks }
                                target.firstOrNull()?.let { onPlayTrack(it, target) }
                            }
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(SonoraColors.CardCream.copy(alpha = 0.8f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Rounded.DownloadDone,
                                contentDescription = null,
                                tint = SonoraColors.SageDot,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Offline",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = SonoraColors.SageInk,
                                maxLines = 1
                            )
                            Text(
                                text = "${offlineTracks.size} tersimpan",
                                fontSize = 11.sp,
                                color = SonoraColors.SageInk.copy(alpha = 0.72f)
                            )
                        }
                    }
                }

                // User playlists compact row (only shown when user has created playlists)
                if (playlists.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(playlists.take(8), key = { "hp_${it.id}" }) { pl ->
                            val plCount = playlistTracks[pl.id]?.size ?: pl.trackIds.size
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(SonoraColors.CardCream)
                                    .border(1.dp, SonoraColors.LineWarm, RoundedCornerShape(14.dp))
                                    .clickable { onOpenPlaylist(pl.id) }
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Rounded.QueueMusic,
                                    contentDescription = null,
                                    tint = SonoraColors.Clay,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "${pl.name} · $plCount",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = SonoraColors.DeepInk,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }

        // Sky Hardware Output Pill
        item {
            HardwareCompactPill(
                status = deviceStatus,
                onRefresh = onRefreshHardware,
                onToggleCarMode = onToggleCarMode,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }

        // Horizontal Album Shelf
        if (displayTracks.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (selectedChip == HomeChip.OFFLINE) "Siap Putar Offline" else "Pilihan Untukmu",
                            style = MaterialTheme.typography.headlineMedium,
                            color = SonoraColors.DeepInk
                        )
                        Text(
                            text = "Bebas Iklan",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = SonoraColors.StoneMuted
                        )
                    }

                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(displayTracks.take(12), key = { "shelf_${it.id}" }) { track ->
                            Column(
                                modifier = Modifier
                                    .width(126.dp)
                                    .clickable { onPlayTrack(track, displayTracks) },
                                verticalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                StudioCoverArt(track = track, size = 126.dp, cornerRadius = 16.dp)
                                Column(verticalArrangement = Arrangement.spacedBy(1.5.dp)) {
                                    Text(
                                        text = track.title,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (currentTrack?.id == track.id) SonoraColors.Clay else SonoraColors.DeepInk,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = track.artist,
                                        fontSize = 11.sp,
                                        color = SonoraColors.StoneMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Tracklist Header
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Putar Cepat",
                    style = MaterialTheme.typography.headlineMedium,
                    color = SonoraColors.DeepInk
                )
                Text(
                    text = if (displayTracks.isEmpty()) "Kosong" else "${displayTracks.size} lagu",
                    fontSize = 11.sp,
                    color = SonoraColors.StoneMuted
                )
            }
        }

        if (displayTracks.isEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(SonoraColors.CardCream)
                        .border(1.dp, SonoraColors.LineWarm, RoundedCornerShape(20.dp))
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = if (selectedChip == HomeChip.OFFLINE) "Belum ada lagu offline" else "Belum ada lagu di katalog",
                        style = MaterialTheme.typography.titleMedium,
                        color = SonoraColors.DeepInk
                    )
                    Text(
                        text = "Buka tab Cari untuk streaming bebas iklan atau pindai file musik dari penyimpanan HP.",
                        fontSize = 12.sp,
                        color = SonoraColors.StoneMuted
                    )
                }
            }
        } else {
            items(displayTracks, key = { "list_${it.id}" }) { track ->
                Box(modifier = Modifier.padding(horizontal = 10.dp)) {
                    TrackListItem(
                        track = track,
                        isActive = currentTrack?.id == track.id,
                        isPlaying = isPlaying,
                        isLiked = track.id in likedIds,
                        downloadProgress = downloadProgress[track.id],
                        onPlay = { onPlayTrack(track, displayTracks) },
                        onToggleLike = { onToggleLike(track.id) },
                        onDownloadOffline = { onDownloadOffline(track) },
                        onRemoveOffline = { onRemoveOffline(track) }
                    )
                }
            }
        }
    }
}

private data class PastelTileStyle(
    val bg: Color,
    val ink: Color
)

@Composable
fun SearchScreen(
    searchResults: List<Track>,
    allTracks: List<Track>,
    currentTrack: Track?,
    isPlaying: Boolean,
    likedIds: Set<String>,
    downloadProgress: Map<String, Float>,
    isSearching: Boolean,
    searchHistory: List<String> = emptyList(),
    moodCategories: List<SearchCategory> = emptyList(),
    onRefreshDiscovery: () -> Unit = {},
    onOpenMood: (SearchCategory) -> Unit = {},
    onRemoveHistory: (String) -> Unit = {},
    onClearHistory: () -> Unit = {},
    onSearch: (String, String?, Boolean) -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onToggleLike: (String) -> Unit,
    onDownloadOffline: (Track) -> Unit,
    onDownloadAll: (List<Track>) -> Unit = {},
    onRemoveOffline: (Track) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var activeCategoryTitle by remember { mutableStateOf<String?>(null) }
    var searchSourceFilter by remember { mutableStateOf("ALL") }

    LaunchedEffect(Unit) {
        onRefreshDiscovery()
    }

    val pastelCycle = remember {
        listOf(
            PastelTileStyle(SonoraColors.SkyBg, SonoraColors.SkyInk),
            PastelTileStyle(SonoraColors.PeachBg, SonoraColors.PeachInk),
            PastelTileStyle(SonoraColors.RoseBg, SonoraColors.RoseInk),
            PastelTileStyle(SonoraColors.LavenderBg, SonoraColors.LavenderInk),
            PastelTileStyle(SonoraColors.ButterBg, SonoraColors.ButterInk),
            PastelTileStyle(SonoraColors.SageBg, SonoraColors.SageInk)
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(SonoraColors.Linen),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header + Sage "Tanpa Iklan" Pill
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Cari",
                    style = MaterialTheme.typography.headlineLarge,
                    color = SonoraColors.DeepInk
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(99.dp))
                        .background(SonoraColors.SageBg)
                        .padding(horizontal = 11.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = "Tanpa Iklan",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = SonoraColors.SageInk
                    )
                }
            }
        }

        // Soft Cream Search Pill
        item {
            OutlinedTextField(
                value = query,
                onValueChange = {
                    query = it
                    activeCategoryTitle = null
                    onSearch(it, null, false)
                },
                placeholder = {
                    Text(
                        "Artis, lagu, atau genre...",
                        color = SonoraColors.StoneDim,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Normal
                    )
                },
                leadingIcon = {
                    Icon(
                        Icons.Rounded.Search,
                        contentDescription = null,
                        tint = SonoraColors.StoneMuted,
                        modifier = Modifier.size(20.dp)
                    )
                },
                trailingIcon = {
                    if (query.isNotEmpty() || activeCategoryTitle != null) {
                        IconButton(onClick = {
                            query = ""
                            activeCategoryTitle = null
                            onSearch("", null, false)
                        }) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = "Hapus",
                                tint = SonoraColors.StoneMuted,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        if (query.isNotBlank()) {
                            activeCategoryTitle = null
                            onSearch(query, null, true)
                        }
                    }
                ),
                shape = RoundedCornerShape(99.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = SonoraColors.CardCream,
                    unfocusedContainerColor = SonoraColors.CardCream,
                    focusedBorderColor = SonoraColors.Clay.copy(alpha = 0.6f),
                    unfocusedBorderColor = SonoraColors.LineWarm,
                    focusedTextColor = SonoraColors.DeepInk,
                    unfocusedTextColor = SonoraColors.DeepInk,
                    cursorColor = SonoraColors.VelvetInk
                ),
                modifier = Modifier.fillMaxWidth()
            )
        }

        // Source Filter Chips
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    "ALL" to "Semua",
                    "AUDIUS" to "Audius",
                    "YOUTUBE" to "YouTube"
                ).forEach { (key, label) ->
                    val selected = searchSourceFilter == key
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(99.dp))
                            .background(if (selected) SonoraColors.VelvetInk else SonoraColors.CardCream)
                            .border(
                                width = 1.dp,
                                color = if (selected) SonoraColors.VelvetInk else SonoraColors.LineWarm,
                                shape = RoundedCornerShape(99.dp)
                            )
                            .clickable { searchSourceFilter = key }
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = label,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (selected) SonoraColors.CardCream else SonoraColors.StoneMuted
                        )
                    }
                }
            }
        }

        if (query.isBlank() && activeCategoryTitle == null) {
            // 30-day Search History Section
            if (searchHistory.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Riwayat Pencarian (30 hari)",
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = SonoraColors.DeepInk
                            )
                            Text(
                                text = "Hapus Semua",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = SonoraColors.Clay,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onClearHistory() }
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            searchHistory.forEach { item ->
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(99.dp))
                                        .background(SonoraColors.CardCream)
                                        .border(1.dp, SonoraColors.LineWarm, RoundedCornerShape(99.dp))
                                        .clickable {
                                            query = item
                                            activeCategoryTitle = null
                                            onSearch(item, null, true)
                                        }
                                        .padding(start = 10.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.History,
                                        contentDescription = null,
                                        tint = SonoraColors.StoneMuted,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = item,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = SonoraColors.DeepInk,
                                        maxLines = 1
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(20.dp)
                                            .clip(CircleShape)
                                            .clickable { onRemoveHistory(item) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Rounded.Close,
                                            contentDescription = "Hapus riwayat",
                                            tint = SonoraColors.StoneDim,
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Scraped YouTube Music Mood/Genre/Chart Discovery Grid
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Jelajahi Suasana",
                        style = MaterialTheme.typography.headlineMedium,
                        color = SonoraColors.DeepInk
                    )
                    Text(
                        text = "${moodCategories.size} kategori",
                        fontSize = 11.sp,
                        color = SonoraColors.StoneMuted
                    )
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    moodCategories.chunked(2).forEachIndexed { rowIdx, pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            pair.forEachIndexed { colIdx, cat ->
                                val style = pastelCycle[(rowIdx * 2 + colIdx) % pastelCycle.size]
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(86.dp)
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(style.bg)
                                        .clickable {
                                            activeCategoryTitle = cat.title
                                            onOpenMood(cat)
                                        }
                                ) {
                                    Canvas(modifier = Modifier.matchParentSize()) {
                                        drawCircle(
                                            color = SonoraColors.DecorativeCircle,
                                            radius = size.height * 0.56f,
                                            center = Offset(size.width * 0.88f, size.height * 0.90f)
                                        )
                                    }
                                    Column(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = cat.subtitle.ifBlank { "Eksplorasi" },
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = style.ink.copy(alpha = 0.68f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = cat.title,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = style.ink,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            lineHeight = 18.sp
                                        )
                                    }
                                }
                            }
                            if (pair.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        } else {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = activeCategoryTitle ?: "Hasil \"$query\"",
                        style = MaterialTheme.typography.titleMedium,
                        color = SonoraColors.DeepInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (isSearching) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                color = SonoraColors.Clay,
                                strokeWidth = 2.dp
                            )
                        }
                        if (searchResults.any { !it.isOfflineAvailable }) {
                            TextButton(onClick = { onDownloadAll(searchResults) }) {
                                Text(
                                    "Unduh Semua",
                                    color = SonoraColors.Clay,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }

            val baseList = searchResults.ifEmpty {
                if (query.isNotBlank()) allTracks.filter { it.title.contains(query, true) || it.artist.contains(query, true) }
                else emptyList()
            }
            val listToShow = when (searchSourceFilter) {
                "AUDIUS" -> baseList.filter { it.sourceType == TrackSourceType.AUDIUS_STREAM }
                "YOUTUBE" -> baseList.filter { it.sourceType == TrackSourceType.PIPED_STREAM }
                else -> baseList
            }

            if (listToShow.isEmpty() && !isSearching) {
                item {
                    Text(
                        text = "Belum ditemukan hasil. Coba kata kunci lain atau ubah filter sumber.",
                        fontSize = 13.sp,
                        color = SonoraColors.StoneMuted
                    )
                }
            } else {
                items(listToShow, key = { "sr_${it.id}" }) { track ->
                    TrackListItem(
                        track = track,
                        isActive = currentTrack?.id == track.id,
                        isPlaying = isPlaying,
                        isLiked = track.id in likedIds,
                        downloadProgress = downloadProgress[track.id],
                        onPlay = { onPlayTrack(track, listToShow) },
                        onToggleLike = { onToggleLike(track.id) },
                        onDownloadOffline = { onDownloadOffline(track) },
                        onRemoveOffline = { onRemoveOffline(track) }
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}

@Composable
fun LibraryScreen(
    tracks: List<Track>,
    playlists: List<Playlist>,
    currentTrack: Track?,
    isPlaying: Boolean,
    likedIds: Set<String>,
    downloadProgress: Map<String, Float>,
    onScanLocalAudio: () -> Unit,
    onCreatePlaylist: (String, String) -> Unit,
    onOpenStreamSources: () -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onShufflePlay: (List<Track>) -> Unit = {},
    onToggleLike: (String) -> Unit,
    onDownloadOffline: (Track) -> Unit,
    onRemoveOffline: (Track) -> Unit,
    playlistTracks: Map<String, List<Track>> = emptyMap(),
    initialPlaylistId: String? = null,
    onInitialPlaylistConsumed: () -> Unit = {},
    downloadQuality: String = "256",
    streamQuality: String = "auto",
    downloadWifiOnly: Boolean = false,
    onSetDownloadQuality: (String) -> Unit = {},
    onSetStreamQuality: (String) -> Unit = {},
    onSetDownloadWifiOnly: (Boolean) -> Unit = {},
    darkMode: Boolean = false,
    onSetDarkMode: (Boolean) -> Unit = {}
) {
    var filter by remember { mutableStateOf(LibraryFilter.ALL) }
    var showCreatePlaylist by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var openedPlaylistId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(initialPlaylistId) {
        if (initialPlaylistId != null) {
            openedPlaylistId = initialPlaylistId
            onInitialPlaylistConsumed()
        }
    }

    BackHandler(enabled = openedPlaylistId != null) { openedPlaylistId = null }

    val openedPlaylist = playlists.firstOrNull { it.id == openedPlaylistId }
    if (openedPlaylist != null) {
        val plTracks = playlistTracks[openedPlaylist.id]
            ?: openedPlaylist.trackIds.mapNotNull { id -> tracks.firstOrNull { it.id == id } }
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(SonoraColors.Linen),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { openedPlaylistId = null }) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Kembali",
                            tint = SonoraColors.DeepInk
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = openedPlaylist.name,
                            style = MaterialTheme.typography.headlineMedium,
                            color = SonoraColors.DeepInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text("${plTracks.size} lagu", fontSize = 12.sp, color = SonoraColors.StoneMuted)
                    }
                    if (plTracks.isNotEmpty()) {
                        IconButton(onClick = { onShufflePlay(plTracks) }) {
                            Icon(
                                Icons.Rounded.Shuffle,
                                contentDescription = "Acak playlist",
                                tint = SonoraColors.Clay
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(SonoraColors.VelvetInk)
                                .clickable { onPlayTrack(plTracks.first(), plTracks) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Rounded.PlayArrow,
                                contentDescription = "Putar semua",
                                tint = SonoraColors.CardCream
                            )
                        }
                    }
                }
            }
            if (plTracks.isEmpty()) {
                item {
                    Text(
                        text = "Belum ada lagu di playlist ini. Tambahkan dari menu ··· di Now Playing.",
                        fontSize = 13.sp,
                        color = SonoraColors.StoneMuted
                    )
                }
            } else {
                items(plTracks, key = { "pld_${it.id}" }) { track ->
                    TrackListItem(
                        track = track,
                        isActive = currentTrack?.id == track.id,
                        isPlaying = isPlaying,
                        isLiked = track.id in likedIds,
                        downloadProgress = downloadProgress[track.id],
                        onPlay = { onPlayTrack(track, plTracks) },
                        onToggleLike = { onToggleLike(track.id) },
                        onDownloadOffline = { onDownloadOffline(track) },
                        onRemoveOffline = { onRemoveOffline(track) }
                    )
                }
            }
            item { Spacer(modifier = Modifier.height(14.dp)) }
        }
        return
    }

    val filteredTracks = remember(tracks, filter, likedIds) {
        tracks.filter { track ->
            when (filter) {
                LibraryFilter.ALL -> true
                LibraryFilter.OFFLINE -> track.isOfflineAvailable
                LibraryFilter.LOCAL -> track.sourceType == TrackSourceType.LOCAL
                LibraryFilter.STREAMING -> track.sourceType in setOf(
                    TrackSourceType.AUDIUS_STREAM,
                    TrackSourceType.PIPED_STREAM,
                    TrackSourceType.NAVIDROME,
                    TrackSourceType.CUSTOM_STREAM
                )
                LibraryFilter.LIKED -> track.id in likedIds
            }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(SonoraColors.Linen),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Koleksi",
                    style = MaterialTheme.typography.headlineLarge,
                    color = SonoraColors.DeepInk
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(onClick = { showSettings = true }) {
                        Icon(Icons.Rounded.Settings, contentDescription = "Pengaturan", tint = SonoraColors.DeepInk)
                    }
                    IconButton(onClick = onOpenStreamSources) {
                        Icon(Icons.Rounded.Tune, contentDescription = "Sumber Stream", tint = SonoraColors.DeepInk)
                    }
                    IconButton(onClick = onScanLocalAudio) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = "Pindai HP", tint = SonoraColors.DeepInk)
                    }
                    IconButton(onClick = { showCreatePlaylist = true }) {
                        Icon(Icons.Rounded.Add, contentDescription = "Buat Playlist", tint = SonoraColors.DeepInk)
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val chips = listOf(
                    LibraryFilter.ALL to "Semua",
                    LibraryFilter.OFFLINE to "Offline",
                    LibraryFilter.LOCAL to "Lokal HP",
                    LibraryFilter.STREAMING to "Stream",
                    LibraryFilter.LIKED to "Disukai"
                )
                chips.forEach { (f, label) ->
                    val selected = filter == f
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(99.dp))
                            .background(if (selected) SonoraColors.VelvetInk else SonoraColors.CardCream)
                            .border(
                                width = 1.dp,
                                color = if (selected) SonoraColors.VelvetInk else SonoraColors.LineWarm,
                                shape = RoundedCornerShape(99.dp)
                            )
                            .clickable { filter = f }
                            .padding(horizontal = 14.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = label,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (selected) SonoraColors.CardCream else SonoraColors.StoneMuted
                        )
                    }
                }
            }
        }

        // Pengaturan Audio Card
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(SonoraColors.CardCream)
                    .border(1.dp, SonoraColors.LineWarm, RoundedCornerShape(18.dp))
                    .clickable { showSettings = true }
                    .padding(horizontal = 13.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(SonoraColors.ButterBg),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.Settings,
                        contentDescription = null,
                        tint = SonoraColors.ButterInk,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.size(11.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Pengaturan Audio",
                        color = SonoraColors.DeepInk,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    val dq = if (downloadQuality == "max") "Maks" else "${downloadQuality}k"
                    val sq = when (streamQuality) {
                        "auto" -> "Auto"
                        "max" -> "Maks"
                        else -> "${streamQuality}k"
                    }
                    Text(
                        text = "Download $dq • Stream $sq • ${if (downloadWifiOnly) "Wi-Fi only" else "Wi-Fi + Data"}",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        color = SonoraColors.StoneMuted
                    )
                }
                Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = SonoraColors.StoneDim)
            }
        }

        if (playlists.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "PLAYLIST (${playlists.size})",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.5.sp,
                        letterSpacing = 0.9.sp,
                        color = SonoraColors.StoneMuted
                    )
                    playlists.forEach { pl ->
                        val plTracks = playlistTracks[pl.id]
                            ?: pl.trackIds.mapNotNull { id -> tracks.firstOrNull { it.id == id } }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(SonoraColors.CardCream)
                                .border(1.dp, SonoraColors.LineWarm, RoundedCornerShape(16.dp))
                                .clickable { openedPlaylistId = pl.id }
                                .padding(horizontal = 13.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(SonoraColors.LavenderBg),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Rounded.QueueMusic,
                                    contentDescription = null,
                                    tint = SonoraColors.LavenderInk,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.size(11.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = pl.name,
                                    color = SonoraColors.DeepInk,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${plTracks.size} lagu",
                                    fontSize = 11.sp,
                                    color = SonoraColors.StoneMuted
                                )
                            }
                            Icon(
                                Icons.Rounded.PlayArrow,
                                contentDescription = "Putar playlist",
                                tint = SonoraColors.DeepInk
                            )
                        }
                    }
                }
            }
        }

        if (filteredTracks.isEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(SonoraColors.CardCream)
                        .border(1.dp, SonoraColors.LineWarm, RoundedCornerShape(20.dp))
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "Belum ada lagu di kategori ini",
                        style = MaterialTheme.typography.titleMedium,
                        color = SonoraColors.DeepInk
                    )
                    Text(
                        text = "Tekan ikon folder di pojok kanan atas untuk memindai file FLAC/WAV/MP3 di HP.",
                        fontSize = 12.sp,
                        color = SonoraColors.StoneMuted
                    )
                }
            }
        } else {
            items(filteredTracks, key = { "lib_${it.id}" }) { track ->
                TrackListItem(
                    track = track,
                    isActive = currentTrack?.id == track.id,
                    isPlaying = isPlaying,
                    isLiked = track.id in likedIds,
                    downloadProgress = downloadProgress[track.id],
                    onPlay = { onPlayTrack(track, filteredTracks) },
                    onToggleLike = { onToggleLike(track.id) },
                    onDownloadOffline = { onDownloadOffline(track) },
                    onRemoveOffline = { onRemoveOffline(track) }
                )
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }

    if (showCreatePlaylist) {
        var name by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        val fieldColors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = SonoraColors.Clay,
            unfocusedBorderColor = SonoraColors.LineWarm,
            focusedTextColor = SonoraColors.DeepInk,
            unfocusedTextColor = SonoraColors.DeepInk,
            focusedLabelColor = SonoraColors.Clay,
            unfocusedLabelColor = SonoraColors.StoneMuted,
            cursorColor = SonoraColors.VelvetInk
        )
        AlertDialog(
            onDismissRequest = { showCreatePlaylist = false },
            containerColor = SonoraColors.CardCream,
            title = { Text("Buat Playlist Baru", color = SonoraColors.DeepInk, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Nama Playlist") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = fieldColors
                    )
                    OutlinedTextField(
                        value = desc,
                        onValueChange = { desc = it },
                        label = { Text("Deskripsi") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = fieldColors
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (name.isNotBlank()) {
                            onCreatePlaylist(name, desc)
                            showCreatePlaylist = false
                        }
                    },
                    shape = RoundedCornerShape(99.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SonoraColors.VelvetInk,
                        contentColor = SonoraColors.CardCream
                    )
                ) {
                    Text("Simpan", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreatePlaylist = false }) {
                    Text("Batal", color = SonoraColors.StoneMuted)
                }
            }
        )
    }

    if (showSettings) {
        AlertDialog(
            onDismissRequest = { showSettings = false },
            containerColor = SonoraColors.CardCream,
            title = { Text("Pengaturan Audio", color = SonoraColors.DeepInk, fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Kualitas Download", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = SonoraColors.DeepInk)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("128" to "128k", "192" to "192k", "256" to "256k", "max" to "Maks").forEach { (key, label) ->
                            val sel = downloadQuality == key
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(99.dp))
                                    .background(if (sel) SonoraColors.VelvetInk else SonoraColors.Linen)
                                    .border(1.dp, if (sel) SonoraColors.VelvetInk else SonoraColors.LineWarm, RoundedCornerShape(99.dp))
                                    .clickable { onSetDownloadQuality(key) }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    label,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (sel) SonoraColors.CardCream else SonoraColors.StoneMuted
                                )
                            }
                        }
                    }

                    Text("Kualitas Streaming", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = SonoraColors.DeepInk)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("auto" to "Auto", "64" to "64k", "128" to "128k", "256" to "256k", "max" to "Maks").forEach { (key, label) ->
                            val sel = streamQuality == key
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(99.dp))
                                    .background(if (sel) SonoraColors.VelvetInk else SonoraColors.Linen)
                                    .border(1.dp, if (sel) SonoraColors.VelvetInk else SonoraColors.LineWarm, RoundedCornerShape(99.dp))
                                    .clickable { onSetStreamQuality(key) }
                                    .padding(horizontal = 9.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    label,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (sel) SonoraColors.CardCream else SonoraColors.StoneMuted
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Mode Gelap",
                            fontSize = 13.sp,
                            color = SonoraColors.DeepInk,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = darkMode,
                            onCheckedChange = { onSetDarkMode(it) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = SonoraColors.CardCream,
                                checkedTrackColor = SonoraColors.VelvetInk,
                                uncheckedThumbColor = if (SonoraColors.isDark) SonoraColors.StoneMuted else SonoraColors.CardCream,
                                uncheckedTrackColor = SonoraColors.LineWarm
                            )
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Download hanya via Wi-Fi",
                            fontSize = 13.sp,
                            color = SonoraColors.DeepInk,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = downloadWifiOnly,
                            onCheckedChange = { onSetDownloadWifiOnly(it) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = SonoraColors.CardCream,
                                checkedTrackColor = SonoraColors.VelvetInk,
                                uncheckedThumbColor = if (SonoraColors.isDark) SonoraColors.StoneMuted else SonoraColors.CardCream,
                                uncheckedTrackColor = SonoraColors.LineWarm
                            )
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSettings = false }) {
                    Text("Tutup", color = SonoraColors.VelvetInk, fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }
}
