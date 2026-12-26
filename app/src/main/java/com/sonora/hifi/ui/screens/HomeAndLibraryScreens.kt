package com.sonora.hifi.ui.screens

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sonora.hifi.model.AudioDeviceStatus
import com.sonora.hifi.model.Playlist
import com.sonora.hifi.model.Track
import com.sonora.hifi.model.TrackSourceType
import com.sonora.hifi.ui.LibraryFilter
import com.sonora.hifi.ui.components.HardwareTelemetryCard
import com.sonora.hifi.ui.components.HiResBadge
import com.sonora.hifi.ui.components.StudioCoverArt
import com.sonora.hifi.ui.components.TrackListItem
import com.sonora.hifi.ui.theme.SonoraColors

@Composable
fun HomeScreen(
    tracks: List<Track>,
    playlists: List<Playlist>,
    currentTrack: Track?,
    isPlaying: Boolean,
    likedIds: Set<String>,
    downloadProgress: Map<String, Float>,
    deviceStatus: AudioDeviceStatus,
    offlineOnlyMode: Boolean,
    onToggleOfflineOnly: () -> Unit,
    onRefreshHardware: () -> Unit,
    onToggleCarMode: () -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onToggleLike: (String) -> Unit,
    onDownloadOffline: (Track) -> Unit,
    onRemoveOffline: (Track) -> Unit,
    onOpenEqualizer: () -> Unit
) {
    val displayTracks = remember(tracks, offlineOnlyMode) {
        if (offlineOnlyMode) tracks.filter { it.isOfflineAvailable } else tracks
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // Editorial Top Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "SONORA HI-FI STUDIO",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = SonoraColors.SignalCoral,
                        letterSpacing = 1.4.sp
                    )
                    Text(
                        text = "Selamat Mendengarkan",
                        style = MaterialTheme.typography.headlineLarge,
                        color = SonoraColors.Alabaster
                    )
                }

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(
                            if (offlineOnlyMode) SonoraColors.HardwareLive.copy(alpha = 0.16f)
                            else SonoraColors.SurfaceElevated
                        )
                        .border(
                            1.dp,
                            if (offlineOnlyMode) SonoraColors.HardwareLive.copy(alpha = 0.45f)
                            else SonoraColors.Hairline,
                            RoundedCornerShape(20.dp)
                        )
                        .clickable { onToggleOfflineOnly() }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = if (offlineOnlyMode) Icons.Rounded.CloudOff else Icons.Rounded.Wifi,
                        contentDescription = null,
                        tint = if (offlineOnlyMode) SonoraColors.HardwareLive else SonoraColors.StoneMuted,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = if (offlineOnlyMode) "Offline" else "Online+Offline",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (offlineOnlyMode) SonoraColors.HardwareLive else SonoraColors.Alabaster
                    )
                }
            }
        }

        // Live Hardware Detection Card (Apple AirPods / EarPods / Car / USB DAC)
        item {
            HardwareTelemetryCard(
                status = deviceStatus,
                onRefresh = onRefreshHardware,
                onToggleCarMode = onToggleCarMode
            )
        }

        // Studio Releases Carousel
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Master & Playlist",
                        style = MaterialTheme.typography.headlineMedium,
                        color = SonoraColors.Alabaster
                    )
                    Text(
                        text = "Atur EQ →",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = SonoraColors.SignalCoral,
                        modifier = Modifier.clickable { onOpenEqualizer() }
                    )
                }

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(playlists, key = { it.id }) { pl ->
                        val firstTrack = pl.trackIds.firstOrNull()?.let { id ->
                            tracks.find { it.id == id }
                        } ?: displayTracks.firstOrNull()
                        val plTracks = pl.trackIds.mapNotNull { id -> tracks.find { it.id == id } }

                        Column(
                            modifier = Modifier
                                .width(156.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(SonoraColors.SurfaceDark)
                                .border(1.dp, SonoraColors.Hairline, RoundedCornerShape(12.dp))
                                .clickable {
                                    if (firstTrack != null) {
                                        onPlayTrack(firstTrack, plTracks.ifEmpty { displayTracks })
                                    }
                                }
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box {
                                if (firstTrack != null) {
                                    StudioCoverArt(track = firstTrack, size = 136.dp, cornerRadius = 8.dp)
                                }
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(6.dp)
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(SonoraColors.SignalCoral),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Rounded.PlayArrow,
                                        contentDescription = "Putar",
                                        tint = SonoraColors.Obsidian,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Text(
                                text = pl.name,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = SonoraColors.Alabaster,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${pl.trackIds.size} trek",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                color = SonoraColors.StoneMuted
                            )
                        }
                    }
                }
            }
        }

        // Tracks Section
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (offlineOnlyMode) "Tersedia Offline" else "Katalog Hi-Res & Lokal",
                    style = MaterialTheme.typography.headlineMedium,
                    color = SonoraColors.Alabaster
                )
                HiResBadge(text = "${displayTracks.size} TREK", isHiRes = true)
            }
        }

        items(displayTracks, key = { it.id }) { track ->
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

        item { Spacer(modifier = Modifier.height(16.dp)) }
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
    onPlayTrack: (Track, List<Track>) -> Unit,
    onToggleLike: (String) -> Unit,
    onDownloadOffline: (Track) -> Unit,
    onRemoveOffline: (Track) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(LibraryFilter.ALL) }
    var showCreatePlaylist by remember { mutableStateOf(false) }

    val filteredTracks = remember(tracks, searchQuery, filter, likedIds) {
        tracks.filter { track ->
            val matchesFilter = when (filter) {
                LibraryFilter.ALL -> true
                LibraryFilter.OFFLINE -> track.isOfflineAvailable
                LibraryFilter.LOCAL -> track.sourceType == TrackSourceType.LOCAL
                LibraryFilter.STREAMING -> track.sourceType == TrackSourceType.NAVIDROME || track.sourceType == TrackSourceType.CUSTOM_STREAM
                LibraryFilter.LIKED -> track.id in likedIds
            }
            val q = searchQuery.trim()
            val matchesQuery = q.isEmpty() ||
                track.title.contains(q, ignoreCase = true) ||
                track.artist.contains(q, ignoreCase = true) ||
                track.album.contains(q, ignoreCase = true) ||
                track.codec.contains(q, ignoreCase = true)
            matchesFilter && matchesQuery
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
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
                    text = "Koleksi & Offline",
                    style = MaterialTheme.typography.headlineLarge,
                    color = SonoraColors.Alabaster
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(SonoraColors.SurfaceElevated)
                            .border(1.dp, SonoraColors.Hairline, RoundedCornerShape(8.dp))
                            .clickable { onScanLocalAudio() }
                            .padding(horizontal = 10.dp, vertical = 7.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = SonoraColors.Alabaster, modifier = Modifier.size(15.dp))
                            Text("Pindai HP", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = SonoraColors.Alabaster)
                        }
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(SonoraColors.SignalCoral)
                            .clickable { showCreatePlaylist = true }
                            .padding(horizontal = 10.dp, vertical = 7.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(Icons.Rounded.Add, contentDescription = null, tint = SonoraColors.Obsidian, modifier = Modifier.size(15.dp))
                            Text("Playlist", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = SonoraColors.Obsidian)
                        }
                    }
                }
            }
        }

        // Search Box
        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Cari lagu, artis, FLAC, WAV...", color = SonoraColors.StoneMuted, fontSize = 13.sp) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = SonoraColors.StoneMuted) },
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = SonoraColors.SurfaceDark,
                    unfocusedContainerColor = SonoraColors.SurfaceDark,
                    focusedBorderColor = SonoraColors.SignalCoral,
                    unfocusedBorderColor = SonoraColors.Hairline,
                    focusedTextColor = SonoraColors.Alabaster,
                    unfocusedTextColor = SonoraColors.Alabaster
                ),
                modifier = Modifier.fillMaxWidth()
            )
        }

        // Filter Chips
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val chips = listOf(
                    LibraryFilter.ALL to "Semua",
                    LibraryFilter.OFFLINE to "Offline Siap",
                    LibraryFilter.LOCAL to "Lokal HP",
                    LibraryFilter.STREAMING to "Streaming",
                    LibraryFilter.LIKED to "Disukai"
                )
                chips.forEach { (f, label) ->
                    val selected = filter == f
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (selected) SonoraColors.Alabaster else SonoraColors.SurfaceDark)
                            .border(1.dp, if (selected) SonoraColors.Alabaster else SonoraColors.Hairline, RoundedCornerShape(8.dp))
                            .clickable { filter = f }
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = label,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (selected) SonoraColors.Obsidian else SonoraColors.StoneMuted
                        )
                    }
                }
            }
        }

        // Empty state hint for Local scan
        if (filteredTracks.isEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(SonoraColors.SurfaceDark)
                        .border(1.dp, SonoraColors.Hairline, RoundedCornerShape(12.dp))
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = if (filter == LibraryFilter.LOCAL) "Belum ada file musik lokal terbaca" else "Tidak ada lagu di filter ini",
                        style = MaterialTheme.typography.titleMedium,
                        color = SonoraColors.Alabaster
                    )
                    Text(
                        text = "Tekan tombol \"Pindai HP\" untuk membaca file FLAC, WAV, ALAC, atau MP3 dari penyimpanan internal.",
                        fontSize = 12.sp,
                        color = SonoraColors.StoneMuted
                    )
                }
            }
        } else {
            items(filteredTracks, key = { it.id }) { track ->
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

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }

    if (showCreatePlaylist) {
        var name by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreatePlaylist = false },
            containerColor = SonoraColors.SurfaceDark,
            title = { Text("Buat Playlist Baru", color = SonoraColors.Alabaster, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Nama Playlist") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = desc,
                        onValueChange = { desc = it },
                        label = { Text("Deskripsi") },
                        singleLine = true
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
                    colors = ButtonDefaults.buttonColors(containerColor = SonoraColors.SignalCoral, contentColor = SonoraColors.Obsidian)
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
}
