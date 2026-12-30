package com.sonora.hifi.audio

import android.content.Context
import android.content.Intent
import android.media.AudioFocusRequest
import android.media.AudioManager
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.sonora.hifi.SonoraApplication
import com.sonora.hifi.model.EqState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

data class LiveDecoderFormat(
    val codec: String = "PCM",
    val sampleRateHz: Int = 48000,
    val bitDepth: Int = 24,
    val channelCount: Int = 2
)

object AudioSessionBridge {
    val dsp = AudioEngineDsp()

    private val _sessionId = MutableStateFlow(0)
    val sessionId: StateFlow<Int> = _sessionId.asStateFlow()

    private val _liveFormat = MutableStateFlow(LiveDecoderFormat())
    val liveFormat: StateFlow<LiveDecoderFormat> = _liveFormat.asStateFlow()

    private val _playerError = MutableStateFlow<String?>(null)
    val playerError: StateFlow<String?> = _playerError.asStateFlow()

    private val urlUserAgents = java.util.concurrent.ConcurrentHashMap<String, String>()

    fun registerStreamUserAgent(url: String, userAgent: String?) {
        if (url.isNotBlank() && !userAgent.isNullOrBlank()) {
            urlUserAgents[url] = userAgent
        }
    }

    fun userAgentForUrl(url: String): String? = urlUserAgents[url]

    fun reportError(message: String?) {
        _playerError.value = message
    }

    fun updateSession(id: Int, eqState: EqState) {
        _sessionId.value = id
        dsp.attachToSession(id, eqState)
    }

    fun updateFormat(format: Format) {
        val mime = format.sampleMimeType.orEmpty()
        val codecLabel = when {
            mime.contains("flac", true) -> "FLAC"
            mime.contains("alac", true) -> "ALAC"
            mime.contains("raw", true) || mime.contains("pcm", true) -> "PCM/WAV"
            mime.contains("opus", true) -> "OPUS"
            mime.contains("mp4a", true) || mime.contains("aac", true) -> "AAC"
            mime.contains("mpeg", true) -> "MP3"
            else -> mime.substringAfter("/").uppercase().ifBlank { "PCM" }
        }
        val bits = when (format.pcmEncoding) {
            C.ENCODING_PCM_24BIT, C.ENCODING_PCM_24BIT_BIG_ENDIAN -> 24
            C.ENCODING_PCM_32BIT, C.ENCODING_PCM_32BIT_BIG_ENDIAN, C.ENCODING_PCM_FLOAT -> 32
            C.ENCODING_PCM_16BIT -> 16
            else -> if (codecLabel in setOf("FLAC", "ALAC")) 24 else 16
        }
        _liveFormat.value = LiveDecoderFormat(
            codec = codecLabel,
            sampleRateHz = format.sampleRate.takeIf { it > 0 } ?: 48000,
            bitDepth = bits,
            channelCount = format.channelCount.takeIf { it > 0 } ?: 2
        )
    }
}

@OptIn(UnstableApi::class)
class SonoraPlaybackService : MediaLibraryService() {

    private var mediaLibrarySession: MediaLibrarySession? = null
    private lateinit var player: ExoPlayer

    companion object {
        const val ROOT_ID = "sonora_root"
        const val FOLDER_DEMO = "folder_demo"
        const val FOLDER_OFFLINE = "folder_offline"
    }

    override fun onCreate() {
        super.onCreate()

        val okHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val req = chain.request()
                val customUa = AudioSessionBridge.userAgentForUrl(req.url.toString())
                val updated = if (customUa != null) {
                    req.newBuilder().header("User-Agent", customUa).build()
                } else {
                    req
                }
                chain.proceed(updated)
            }
            .build()

        val httpFactory = OkHttpDataSource.Factory(okHttpClient)
            .setUserAgent("SonoraHiFi-Android/1.0")
        val dataSourceFactory = DefaultDataSource.Factory(this, httpFactory)

