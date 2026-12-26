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
    val downloadManager = OfflineDownloadManager(context)

    private var persisted = loadStore()

    private val demoTracks = listOf(
        Track(
            id = "demo_kemang_96k",
            title = "Hujan di Kemang (Studio Master)",
            artist = "Senja & Kopi",
            album = "Nocturne 96kHz Sessions",
            genre = "Lo-Fi Hi-Res",
            durationMs = 8000L,
            sourceType = TrackSourceType.DEMO_HIRES,
            uri = "asset:///demo/kemang_rain_96k.wav",
            bitDepth = 24,
            sampleRateHz = 96000,
            codec = "WAV",
            bitrateKbps = 4608,
            accentHex = 0xFFE85D2AL,
            secondaryHex = 0xFF1F242DL,
            lyrics = listOf(
                "24-bit / 96 kHz Master PCM Signal",
                "Rintik hujan jatuh di kaca jendela",
                "Secangkir kopi hangat menemani malam",
                "Biarkan nada analog menenangkan pikiranmu"
            )
        ),
        Track(
            id = "demo_neon_48k",
            title = "Neon Jakarta 1988",
            artist = "Kavinsky Nusantara",
            album = "Analog Tape Masters",
            genre = "Synthwave",
            durationMs = 10000L,
            sourceType = TrackSourceType.DEMO_HIRES,
            uri = "asset:///demo/neon_jakarta_48k.wav",
            bitDepth = 24,
            sampleRateHz = 48000,
            codec = "WAV",
            bitrateKbps = 2304,
            accentHex = 0xFFF59E0BL,
            secondaryHex = 0xFF281D1EL,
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
            genre = "Akustik",
            durationMs = 10000L,
            sourceType = TrackSourceType.DEMO_HIRES,
            uri = "asset:///demo/ubud_morning_48k.wav",
            bitDepth = 24,
            sampleRateHz = 48000,
            codec = "WAV",
            bitrateKbps = 2304,
            accentHex = 0xFF22C55EL,
            secondaryHex = 0xFF1B2721L,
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
            album = "Late Night Sessions",
            genre = "Jazz Malam",
            durationMs = 10000L,
            sourceType = TrackSourceType.DEMO_HIRES,
            uri = "asset:///demo/menteng_jazz_48k.wav",
            bitDepth = 24,
            sampleRateHz = 48000,
            codec = "WAV",
            bitrateKbps = 2304,
            accentHex = 0xFF38BDF8L,
            secondaryHex = 0xFF1B222BL,
            lyrics = listOf(
                "Lampu temaram di sudut ruang jazz",
                "Akord tujuh mengalun penuh kehangatan",
                "Biarkan improvisasi berbicara untuk kita"
            )
        )
    )

    private var localTracks: List<Track> = emptyList()
    private var navidromeTracks: List<Track> = emptyList()

    private val _tracks = MutableStateFlow<List<Track>>(emptyList())
    val tracks: StateFlow<List<Track>> = _tracks.asStateFlow()

    private val _playlists = MutableStateFlow<List<Playlist>>(emptyList())
    val playlists: StateFlow<List<Playlist>> = _playlists.asStateFlow()

    private val _likedIds = MutableStateFlow<Set<String>>(emptySet())
    val likedIds: StateFlow<Set<String>> = _likedIds.asStateFlow()

    private val _eqState = MutableStateFlow(persisted.eqState)
    val eqState: StateFlow<EqState> = _eqState.asStateFlow()

    private val _navidromeConfig = MutableStateFlow(persisted.navidromeConfig)
    val navidromeConfig: StateFlow<NavidromeConfig> = _navidromeConfig.asStateFlow()

    init {
        if (persisted.playlists.isEmpty()) {
            persisted = persisted.copy(
                playlists = listOf(
                    Playlist(
                        id = "pl_master",
                        name = "Studio Master 24-Bit",
                        description = "Koleksi rekaman lossless bawaan siap putar offline.",
                        trackIds = demoTracks.map { it.id }
                    ),
                    Playlist(
                        id = "pl_drive",
                        name = "Night Drive",
                        description = "Tuning optimal untuk head unit mobil & EarPods.",
                        trackIds = listOf("demo_neon_48k", "demo_menteng_48k", "demo_kemang_96k")
                    )
                ),
                likedTrackIds = listOf("demo_kemang_96k", "demo_menteng_48k")
            )
            saveStore()
        }
        _playlists.value = persisted.playlists
        _likedIds.value = persisted.likedTrackIds.toSet()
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

    private fun rebuildTrackList() {
        val offlineMap = persisted.offlinePaths
        val merged = (demoTracks + localTracks + navidromeTracks + persisted.customTracks)
            .distinctBy { it.id }
            .map { track ->
                val savedPath = offlineMap[track.id]
                if (savedPath != null && File(savedPath).exists()) {
                    track.copy(localOfflinePath = savedPath)
                } else {
                    track
                }
            }
        _tracks.value = merged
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
        val result = navidromeClient.syncServerTracks(config)
        if (result.success) {
            navidromeTracks = result.tracks
            rebuildTrackList()
        }
        return result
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
            title = title.ifBlank { "Custom Hi-Res Stream" },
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
            accentHex = 0xFFE85D2AL,
            secondaryHex = 0xFF20222CL
        )
        persisted = persisted.copy(customTracks = persisted.customTracks + track)
        saveStore()
        rebuildTrackList()
        return track
    }

    suspend fun downloadTrackOffline(track: Track): Result<String> {
        val res = downloadManager.downloadTrack(track)
        res.onSuccess { path ->
            persisted = persisted.copy(offlinePaths = persisted.offlinePaths + (track.id to path))
            saveStore()
            rebuildTrackList()
        }
        return res
    }

    fun removeOfflineTrack(track: Track) {
        downloadManager.deleteOfflineFile(track.localOfflinePath)
        persisted = persisted.copy(offlinePaths = persisted.offlinePaths - track.id)
        saveStore()
        rebuildTrackList()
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
            description = description.trim().ifBlank { "Playlist Hi-Fi kustom" },
            trackIds = listOfNotNull(initialTrackId)
        )
        val updated = persisted.playlists + pl
        persisted = persisted.copy(playlists = updated)
        _playlists.value = updated
        saveStore()
    }

    fun addTrackToPlaylist(playlistId: String, trackId: String) {
        val updated = persisted.playlists.map { pl ->
            if (pl.id == playlistId && trackId !in pl.trackIds) {
                pl.copy(trackIds = pl.trackIds + trackId)
            } else pl
        }
        persisted = persisted.copy(playlists = updated)
        _playlists.value = updated
        saveStore()
    }

    fun updateEqState(newState: EqState) {
        _eqState.value = newState
        persisted = persisted.copy(eqState = newState)
        saveStore()
    }
}
