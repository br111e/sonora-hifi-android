package com.sonora.hifi.audio

import android.app.ActivityManager
import android.app.PendingIntent
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.Intent
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.sonora.hifi.MainActivity
import com.sonora.hifi.R
import com.sonora.hifi.SonoraApplication
import com.sonora.hifi.model.EqState
import com.sonora.hifi.ui.components.CoverMemory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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

    // Bounded LRU map so long listening sessions never leak URL strings on 4 GB RAM phones.
    private val urlUserAgents = object : LinkedHashMap<String, String>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?): Boolean = size > 32
    }

    fun registerStreamUserAgent(url: String, userAgent: String?) {
        if (url.isNotBlank() && !userAgent.isNullOrBlank()) {
            synchronized(urlUserAgents) { urlUserAgents[url] = userAgent }
        }
    }

    fun userAgentForUrl(url: String): String? = synchronized(urlUserAgents) { urlUserAgents[url] }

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

/** Shared transport bridge between floating notification controls and SonoraViewModel. */
object PlaybackBridge {
    const val ACTION_CYCLE_REPEAT = "app.symphonia.player.ACTION_CYCLE_REPEAT"

    private val _repeatMode = MutableStateFlow(Player.REPEAT_MODE_ALL)
    val repeatMode: StateFlow<Int> = _repeatMode.asStateFlow()

    @Volatile
    var hasQueue: Boolean = true

    @Volatile
    var onNextRequested: (() -> Unit)? = null

    @Volatile
    var onPrevRequested: (() -> Unit)? = null

    fun setRepeatMode(mode: Int) {
        val normalized = when (mode) {
            Player.REPEAT_MODE_ONE -> Player.REPEAT_MODE_ONE
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_OFF
            else -> Player.REPEAT_MODE_ALL
        }
        _repeatMode.value = normalized
    }

    fun cycleRepeat(): Int {
        val next = when (_repeatMode.value) {
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            Player.REPEAT_MODE_ONE -> Player.REPEAT_MODE_OFF
            else -> Player.REPEAT_MODE_ALL
        }
        _repeatMode.value = next
        return next
    }
}

@OptIn(UnstableApi::class)
class SonoraPlaybackService : MediaLibraryService() {

    private var mediaLibrarySession: MediaLibrarySession? = null
    private lateinit var player: ExoPlayer
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    companion object {
        const val ROOT_ID = "sonora_root"
        const val FOLDER_DEMO = "folder_demo"
        const val FOLDER_OFFLINE = "folder_offline"
    }

    private fun isLowRamDevice(): Boolean {
        return try {
            val am = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val info = ActivityManager.MemoryInfo()
            am.getMemoryInfo(info)
            am.isLowRamDevice || info.totalMem <= 4_800_000_000L
        } catch (_: Throwable) {
            false
        }
    }

    private fun buildRepeatButton(repeatMode: Int): CommandButton {
        val (label, iconRes) = when (repeatMode) {
            Player.REPEAT_MODE_ONE -> "Ulangi 1" to R.drawable.ic_repeat_one
            Player.REPEAT_MODE_ALL -> "Ulangi Semua" to R.drawable.ic_repeat_all
            else -> "Ulangi Off" to R.drawable.ic_repeat_off
        }
        return CommandButton.Builder()
            .setDisplayName(label)
            .setIconResId(iconRes)
            .setEnabled(true)
            .setSessionCommand(SessionCommand(PlaybackBridge.ACTION_CYCLE_REPEAT, Bundle.EMPTY))
            .build()
    }

    private fun applyRepeatToExo(mode: Int) {
        if (::player.isInitialized) {
            player.repeatMode = if (mode == Player.REPEAT_MODE_ONE) {
                Player.REPEAT_MODE_ONE
            } else {
                Player.REPEAT_MODE_OFF
            }
        }
    }

