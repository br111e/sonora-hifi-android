package com.sonora.hifi.data

import android.content.Context
import com.sonora.hifi.model.EqState
import com.sonora.hifi.model.NavidromeConfig
import com.sonora.hifi.model.PersistedStore
import com.sonora.hifi.model.Playlist
import com.sonora.hifi.model.SearchCategory
import com.sonora.hifi.model.SearchHistoryItem
import com.sonora.hifi.model.Track
import com.sonora.hifi.model.TrackSourceType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

class SonoraRepository(private val context: Context) {

    companion object {
        const val SEARCH_HISTORY_TTL_MS = 30L * 24L * 60L * 60L * 1000L
        private const val MAX_SEARCH_HISTORY = 30

        val DEFAULT_SEARCH_CATEGORIES = listOf(
            SearchCategory(title = "Tangga Lagu", subtitle = "Terpopuler minggu ini", isChart = true),
            SearchCategory(title = "Electronic", subtitle = "Energi · Synth"),
            SearchCategory(title = "Hip-Hop", subtitle = "Beat · Flow"),
            SearchCategory(title = "Pop", subtitle = "Melodi · Segar"),
            SearchCategory(title = "Lo-Fi", subtitle = "Tenang · Fokus"),
            SearchCategory(title = "Jazz", subtitle = "Hangat · Klasik"),
            SearchCategory(title = "Akustik", subtitle = "Natural · Pagi")
        )
    }

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = false
    }
    private val storeFile = File(context.filesDir, "sonora_store.json")
    private val localScanner = LocalAudioScanner(context)
    private val navidromeClient = NavidromeClient()
    private val streamClient = AdFreeStreamClient()
    val downloadManager = OfflineDownloadManager(context)

    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val saveExecutor = java.util.concurrent.Executors.newSingleThreadExecutor()

    @Volatile
    private var persisted = PersistedStore()

    // Semua lagu sekarang dari YouTube / file lokal — tidak ada lagi track demo bawaan APK.
    private val demoTracks: List<Track> = emptyList()

    private var localTracks: List<Track> = emptyList()
    private var navidromeTracks: List<Track> = emptyList()
    private var liveStreamTracks: List<Track> = persisted.cachedStreamTracks
    private var remotePlaylists: List<Playlist> = emptyList()

    private val _tracks = MutableStateFlow<List<Track>>(emptyList())
    val tracks: StateFlow<List<Track>> = _tracks.asStateFlow()

    private val _searchResults = MutableStateFlow<List<Track>>(emptyList())
    val searchResults: StateFlow<List<Track>> = _searchResults.asStateFlow()

    private val _searchHistory = MutableStateFlow<List<String>>(emptyList())
    val searchHistory: StateFlow<List<String>> = _searchHistory.asStateFlow()

    private val _moodCategories = MutableStateFlow<List<SearchCategory>>(DEFAULT_SEARCH_CATEGORIES)
    val moodCategories: StateFlow<List<SearchCategory>> = _moodCategories.asStateFlow()

    private val _playlists = MutableStateFlow<List<Playlist>>(emptyList())
    val playlists: StateFlow<List<Playlist>> = _playlists.asStateFlow()

    /** Every track ever seen (home, search, local, playlists) so playlist trackIds always resolve. */
    private val catalog = mutableMapOf<String, Track>()

    private val _playlistTracks = MutableStateFlow<Map<String, List<Track>>>(emptyMap())
    val playlistTracks: StateFlow<Map<String, List<Track>>> = _playlistTracks.asStateFlow()

    private fun registerTracks(list: List<Track>) {
        list.forEach { catalog[it.id] = it }
        if (catalog.size > 600) {
            val keepIds = (persisted.playlists.flatMap { it.trackIds } + catalog.keys.toList().takeLast(400)).toSet()
            val keep = catalog.filterKeys { it in keepIds }
            catalog.clear()
            catalog.putAll(keep)
        }
    }

    private fun applyOffline(list: List<Track>): List<Track> {
        val offlineMap = persisted.offlinePaths
        return list.map { track ->
            val savedPath = offlineMap[track.id]
            if (savedPath != null && File(savedPath).exists()) track.copy(localOfflinePath = savedPath) else track
        }
    }

    private val _likedIds = MutableStateFlow<Set<String>>(emptySet())
    val likedIds: StateFlow<Set<String>> = _likedIds.asStateFlow()

    private val _eqState = MutableStateFlow(persisted.eqState)
    val eqState: StateFlow<EqState> = _eqState.asStateFlow()

    private val _navidromeConfig = MutableStateFlow(persisted.navidromeConfig)
    val navidromeConfig: StateFlow<NavidromeConfig> = _navidromeConfig.asStateFlow()

    private val _downloadQuality = MutableStateFlow(persisted.downloadQuality)
    val downloadQuality: StateFlow<String> = _downloadQuality.asStateFlow()
    private val _streamQuality = MutableStateFlow(persisted.streamQuality)
    val streamQuality: StateFlow<String> = _streamQuality.asStateFlow()
    private val _downloadWifiOnly = MutableStateFlow(persisted.downloadWifiOnly)
    val downloadWifiOnly: StateFlow<Boolean> = _downloadWifiOnly.asStateFlow()
    private val _darkMode = MutableStateFlow(persisted.darkMode)
    val darkMode: StateFlow<Boolean> = _darkMode.asStateFlow()

    init {
        // Cold start: load store di background (jangan parse JSON 400 track di main thread).
        ioScope.launch { applyLoadedStore(loadStore()) }
    }

    private fun applyLoadedStore(loaded: PersistedStore) {
        persisted = loaded
        // Bersihkan playlist auto-curated yang sempat dibuat API v1.1.3
        val withoutAuto = persisted.playlists.filterNot { it.id.startsWith("pl_curated_") }
        if (withoutAuto.size != persisted.playlists.size) {
            persisted = persisted.copy(playlists = withoutAuto)
            saveStore()
        }
        // Migrasi nama preset lama (v1.0.13 sempat menamai "Dolby Atmos") -> "Wide Stage"
        if (persisted.eqState.presetName == "Dolby Atmos") {
            val wide = com.sonora.hifi.model.EqPresets.PRESETS["Wide Stage"] ?: emptyList()
            persisted = persisted.copy(eqState = persisted.eqState.copy(presetName = "Wide Stage", bandGainsDb = wide))
            saveStore()
        }
        QualitySettings.downloadKbps = QualitySettings.kbpsFor(persisted.downloadQuality)
        QualitySettings.streamKbps = QualitySettings.kbpsFor(persisted.streamQuality)
        QualitySettings.downloadWifiOnly = persisted.downloadWifiOnly
        // Bersihkan sisa track demo bawaan APK lama dari data tersimpan.
        val cleanedPlaylists = persisted.playlists
            .map { pl -> pl.copy(trackIds = pl.trackIds.filterNot { it.startsWith("demo_") }) }
            .filter { it.trackIds.isNotEmpty() }
        val cleanedLiked = persisted.likedTrackIds.filterNot { it.startsWith("demo_") }
        val cleanedCache = persisted.cachedStreamTracks.filterNot { it.id.startsWith("demo_") }
        if (cleanedPlaylists != persisted.playlists ||
            cleanedLiked != persisted.likedTrackIds ||
            cleanedCache != persisted.cachedStreamTracks
        ) {
            persisted = persisted.copy(
                playlists = cleanedPlaylists,
                likedTrackIds = cleanedLiked,
                cachedStreamTracks = cleanedCache
            )
            saveStore()
        }
        val prunedHistory = pruneHistory(persisted.searchHistory)
        if (prunedHistory.size != persisted.searchHistory.size) {
            persisted = persisted.copy(searchHistory = prunedHistory)
            saveStore()
        }
        _searchHistory.value = prunedHistory.map { it.query }
        if (persisted.cachedMoodCategories.isNotEmpty()) {
            _moodCategories.value = persisted.cachedMoodCategories
        }
        _eqState.value = persisted.eqState
        _navidromeConfig.value = persisted.navidromeConfig
        _downloadQuality.value = persisted.downloadQuality
        _streamQuality.value = persisted.streamQuality
        _downloadWifiOnly.value = persisted.downloadWifiOnly
        _darkMode.value = persisted.darkMode
        liveStreamTracks = persisted.cachedStreamTracks
        registerTracks(persisted.savedTracks)
        _likedIds.value = persisted.likedTrackIds.toSet()
        rebuildPlaylists()
        rebuildTrackList()
        _loaded.value = true
    }

    private fun pruneHistory(list: List<SearchHistoryItem>): List<SearchHistoryItem> {
        val cutoff = System.currentTimeMillis() - SEARCH_HISTORY_TTL_MS
        return list
            .filter { it.query.isNotBlank() && it.timestampMs >= cutoff }
            .sortedByDescending { it.timestampMs }
            .distinctBy { it.query.lowercase() }
            .take(MAX_SEARCH_HISTORY)
    }

    private fun loadStore(): PersistedStore {
        return try {
            if (storeFile.exists()) {
                json.decodeFromString<PersistedStore>(storeFile.readText())
            } else {
                PersistedStore()
            }
        } catch (_: Throwable) {
            PersistedStore()
        }
    }

    private fun saveStore() {
        val snapshot = persisted
        saveExecutor.execute {
            try {
                storeFile.writeText(json.encodeToString(snapshot))
            } catch (_: Throwable) {
            }
        }
    }

    private fun rebuildPlaylists() {
        val all = persisted.playlists + remotePlaylists
        _playlists.value = all
        _playlistTracks.value = all.associate { pl ->
            pl.id to applyOffline(
                pl.trackIds.mapNotNull { id ->
                    catalog[id] ?: _tracks.value.firstOrNull { it.id == id } ?: _searchResults.value.firstOrNull { it.id == id }
                }
            )
        }
    }

    private fun rebuildTrackList() {
        val merged = (liveStreamTracks + persisted.cachedStreamTracks + localTracks + navidromeTracks + persisted.customTracks)
            .distinctBy { it.id }
        registerTracks(merged)
        _tracks.value = applyOffline(merged)
        // keep playlist resolution & search results in sync with latest offline paths
        _playlistTracks.value = _playlists.value.associate { pl ->
            pl.id to applyOffline(
                pl.trackIds.mapNotNull { id ->
                    catalog[id] ?: merged.firstOrNull { it.id == id } ?: _searchResults.value.firstOrNull { it.id == id }
                }
            )
        }
        if (_searchResults.value.isNotEmpty()) {
            _searchResults.value = applyOffline(_searchResults.value)
        }
    }

    suspend fun refreshAdFreeDiscovery(): Int {
        val bundle = streamClient.fetchHomeDiscovery()
        if (bundle.trendingTracks.isNotEmpty()) {
            liveStreamTracks = bundle.trendingTracks
            val downloaded = persisted.cachedStreamTracks.filter { persisted.offlinePaths.containsKey(it.id) }
            persisted = persisted.copy(
                cachedStreamTracks = (downloaded + bundle.trendingTracks).distinctBy { it.id }.take(60)
            )
            saveStore()
        }
        // Playlist trending Audius tidak lagi diimpor ke daftar playlist user.
        remotePlaylists = emptyList()
        rebuildTrackList()
        return bundle.trendingTracks.size
    }

    // (curated auto-playlist dihapus — user tidak mau playlist buatan sendiri selain miliknya)

    suspend fun relatedTracks(videoId: String, limit: Int = 25): List<Track> =
        streamClient.relatedTracks(videoId, limit)

    suspend fun searchStreamingAndLocal(query: String, genre: String? = null): List<Track> {
        val remote = if (query.isBlank() && genre.isNullOrBlank()) {
            emptyList()
        } else {
            streamClient.searchTracks(
                query = query,
                genre = genre,
                pipedBaseUrl = persisted.navidromeConfig.pipedInstanceUrl
            )
        }
        val localMatches = if (query.isBlank()) {
            emptyList()
        } else {
            _tracks.value.filter {
                it.title.contains(query, true) ||
                    it.artist.contains(query, true) ||
                    it.genre.contains(query, true)
            }
        }
        val merged = (localMatches + remote).distinctBy { it.id }
        registerTracks(merged)
        val combined = applyOffline(merged)
        _searchResults.value = combined
        return combined
    }

    fun addSearchHistory(rawQuery: String) {
        val clean = rawQuery.trim()
        if (clean.length < 2) return
        val now = System.currentTimeMillis()
        val updated = pruneHistory(
            listOf(SearchHistoryItem(clean, now)) +
                persisted.searchHistory.filterNot { it.query.equals(clean, ignoreCase = true) }
        )
        persisted = persisted.copy(searchHistory = updated)
        _searchHistory.value = updated.map { it.query }
        saveStore()
    }

    fun removeSearchHistory(query: String) {
        val updated = pruneHistory(
            persisted.searchHistory.filterNot { it.query.equals(query, ignoreCase = true) }
        )
        persisted = persisted.copy(searchHistory = updated)
        _searchHistory.value = updated.map { it.query }
        saveStore()
    }

    fun clearSearchHistory() {
        persisted = persisted.copy(searchHistory = emptyList())
        _searchHistory.value = emptyList()
        saveStore()
    }

    suspend fun refreshSearchDiscovery(): Int {
        val fetched = runCatching { streamClient.fetchMoodAndGenres(18) }.getOrNull().orEmpty()
        if (fetched.size >= 4) {
            _moodCategories.value = fetched
            persisted = persisted.copy(cachedMoodCategories = fetched)
            saveStore()
        }
        return fetched.size
    }

    suspend fun browseCategory(category: SearchCategory): List<Track> {
        val remote = streamClient.browseCategory(category, 35)
        registerTracks(remote)
        val combined = applyOffline(remote.distinctBy { it.id })
        _searchResults.value = combined
        return combined
    }

    fun setDownloadQuality(label: String) {
        persisted = persisted.copy(downloadQuality = label)
        QualitySettings.downloadKbps = QualitySettings.kbpsFor(label)
        _downloadQuality.value = label
        saveStore()
    }

    fun setStreamQuality(label: String) {
        persisted = persisted.copy(streamQuality = label)
        QualitySettings.streamKbps = QualitySettings.kbpsFor(label)
        _streamQuality.value = label
        saveStore()
    }

    fun setDownloadWifiOnly(enabled: Boolean) {
        persisted = persisted.copy(downloadWifiOnly = enabled)
        QualitySettings.downloadWifiOnly = enabled
        _downloadWifiOnly.value = enabled
        saveStore()
    }

    fun setDarkMode(enabled: Boolean) {
        persisted = persisted.copy(darkMode = enabled)
        _darkMode.value = enabled
        saveStore()
    }

    /** Returns the verified local file path for a downloaded track, or null if missing/empty. */
    fun offlinePathFor(trackId: String): String? {
        val savedPath = persisted.offlinePaths[trackId] ?: return null
        val f = File(savedPath)
        return if (f.exists() && f.length() > 1024L) savedPath else null
    }

    private fun applyOfflineSingle(track: Track): Track {
        val savedPath = offlinePathFor(track.id) ?: return track
        return if (track.localOfflinePath == savedPath) track else track.copy(localOfflinePath = savedPath)
    }

    private fun extractYouTubeVideoId(track: Track): String? = when {
        track.uri.startsWith("piped://") -> track.uri.removePrefix("piped://").takeIf { it.isNotBlank() }
        track.id.startsWith("yt_") -> track.id.removePrefix("yt_").takeIf { it.isNotBlank() }
        else -> null
    }

    suspend fun resolvePlayableTrack(
        track: Track,
        forDownload: Boolean = false,
        skipClients: Set<String> = emptySet()
    ): Track {
        // Offline-first: ALWAYS prefer verified downloaded file on disk before any network call.
        val offlinePath = offlinePathFor(track.id)
            ?: track.localOfflinePath?.takeIf { val f = File(it); f.exists() && f.length() > 1024L }
        if (offlinePath != null) {
            return track.copy(
                localOfflinePath = offlinePath,
                uri = android.net.Uri.fromFile(File(offlinePath)).toString()
            )
        }
        if (track.sourceType == TrackSourceType.LOCAL || track.sourceType == TrackSourceType.DEMO_HIRES) {
            return track
        }
        if (track.sourceType == TrackSourceType.PIPED_STREAM) {
            val vid = extractYouTubeVideoId(track)
            if (vid != null) {
                val capKbps = if (forDownload) QualitySettings.downloadKbps else QualitySettings.streamKbps
                val stream = streamClient.resolveYouTubeAudio(
                    persisted.navidromeConfig.pipedInstanceUrl,
                    vid,
                    capKbps,
                    skipClients
                )
                if (stream != null) {
                    return track.copy(
                        uri = stream.url,
                        streamUrl = stream.url,
                        streamUserAgent = stream.userAgent,
                        codec = stream.codec,
                        bitrateKbps = stream.bitrateKbps,
                        sampleRateHz = stream.sampleRateHz,
                        bitDepth = stream.bitDepth
                    )
                }
            }
        }
        return track
    }

    suspend fun refreshLocalAudio(): Int {
        localTracks = localScanner.scanDeviceAudio()
        rebuildTrackList()
        return localTracks.size
    }

    suspend fun syncNavidrome(config: NavidromeConfig): NavidromeSyncResult {
        persisted = persisted.copy(navidromeConfig = config)
        _navidromeConfig.value = config
        saveStore()
        if (config.serverUrl.isBlank()) {
            return NavidromeSyncResult(true, "Pengaturan disimpan.")
        }
        val result = navidromeClient.syncServerTracks(config)
        if (result.success) {
            navidromeTracks = result.tracks
            rebuildTrackList()
        }
        return result
    }

    fun updatePipedInstance(url: String) {
        val updated = persisted.navidromeConfig.copy(pipedInstanceUrl = url.trim())
        persisted = persisted.copy(navidromeConfig = updated)
        _navidromeConfig.value = updated
        saveStore()
    }

    fun addCustomStreamTrack(
        title: String,
        artist: String,
        url: String,
        codec: String,
        sampleRateHz: Int,
        bitDepth: Int
    ): Track {
        val track = Track(
            id = "stream_${System.currentTimeMillis()}",
            title = title.ifBlank { "Custom Stream" },
            artist = artist.ifBlank { "Live Stream" },
            album = "Stream URL",
            genre = "Hi-Res Stream",
            durationMs = 180_000L,
            sourceType = TrackSourceType.CUSTOM_STREAM,
            uri = url.trim(),
            streamUrl = url.trim(),
            bitDepth = bitDepth,
            sampleRateHz = sampleRateHz,
            codec = codec,
            bitrateKbps = if (codec in setOf("FLAC", "WAV", "ALAC")) 2304 else 320,
            accentHex = 0xFF1DB954L,
            secondaryHex = 0xFF1C1F26L
        )
        persisted = persisted.copy(customTracks = persisted.customTracks + track)
        saveStore()
        rebuildTrackList()
        return track
    }

    suspend fun downloadTrackOffline(track: Track): Result<String> {
        val isYouTube = track.sourceType == TrackSourceType.PIPED_STREAM || track.id.startsWith("yt_")
        val triedClients = mutableSetOf<String>()
        var lastResult: Result<String> = Result.failure(IllegalStateException("Download gagal"))
        val maxAttempts = if (isYouTube) 3 else 1

        for (attempt in 1..maxAttempts) {
            val resolved: Track
            var pickedClient = ""
            if (isYouTube && track.localOfflinePath == null) {
                val vid = extractYouTubeVideoId(track)
                val stream = if (vid != null) {
                    streamClient.resolveYouTubeAudio(
                        persisted.navidromeConfig.pipedInstanceUrl,
                        vid,
                        QualitySettings.downloadKbps,
                        triedClients
                    )
                } else null
                if (stream != null) {
                    pickedClient = stream.clientName
                    resolved = track.copy(
                        uri = stream.url,
                        streamUrl = stream.url,
                        streamUserAgent = stream.userAgent,
                        codec = stream.codec,
                        bitrateKbps = stream.bitrateKbps,
                        sampleRateHz = stream.sampleRateHz,
                        bitDepth = stream.bitDepth
                    )
                } else if (attempt == 1) {
                    resolved = track
                } else {
                    break
                }
            } else {
                resolved = resolvePlayableTrack(track, forDownload = true)
            }

            val res = downloadManager.downloadTrack(resolved)
            lastResult = res
            if (res.isSuccess) {
                res.onSuccess { path ->
                    val extraCache = if (persisted.cachedStreamTracks.none { it.id == resolved.id } &&
                        resolved.sourceType in setOf(TrackSourceType.AUDIUS_STREAM, TrackSourceType.PIPED_STREAM)
                    ) {
                        persisted.cachedStreamTracks + resolved
                    } else {
                        persisted.cachedStreamTracks
                    }
                    persisted = persisted.copy(
                        offlinePaths = persisted.offlinePaths + (resolved.id to path),
                        cachedStreamTracks = extraCache
                    )
                    saveStore()
                    rebuildTrackList()
                    rebuildPlaylists()
                }
                return res
            }

            val err = res.exceptionOrNull()
            val is403 = (err is HttpStatusException && err.code == 403) ||
                err?.message?.contains("403") == true
            if (!isYouTube || !is403) break
            if (pickedClient.isNotBlank()) triedClients.add(pickedClient)
        }
        return lastResult
    }

    fun removeOfflineTrack(track: Track) {
        downloadManager.deleteOfflineFile(track.localOfflinePath)
        persisted = persisted.copy(offlinePaths = persisted.offlinePaths - track.id)
        saveStore()
        rebuildTrackList()
        rebuildPlaylists()
    }

    fun toggleLike(trackId: String) {
        val current = _likedIds.value.toMutableSet()
        if (!current.add(trackId)) current.remove(trackId)
        _likedIds.value = current
        persisted = persisted.copy(likedTrackIds = current.toList())
        saveStore()
    }

    fun createPlaylist(name: String, description: String, initialTrackId: String? = null) {
        val pl = Playlist(
            id = "pl_${System.currentTimeMillis()}",
            name = name.trim(),
            description = description.trim().ifBlank { "Playlist kustom" },
            trackIds = listOfNotNull(initialTrackId),
            accentHex = 0xFF1DB954L
        )
        val updated = persisted.playlists + pl
        persisted = persisted.copy(playlists = updated)
        rebuildPlaylists()
        saveStore()
    }

    private val _loaded = MutableStateFlow(false)
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()

    private val _lyricOffset = MutableStateFlow(0L)
    val lyricOffset: StateFlow<Long> = _lyricOffset.asStateFlow()

    fun loadLyricOffset(trackId: String) {
        _lyricOffset.value = persisted.lyricOffsets[trackId] ?: 0L
    }

    fun setLyricOffset(trackId: String, offsetMs: Long) {
        val m = persisted.lyricOffsets.toMutableMap()
        if (offsetMs == 0L) m.remove(trackId) else m[trackId] = offsetMs
        persisted = persisted.copy(lyricOffsets = m)
        _lyricOffset.value = offsetMs
        saveStore()
    }

    private fun sanitizeForPersistence(track: Track): Track {
        val vid = if (track.sourceType == TrackSourceType.PIPED_STREAM && track.id.startsWith("yt_")) {
            track.id.removePrefix("yt_").takeIf { it.isNotBlank() }
        } else null
        return if (vid != null && !track.uri.startsWith("piped://") && track.localOfflinePath == null) {
            track.copy(uri = "piped://$vid", streamUrl = "piped://$vid", streamUserAgent = null)
        } else {
            track
        }
    }

    val lastTrack: Track? get() = persisted.lastTrack?.let { applyOfflineSingle(sanitizeForPersistence(it)) }

    val lastQueue: List<String> get() = persisted.lastQueue
    val lastQueueIsPlaylist: Boolean get() = persisted.lastQueueIsPlaylist

    fun trackById(id: String): Track? {
        val found = catalog[id]
            ?: _tracks.value.firstOrNull { it.id == id }
            ?: _searchResults.value.firstOrNull { it.id == id }
            ?: persisted.savedTracks.firstOrNull { it.id == id }
            ?: persisted.lastTrack?.takeIf { it.id == id }
        return found?.let { applyOfflineSingle(it) }
    }

    /** Simpan antrean aktif supaya setelah app dimatikan paksa, Play tetap di playlist yang sama. */
    fun setLastQueue(trackIds: List<String>, isPlaylist: Boolean, tracks: List<Track> = emptyList()) {
        val cleaned = tracks.map(::sanitizeForPersistence)
        val merged = if (cleaned.isEmpty()) persisted.savedTracks
            else (cleaned + persisted.savedTracks).distinctBy { it.id }.take(400)
        if (persisted.lastQueue == trackIds && persisted.lastQueueIsPlaylist == isPlaylist && merged === persisted.savedTracks) return
        persisted = persisted.copy(lastQueue = trackIds, lastQueueIsPlaylist = isPlaylist, savedTracks = merged)
        if (cleaned.isNotEmpty()) registerTracks(cleaned)
        saveStore()
    }

    fun setLastTrack(track: Track) {
        val cleaned = applyOfflineSingle(sanitizeForPersistence(track))
        if (persisted.lastTrack?.id == cleaned.id && persisted.lastTrack?.localOfflinePath == cleaned.localOfflinePath) return
        persisted = persisted.copy(
            lastTrack = cleaned,
            savedTracks = (listOf(cleaned) + persisted.savedTracks).distinctBy { it.id }.take(400)
        )
        registerTracks(listOf(cleaned))
        saveStore()
    }

    fun isPlaylistQueue(ids: List<String>): Boolean =
        (persisted.playlists + remotePlaylists).any { pl -> pl.trackIds.isNotEmpty() && pl.trackIds == ids }

    private fun persistTracks(list: List<Track>) {
        if (list.isEmpty()) return
        val merged = (list + persisted.savedTracks).distinctBy { it.id }.take(400)
        persisted = persisted.copy(savedTracks = merged)
        registerTracks(merged)
        saveStore()
    }

    fun addTrackToPlaylist(playlistId: String, trackId: String) {
        val updated = persisted.playlists.map { pl ->
            if (pl.id == playlistId && trackId !in pl.trackIds) {
                pl.copy(trackIds = pl.trackIds + trackId)
            } else pl
        }
        persisted = persisted.copy(playlists = updated)
        rebuildPlaylists()
        saveStore()
    }

    fun addTrackToPlaylist(playlistId: String, track: Track) {
        persistTracks(listOf(track))
        val trackId = track.id
        val updated = persisted.playlists.map { pl ->
            if (pl.id == playlistId && trackId !in pl.trackIds) {
                pl.copy(trackIds = pl.trackIds + trackId)
            } else pl
        }
        persisted = persisted.copy(playlists = updated)
        rebuildPlaylists()
        saveStore()
    }

    fun updateEqState(newState: EqState) {
        _eqState.value = newState
        persisted = persisted.copy(eqState = newState)
        saveStore()
    }
}
