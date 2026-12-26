package com.sonora.hifi.data

import android.content.Context
import com.sonora.hifi.model.EqState
import com.sonora.hifi.model.NavidromeConfig
import com.sonora.hifi.model.PersistedStore
import com.sonora.hifi.model.Playlist
import com.sonora.hifi.model.Track
import com.sonora.hifi.model.TrackSourceType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

class SonoraRepository(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = false
    }
    private val storeFile = File(context.filesDir, "sonora_store.json")
    private val localScanner = LocalAudioScanner(context)
    private val navidromeClient = NavidromeClient()
    private val streamClient = AdFreeStreamClient()
    val downloadManager = OfflineDownloadManager(context)

    private var persisted = loadStore()

    private val demoTracks = listOf(
        Track(
            id = "demo_kemang_96k",
            title = "Hujan di Kemang",
            artist = "Senja & Kopi",
            album = "Nocturne 96kHz",
            genre = "Lo-Fi",
            durationMs = 8000L,
            sourceType = TrackSourceType.DEMO_HIRES,
            uri = "asset:///demo/kemang_rain_96k.wav",
            bitDepth = 24,
            sampleRateHz = 96000,
            codec = "WAV",
            bitrateKbps = 4608,
            accentHex = 0xFF1DB954L,
            secondaryHex = 0xFF123228L,
            lyrics = listOf(
                "24-bit / 96 kHz Master PCM Signal",
                "Rintik hujan jatuh di kaca jendela",
                "Secangkir kopi hangat menemani malam",
                "Biarkan nada hangat menenangkan pikiranmu"
            )
        ),
        Track(
            id = "demo_neon_48k",
            title = "Neon Jakarta 1988",
            artist = "Kavinsky Nusantara",
            album = "Analog Tape",
            genre = "Synthwave",
            durationMs = 10000L,
            sourceType = TrackSourceType.DEMO_HIRES,
            uri = "asset:///demo/neon_jakarta_48k.wav",
            bitDepth = 24,
            sampleRateHz = 48000,
            codec = "WAV",
            bitrateKbps = 2304,
            accentHex = 0xFFE13300L,
            secondaryHex = 0xFF331814L,
            lyrics = listOf(
                "Melaju kencang di jalan layang tengah malam",
                "Lampu neon memantul di kap mobil klasik",
                "Synth analog berdetak seirama detak jantung"
            )
        ),
        Track(
            id = "demo_ubud_48k",
            title = "Pagi di Ubud",
            artist = "Raka Pratama",
            album = "Acoustic Chamber",
            genre = "Acoustic",
            durationMs = 10000L,
            sourceType = TrackSourceType.DEMO_HIRES,
            uri = "asset:///demo/ubud_morning_48k.wav",
            bitDepth = 24,
            sampleRateHz = 48000,
            codec = "WAV",
            bitrateKbps = 2304,
            accentHex = 0xFF148A08L,
            secondaryHex = 0xFF162C19L,
            lyrics = listOf(
                "Embun pagi menyapa dedaunan hijau",
                "Petikan harmoni mengalun pelan",
                "Angin lembah membawa damai di hati"
            )
        ),
        Track(
            id = "demo_menteng_48k",
            title = "Blue Note Menteng",
            artist = "Trio Sudirman",
            album = "Late Night Jazz",
            genre = "Jazz",
            durationMs = 10000L,
            sourceType = TrackSourceType.DEMO_HIRES,
            uri = "asset:///demo/menteng_jazz_48k.wav",
            bitDepth = 24,
            sampleRateHz = 48000,
            codec = "WAV",
            bitrateKbps = 2304,
            accentHex = 0xFF477D95L,
            secondaryHex = 0xFF172732L,
            lyrics = listOf(
                "Lampu temaram di sudut ruang jazz",
                "Akord tujuh mengalun penuh kehangatan",
                "Biarkan improvisasi berbicara untuk kita"
            )
        )
    )

    private var localTracks: List<Track> = emptyList()
    private var navidromeTracks: List<Track> = emptyList()
    private var liveStreamTracks: List<Track> = persisted.cachedStreamTracks
    private var remotePlaylists: List<Playlist> = emptyList()

    private val _tracks = MutableStateFlow<List<Track>>(emptyList())
    val tracks: StateFlow<List<Track>> = _tracks.asStateFlow()

    private val _searchResults = MutableStateFlow<List<Track>>(emptyList())
    val searchResults: StateFlow<List<Track>> = _searchResults.asStateFlow()

    private val _playlists = MutableStateFlow<List<Playlist>>(emptyList())
    val playlists: StateFlow<List<Playlist>> = _playlists.asStateFlow()

    /** Every track ever seen (home, search, local, playlists) so playlist trackIds always resolve. */
    private val catalog = mutableMapOf<String, Track>()

    private val _playlistTracks = MutableStateFlow<Map<String, List<Track>>>(emptyMap())
    val playlistTracks: StateFlow<Map<String, List<Track>>> = _playlistTracks.asStateFlow()

    private fun registerTracks(list: List<Track>) {
        list.forEach { catalog[it.id] = it }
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

    init {
        QualitySettings.downloadKbps = QualitySettings.kbpsFor(persisted.downloadQuality)
        QualitySettings.streamKbps = QualitySettings.kbpsFor(persisted.streamQuality)
        QualitySettings.downloadWifiOnly = persisted.downloadWifiOnly
        if (persisted.playlists.isEmpty()) {
            persisted = persisted.copy(
                playlists = listOf(
                    Playlist(
                        id = "pl_master",
                        name = "Hi-Res Master Mix",
                        description = "Kualitas 24-bit WAV siap dengar offline.",
                        trackIds = demoTracks.map { it.id },
                        accentHex = 0xFF1DB954L
                    ),
                    Playlist(
                        id = "pl_drive",
                        name = "Night Drive",
                        description = "Nuansa malam untuk perjalanan & Car Audio.",
                        trackIds = listOf("demo_neon_48k", "demo_menteng_48k", "demo_kemang_96k"),
                        accentHex = 0xFFE13300L
                    )
                ),
                likedTrackIds = listOf("demo_kemang_96k", "demo_menteng_48k")
            )
            saveStore()
        }
        _likedIds.value = persisted.likedTrackIds.toSet()
        rebuildPlaylists()
        rebuildTrackList()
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
        try {
            storeFile.writeText(json.encodeToString(persisted))
        } catch (_: Throwable) {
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
        val merged = (liveStreamTracks + persisted.cachedStreamTracks + demoTracks + localTracks + navidromeTracks + persisted.customTracks)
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
        if (bundle.featuredPlaylists.isNotEmpty()) {
            remotePlaylists = bundle.featuredPlaylists
            rebuildPlaylists()
        }
        rebuildTrackList()
        return bundle.trendingTracks.size
    }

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

    suspend fun resolvePlayableTrack(track: Track, forDownload: Boolean = false): Track {
        if (track.sourceType == TrackSourceType.PIPED_STREAM && track.localOfflinePath == null) {
            val vid = track.uri.removePrefix("piped://")
            val capKbps = if (forDownload) QualitySettings.downloadKbps else QualitySettings.streamKbps
            val stream = streamClient.resolveYouTubeAudio(persisted.navidromeConfig.pipedInstanceUrl, vid, capKbps)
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
        val resolved = resolvePlayableTrack(track, forDownload = true)
        val res = downloadManager.downloadTrack(resolved)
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

    fun updateEqState(newState: EqState) {
        _eqState.value = newState
        persisted = persisted.copy(eqState = newState)
        saveStore()
    }
}