        val renderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(true)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .build()
            }
        }.setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            // Izinkan Dolby Atmos / Spatial Audio sistem memproses output kita.
            .setSpatializationBehavior(C.SPATIALIZATION_BEHAVIOR_AUTO)
            .build()

        val loadControl = androidx.media3.exoplayer.DefaultLoadControl.Builder()
            .setBufferDurationsMs(15_000, 30_000, 2_000, 4_000)
            .build()

        // Satu audio session untuk seluruh proses: efek EQ/DSP dibuat SEKALI, bukan tiap lagu.
        // Tanpa ini setiap track baru (ExoPlayer ganti audio session id) membuat DynamicsProcessing
        // + Virtualizer baru terus-menerus → native audio effect menumpuk dan di HP RAM 2/4 GB
        // app force close setelah beberapa lagu.
        val audioManager = getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager
        val fixedAudioSessionId = runCatching { audioManager.generateAudioSessionId() }.getOrDefault(0)

        player = ExoPlayer.Builder(this, renderersFactory)
            .setLoadControl(loadControl)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .setAudioAttributes(audioAttributes, false)
            .setHandleAudioBecomingNoisy(true)
            .build()

        if (fixedAudioSessionId != 0) {
            runCatching { player.setAudioSessionId(fixedAudioSessionId) }
        }

        // Audio focus sendiri (bukan handleAudioFocus bawaan ExoPlayer yang default-nya tidak
        // ducking penuh). Saat Google Maps / TTS navigasi minta fokus, volume musik diturunkan
        // ke 12% supaya suara petunjuk jelas terdengar, lalu dikembalikan ke 100%.
        val audioFocusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                android.media.AudioAttributes.Builder()
                    .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                    .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setAcceptsDelayedFocusGain(false)
            .setWillPauseWhenDucked(false)
            .setOnAudioFocusChangeListener { focusChange ->
                when (focusChange) {
                    AudioManager.AUDIOFOCUS_LOSS -> {
                        player.volume = 1f
                        player.playWhenReady = false
                    }
                    AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
                    AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                        player.volume = 0.12f
                    }
                    AudioManager.AUDIOFOCUS_GAIN -> {
                        player.volume = 1f
                    }
                }
            }
            .build()
        var hasAudioFocus = false
        fun requestFocus() {
            if (hasAudioFocus) return
            runCatching {
                val res = audioManager.requestAudioFocus(audioFocusRequest)
                hasAudioFocus = res == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            }
        }
        fun releaseFocus() {
            if (!hasAudioFocus) return
            hasAudioFocus = false
            runCatching { audioManager.abandonAudioFocusRequest(audioFocusRequest) }
            player.volume = 1f
        }
        player.addListener(object : Player.Listener {
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (playWhenReady) requestFocus() else releaseFocus()
            }
        })

        val repo = (applicationContext as? SonoraApplication)?.repository
        val initialEq = repo?.eqState?.value ?: EqState()

        player.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                val eq = repo?.eqState?.value ?: initialEq
                AudioSessionBridge.updateSession(if (fixedAudioSessionId != 0) fixedAudioSessionId else audioSessionId, eq)
            }

            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                val msg = error.cause?.localizedMessage ?: error.localizedMessage ?: "Gagal memutar stream"
                AudioSessionBridge.reportError("Gagal memutar: $msg")
            }
        })

        player.addAnalyticsListener(object : AnalyticsListener {
            override fun onAudioInputFormatChanged(
                eventTime: AnalyticsListener.EventTime,
                format: Format,
                decoderReuseEvaluation: androidx.media3.exoplayer.DecoderReuseEvaluation?
            ) {
                AudioSessionBridge.updateFormat(format)
            }

            override fun onAudioSessionIdChanged(
                eventTime: AnalyticsListener.EventTime,
                audioSessionId: Int
            ) {
                val eq = repo?.eqState?.value ?: initialEq
                AudioSessionBridge.updateSession(if (fixedAudioSessionId != 0) fixedAudioSessionId else audioSessionId, eq)
            }
        })

        val sessionForDsp = if (fixedAudioSessionId != 0) fixedAudioSessionId else player.audioSessionId
        if (sessionForDsp != 0) {
            AudioSessionBridge.updateSession(sessionForDsp, initialEq)
        }

        mediaLibrarySession = MediaLibrarySession.Builder(this, player, LibraryCallback())
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? {
        return mediaLibrarySession
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        when (level) {
            android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW,
            android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL,
            android.content.ComponentCallbacks2.TRIM_MEMORY_MODERATE,
            android.content.ComponentCallbacks2.TRIM_MEMORY_COMPLETE ->
                com.sonora.hifi.ui.components.CoverMemory.clear()
        }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val p = mediaLibrarySession?.player
        if (p == null || !p.playWhenReady || p.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        AudioSessionBridge.dsp.release()
        mediaLibrarySession?.run {
            player.release()
            release()
            mediaLibrarySession = null
        }
        super.onDestroy()
    }

    private inner class LibraryCallback : MediaLibrarySession.Callback {
        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<MediaItem>> {
            val root = MediaItem.Builder()
                .setMediaId(ROOT_ID)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle("Sonora Hi-Fi")
                        .setIsBrowsable(true)
                        .setIsPlayable(false)
                        .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
                        .build()
                )
                .build()
            return Futures.immediateFuture(LibraryResult.ofItem(root, params))
        }

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
            val repo = (applicationContext as? SonoraApplication)?.repository
            val tracks = repo?.tracks?.value.orEmpty()

            val items = when (parentId) {
                ROOT_ID -> listOf(
                    browsableItem(FOLDER_DEMO, "Studio Hi-Res Demo"),
                    browsableItem(FOLDER_OFFLINE, "Tersedia Offline (${tracks.count { it.isOfflineAvailable }})")
                )
                FOLDER_DEMO -> tracks.filter { it.sourceType.name == "DEMO_HIRES" }.map { toAutoMediaItem(it) }
                FOLDER_OFFLINE -> tracks.filter { it.isOfflineAvailable }.map { toAutoMediaItem(it) }
                else -> emptyList()
            }
            return Futures.immediateFuture(LibraryResult.ofItemList(ImmutableList.copyOf(items), params))
        }

        private fun browsableItem(id: String, title: String): MediaItem {
            return MediaItem.Builder()
                .setMediaId(id)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(title)
                        .setIsBrowsable(true)
                        .setIsPlayable(false)
                        .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_ALBUMS)
                        .build()
                )
                .build()
        }

        private fun toAutoMediaItem(track: com.sonora.hifi.model.Track): MediaItem {
            val playableUri = track.localOfflinePath?.let { "file://$it" } ?: track.uri
            return MediaItem.Builder()
                .setMediaId(track.id)
                .setUri(playableUri)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(track.title)
                        .setArtist(track.artist)
                        .setAlbumTitle(track.album)
                        .setIsBrowsable(false)
                        .setIsPlayable(true)
                        .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
                        .build()
                )
                .build()
        }
    }
}
