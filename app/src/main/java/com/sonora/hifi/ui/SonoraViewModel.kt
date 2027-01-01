package com.sonora.hifi.ui

import android.app.Application
import android.content.ComponentName
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import com.sonora.hifi.SonoraApplication
import com.sonora.hifi.audio.AppleAndCarDetector
import com.sonora.hifi.audio.AudioSessionBridge
import com.sonora.hifi.audio.LiveDecoderFormat
import com.sonora.hifi.audio.PlaybackBridge
import com.sonora.hifi.audio.SonoraPlaybackService
import com.sonora.hifi.data.YouTubeMusicClient
import com.sonora.hifi.model.AudioDeviceStatus
import com.sonora.hifi.model.EqPresets
import com.sonora.hifi.model.EqState
import com.sonora.hifi.model.NavidromeConfig
import com.sonora.hifi.model.OutputDeviceCategory
import com.sonora.hifi.model.Playlist
import com.sonora.hifi.model.Track
import com.sonora.hifi.model.TrackSourceType
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.random.Random

enum class LibraryFilter {
    ALL, OFFLINE, LOCAL, STREAMING, LIKED
}

class SonoraViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = (application as SonoraApplication).repository
    private val detector = AppleAndCarDetector(application)

    val tracks: StateFlow<List<Track>> = repo.tracks
    val searchResults: StateFlow<List<Track>> = repo.searchResults
    val searchHistory: StateFlow<List<String>> = repo.searchHistory
    val moodCategories: StateFlow<List<com.sonora.hifi.model.SearchCategory>> = repo.moodCategories
    val playlists: StateFlow<List<Playlist>> = repo.playlists
    val playlistTracks: StateFlow<Map<String, List<Track>>> = repo.playlistTracks
    val downloadQuality: StateFlow<String> = repo.downloadQuality
    val streamQuality: StateFlow<String> = repo.streamQuality
    val downloadWifiOnly: StateFlow<Boolean> = repo.downloadWifiOnly
    val darkMode: StateFlow<Boolean> = repo.darkMode

    fun setDownloadQuality(label: String) { repo.setDownloadQuality(label) }
    fun setStreamQuality(label: String) { repo.setStreamQuality(label) }
    fun setDownloadWifiOnly(enabled: Boolean) { repo.setDownloadWifiOnly(enabled) }
    fun setDarkMode(enabled: Boolean) { repo.setDarkMode(enabled) }
    fun toggleDarkMode() { repo.setDarkMode(!repo.darkMode.value) }
    fun addSearchHistory(query: String) { repo.addSearchHistory(query) }
    fun removeSearchHistory(query: String) { repo.removeSearchHistory(query) }
    fun clearSearchHistory() { repo.clearSearchHistory() }
    suspend fun resolveTrackForShare(track: Track): Track = repo.resolvePlayableTrack(track)

    private fun isOnWifi(): Boolean {
        return try {
            val cm = getApplication<Application>().getSystemService(android.content.Context.CONNECTIVITY_SERVICE)
                    as? android.net.ConnectivityManager ?: return false
            val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
            caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_ETHERNET)
        } catch (_: Throwable) {
            false
        }
    }

    private fun downloadNetworkBlocked(): Boolean {
        if (!repo.downloadWifiOnly.value) return false
        if (isOnWifi()) return false
        showToast("Download hanya lewat Wi-Fi — sambungkan ke Wi-Fi atau ubah di Pengaturan")
        return true
    }

    private var consecutiveErrors = 0

    private val lyricsClient = com.sonora.hifi.data.LyricsClient()
    private var lyricsJob: kotlinx.coroutines.Job? = null

    private val _lyrics = MutableStateFlow<List<com.sonora.hifi.model.LyricLine>>(emptyList())
    val lyrics: StateFlow<List<com.sonora.hifi.model.LyricLine>> = _lyrics.asStateFlow()
    val lyricOffset: StateFlow<Long> = repo.lyricOffset

    fun nudgeLyricOffset(deltaMs: Long) {
        val id = _currentTrack.value?.id ?: return
        val next = (repo.lyricOffset.value + deltaMs).coerceIn(-15000L, 15000L)
        repo.setLyricOffset(id, next)
    }

    private fun refreshLyrics(track: Track) {
        lyricsJob?.cancel()
        repo.loadLyricOffset(track.id)
        if (track.lyrics.isNotEmpty()) {
            _lyrics.value = track.lyrics.map { com.sonora.hifi.model.LyricLine(-1L, it) }
            return
        }
        _lyrics.value = emptyList()
        lyricsJob = viewModelScope.launch {
            val lines = runCatching {
                lyricsClient.fetchLyrics(track.title, track.artist, track.durationMs)
            }.getOrNull().orEmpty()
            if (_currentTrack.value?.id == track.id) _lyrics.value = lines
        }
    }
    val likedIds: StateFlow<Set<String>> = repo.likedIds
    val eqState: StateFlow<EqState> = repo.eqState
    val navidromeConfig: StateFlow<NavidromeConfig> = repo.navidromeConfig
    val downloadProgress: StateFlow<Map<String, Float>> = repo.downloadManager.downloadProgress
    val deviceStatus: StateFlow<AudioDeviceStatus> = detector.deviceStatus
    val liveFormat: StateFlow<LiveDecoderFormat> = AudioSessionBridge.liveFormat

    private val _currentTrack = MutableStateFlow<Track?>(null)
    val currentTrack: StateFlow<Track?> = _currentTrack.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _positionMs = MutableStateFlow(0L)
    val positionMs: StateFlow<Long> = _positionMs.asStateFlow()

    private val _durationMs = MutableStateFlow(0L)
    val durationMs: StateFlow<Long> = _durationMs.asStateFlow()

    private val _shuffleEnabled = MutableStateFlow(false)
    val shuffleEnabled: StateFlow<Boolean> = _shuffleEnabled.asStateFlow()

    private val _repeatMode = MutableStateFlow(Player.REPEAT_MODE_ALL)
    val repeatMode: StateFlow<Int> = _repeatMode.asStateFlow()

    private val _offlineOnlyMode = MutableStateFlow(false)
    val offlineOnlyMode: StateFlow<Boolean> = _offlineOnlyMode.asStateFlow()

    private val _carModeOverride = MutableStateFlow<Boolean?>(null)
    val carModeOverride: StateFlow<Boolean?> = _carModeOverride.asStateFlow()

    private val _statusToast = MutableStateFlow<String?>(null)
    val statusToast: StateFlow<String?> = _statusToast.asStateFlow()

    private val _isSearching = MutableStateFlow(false)
    val isSearching: StateFlow<Boolean> = _isSearching.asStateFlow()

    private val _navidromeSyncBusy = MutableStateFlow(false)
    val navidromeSyncBusy: StateFlow<Boolean> = _navidromeSyncBusy.asStateFlow()

    private val _navidromeStatusMsg = MutableStateFlow<String?>(null)
    val navidromeStatusMsg: StateFlow<String?> = _navidromeStatusMsg.asStateFlow()

    private val _spectrumBars = MutableStateFlow(List(24) { 0.12f })
    val spectrumBars: StateFlow<List<Float>> = _spectrumBars.asStateFlow()

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var lastAutoPresetCategory: OutputDeviceCategory? = null
    private var searchJob: Job? = null
    private var activeQueue: List<Track> = emptyList()
    private var queueIsPlaylist: Boolean = false

    // Shuffle: satu urutan acak per antrean (Fisher-Yates), disimpan sampai antrean berganti.
    private var shuffleQueueIds: List<String> = emptyList()
    private var shuffleOrder: MutableList<Int> = mutableListOf()

    private fun ensureShuffleOrder(q: List<Track>, curIdx: Int) {
        val ids = q.map { it.id }
        if (shuffleQueueIds == ids && shuffleOrder.size == q.size && shuffleOrder.isNotEmpty()) return
        shuffleQueueIds = ids
        val order = q.indices.toMutableList()
        for (i in order.lastIndex downTo 1) {
            val j = Random.nextInt(i + 1)
            val t = order[i]; order[i] = order[j]; order[j] = t
        }
        // Lagu yang sedang diputar jadi posisi pertama supaya "next" tidak mengulang lagu itu.
        if (curIdx in order) {
            order.remove(curIdx)
            order.add(0, curIdx)
        }
        shuffleOrder = order
    }

    /** Index tujuan saat shuffle aktif: urutan acak yang konsisten, satu siklus penuh lalu diacak ulang. */
    private fun nextShuffledIndex(q: List<Track>, curIdx: Int): Int {
        if (q.size <= 1) return 0
        ensureShuffleOrder(q, curIdx)
        val pos = shuffleOrder.indexOf(curIdx)
        if (pos >= 0 && pos + 1 < shuffleOrder.size) return shuffleOrder[pos + 1]
        // Siklus selesai: acak ulang, jangan langsung mengulang lagu yang barusan diputar.
        val next = q.indices.toMutableList()
        for (i in next.lastIndex downTo 1) {
            val j = Random.nextInt(i + 1)
            val t = next[i]; next[i] = next[j]; next[j] = t
        }
        if (next.size > 1 && next.first() == curIdx) {
            val swapWith = 1 + Random.nextInt(next.size - 1)
            val t = next[0]; next[0] = next[swapWith]; next[swapWith] = t
        }
        shuffleOrder = next
        return next.first()
    }

    init {
        detector.start()
        _currentTrack.value = tracks.value.firstOrNull()
        // Tunggu store selesai dimuat (async) lalu restore lagu terakhir + liriknya.
        viewModelScope.launch {
            runCatching { repo.loaded.first { it } }
            val restored = repo.lastTrack
            if (restored != null) {
                _currentTrack.value = tracks.value.firstOrNull { it.id == restored.id } ?: restored
            } else if (_currentTrack.value == null) {
                _currentTrack.value = tracks.value.firstOrNull()
            }
            // Pulihkan antrean terakhir (playlist / album / hasil pencarian) supaya Play tidak
            // mencampur dengan semua lagu di perangkat setelah force close.
            val savedQueue = repo.lastQueue.mapNotNull { id -> repo.trackById(id) }
            if (savedQueue.isNotEmpty()) {
                val ids = savedQueue.map { it.id }
                val wasPlaylist = repo.lastQueueIsPlaylist ||
                    repo.isPlaylistQueue(ids) ||
                    repo.playlistTracks.value.values.any { pl -> pl.map { it.id } == ids }
                if (wasPlaylist || ids.contains(restored?.id)) {
                    activeQueue = savedQueue
                    queueIsPlaylist = wasPlaylist
                }
                val cur = _currentTrack.value
                if (cur != null && savedQueue.none { it.id == cur.id }) {
                    val idx = savedQueue.indexOfFirst { it.id == cur.id }
                    if (idx < 0 && wasPlaylist) {
                        // current tidak ada di antrean tersimpan -> pakai lagu pertama antrean
                        _currentTrack.value = savedQueue.first()
                    }
                }
            }
            _currentTrack.value?.let { refreshLyrics(it) }
        }
        PlaybackBridge.onNextRequested = { skipNext() }
        PlaybackBridge.onPrevRequested = { skipPrev() }
        viewModelScope.launch {
            PlaybackBridge.repeatMode.collect { mode ->
                if (_repeatMode.value != mode) {
                    _repeatMode.value = mode
                }
            }
        }
        connectMediaController()
        startProgressAndSpectrumLoop()
        observeAutoEqSwitch()
        observePlayerErrors()
        loadInitialAdFreeStreams()
    }

    private fun observePlayerErrors() {
        viewModelScope.launch {
            AudioSessionBridge.playerError.collect { err ->
                if (!err.isNullOrBlank()) {
                    AudioSessionBridge.reportError(null)
                    showToast(err)
                    autoSkipAfterFailure()
                }
            }
        }
    }

    /** Stream mati / lagu gagal diputar -> otomatis lanjut ke lagu berikutnya. */
    private fun autoSkipAfterFailure() {
        val q = activeQueue.ifEmpty { tracks.value }
        if (q.isEmpty()) return
        if (consecutiveErrors >= 6) {
            showToast("Beberapa lagu gagal diputar — auto-lanjut dihentikan")
            return
        }
        val curIdx = q.indexOfFirst { it.id == _currentTrack.value?.id }
        consecutiveErrors++
        // Shuffle aktif: selalu lanjut acak di dalam antrean, jangan pernah lari ke radio.
        if (_shuffleEnabled.value && q.size > 1) {
            val nextIdx = nextShuffledIndex(q, curIdx)
            if (nextIdx != curIdx) playTrack(q[nextIdx], q)
            return
        }
        // Playlist: lanjut ke lagu berikutnya (putar ulang dari awal kalau sudah di ujung), tetap di playlist.
        if (queueIsPlaylist) {
            val nextIdx = if (curIdx < 0 || curIdx >= q.lastIndex) 0 else curIdx + 1
            playTrack(q[nextIdx], q)
            return
        }
        if (curIdx == q.lastIndex) {
            // lagu terakhir gagal -> coba rekomendasi YouTube
            loadRelatedAndPlay(q)
            return
        }
        skipNext()
    }

    private fun loadInitialAdFreeStreams() {
        viewModelScope.launch {
            val count = repo.refreshAdFreeDiscovery()
            if (_currentTrack.value == null && count > 0) {
                _currentTrack.value = tracks.value.firstOrNull()
            }
        }
        viewModelScope.launch {
            repo.refreshSearchDiscovery()
        }
    }

    private var lastDiscoveryFetchMs = 0L

    fun refreshSearchDiscovery(force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && now - lastDiscoveryFetchMs < 15 * 60 * 1000L) return
        lastDiscoveryFetchMs = now
        viewModelScope.launch {
            repo.refreshSearchDiscovery()
        }
    }

    fun openMoodCategory(category: com.sonora.hifi.model.SearchCategory) {
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            _isSearching.value = true
            repo.browseCategory(category)
            _isSearching.value = false
        }
    }

    fun refreshStreams() {
        viewModelScope.launch {
            val count = repo.refreshAdFreeDiscovery()
            repo.refreshSearchDiscovery()
            if (count > 0) showToast("Katalog stream bebas iklan diperbarui ($count lagu)")
            else showToast("Offline / jaringan tidak tersedia")
        }
    }

    fun searchMusic(query: String, genre: String? = null, recordHistory: Boolean = false) {
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            if (query.isNotBlank() && genre == null) delay(if (recordHistory) 0L else 380L)
            _isSearching.value = true
            repo.searchStreamingAndLocal(query, genre)
            _isSearching.value = false
            val trimmed = query.trim()
            if (genre == null && trimmed.length >= 2 && (recordHistory || trimmed.length >= 3)) {
                repo.addSearchHistory(trimmed)
            }
        }
    }

    private fun connectMediaController() {
        val app = getApplication<Application>()
        val token = SessionToken(app, ComponentName(app, SonoraPlaybackService::class.java))
        val future = MediaController.Builder(app, token).buildAsync()
        controllerFuture = future
        future.addListener({
            try {
                val mc = future.get()
                controller = mc
                mc.repeatMode = PlaybackBridge.repeatMode.value
                mc.shuffleModeEnabled = _shuffleEnabled.value
                mc.addListener(object : Player.Listener {
                    override fun onIsPlayingChanged(isPlaying: Boolean) {
                        _isPlaying.value = isPlaying
                    }

                    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                        val id = mediaItem?.mediaId ?: return
                        (tracks.value + searchResults.value).find { it.id == id }?.let {
                            _currentTrack.value = it
                            repo.setLastTrack(it)
                            refreshLyrics(it)
                        }
                    }

                    override fun onPlaybackStateChanged(playbackState: Int) {
                        if (playbackState == Player.STATE_READY) {
                            val d = mc.duration
                            if (d > 0) _durationMs.value = d
                        } else if (playbackState == Player.STATE_ENDED) {
                            val q = activeQueue.ifEmpty { tracks.value }
                            val idx = q.indexOfFirst { it.id == _currentTrack.value?.id }
                            val hasMore = idx in 0 until q.lastIndex
                            if (_shuffleEnabled.value || _repeatMode.value == Player.REPEAT_MODE_ALL || hasMore) {
                                skipNext()
                            }
                        }
                    }
                })
            } catch (_: Throwable) {
            }
        }, MoreExecutors.directExecutor())
    }

    private fun startProgressAndSpectrumLoop() {
        val idleBars = List(24) { 0.08f }
        viewModelScope.launch {
            var phase = 0f
            var wasIdle = false
            while (true) {
                controller?.let { mc ->
                    val d = mc.duration
                    if (d > 0 && d != _durationMs.value) _durationMs.value = d
                    val pos = mc.currentPosition.coerceAtLeast(0L)
                    if (pos != _positionMs.value) _positionMs.value = pos
                    val playing = mc.isPlaying
                    if (playing != _isPlaying.value) _isPlaying.value = playing
                }
                if (_isPlaying.value) {
                    wasIdle = false
                    // Reset hitungan gagal hanya kalau lagu beneran jalan > 10 detik.
                    if (_positionMs.value > 10_000L) consecutiveErrors = 0
                    phase += 0.28f
                    val gains = eqState.value.bandGainsDb
                    val bars = List(24) { i ->
                        val bandIdx = (i * 10) / 24
                        val eqBoost = ((gains.getOrElse(bandIdx) { 0f } + 12f) / 24f).coerceIn(0.2f, 1.3f)
                        val wave = (kotlin.math.sin(phase + i * 0.55f) * 0.3f +
                            kotlin.math.cos(phase * 1.4f - i * 0.3f) * 0.22f + 0.52f)
                        (wave * eqBoost).coerceIn(0.08f, 0.98f)
                    }
                    _spectrumBars.value = bars
                    delay(120L)
                } else {
                    if (!wasIdle) {
                        wasIdle = true
                        _spectrumBars.value = idleBars
                    }
                    delay(500L)
                }
            }
        }
    }

    private fun observeAutoEqSwitch() {
        viewModelScope.launch {
            deviceStatus.collect { dev ->
                if (!eqState.value.autoSwitchOnDevice) return@collect
                if (dev.category == lastAutoPresetCategory) return@collect
                lastAutoPresetCategory = dev.category

                val targetPreset = when (dev.category) {
                    OutputDeviceCategory.AIRPODS, OutputDeviceCategory.APPLE_EARPODS -> "AirPods Tuning"
                    OutputDeviceCategory.CAR_HEAD_UNIT, OutputDeviceCategory.ANDROID_AUTO -> "Car Audio"
                    else -> null
                }
                if (targetPreset != null) {
                    selectEqPreset(targetPreset)
                    showToast("Auto-EQ: $targetPreset (${dev.deviceName})")
                }
            }
        }
    }

    private fun hasInternet(): Boolean {
        return try {
            val cm = getApplication<Application>().getSystemService(android.content.Context.CONNECTIVITY_SERVICE)
                as? android.net.ConnectivityManager ?: return true
            val net = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(net) ?: return false
            caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (_: Throwable) {
            true
        }
    }

    fun playTrack(track: Track, queueTracks: List<Track> = tracks.value) {
        val knownOfflinePath = repo.offlinePathFor(track.id) ?: track.localOfflinePath
        val effectiveTrack = if (knownOfflinePath != null) track.copy(localOfflinePath = knownOfflinePath) else track

        if (_offlineOnlyMode.value && !effectiveTrack.isOfflineAvailable) {
            showToast("Mode Offline aktif: unduh lagu ini dulu untuk diputar offline.")
            return
        }
        viewModelScope.launch {
            val isAlreadyLocal = effectiveTrack.sourceType == TrackSourceType.LOCAL ||
                effectiveTrack.sourceType == TrackSourceType.DEMO_HIRES ||
                knownOfflinePath != null

            if (!isAlreadyLocal && effectiveTrack.uri.startsWith("piped://")) {
                if (!hasInternet()) {
                    showToast("Offline: \"${effectiveTrack.title}\" belum diunduh.")
                    if (_offlineOnlyMode.value || queueTracks.any { repo.offlinePathFor(it.id) != null || it.isOfflineAvailable }) {
                        autoSkipAfterFailure()
                    }
                    return@launch
                }
                showToast("Memuat stream...")
            }

            val resolvedSelected = repo.resolvePlayableTrack(effectiveTrack)
            val resolvedOfflinePath = repo.offlinePathFor(resolvedSelected.id) ?: resolvedSelected.localOfflinePath
            val isPlayableOffline = resolvedOfflinePath != null ||
                resolvedSelected.sourceType == TrackSourceType.LOCAL ||
                resolvedSelected.sourceType == TrackSourceType.DEMO_HIRES

            if (!isPlayableOffline && resolvedSelected.uri.startsWith("piped://")) {
                if (!hasInternet()) {
                    showToast("Offline: \"${resolvedSelected.title}\" belum diunduh.")
                } else {
                    val d = YouTubeMusicClient.lastDiagnostics
                    showToast("Stream YouTube diblokir (HTTP 403). " + (if (d.isNotBlank()) "[$d]" else "Coba matikan VPN atau putar lagu Audius / Lokal."))
                }
                autoSkipAfterFailure()
                return@launch
            }

            val filteredQueue = if (_offlineOnlyMode.value) {
                queueTracks.filter { repo.offlinePathFor(it.id) != null || it.isOfflineAvailable }
            } else {
                queueTracks
            }.ifEmpty { listOf(resolvedSelected) }

            activeQueue = filteredQueue.map { qTrack ->
                when {
                    qTrack.id == resolvedSelected.id -> resolvedSelected
                    else -> repo.offlinePathFor(qTrack.id)?.let { p -> qTrack.copy(localOfflinePath = p) } ?: qTrack
                }
            }
            queueIsPlaylist = repo.isPlaylistQueue(activeQueue.map { it.id })
            repo.setLastQueue(activeQueue.map { it.id }, queueIsPlaylist, activeQueue)

            _currentTrack.value = resolvedSelected
            repo.setLastTrack(resolvedSelected)
            _durationMs.value = resolvedSelected.durationMs
            refreshLyrics(resolvedSelected)

            val playableUri = if (resolvedOfflinePath != null) {
                Uri.fromFile(java.io.File(resolvedOfflinePath)).toString()
            } else {
                resolvedSelected.uri
            }
            if (resolvedOfflinePath == null) {
                AudioSessionBridge.registerStreamUserAgent(playableUri, resolvedSelected.streamUserAgent)
            }

            val mediaItem = MediaItem.Builder()
                .setMediaId(resolvedSelected.id)
                .setUri(playableUri)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(resolvedSelected.title)
                        .setArtist(resolvedSelected.artist)
                        .setAlbumTitle(resolvedSelected.album)
                        .setArtworkUri(resolvedSelected.coverUri?.let { Uri.parse(it) })
                        .build()
                )
                .build()

            controller?.let { mc ->
                mc.setMediaItems(listOf(mediaItem), 0, 0L)
                mc.prepare()
                mc.play()
            }
        }
    }

    fun togglePlayPause() {
        val mc = controller ?: return
        if (mc.mediaItemCount == 0) {
            // Pakai antrean terakhir (playlist) kalau ada, jangan jatuh ke semua lagu perangkat.
            _currentTrack.value?.let { cur ->
                val q = activeQueue.ifEmpty { listOf(cur) }
                playTrack(cur, q)
            }
            return
        }
        if (mc.isPlaying) mc.pause() else mc.play()
    }

    fun seekTo(posMs: Long) {
        controller?.seekTo(posMs)
        _positionMs.value = posMs
    }

    fun skipNext() {
        val q = activeQueue.ifEmpty { tracks.value }
        if (q.isEmpty()) return
        val curIdx = q.indexOfFirst { it.id == _currentTrack.value?.id }

        // Shuffle dicek paling awal: acak di dalam antrean, jangan pernah pindah ke radio.
        if (_shuffleEnabled.value && q.size > 1) {
            playTrack(q[nextShuffledIndex(q, curIdx)], q)
            return
        }

        if (curIdx == q.lastIndex || curIdx < 0) {
            if (queueIsPlaylist) {
                // Playlist: muter ulang dari lagu pertama, JANGAN lari ke rekomendasi YouTube.
                playTrack(q.first(), q)
                return
            }
            // Ujung antrean non-playlist: ambil rekomendasi YouTube (radio).
            loadRelatedAndPlay(q)
            return
        }
        playTrack(q[curIdx + 1], q)
    }

    private var loadingRelated = false

    private fun loadRelatedAndPlay(q: List<Track>) {
        if (loadingRelated) return
        loadingRelated = true
        viewModelScope.launch {
            try {
                val cur = _currentTrack.value ?: q.lastOrNull()
                val vid = cur?.let { t ->
                    when {
                        t.uri.startsWith("piped://") -> t.uri.removePrefix("piped://")
                        t.id.startsWith("yt_") -> t.id.removePrefix("yt_")
                        else -> null
                    }
                }
                if (cur == null || vid.isNullOrBlank()) {
                    playTrack(q.first(), q)
                    return@launch
                }
                showToast("Mencari rekomendasi untuk \"${cur.title}\"...")
                val related = runCatching { repo.relatedTracks(vid) }.getOrNull().orEmpty()
                val fresh = related.filter { r -> q.none { it.id == r.id } }
                if (fresh.isEmpty()) {
                    playTrack(q.first(), q)
                } else {
                    val newQueue = q + fresh
                    activeQueue = newQueue
                    showToast("Lanjut ke rekomendasi YouTube (${fresh.size} lagu)")
                    playTrack(fresh.first(), newQueue)
                }
            } finally {
                loadingRelated = false
            }
        }
    }

    fun skipPrev() {
        val mc = controller
        if (mc != null && mc.currentPosition > 3500L) {
            mc.seekTo(0L)
            return
        }
        val q = activeQueue.ifEmpty { tracks.value }
        if (q.isEmpty()) return
        val curIdx = q.indexOfFirst { it.id == _currentTrack.value?.id }
        val prevIdx = if (curIdx > 0) curIdx - 1 else q.lastIndex
        playTrack(q[prevIdx], q)
    }

    fun toggleShuffle() {
        val next = !_shuffleEnabled.value
        _shuffleEnabled.value = next
        // Urutan acak dibangun ulang dari lagu yang sedang diputar saat shuffle dinyalakan.
        shuffleQueueIds = emptyList()
        shuffleOrder = mutableListOf()
        controller?.shuffleModeEnabled = next
        showToast(if (next) "Acak aktif" else "Acak nonaktif")
    }

    /** Mulai playlist dalam mode acak: shuffle ON, urutan baru, lagu pertama acak. */
    fun playShuffled(queue: List<Track>) {
        if (queue.isEmpty()) return
        if (!_shuffleEnabled.value) {
            _shuffleEnabled.value = true
            controller?.shuffleModeEnabled = true
        }
        shuffleQueueIds = emptyList()
        shuffleOrder = mutableListOf()
        val start = queue[Random.nextInt(queue.size)]
        showToast("Acak aktif")
        playTrack(start, queue)
    }

    fun cycleRepeat() {
        val next = PlaybackBridge.cycleRepeat()
        _repeatMode.value = next
        controller?.repeatMode = next
        val msg = when (next) {
            Player.REPEAT_MODE_ONE -> "Ulangi satu lagu"
            Player.REPEAT_MODE_ALL -> "Ulangi antrean"
            else -> "Ulangi nonaktif"
        }
        showToast(msg)
    }

    fun toggleOfflineOnlyMode() {
        val next = !_offlineOnlyMode.value
        _offlineOnlyMode.value = next
        showToast(if (next) "Mode Offline aktif" else "Mode Online & Offline aktif")
    }

    fun toggleCarModeManual() {
        val currentEffective = _carModeOverride.value ?: deviceStatus.value.isCarAudio
        _carModeOverride.value = !currentEffective
    }

    fun refreshHardwareDetection() {
        detector.refreshStatus()
        showToast("Perangkat audio diperbarui")
    }

    fun scanLocalFiles() {
        viewModelScope.launch {
            val count = repo.refreshLocalAudio()
            showToast("Ditemukan $count lagu lokal di HP")
        }
    }

    fun syncNavidrome(config: NavidromeConfig) {
        viewModelScope.launch {
            _navidromeSyncBusy.value = true
            val res = repo.syncNavidrome(config)
            _navidromeSyncBusy.value = false
            _navidromeStatusMsg.value = res.message
            showToast(res.message)
        }
    }

    fun updatePipedInstance(url: String) {
        repo.updatePipedInstance(url)
        showToast("Instance YouTube Bebas Iklan (Piped) disimpan")
    }

    fun addCustomStream(title: String, artist: String, url: String, codec: String, sampleRateHz: Int, bitDepth: Int) {
        val t = repo.addCustomStreamTrack(title, artist, url, codec, sampleRateHz, bitDepth)
        showToast("Stream \"${t.title}\" ditambahkan")
        playTrack(t)
    }

    fun downloadOffline(track: Track) {
        if (downloadNetworkBlocked()) return
        viewModelScope.launch {
            showToast("Mengunduh \"${track.title}\" untuk offline...")
            val res = repo.downloadTrackOffline(track)
            res.onSuccess { path ->
                activeQueue = activeQueue.map { if (it.id == track.id) it.copy(localOfflinePath = path) else it }
                if (_currentTrack.value?.id == track.id) {
                    _currentTrack.value = tracks.value.find { it.id == track.id } ?: _currentTrack.value?.copy(localOfflinePath = path)
                }
                showToast("Tersedia offline: ${track.title}")
            }.onFailure { err ->
                showToast("Gagal unduh: ${err.localizedMessage ?: "Error jaringan"}")
            }
        }
    }

    fun downloadAllOffline(tracks: List<Track>) {
        if (downloadNetworkBlocked()) return
        val targets = tracks.filter { !it.isOfflineAvailable }
        if (targets.isEmpty()) {
            showToast("Semua lagu sudah tersedia offline")
            return
        }
        viewModelScope.launch {
            showToast("Mengunduh ${targets.size} lagu untuk offline...")
            var ok = 0
            for (t in targets) {
                val res = repo.downloadTrackOffline(t)
                if (res.isSuccess) ok++
            }
            showToast("Selesai: $ok/${targets.size} lagu tersedia offline")
        }
    }

    fun removeOffline(track: Track) {
        repo.removeOfflineTrack(track)
        showToast("File offline dihapus")
    }

    fun toggleLike(trackId: String) {
        repo.toggleLike(trackId)
    }

    fun addToPlaylist(playlistId: String, trackId: String) {
        val track = _currentTrack.value?.takeIf { it.id == trackId }
            ?: searchResults.value.firstOrNull { it.id == trackId }
            ?: tracks.value.firstOrNull { it.id == trackId }
            ?: repo.playlistTracks.value.values.flatten().firstOrNull { it.id == trackId }
        if (track != null) repo.addTrackToPlaylist(playlistId, track)
        else repo.addTrackToPlaylist(playlistId, trackId)
        val name = playlists.value.firstOrNull { it.id == playlistId }?.name ?: "playlist"
        showToast("Ditambahkan ke $name")
    }

    fun createPlaylist(name: String, desc: String, trackId: String? = null) {
        repo.createPlaylist(name, desc, trackId)
        showToast("Playlist \"$name\" dibuat")
    }

    // Equalizer Controls
    fun setEqEnabled(enabled: Boolean) {
        val updated = eqState.value.copy(enabled = enabled)
        applyAndSaveEq(updated)
    }

    fun setAutoSwitchEq(enabled: Boolean) {
        val updated = eqState.value.copy(autoSwitchOnDevice = enabled)
        applyAndSaveEq(updated)
    }

    fun selectEqPreset(presetName: String) {
        val bands = EqPresets.PRESETS[presetName] ?: return
        val updated = eqState.value.copy(
            enabled = true,
            presetName = presetName,
            bandGainsDb = bands
        )
        applyAndSaveEq(updated)
    }

    fun updateEqBand(index: Int, gainDb: Float) {
        val mutable = eqState.value.bandGainsDb.toMutableList()
        if (index in mutable.indices) {
            mutable[index] = gainDb.coerceIn(-12f, 12f)
        }
        val updated = eqState.value.copy(
            enabled = true,
            presetName = "Custom",
            bandGainsDb = mutable
        )
        applyAndSaveEq(updated)
    }

    fun updatePreAmp(preAmpDb: Float) {
        val updated = eqState.value.copy(preAmpDb = preAmpDb.coerceIn(-6f, 6f))
        applyAndSaveEq(updated)
    }

    private fun applyAndSaveEq(newState: EqState) {
        repo.updateEqState(newState)
        AudioSessionBridge.dsp.applyEqState(newState)
    }

    fun showToast(msg: String) {
        _statusToast.value = msg
        viewModelScope.launch {
            delay(2600L)
            if (_statusToast.value == msg) _statusToast.value = null
        }
    }

    override fun onCleared() {
        PlaybackBridge.onNextRequested = null
        PlaybackBridge.onPrevRequested = null
        detector.release()
        controllerFuture?.let { MediaController.releaseFuture(it) }
        super.onCleared()
    }
}
