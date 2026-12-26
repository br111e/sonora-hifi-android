package com.sonora.hifi.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sonora.hifi.model.AudioDeviceStatus
import com.sonora.hifi.model.Playlist
import com.sonora.hifi.model.Track
import com.sonora.hifi.model.TrackSourceType
import com.sonora.hifi.ui.LibraryFilter
import com.sonora.hifi.ui.components.HardwareCompactPill
import com.sonora.hifi.ui.components.RemoteOrProceduralCover
import com.sonora.hifi.ui.components.StudioCoverArt
import com.sonora.hifi.ui.components.TrackListItem
import com.sonora.hifi.ui.theme.SonoraColors

private enum class HomeChip(val label: String) {
    ALL("Semua"),
    STREAM("Musik"),
    OFFLINE("Offline"),
    HIRES("Hi-Res")
}

private data class QuickPickItem(
    val playlistId: String?,
    val title: String,
    val cover: String?,
    val tracks: List<Track>
)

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
    onOpenEqualizer: () -> Unit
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

    val topGlowColor = Color(currentTrack?.accentHex ?: 0xFF1DB954L).copy(alpha = 0.24f)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to topGlowColor,
                        0.28f to SonoraColors.Obsidian,
                        1.0f to SonoraColors.Obsidian
                    )
                )
            ),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // Spotify-Style Top Filter Bar (Avatar + Single-line Chips + Refresh/EQ)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(SonoraColors.SignalCoral)
                        .clickable { onOpenEqualizer() },
                    contentAlignment = Alignment.Center
                ) {
                    Text("S", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, color = Color.Black)
                }

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HomeChip.entries.forEach { chip ->
                        val active = selectedChip == chip
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(if (active) SonoraColors.SignalCoral else SonoraColors.SurfaceElevated)
                                .clickable {
                                    selectedChip = chip
                                    if ((chip == HomeChip.OFFLINE) != offlineOnlyMode) {
                                        onToggleOfflineOnly()
                                    }
                                }
                                .padding(horizontal = 14.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = chip.label,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (active) Color.Black else SonoraColors.Alabaster,
                                maxLines = 1
                            )
                        }
                    }
                }

                IconButton(onClick = onRefreshStreams, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Muat ulang stream", tint = SonoraColors.StoneMuted, modifier = Modifier.size(19.dp))
                }
            }
        }

        // Spotify 2-Column Quick-Pick Grid (6 compact rounded tiles, no borders!)
        item {
            val quickPicks = remember(playlists, tracks, playlistTracks) {
                val items = mutableListOf<QuickPickItem>()
                val likedTracks = tracks.filter { it.id in likedIds }
                items += QuickPickItem(null, "Lagu Disukai", likedTracks.firstOrNull()?.coverUri, likedTracks.ifEmpty { tracks })
                playlists.take(8).forEach { pl ->
                    val plTracks = playlistTracks[pl.id]
                        ?: pl.trackIds.mapNotNull { id -> tracks.find { it.id == id } }
                    items += QuickPickItem(pl.id, pl.name, pl.coverUri ?: plTracks.firstOrNull()?.coverUri, plTracks)
                }
                items.take(6)
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                quickPicks.chunked(2).forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowItems.forEach { pick ->
                            val title = pick.title
                            val cover = pick.cover
                            val qTracks = pick.tracks
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(54.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(SonoraColors.SurfaceElevated)
                                    .clickable {
                                        val pid = pick.playlistId
                                        if (pid != null) onOpenPlaylist(pid)
                                        else qTracks.firstOrNull()?.let { onPlayTrack(it, qTracks) }
                                    },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RemoteOrProceduralCover(
                                    title = title,
                                    coverUri = cover,
                                    accentHex = if (title == "Lagu Disukai") 0xFF5038A0L else 0xFF1DB954L,
                                    secondaryHex = 0xFF282830L,
                                    size = 54.dp,
                                    cornerRadius = 0.dp
                                )
                                Text(
                                    text = title,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = SonoraColors.Alabaster,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    lineHeight = 15.sp,
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(horizontal = 10.dp)
                                )
                            }
                        }
                        if (rowItems.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        // Compact Hardware Output Pill (Apple AirPods / Car Audio / Speaker)
        item {
            HardwareCompactPill(
                status = deviceStatus,
                onRefresh = onRefreshHardware,
                onToggleCarMode = onToggleCarMode,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }

        // Horizontal Shelf: Trending Ad-Free Streams
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = if (selectedChip == HomeChip.OFFLINE) "Siap Putar Offline" else "Pilihan Untukmu (Bebas Iklan)",
                    style = MaterialTheme.typography.headlineMedium,
                    color = SonoraColors.Alabaster,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )

                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    items(displayTracks.take(12), key = { "shelf_${it.id}" }) { track ->
                        Column(
                            modifier = Modifier
                                .width(148.dp)
                                .clickable { onPlayTrack(track, displayTracks) },
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StudioCoverArt(track = track, size = 148.dp, cornerRadius = 8.dp)
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = track.title,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (currentTrack?.id == track.id) SonoraColors.SignalCoral else SonoraColors.Alabaster,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = track.artist,
                                    fontSize = 12.sp,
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

        // Tracklist: Stream & Offline
        item {
            Text(
                text = "Putar Cepat & Unduh Offline",
                style = MaterialTheme.typography.headlineMedium,
                color = SonoraColors.Alabaster,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }

        items(displayTracks, key = { "list_${it.id}" }) { track ->
            Box(modifier = Modifier.padding(horizontal = 8.dp)) {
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

@Composable
fun SearchScreen(
    searchResults: List<Track>,
    allTracks: List<Track>,
    currentTrack: Track?,
    isPlaying: Boolean,
    likedIds: Set<String>,
    downloadProgress: Map<String, Float>,
    isSearching: Boolean,
    onSearch: (String, String?) -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onToggleLike: (String) -> Unit,
    onDownloadOffline: (Track) -> Unit,
    onDownloadAll: (List<Track>) -> Unit = {},
    onRemoveOffline: (Track) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var activeGenre by remember { mutableStateOf<String?>(null) }
    var searchSourceFilter by remember { mutableStateOf("ALL") }

    val browseGenres = remember {
        listOf(
            "Electronic" to 0xFF0D73ECL,
            "Hip-Hop/Rap" to 0xFFE13300L,
            "Pop" to 0xFF8D67ABL,
            "Lo-Fi" to 0xFF1E3264L,
            "Rock" to 0xFFBA5D07L,
            "R&B/Soul" to 0xFFDC148CL,
            "Jazz" to 0xFF477D95L,
            "Acoustic" to 0xFF148A08L
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(SonoraColors.Obsidian),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text(
                text = "Cari",
                style = MaterialTheme.typography.headlineLarge,
                color = SonoraColors.Alabaster
            )
        }

        item {
            OutlinedTextField(
                value = query,
                onValueChange = {
                    query = it
                    activeGenre = null
                    onSearch(it, null)
                },
                placeholder = {
                    Text("Artis, lagu, atau genre bebas iklan...", color = Color(0xFF535353), fontSize = 14.sp, fontWeight = FontWeight.Medium)
                },
                leadingIcon = {
                    Icon(Icons.Rounded.Search, contentDescription = null, tint = Color(0xFF121212))
                },
                trailingIcon = {
                    if (query.isNotEmpty() || activeGenre != null) {
                        IconButton(onClick = {
                            query = ""
                            activeGenre = null
                            onSearch("", null)
                        }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Hapus", tint = Color(0xFF121212))
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(8.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = Color.White,
                    unfocusedContainerColor = Color.White,
                    focusedBorderColor = Color.White,
                    unfocusedBorderColor = Color.White,
                    focusedTextColor = Color(0xFF121212),
                    unfocusedTextColor = Color(0xFF121212),
                    cursorColor = Color(0xFF121212)
                ),
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (query.isBlank() && activeGenre == null) {
            item {
                Text(
                    text = "Jelajahi Semua",
                    style = MaterialTheme.typography.titleMedium,
                    color = SonoraColors.Alabaster
                )
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    browseGenres.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            pair.forEach { (genre, hex) ->
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(88.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(hex))
                                        .clickable {
                                            activeGenre = genre
                                            onSearch("", genre)
                                        }
                                        .padding(14.dp)
                                ) {
                                    Text(
                                        text = genre,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = activeGenre?.let { "Genre: $it" } ?: "Hasil untuk \"$query\"",
                            style = MaterialTheme.typography.titleMedium,
                            color = SonoraColors.Alabaster
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (isSearching) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), color = SonoraColors.SignalCoral, strokeWidth = 2.dp)
                            }
                            if (searchResults.any { !it.isOfflineAvailable }) {
                                TextButton(onClick = { onDownloadAll(searchResults) }) {
                                    Text("Unduh Semua", color = SonoraColors.SignalCoral, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            "ALL" to "Semua",
                            "AUDIUS" to "Audius (Bebas Blokir)",
                            "YOUTUBE" to "YouTube"
                        ).forEach { (key, label) ->
                            val selected = searchSourceFilter == key
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(if (selected) SonoraColors.SignalCoral else SonoraColors.SurfaceElevated)
                                    .clickable { searchSourceFilter = key }
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (selected) Color.Black else SonoraColors.Alabaster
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
    onOpenStreamSources: () -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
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
    onSetDownloadWifiOnly: (Boolean) -> Unit = {}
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
                .background(SonoraColors.Obsidian),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { openedPlaylistId = null }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Kembali", tint = SonoraColors.Alabaster)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = openedPlaylist.name,
                            style = MaterialTheme.typography.headlineMedium,
                            color = SonoraColors.Alabaster,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text("${plTracks.size} lagu", fontSize = 12.sp, color = SonoraColors.StoneMuted)
                    }
                    if (plTracks.isNotEmpty()) {
                        IconButton(onClick = { onPlayTrack(plTracks.first(), plTracks) }) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = "Putar semua", tint = SonoraColors.SignalCoral)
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
            item { Spacer(modifier = Modifier.height(16.dp)) }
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
            .background(SonoraColors.Obsidian),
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
                    text = "Koleksi Kamu",
                    style = MaterialTheme.typography.headlineLarge,
                    color = SonoraColors.Alabaster
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(onClick = { showSettings = true }) {
                        Icon(Icons.Rounded.Settings, contentDescription = "Pengaturan", tint = SonoraColors.Alabaster)
                    }
                    IconButton(onClick = onOpenStreamSources) {
                        Icon(Icons.Rounded.Tune, contentDescription = "Sumber Stream", tint = SonoraColors.Alabaster)
                    }
                    IconButton(onClick = onScanLocalAudio) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = "Pindai HP", tint = SonoraColors.Alabaster)
                    }
                    IconButton(onClick = { showCreatePlaylist = true }) {
                        Icon(Icons.Rounded.Add, contentDescription = "Buat Playlist", tint = SonoraColors.Alabaster)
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
                            .clip(RoundedCornerShape(20.dp))
                            .background(if (selected) SonoraColors.SignalCoral else SonoraColors.SurfaceElevated)
                            .clickable { filter = f }
                            .padding(horizontal = 14.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = label,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (selected) Color.Black else SonoraColors.Alabaster
                        )
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(SonoraColors.SurfaceDark)
                    .clickable { showSettings = true }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Settings, contentDescription = null, tint = SonoraColors.SignalCoral)
                Spacer(modifier = Modifier.size(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Pengaturan Audio",
                        color = SonoraColors.Alabaster,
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
                        fontSize = 11.sp,
                        color = SonoraColors.StoneMuted
                    )
                }
                Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = SonoraColors.StoneMuted)
            }
        }

        if (playlists.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Playlist (${playlists.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = SonoraColors.Alabaster
                    )
                    playlists.forEach { pl ->
                        val plTracks = playlistTracks[pl.id] ?: pl.trackIds.mapNotNull { id -> tracks.firstOrNull { it.id == id } }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(SonoraColors.SurfaceDark)
                                .clickable { openedPlaylistId = pl.id }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.QueueMusic, contentDescription = null, tint = SonoraColors.SignalCoral)
                            Spacer(modifier = Modifier.size(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = pl.name,
                                    color = SonoraColors.Alabaster,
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
                            Icon(Icons.Rounded.PlayArrow, contentDescription = "Putar playlist", tint = SonoraColors.Alabaster)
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
                        .clip(RoundedCornerShape(12.dp))
                        .background(SonoraColors.SurfaceDark)
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Belum ada lagu di kategori ini", style = MaterialTheme.typography.titleMedium, color = SonoraColors.Alabaster)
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

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }

    if (showCreatePlaylist) {
        var name by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreatePlaylist = false },
            containerColor = SonoraColors.SurfaceElevated,
            title = { Text("Buat Playlist Baru", color = SonoraColors.Alabaster, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nama Playlist") }, singleLine = true)
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Deskripsi") }, singleLine = true)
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
                    colors = ButtonDefaults.buttonColors(containerColor = SonoraColors.SignalCoral, contentColor = Color.Black)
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
            containerColor = SonoraColors.SurfaceElevated,
            title = { Text("Pengaturan Audio", color = SonoraColors.Alabaster, fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Kualitas Download", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = SonoraColors.Alabaster)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("128" to "128k", "192" to "192k", "256" to "256k", "max" to "Maks").forEach { (key, label) ->
                            val sel = downloadQuality == key
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(if (sel) SonoraColors.SignalCoral else SonoraColors.SurfaceDark)
                                    .clickable { onSetDownloadQuality(key) }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = if (sel) Color.Black else SonoraColors.Alabaster)
                            }
                        }
                    }

                    Text("Kualitas Streaming", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = SonoraColors.Alabaster)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("auto" to "Auto", "64" to "64k", "128" to "128k", "256" to "256k", "max" to "Maks").forEach { (key, label) ->
                            val sel = streamQuality == key
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(if (sel) SonoraColors.SignalCoral else SonoraColors.SurfaceDark)
                                    .clickable { onSetStreamQuality(key) }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = if (sel) Color.Black else SonoraColors.Alabaster)
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Download hanya via Wi-Fi",
                            fontSize = 13.sp,
                            color = SonoraColors.Alabaster,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(checked = downloadWifiOnly, onCheckedChange = { onSetDownloadWifiOnly(it) })
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSettings = false }) { Text("Tutup") }
            }
        )
    }
}
