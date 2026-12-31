package com.sonora.hifi.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Settings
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sonora.hifi.R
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
    val trackIdHint: String?,
    val tracks: List<Track>,
    val isLikedIcon: Boolean = false,
    val isOfflineIcon: Boolean = false
)

private data class BrowseGenreTile(
    val name: String,
    val apiQuery: String,
    val bgHex: Long,
    val coverRes: Int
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

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(SonoraColors.Obsidian)
            .background(
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to Color(0xFF151519),
                        0.26f to SonoraColors.Obsidian,
                        1.0f to SonoraColors.Obsidian
                    )
                )
            ),
        contentPadding = PaddingValues(bottom = 18.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // Brand Header + Refresh + Filter Pills
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 12.dp, top = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onOpenEqualizer() }
                            .padding(end = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.sonora_brand_logo),
                            contentDescription = androidx.compose.ui.res.stringResource(id = R.string.app_name),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .border(1.dp, SonoraColors.Hairline, RoundedCornerShape(8.dp))
                        )
                        Text(
                            text = androidx.compose.ui.res.stringResource(id = R.string.app_name),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.4).sp,
                            color = SonoraColors.Alabaster
                        )
                    }

                    IconButton(onClick = onRefreshStreams, modifier = Modifier.size(34.dp)) {
                        Icon(
                            Icons.Rounded.Refresh,
                            contentDescription = "Muat ulang stream",
                            tint = SonoraColors.StoneMuted,
                            modifier = Modifier.size(19.dp)
                        )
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
                                .background(if (active) SonoraColors.Alabaster else SonoraColors.SurfaceDark)
                                .border(
                                    width = 1.dp,
                                    color = if (active) SonoraColors.Alabaster else SonoraColors.HairlineSoft,
                                    shape = RoundedCornerShape(99.dp)
                                )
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
                                color = if (active) SonoraColors.Obsidian else SonoraColors.StoneMuted,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // 2-Column Architectural Quick-Pick Tiles
        item {
            val quickPicks = remember(playlists, tracks, playlistTracks, likedIds) {
                val items = mutableListOf<QuickPickItem>()
                val likedTracks = tracks.filter { it.id in likedIds }
                items += QuickPickItem(
                    playlistId = null,
                    title = "Lagu Disukai",
                    cover = likedTracks.firstOrNull()?.coverUri,
                    trackIdHint = null,
                    tracks = likedTracks.ifEmpty { tracks },
                    isLikedIcon = true
                )
                playlists.take(8).forEach { pl ->
                    val plTracks = playlistTracks[pl.id]
                        ?: pl.trackIds.mapNotNull { id -> tracks.find { it.id == id } }
                    items += QuickPickItem(
                        playlistId = pl.id,
                        title = pl.name,
                        cover = pl.coverUri ?: plTracks.firstOrNull()?.coverUri,
                        trackIdHint = plTracks.firstOrNull()?.id ?: pl.name,
                        tracks = plTracks
                    )
                }
                if (items.size < 6) {
                    val offlineTracks = tracks.filter { it.isOfflineAvailable }
                    items += QuickPickItem(
                        playlistId = null,
                        title = "Offline Siap",
                        cover = null,
                        trackIdHint = null,
                        tracks = offlineTracks.ifEmpty { tracks },
                        isOfflineIcon = true
                    )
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
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(54.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(SonoraColors.SurfaceDark)
                                    .border(1.dp, SonoraColors.HairlineSoft, RoundedCornerShape(10.dp))
                                    .clickable {
                                        val pid = pick.playlistId
                                        if (pid != null) onOpenPlaylist(pid)
                                        else pick.tracks.firstOrNull()?.let { onPlayTrack(it, pick.tracks) }
                                    },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                when {
                                    pick.isLikedIcon -> {
                                        Box(
                                            modifier = Modifier
                                                .size(54.dp)
                                                .background(
                                                    Brush.linearGradient(
                                                        listOf(Color(0xFF282830), Color(0xFF141418))
                                                    )
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                Icons.Rounded.Favorite,
                                                contentDescription = null,
                                                tint = SonoraColors.Alabaster,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                    pick.isOfflineIcon -> {
                                        Box(
                                            modifier = Modifier
                                                .size(54.dp)
                                                .background(Color(0xFF18181E)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                Icons.Rounded.DownloadDone,
                                                contentDescription = null,
                                                tint = SonoraColors.HiResGold,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                    else -> {
                                        RemoteOrProceduralCover(
                                            title = pick.title,
                                            coverUri = pick.cover,
                                            accentHex = 0xFF282830L,
                                            secondaryHex = 0xFF141418L,
                                            size = 54.dp,
                                            cornerRadius = 0.dp,
                                            trackId = pick.trackIdHint
                                        )
                                    }
                                }
                                Text(
                                    text = pick.title,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = SonoraColors.Alabaster,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    lineHeight = 14.sp,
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

        // Hardware Output Pill
        item {
            HardwareCompactPill(
                status = deviceStatus,
                onRefresh = onRefreshHardware,
                onToggleCarMode = onToggleCarMode,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }

        // Horizontal Album Shelf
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
                        color = SonoraColors.Alabaster
                    )
                    Text(
                        text = "Bebas Iklan",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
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
                                .width(132.dp)
                                .clickable { onPlayTrack(track, displayTracks) },
                            verticalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            StudioCoverArt(track = track, size = 132.dp, cornerRadius = 12.dp)
                            Column(verticalArrangement = Arrangement.spacedBy(1.5.dp)) {
                                Text(
                                    text = track.title,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (currentTrack?.id == track.id) SonoraColors.HiResGold else SonoraColors.Alabaster,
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

        // Tracklist Header
        item {
            Text(
                text = "Putar Cepat",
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
            BrowseGenreTile("Electronic", "Electronic", 0xFF171B22L, R.drawable.cover_nocturne),
            BrowseGenreTile("Hip-Hop", "Hip-Hop/Rap", 0xFF211917L, R.drawable.cover_synth),
            BrowseGenreTile("Pop", "Pop", 0xFF171E1BL, R.drawable.cover_acoustic),
            BrowseGenreTile("Lo-Fi", "Lo-Fi", 0xFF161920L, R.drawable.cover_nocturne),
            BrowseGenreTile("Jazz", "Jazz", 0xFF201B14L, R.drawable.cover_jazz),
            BrowseGenreTile("Akustik", "Acoustic", 0xFF1B1E17L, R.drawable.cover_acoustic),
            BrowseGenreTile("R&B/Soul", "R&B/Soul", 0xFF1D181CL, R.drawable.cover_jazz),
            BrowseGenreTile("Rock", "Rock", 0xFF19191EL, R.drawable.cover_synth)
        )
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
                    text = "Cari",
                    style = MaterialTheme.typography.headlineLarge,
                    color = SonoraColors.Alabaster
                )
                Text(
                    text = "TANPA IKLAN",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    letterSpacing = 0.8.sp,
                    color = SonoraColors.StoneMuted
                )
            }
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
                    if (query.isNotEmpty() || activeGenre != null) {
                        IconButton(onClick = {
                            query = ""
                            activeGenre = null
                            onSearch("", null)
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
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = SonoraColors.SurfaceDark,
                    unfocusedContainerColor = SonoraColors.SurfaceDark,
                    focusedBorderColor = SonoraColors.Alabaster.copy(alpha = 0.35f),
                    unfocusedBorderColor = SonoraColors.Hairline,
                    focusedTextColor = SonoraColors.Alabaster,
                    unfocusedTextColor = SonoraColors.Alabaster,
                    cursorColor = SonoraColors.Alabaster
                ),
                modifier = Modifier.fillMaxWidth()
            )
        }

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
                            .background(if (selected) SonoraColors.Alabaster else SonoraColors.SurfaceDark)
                            .border(
                                width = 1.dp,
                                color = if (selected) SonoraColors.Alabaster else SonoraColors.HairlineSoft,
                                shape = RoundedCornerShape(99.dp)
                            )
                            .clickable { searchSourceFilter = key }
                            .padding(horizontal = 13.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = label,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (selected) SonoraColors.Obsidian else SonoraColors.StoneMuted
                        )
                    }
                }
            }
        }

        if (query.isBlank() && activeGenre == null) {
            item {
                Text(
                    text = "JELAJAHI",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.5.sp,
                    letterSpacing = 1.sp,
                    color = SonoraColors.StoneMuted
                )
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    browseGenres.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            pair.forEach { genre ->
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(82.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Color(genre.bgHex))
                                        .border(1.dp, SonoraColors.HairlineSoft, RoundedCornerShape(14.dp))
                                        .clickable {
                                            activeGenre = genre.name
                                            onSearch("", genre.apiQuery)
                                        }
                                ) {
                                    Text(
                                        text = genre.name,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = SonoraColors.Alabaster,
                                        modifier = Modifier
                                            .align(Alignment.TopStart)
                                            .padding(14.dp)
                                    )
                                    Image(
                                        painter = painterResource(id = genre.coverRes),
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        alpha = 0.62f,
                                        modifier = Modifier
                                            .size(56.dp)
                                            .align(Alignment.BottomEnd)
                                            .offset(x = 10.dp, y = 10.dp)
                                            .rotate(14f)
                                            .clip(RoundedCornerShape(8.dp))
                                    )
                                }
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
                        text = activeGenre?.let { "Genre: $it" } ?: "Hasil \"$query\"",
                        style = MaterialTheme.typography.titleMedium,
                        color = SonoraColors.Alabaster
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (isSearching) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                color = SonoraColors.Alabaster,
                                strokeWidth = 1.8.dp
                            )
                        }
                        if (searchResults.any { !it.isOfflineAvailable }) {
                            TextButton(onClick = { onDownloadAll(searchResults) }) {
                                Text(
                                    "Unduh Semua",
                                    color = SonoraColors.HiResGold,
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
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Kembali",
                            tint = SonoraColors.Alabaster
                        )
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
                        IconButton(onClick = { onShufflePlay(plTracks) }) {
                            Icon(
                                Icons.Rounded.Shuffle,
                                contentDescription = "Acak playlist",
                                tint = SonoraColors.Alabaster
                            )
                        }
                        IconButton(onClick = { onPlayTrack(plTracks.first(), plTracks) }) {
                            Icon(
                                Icons.Rounded.PlayArrow,
                                contentDescription = "Putar semua",
                                tint = SonoraColors.Alabaster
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
                    text = "Koleksi",
                    style = MaterialTheme.typography.headlineLarge,
                    color = SonoraColors.Alabaster
                )
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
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
                            .clip(RoundedCornerShape(99.dp))
                            .background(if (selected) SonoraColors.Alabaster else SonoraColors.SurfaceDark)
                            .border(
                                width = 1.dp,
                                color = if (selected) SonoraColors.Alabaster else SonoraColors.HairlineSoft,
                                shape = RoundedCornerShape(99.dp)
                            )
                            .clickable { filter = f }
                            .padding(horizontal = 14.dp, vertical = 7.dp)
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

        // Pengaturan Audio Card
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(SonoraColors.SurfaceDark)
                    .border(1.dp, SonoraColors.HairlineSoft, RoundedCornerShape(14.dp))
                    .clickable { showSettings = true }
                    .padding(horizontal = 13.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.White.copy(alpha = 0.06f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.Settings,
                        contentDescription = null,
                        tint = SonoraColors.Alabaster,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.size(11.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Pengaturan Audio",
                        color = SonoraColors.Alabaster,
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
                                .clip(RoundedCornerShape(12.dp))
                                .background(SonoraColors.SurfaceDark)
                                .border(1.dp, SonoraColors.HairlineSoft, RoundedCornerShape(12.dp))
                                .clickable { openedPlaylistId = pl.id }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Rounded.QueueMusic,
                                contentDescription = null,
                                tint = SonoraColors.HiResGold,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.size(11.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = pl.name,
                                    color = SonoraColors.Alabaster,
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
                                tint = SonoraColors.Alabaster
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
                        .clip(RoundedCornerShape(14.dp))
                        .background(SonoraColors.SurfaceDark)
                        .border(1.dp, SonoraColors.HairlineSoft, RoundedCornerShape(14.dp))
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "Belum ada lagu di kategori ini",
                        style = MaterialTheme.typography.titleMedium,
                        color = SonoraColors.Alabaster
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
            focusedBorderColor = SonoraColors.Alabaster.copy(alpha = 0.45f),
            unfocusedBorderColor = SonoraColors.Hairline,
            focusedTextColor = SonoraColors.Alabaster,
            unfocusedTextColor = SonoraColors.Alabaster,
            focusedLabelColor = SonoraColors.Alabaster,
            unfocusedLabelColor = SonoraColors.StoneMuted,
            cursorColor = SonoraColors.Alabaster
        )
        AlertDialog(
            onDismissRequest = { showCreatePlaylist = false },
            containerColor = SonoraColors.SurfaceElevated,
            title = { Text("Buat Playlist Baru", color = SonoraColors.Alabaster, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Nama Playlist") },
                        singleLine = true,
                        colors = fieldColors
                    )
                    OutlinedTextField(
                        value = desc,
                        onValueChange = { desc = it },
                        label = { Text("Deskripsi") },
                        singleLine = true,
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
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SonoraColors.Alabaster,
                        contentColor = SonoraColors.Obsidian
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
                                    .clip(RoundedCornerShape(99.dp))
                                    .background(if (sel) SonoraColors.Alabaster else SonoraColors.SurfaceDark)
                                    .border(1.dp, if (sel) SonoraColors.Alabaster else SonoraColors.HairlineSoft, RoundedCornerShape(99.dp))
                                    .clickable { onSetDownloadQuality(key) }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    label,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (sel) SonoraColors.Obsidian else SonoraColors.StoneMuted
                                )
                            }
                        }
                    }

                    Text("Kualitas Streaming", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = SonoraColors.Alabaster)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("auto" to "Auto", "64" to "64k", "128" to "128k", "256" to "256k", "max" to "Maks").forEach { (key, label) ->
                            val sel = streamQuality == key
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(99.dp))
                                    .background(if (sel) SonoraColors.Alabaster else SonoraColors.SurfaceDark)
                                    .border(1.dp, if (sel) SonoraColors.Alabaster else SonoraColors.HairlineSoft, RoundedCornerShape(99.dp))
                                    .clickable { onSetStreamQuality(key) }
                                    .padding(horizontal = 9.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    label,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (sel) SonoraColors.Obsidian else SonoraColors.StoneMuted
                                )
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
                        Switch(
                            checked = downloadWifiOnly,
                            onCheckedChange = { onSetDownloadWifiOnly(it) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = SonoraColors.Obsidian,
                                checkedTrackColor = SonoraColors.Alabaster,
                                uncheckedThumbColor = SonoraColors.StoneMuted,
                                uncheckedTrackColor = SonoraColors.SurfaceDark,
                                uncheckedBorderColor = SonoraColors.Hairline
                            )
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSettings = false }) {
                    Text("Tutup", color = SonoraColors.Alabaster, fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }
}
