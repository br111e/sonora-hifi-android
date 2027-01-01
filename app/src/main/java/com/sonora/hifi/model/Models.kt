package com.sonora.hifi.model

import kotlinx.serialization.Serializable

@Serializable
enum class TrackSourceType {
    AUDIUS_STREAM,
    PIPED_STREAM,
    DEMO_HIRES,
    LOCAL,
    NAVIDROME,
    CUSTOM_STREAM
}

@Serializable
data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val genre: String,
    val durationMs: Long,
    val sourceType: TrackSourceType,
    val uri: String,
    val streamUrl: String? = null,
    val streamUserAgent: String? = null,
    val localOfflinePath: String? = null,
    val coverUri: String? = null,
    val bitDepth: Int = 24,
    val sampleRateHz: Int = 48000,
    val codec: String = "MP3",
    val bitrateKbps: Int = 320,
    val accentHex: Long = 0xFF1DB954L,
    val secondaryHex: Long = 0xFF1E293BL,
    val lyrics: List<String> = emptyList()
) {
    val isOfflineAvailable: Boolean
        get() = sourceType == TrackSourceType.DEMO_HIRES ||
            sourceType == TrackSourceType.LOCAL ||
            !localOfflinePath.isNullOrBlank()

    val isHiRes: Boolean
        get() = bitDepth >= 24 || sampleRateHz >= 48000 || codec.uppercase() in setOf("FLAC", "ALAC", "WAV", "AIFF", "DSD")

    val technicalSpecLabel: String
        get() {
            val khz = if (sampleRateHz % 1000 == 0) {
                "${sampleRateHz / 1000} kHz"
            } else {
                String.format("%.1f kHz", sampleRateHz / 1000.0)
            }
            return "$bitDepth-BIT / $khz • $codec"
        }
}

@Serializable
data class Playlist(
    val id: String,
    val name: String,
    val description: String,
    val trackIds: List<String> = emptyList(),
    val coverUri: String? = null,
    val accentHex: Long = 0xFF1DB954L,
    val isSystem: Boolean = false
)

enum class OutputDeviceCategory {
    AIRPODS,
    APPLE_EARPODS,
    CAR_HEAD_UNIT,
    ANDROID_AUTO,
    BLUETOOTH_HEADSET,
    WIRED_DAC,
    SPEAKER
}

data class AudioDeviceStatus(
    val deviceName: String = "Speaker Perangkat",
    val category: OutputDeviceCategory = OutputDeviceCategory.SPEAKER,
    val isAppleHardware: Boolean = false,
    val isCarAudio: Boolean = false,
    val isHiResCapable: Boolean = false,
    val maxSampleRateHz: Int = 48000,
    val encodingLabel: String = "PCM 16/24-bit",
    val detectionMethod: String = "AudioManager Route",
    val batteryLeft: Int? = null,
    val batteryRight: Int? = null,
    val batteryCase: Int? = null,
    val bluetoothCodecHint: String? = null
)

@Serializable
data class LyricLine(
    val timeMs: Long = -1L,   // -1 = lirik plain (tidak sinkron)
    val text: String = ""
)

@Serializable
data class EqState(
    val enabled: Boolean = true,
    val autoSwitchOnDevice: Boolean = true,
    val presetName: String = "Wide Stage",
    val preAmpDb: Float = 0f,
    val bandGainsDb: List<Float> = listOf(4.5f, 3.5f, 1.5f, 0f, -1f, 0.5f, 2f, 3f, 2.5f, 1.5f)
)

@Serializable
data class NavidromeConfig(
    val serverUrl: String = "",
    val username: String = "",
    val password: String = "",
    val preferRawHiRes: Boolean = true,
    val pipedInstanceUrl: String = ""
)

@Serializable
data class SearchHistoryItem(
    val query: String,
    val timestampMs: Long
)

@Serializable
data class SearchCategory(
    val title: String,
    val browseId: String? = null,
    val params: String? = null,
    val subtitle: String = "",
    val isChart: Boolean = false
)

@Serializable
data class PersistedStore(
    val playlists: List<Playlist> = emptyList(),
    val likedTrackIds: List<String> = emptyList(),
    val customTracks: List<Track> = emptyList(),
    val cachedStreamTracks: List<Track> = emptyList(),
    val offlinePaths: Map<String, String> = emptyMap(),
    val eqState: EqState = EqState(),
    val navidromeConfig: NavidromeConfig = NavidromeConfig(),
    val downloadQuality: String = "256",
    val streamQuality: String = "auto",
    val downloadWifiOnly: Boolean = false,
    val savedTracks: List<Track> = emptyList(),
    val lastTrack: Track? = null,
    val lastQueue: List<String> = emptyList(),
    val lastQueueIsPlaylist: Boolean = false,
    val lyricOffsets: Map<String, Long> = emptyMap(),
    val searchHistory: List<SearchHistoryItem> = emptyList(),
    val cachedMoodCategories: List<SearchCategory> = emptyList(),
    val darkMode: Boolean = false
)

object EqPresets {
    val BAND_FREQUENCIES = listOf("31", "62", "125", "250", "500", "1k", "2k", "4k", "8k", "16k")

    val PRESETS: Map<String, List<Float>> = linkedMapOf(
        "Wide Stage" to listOf(4.5f, 3.5f, 1.5f, 0f, -1f, 0.5f, 2f, 3f, 2.5f, 1.5f),
        "Studio Flat" to listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f),
        "AirPods Tuning" to listOf(2.5f, 3.0f, 1.5f, -0.5f, 0f, 1.5f, 2.5f, 2.0f, 1.0f, 1.5f),
        "Car Audio" to listOf(4.0f, 3.5f, 1.5f, -1.5f, 0.5f, 2.0f, 2.5f, 1.5f, 0.5f, 0f),
        "Warm Vinyl" to listOf(2.0f, 2.5f, 2.0f, 1.0f, 0f, -0.5f, -1.0f, -1.5f, -2.0f, -2.5f),
        "Vocal & Akustik" to listOf(-1.5f, -1.0f, 0f, 1.5f, 3.0f, 3.5f, 2.5f, 1.5f, 0.5f, 0f),
        "Bass Precision" to listOf(5.5f, 4.5f, 2.5f, 0.5f, -0.5f, 0f, 1.0f, 1.5f, 1.0f, 0.5f)
    )
}