    private fun dispatchSkip(delta: Int) {
        val cb = if (delta >= 0) PlaybackBridge.onNextRequested else PlaybackBridge.onPrevRequested
        if (cb != null) {
            cb.invoke()
            return
        }
        // Fallback when Android killed MainActivity on a 4 GB RAM device: advance directly in service.
        val repo = (applicationContext as? SonoraApplication)?.repository ?: return
        serviceScope.launch {
            val queue = repo.lastQueue.mapNotNull { id -> repo.trackById(id) }
                .ifEmpty { repo.tracks.value }
            if (queue.isEmpty()) return@launch
            val currentId = player.currentMediaItem?.mediaId ?: repo.lastTrack?.id
            val curIdx = queue.indexOfFirst { it.id == currentId }
            val targetIdx = if (delta >= 0) {
                if (curIdx < 0 || curIdx >= queue.lastIndex) 0 else curIdx + 1
            } else {
                if (curIdx > 0) curIdx - 1 else queue.lastIndex
            }
            val resolved = withContext(Dispatchers.IO) {
                runCatching { repo.resolvePlayableTrack(queue[targetIdx]) }.getOrNull() ?: queue[targetIdx]
            }
            val offlinePath = repo.offlinePathFor(resolved.id) ?: resolved.localOfflinePath
            if (offlinePath == null && resolved.uri.startsWith("piped://")) {
                AudioSessionBridge.reportError("Offline / gagal memuat lagu berikutnya")
                return@launch
            }
            val playableUri = if (offlinePath != null) {
                Uri.fromFile(java.io.File(offlinePath)).toString()
            } else {
                resolved.uri
            }
            if (offlinePath == null) {
                AudioSessionBridge.registerStreamUserAgent(playableUri, resolved.streamUserAgent)
            }
            repo.setLastTrack(resolved)
            val item = MediaItem.Builder()
                .setMediaId(resolved.id)
                .setUri(playableUri)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(resolved.title)
                        .setArtist(resolved.artist)
                        .setAlbumTitle(resolved.album)
                        .setArtworkUri(resolved.coverUri?.let { Uri.parse(it) })
                        .build()
                )
                .build()
            player.setMediaItems(listOf(item), 0, 0L)
            player.prepare()
            player.play()
        }
    }

    override fun onCreate() {
        super.onCreate()

        val lowRam = isLowRamDevice()

        val notificationProvider = DefaultMediaNotificationProvider(this).apply {
            setSmallIcon(R.drawable.ic_sonora_launcher)
        }
        setMediaNotificationProvider(notificationProvider)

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
            .setUserAgent("Symphonia-Android/1.0")
        val dataSourceFactory = DefaultDataSource.Factory(this, httpFactory)

        val renderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(!lowRam)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .build()
            }
        }.setExtensionRendererMode(
            if (lowRam) DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER
            else DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON
        )

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            // Izinkan Dolby Atmos / Spatial Audio sistem memproses output kita.
            .setSpatializationBehavior(C.SPATIALIZATION_BEHAVIOR_AUTO)
            .build()

        // Bound buffer bytes strictly so 4 GB RAM devices don't OOM on long high-bitrate streams.
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                if (lowRam) 8_000 else 15_000,
                if (lowRam) 15_000 else 30_000,
                1_500,
                3_000
            )
            .setTargetBufferBytes(if (lowRam) 4 * 1024 * 1024 else 8 * 1024 * 1024)
            .setPrioritizeTimeOverSizeThresholds(false)
            .build()

        // Satu audio session untuk seluruh proses: efek EQ/DSP dibuat SEKALI, bukan tiap lagu.
        val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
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
        applyRepeatToExo(PlaybackBridge.repeatMode.value)

        // Audio focus sendiri: saat Google Maps / TTS navigasi minta fokus, musik ducking ke 12%.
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

        // Wrap ExoPlayer so Android floating/lockscreen media notifications ALWAYS show
        // Previous, Play/Pause, Next, and Repeat/Repeat-One even when ExoPlayer holds 1 lazy-resolved item.
        val sessionPlayer = object : ForwardingPlayer(player) {
            override fun getAvailableCommands(): Player.Commands {
                return super.getAvailableCommands().buildUpon()
                    .add(Player.COMMAND_SEEK_TO_NEXT)
                    .add(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                    .add(Player.COMMAND_SEEK_TO_PREVIOUS)
                    .add(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                    .add(Player.COMMAND_SET_REPEAT_MODE)
                    .build()
            }

            override fun isCommandAvailable(command: Int): Boolean {
                return when (command) {
                    Player.COMMAND_SEEK_TO_NEXT,
                    Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
                    Player.COMMAND_SEEK_TO_PREVIOUS,
                    Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
                    Player.COMMAND_SET_REPEAT_MODE -> true
                    else -> super.isCommandAvailable(command)
                }
            }

            override fun hasNextMediaItem(): Boolean = PlaybackBridge.hasQueue || super.hasNextMediaItem()

            override fun hasPreviousMediaItem(): Boolean = PlaybackBridge.hasQueue || super.hasPreviousMediaItem()

            override fun seekToNext() {
                dispatchSkip(+1)
            }

            override fun seekToNextMediaItem() {
                dispatchSkip(+1)
            }

            override fun seekToPrevious() {
                if (currentPosition > 3_500L) super.seekTo(0L) else dispatchSkip(-1)
            }

            override fun seekToPreviousMediaItem() {
                if (currentPosition > 3_500L) super.seekTo(0L) else dispatchSkip(-1)
            }

            override fun getRepeatMode(): Int = PlaybackBridge.repeatMode.value

            override fun setRepeatMode(repeatMode: Int) {
                PlaybackBridge.setRepeatMode(repeatMode)
                applyRepeatToExo(repeatMode)
            }
        }

        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val sessionActivity = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val session = MediaLibrarySession.Builder(this, sessionPlayer, LibraryCallback())
            .setSessionActivity(sessionActivity)
            .setCustomLayout(ImmutableList.of(buildRepeatButton(PlaybackBridge.repeatMode.value)))
            .build()
        mediaLibrarySession = session

        serviceScope.launch {
            PlaybackBridge.repeatMode.collect { mode ->
                applyRepeatToExo(mode)
                session.setCustomLayout(ImmutableList.of(buildRepeatButton(mode)))
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? {
        return mediaLibrarySession
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN ||
            level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
            level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL
        ) {
            CoverMemory.clear()
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        CoverMemory.clear()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val p = mediaLibrarySession?.player
        if (p == null || !p.playWhenReady || p.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        AudioSessionBridge.dsp.release()
        mediaLibrarySession?.run {
            release()
            mediaLibrarySession = null
        }
        if (::player.isInitialized) {
            player.release()
        }
        super.onDestroy()
    }

    private inner class LibraryCallback : MediaLibrarySession.Callback {
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo
        ): MediaSession.ConnectionResult {
            val base = super.onConnect(session, controller)
            val sessionCommands = base.availableSessionCommands.buildUpon()
                .add(SessionCommand(PlaybackBridge.ACTION_CYCLE_REPEAT, Bundle.EMPTY))
                .build()
            val playerCommands = base.availablePlayerCommands.buildUpon()
                .add(Player.COMMAND_SEEK_TO_NEXT)
                .add(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                .add(Player.COMMAND_SEEK_TO_PREVIOUS)
                .add(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                .add(Player.COMMAND_SET_REPEAT_MODE)
                .build()
            return MediaSession.ConnectionResult.accept(sessionCommands, playerCommands)
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle
        ): ListenableFuture<SessionResult> {
            if (customCommand.customAction == PlaybackBridge.ACTION_CYCLE_REPEAT) {
                val next = PlaybackBridge.cycleRepeat()
                applyRepeatToExo(next)
                session.setCustomLayout(ImmutableList.of(buildRepeatButton(next)))
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }
            return super.onCustomCommand(session, controller, customCommand, args)
        }

        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<MediaItem>> {
            val root = MediaItem.Builder()
                .setMediaId(ROOT_ID)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(getString(R.string.app_name))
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
            val playableUri = track.localOfflinePath?.let { Uri.fromFile(java.io.File(it)).toString() } ?: track.uri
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
