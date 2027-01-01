package com.sonora.hifi

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sonora.hifi.ui.SonoraViewModel
import com.sonora.hifi.ui.components.MiniPlayerBar
import com.sonora.hifi.ui.screens.CarCockpitScreen
import com.sonora.hifi.ui.screens.EqualizerScreen
import com.sonora.hifi.ui.screens.HomeScreen
import com.sonora.hifi.ui.screens.LibraryScreen
import com.sonora.hifi.ui.screens.NowPlayingScreen
import com.sonora.hifi.ui.screens.SearchScreen
import com.sonora.hifi.ui.screens.StreamSourcesSheet
import com.sonora.hifi.ui.theme.SonoraColors
import com.sonora.hifi.ui.theme.SonoraTheme

private enum class MainTab(val label: String) {
    HOME("Beranda"),
    SEARCH("Cari"),
    LIBRARY("Koleksi"),
    EQUALIZER("EQ")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val vm: SonoraViewModel = viewModel()
            val darkMode by vm.darkMode.collectAsState()
            LaunchedEffect(darkMode) {
                val barColor = if (darkMode) AndroidColor.parseColor("#151318") else AndroidColor.parseColor("#F7F3EC")
                val style = if (darkMode) SystemBarStyle.dark(barColor) else SystemBarStyle.light(barColor, barColor)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                window.decorView.setBackgroundColor(barColor)
            }
            SonoraTheme(darkTheme = darkMode) {
                SonoraAppRoot(vm = vm)
            }
        }
    }
}

@Composable
fun SonoraAppRoot(vm: SonoraViewModel = viewModel()) {
    val context = LocalContext.current

    val tracks by vm.tracks.collectAsState()
    val searchResults by vm.searchResults.collectAsState()
    val searchHistory by vm.searchHistory.collectAsState()
    val moodCategories by vm.moodCategories.collectAsState()
    val playlists by vm.playlists.collectAsState()
    val playlistTracks by vm.playlistTracks.collectAsState()
    val lyrics by vm.lyrics.collectAsState()
    val lyricOffset by vm.lyricOffset.collectAsState()
    val downloadQuality by vm.downloadQuality.collectAsState()
    val streamQuality by vm.streamQuality.collectAsState()
    val downloadWifiOnly by vm.downloadWifiOnly.collectAsState()
    val darkMode by vm.darkMode.collectAsState()
    val likedIds by vm.likedIds.collectAsState()
    val eqState by vm.eqState.collectAsState()
    val navidromeConfig by vm.navidromeConfig.collectAsState()
    val downloadProgress by vm.downloadProgress.collectAsState()
    val deviceStatus by vm.deviceStatus.collectAsState()
    val liveFormat by vm.liveFormat.collectAsState()
    val currentTrack by vm.currentTrack.collectAsState()
    val isPlaying by vm.isPlaying.collectAsState()
    val positionMs by vm.positionMs.collectAsState()
    val durationMs by vm.durationMs.collectAsState()
    val shuffleEnabled by vm.shuffleEnabled.collectAsState()
    val repeatMode by vm.repeatMode.collectAsState()
    val offlineOnlyMode by vm.offlineOnlyMode.collectAsState()
    val carModeOverride by vm.carModeOverride.collectAsState()
    val statusToast by vm.statusToast.collectAsState()
    val isSearching by vm.isSearching.collectAsState()
    val navidromeBusy by vm.navidromeSyncBusy.collectAsState()
    val navidromeMsg by vm.navidromeStatusMsg.collectAsState()
    val spectrumBars by vm.spectrumBars.collectAsState()

    var currentTab by remember { mutableStateOf(MainTab.HOME) }
    var showNowPlaying by remember { mutableStateOf(false) }
    var showStreamSources by remember { mutableStateOf(false) }
    var openPlaylistRequest by remember { mutableStateOf<String?>(null) }

    BackHandler(enabled = currentTab != MainTab.HOME && !showNowPlaying && !showStreamSources) {
        currentTab = MainTab.HOME
    }
    BackHandler(enabled = showStreamSources) { showStreamSources = false }
    BackHandler(enabled = showNowPlaying) { showNowPlaying = false }

    val audioPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results[audioPermission] == true) {
            vm.scanLocalFiles()
        }
        vm.refreshHardwareDetection()
    }

    LaunchedEffect(Unit) {
        val needed = buildList {
            if (ContextCompat.checkSelfPermission(context, audioPermission) != PackageManager.PERMISSION_GRANTED) {
                add(audioPermission)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
                    add(Manifest.permission.BLUETOOTH_CONNECT)
                }
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) != PackageManager.PERMISSION_GRANTED) {
                    add(Manifest.permission.BLUETOOTH_SCAN)
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                    add(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
        }
        if (needed.isNotEmpty()) {
            permLauncher.launch(needed.toTypedArray())
        } else {
            vm.scanLocalFiles()
        }
    }

    val effectiveCarMode = carModeOverride ?: deviceStatus.isCarAudio

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SonoraColors.Linen)
    ) {
        Scaffold(
            containerColor = SonoraColors.Linen,
            bottomBar = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(SonoraColors.Linen)
                        .navigationBarsPadding(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    currentTrack?.let { activeTrack ->
                        val frac = if (durationMs > 0) positionMs.toFloat() / durationMs.toFloat() else 0f
                        MiniPlayerBar(
                            track = activeTrack,
                            isPlaying = isPlaying,
                            isLiked = activeTrack.id in likedIds,
                            progressFraction = frac,
                            deviceName = deviceStatus.deviceName,
                            repeatMode = repeatMode,
                            onTogglePlay = { vm.togglePlayPause() },
                            onToggleLike = { vm.toggleLike(activeTrack.id) },
                            onNext = { vm.skipNext() },
                            onCycleRepeat = { vm.cycleRepeat() },
                            onOpenNowPlaying = { showNowPlaying = true }
                        )
                    }

                    // Centered Unified Floating Dock with Terracotta Clay active dot
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp, bottom = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            modifier = Modifier
                                .width(256.dp)
                                .height(52.dp)
                                .shadow(
                                    elevation = 10.dp,
                                    shape = RoundedCornerShape(99.dp),
                                    ambientColor = Color(0x1C2C2633),
                                    spotColor = Color(0x1C2C2633)
                                )
                                .clip(RoundedCornerShape(99.dp))
                                .background(SonoraColors.CardCream)
                                .border(1.dp, SonoraColors.LineWarm, RoundedCornerShape(99.dp))
                                .padding(horizontal = 10.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            MainTab.entries.forEach { tab ->
                                val selected = currentTab == tab
                                val icon = when (tab) {
                                    MainTab.HOME -> if (selected) Icons.Rounded.Home else Icons.Outlined.Home
                                    MainTab.SEARCH -> if (selected) Icons.Rounded.Search else Icons.Outlined.Search
                                    MainTab.LIBRARY -> if (selected) Icons.Rounded.LibraryMusic else Icons.Outlined.LibraryMusic
                                    MainTab.EQUALIZER -> if (selected) Icons.Rounded.GraphicEq else Icons.Outlined.GraphicEq
                                }
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(44.dp)
                                        .clip(RoundedCornerShape(99.dp))
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null
                                        ) {
                                            currentTab = tab
                                            showStreamSources = false
                                        },
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = tab.label,
                                        tint = if (selected) SonoraColors.DeepInk else SonoraColors.StoneDim,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Box(
                                        modifier = Modifier
                                            .padding(top = 3.dp)
                                            .size(4.5.dp)
                                            .clip(CircleShape)
                                            .background(if (selected) SonoraColors.Clay else Color.Transparent)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .padding(innerPadding)
            ) {
                if (showStreamSources) {
                    StreamSourcesSheet(
                        config = navidromeConfig,
                        tracks = tracks,
                        currentTrack = currentTrack,
                        isPlaying = isPlaying,
                        likedIds = likedIds,
                        downloadProgress = downloadProgress,
                        syncBusy = navidromeBusy,
                        syncStatusMsg = navidromeMsg,
                        onClose = { showStreamSources = false },
                        onSavePipedUrl = { vm.updatePipedInstance(it) },
                        onSyncNavidrome = { vm.syncNavidrome(it) },
                        onAddCustomStream = { t, a, u, c, sr, bd ->
                            vm.addCustomStream(t, a, u, c, sr, bd)
                        },
                        onPlayTrack = { track, q -> vm.playTrack(track, q) },
                        onToggleLike = { vm.toggleLike(it) },
                        onDownloadOffline = { vm.downloadOffline(it) },
                        onRemoveOffline = { vm.removeOffline(it) }
                    )
                } else {
                    when (currentTab) {
                        MainTab.HOME -> HomeScreen(
                            tracks = tracks,
                            playlists = playlists,
                            playlistTracks = playlistTracks,
                            onOpenPlaylist = { pid ->
                                openPlaylistRequest = pid
                                currentTab = MainTab.LIBRARY
                            },
                            currentTrack = currentTrack,
                            isPlaying = isPlaying,
                            likedIds = likedIds,
                            downloadProgress = downloadProgress,
                            deviceStatus = deviceStatus,
                            offlineOnlyMode = offlineOnlyMode,
                            onToggleOfflineOnly = { vm.toggleOfflineOnlyMode() },
                            onRefreshStreams = { vm.refreshStreams() },
                            onRefreshHardware = { vm.refreshHardwareDetection() },
                            onToggleCarMode = { vm.toggleCarModeManual() },
                            onPlayTrack = { track, q -> vm.playTrack(track, q) },
                            onToggleLike = { vm.toggleLike(it) },
                            onDownloadOffline = { vm.downloadOffline(it) },
                            onRemoveOffline = { vm.removeOffline(it) },
                            onOpenEqualizer = { currentTab = MainTab.EQUALIZER },
                            darkMode = darkMode,
                            onToggleDarkMode = { vm.toggleDarkMode() }
                        )

                        MainTab.SEARCH -> SearchScreen(
                            searchResults = searchResults,
                            allTracks = tracks,
                            currentTrack = currentTrack,
                            isPlaying = isPlaying,
                            likedIds = likedIds,
                            downloadProgress = downloadProgress,
                            isSearching = isSearching,
                            searchHistory = searchHistory,
                            moodCategories = moodCategories,
                            onRefreshDiscovery = { vm.refreshSearchDiscovery() },
                            onOpenMood = { cat -> vm.openMoodCategory(cat) },
                            onRemoveHistory = { q -> vm.removeSearchHistory(q) },
                            onClearHistory = { vm.clearSearchHistory() },
                            onSearch = { q, g, rec -> vm.searchMusic(q, g, rec) },
                            onPlayTrack = { track, q -> vm.playTrack(track, q) },
                            onToggleLike = { vm.toggleLike(it) },
                            onDownloadOffline = { vm.downloadOffline(it) },
                            onDownloadAll = { list -> vm.downloadAllOffline(list) },
                            onRemoveOffline = { vm.removeOffline(it) }
                        )

                        MainTab.LIBRARY -> LibraryScreen(
                            tracks = tracks,
                            playlists = playlists,
                            currentTrack = currentTrack,
                            isPlaying = isPlaying,
                            likedIds = likedIds,
                            downloadProgress = downloadProgress,
                            onScanLocalAudio = {
                                if (ContextCompat.checkSelfPermission(context, audioPermission) == PackageManager.PERMISSION_GRANTED) {
                                    vm.scanLocalFiles()
                                } else {
                                    permLauncher.launch(arrayOf(audioPermission))
                                }
                            },
                            onCreatePlaylist = { name, desc -> vm.createPlaylist(name, desc) },
                            onOpenStreamSources = { showStreamSources = true },
                            onPlayTrack = { track, q -> vm.playTrack(track, q) },
                            onShufflePlay = { q -> vm.playShuffled(q) },
                            onToggleLike = { vm.toggleLike(it) },
                            onDownloadOffline = { vm.downloadOffline(it) },
                            onRemoveOffline = { vm.removeOffline(it) },
                            playlistTracks = playlistTracks,
                            initialPlaylistId = openPlaylistRequest,
                            onInitialPlaylistConsumed = { openPlaylistRequest = null },
                            downloadQuality = downloadQuality,
                            streamQuality = streamQuality,
                            downloadWifiOnly = downloadWifiOnly,
                            onSetDownloadQuality = { vm.setDownloadQuality(it) },
                            onSetStreamQuality = { vm.setStreamQuality(it) },
                            onSetDownloadWifiOnly = { vm.setDownloadWifiOnly(it) },
                            darkMode = darkMode,
                            onSetDarkMode = { vm.setDarkMode(it) }
                        )

                        MainTab.EQUALIZER -> EqualizerScreen(
                            eqState = eqState,
                            deviceStatus = deviceStatus,
                            onToggleEq = { vm.setEqEnabled(it) },
                            onToggleAutoSwitch = { vm.setAutoSwitchEq(it) },
                            onSelectPreset = { vm.selectEqPreset(it) },
                            onUpdateBand = { idx, db -> vm.updateEqBand(idx, db) },
                            onUpdatePreAmp = { vm.updatePreAmp(it) }
                        )
                    }
                }
            }
        }

        // Full-Screen Now Playing Sheet
        AnimatedVisibility(
            visible = showNowPlaying && currentTrack != null,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut()
        ) {
            currentTrack?.let { active ->
                NowPlayingScreen(
                    track = active,
                    isPlaying = isPlaying,
                    positionMs = positionMs,
                    durationMs = durationMs.takeIf { it > 0 } ?: active.durationMs,
                    shuffleEnabled = shuffleEnabled,
                    repeatMode = repeatMode,
                    isLiked = active.id in likedIds,
                    eqState = eqState,
                    deviceStatus = deviceStatus,
                    liveFormat = liveFormat,
                    spectrumBars = spectrumBars,
                    onClose = { showNowPlaying = false },
                    onTogglePlay = { vm.togglePlayPause() },
                    onSeek = { vm.seekTo(it) },
                    onPrev = { vm.skipPrev() },
                    onNext = { vm.skipNext() },
                    onToggleShuffle = { vm.toggleShuffle() },
                    onCycleRepeat = { vm.cycleRepeat() },
                    onToggleLike = { vm.toggleLike(active.id) },
                    onDownloadOffline = { vm.downloadOffline(active) },
                    onOpenEqualizer = {
                        showNowPlaying = false
                        currentTab = MainTab.EQUALIZER
                    },
                    lyrics = lyrics,
                    lyricOffsetMs = lyricOffset,
                    onNudgeLyricOffset = { vm.nudgeLyricOffset(it) },
                    playlists = playlists,
                    onAddToPlaylist = { plId -> vm.addToPlaylist(plId, active.id) },
                    onResolveTrackForShare = { vm.resolveTrackForShare(it) },
                    onStatusMessage = { vm.showToast(it) }
                )
            }
        }

        // Car Cockpit Mode Overlay
        AnimatedVisibility(
            visible = effectiveCarMode && currentTrack != null,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            currentTrack?.let { active ->
                CarCockpitScreen(
                    track = active,
                    isPlaying = isPlaying,
                    deviceStatus = deviceStatus,
                    onTogglePlay = { vm.togglePlayPause() },
                    onPrev = { vm.skipPrev() },
                    onNext = { vm.skipNext() },
                    onExitCarMode = { vm.toggleCarModeManual() }
                )
            }
        }

        statusToast?.let { msg ->
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 12.dp, start = 20.dp, end = 20.dp)
                    .shadow(8.dp, RoundedCornerShape(99.dp))
                    .clip(RoundedCornerShape(99.dp))
                    .background(SonoraColors.VelvetInk)
                    .padding(horizontal = 16.dp, vertical = 9.dp)
            ) {
                Text(text = msg, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = SonoraColors.CardCream)
            }
        }
    }
}
