package com.sonora.hifi.ui.screens

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.sonora.hifi.audio.DolbyAtmos
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sonora.hifi.model.AudioDeviceStatus
import com.sonora.hifi.model.EqPresets
import com.sonora.hifi.model.EqState
import com.sonora.hifi.model.NavidromeConfig
import com.sonora.hifi.model.Track
import com.sonora.hifi.model.TrackSourceType
import com.sonora.hifi.ui.components.AnalogEqFader
import com.sonora.hifi.ui.components.HiResBadge
import com.sonora.hifi.ui.components.TrackListItem
import com.sonora.hifi.ui.theme.SonoraColors
import kotlin.math.roundToInt

@Composable
fun EqualizerScreen(
    eqState: EqState,
    deviceStatus: AudioDeviceStatus,
    onToggleEq: (Boolean) -> Unit,
    onToggleAutoSwitch: (Boolean) -> Unit,
    onSelectPreset: (String) -> Unit,
    onUpdateBand: (Int, Float) -> Unit,
    onUpdatePreAmp: (Float) -> Unit
) {
    val ctx = LocalContext.current
    val dolbyStatus = remember { DolbyAtmos.status(ctx) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(SonoraColors.Obsidian),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Equalizer 10-Band",
                        style = MaterialTheme.typography.headlineLarge,
                        color = SonoraColors.Alabaster
                    )
                    Text(
                        text = "Output aktif: ${deviceStatus.deviceName}",
                        fontSize = 12.sp,
                        color = SonoraColors.StoneMuted
                    )
                }
                Switch(
                    checked = eqState.enabled,
                    onCheckedChange = onToggleEq,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.Black,
                        checkedTrackColor = SonoraColors.SignalCoral
                    )
                )
            }
        }

        // Dolby Atmos (efek sistem HP) card
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(SonoraColors.SurfaceDark)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Dolby Atmos (Sistem HP)",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = SonoraColors.Alabaster
                        )
                        Text(
                            text = dolbyStatus.label,
                            fontSize = 11.sp,
                            color = if (dolbyStatus.enabled) SonoraColors.SignalCoral else SonoraColors.StoneMuted
                        )
                    }
                }
                Text(
                    text = "Dolby Atmos diatur oleh HP (bukan di dalam app). Sonora sudah dikonfigurasi supaya output-nya diproses Dolby/Spatial saat efek itu aktif — cukup nyalakan di pengaturan suara HP. Kalau Dolby aktif, matikan EQ 10-band app ini biar gak dobel.",
                    fontSize = 11.sp,
                    color = SonoraColors.StoneMuted,
                    lineHeight = 16.sp
                )
                Button(
                    onClick = { DolbyAtmos.openSoundSettings(ctx) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SonoraColors.SignalCoral,
                        contentColor = Color.Black
                    ),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("Buka Pengaturan Suara HP", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
        }

        // Frequency Response Curve Card
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(SonoraColors.SurfaceDark)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = eqState.presetName.uppercase(),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        color = SonoraColors.StoneMuted
                    )
                    HiResBadge(
                        text = if (eqState.enabled) "DSP AKTIF" else "BYPASS",
                        isHiRes = eqState.enabled
                    )
                }

                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(90.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(SonoraColors.Obsidian)
                        .padding(horizontal = 10.dp, vertical = 10.dp)
                ) {
                    val midY = size.height * 0.5f
                    drawLine(
                        color = SonoraColors.Hairline,
                        start = Offset(0f, midY),
                        end = Offset(size.width, midY),
                        strokeWidth = 1.5f
                    )

                    val pts = eqState.bandGainsDb.mapIndexed { idx, db ->
                        val x = (idx.toFloat() / (eqState.bandGainsDb.size - 1)) * size.width
                        val norm = ((db + 12f) / 24f).coerceIn(0f, 1f)
                        val y = size.height - norm * size.height
                        Offset(x, y)
                    }

                    if (pts.size >= 2) {
                        val path = Path().apply {
                            moveTo(pts[0].x, pts[0].y)
                            for (i in 0 until pts.size - 1) {
                                val p0 = pts[i]
                                val p1 = pts[i + 1]
                                val cx = (p0.x + p1.x) * 0.5f
                                cubicTo(cx, p0.y, cx, p1.y, p1.x, p1.y)
                            }
                        }
                        drawPath(
                            path = path,
                            color = if (eqState.enabled) SonoraColors.SignalCoral else SonoraColors.StoneDim,
                            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                        )
                        pts.forEach { p ->
                            drawCircle(
                                color = if (eqState.enabled) SonoraColors.Alabaster else SonoraColors.StoneDim,
                                radius = 3.5.dp.toPx(),
                                center = p
                            )
                        }
                    }
                }
            }
        }

        // Preset Strip
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                EqPresets.PRESETS.keys.forEach { preset ->
                    val selected = eqState.presetName == preset
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(if (selected) SonoraColors.SignalCoral else SonoraColors.SurfaceElevated)
                            .clickable { onSelectPreset(preset) }
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = preset,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (selected) Color.Black else SonoraColors.Alabaster
                        )
                    }
                }
            }
        }

        // 10-Band Faders
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(SonoraColors.SurfaceDark)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    EqPresets.BAND_FREQUENCIES.forEachIndexed { idx, freq ->
                        AnalogEqFader(
                            label = freq,
                            gainDb = eqState.bandGainsDb.getOrElse(idx) { 0f },
                            enabled = eqState.enabled,
                            onGainChange = { db -> onUpdateBand(idx, db) }
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("PRE-AMP", fontFamily = FontFamily.Monospace, fontSize = 10.sp, color = SonoraColors.StoneMuted)
                        Text(
                            text = "${if (eqState.preAmpDb > 0f) "+" else ""}${(eqState.preAmpDb * 10).roundToInt() / 10f} dB",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            color = SonoraColors.SignalCoral
                        )
                    }
                    Slider(
                        value = eqState.preAmpDb,
                        onValueChange = onUpdatePreAmp,
                        valueRange = -6f..6f,
                        enabled = eqState.enabled,
                        colors = SliderDefaults.colors(
                            thumbColor = SonoraColors.Alabaster,
                            activeTrackColor = SonoraColors.SignalCoral,
                            inactiveTrackColor = SonoraColors.Hairline
                        )
                    )
                }
            }
        }

        // Auto-Switch on Apple Earphones / Car Audio
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(SonoraColors.SurfaceDark)
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = "Auto-EQ Earphone Apple & Mobil",
                        style = MaterialTheme.typography.titleMedium,
                        color = SonoraColors.Alabaster
                    )
                    Text(
                        text = "Otomatis ubah preset saat AirPods, EarPods, atau audio mobil terdeteksi.",
                        fontSize = 12.sp,
                        color = SonoraColors.StoneMuted
                    )
                }
                Switch(
                    checked = eqState.autoSwitchOnDevice,
                    onCheckedChange = onToggleAutoSwitch,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.Black,
                        checkedTrackColor = SonoraColors.SignalCoral
                    )
                )
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
fun StreamSourcesSheet(
    config: NavidromeConfig,
    tracks: List<Track>,
    currentTrack: Track?,
    isPlaying: Boolean,
    likedIds: Set<String>,
    downloadProgress: Map<String, Float>,
    syncBusy: Boolean,
    syncStatusMsg: String?,
    onClose: () -> Unit,
    onSavePipedUrl: (String) -> Unit,
    onSyncNavidrome: (NavidromeConfig) -> Unit,
    onAddCustomStream: (String, String, String, String, Int, Int) -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onToggleLike: (String) -> Unit,
    onDownloadOffline: (Track) -> Unit,
    onRemoveOffline: (Track) -> Unit
) {
    var pipedUrl by remember(config.pipedInstanceUrl) { mutableStateOf(config.pipedInstanceUrl) }
    var serverUrl by remember(config.serverUrl) { mutableStateOf(config.serverUrl) }
    var username by remember(config.username) { mutableStateOf(config.username) }
    var password by remember(config.password) { mutableStateOf(config.password) }
    var preferRaw by remember(config.preferRawHiRes) { mutableStateOf(config.preferRawHiRes) }

    var streamTitle by remember { mutableStateOf("") }
    var streamArtist by remember { mutableStateOf("") }
    var streamUrl by remember { mutableStateOf("") }
    var streamCodec by remember { mutableStateOf("FLAC") }
    var streamSampleRate by remember { mutableIntStateOf(96000) }

    val remoteTracks = remember(tracks) {
        tracks.filter {
            it.sourceType in setOf(TrackSourceType.PIPED_STREAM, TrackSourceType.NAVIDROME, TrackSourceType.CUSTOM_STREAM)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(SonoraColors.Obsidian),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IconButton(onClick = onClose) {
                    Icon(Icons.Rounded.ArrowBack, contentDescription = "Kembali", tint = SonoraColors.Alabaster)
                }
                Text(
                    text = "Sumber Stream Eksternal",
                    style = MaterialTheme.typography.headlineMedium,
                    color = SonoraColors.Alabaster
                )
            }
        }

        // Piped YouTube Ad-Free Instance
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(SonoraColors.SurfaceDark)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("YouTube Music Bebas Iklan (Piped API)", style = MaterialTheme.typography.titleMedium, color = SonoraColors.Alabaster)
                Text(
                    text = "YouTube Music bebas iklan sudah aktif otomatis (instance Piped & Invidious publik, fallback bergantian) — tidak perlu mengisi URL. Kolom di bawah hanya untuk instance Piped kustom.",
                    fontSize = 12.sp,
                    color = SonoraColors.StoneMuted
                )
                OutlinedTextField(
                    value = pipedUrl,
                    onValueChange = { pipedUrl = it },
                    label = { Text("URL Instance Piped (contoh: https://pipedapi.kavin.rocks)") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = SonoraColors.SignalCoral,
                        unfocusedBorderColor = SonoraColors.Hairline,
                        focusedTextColor = SonoraColors.Alabaster,
                        unfocusedTextColor = SonoraColors.Alabaster
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = { onSavePipedUrl(pipedUrl) },
                    colors = ButtonDefaults.buttonColors(containerColor = SonoraColors.SignalCoral, contentColor = Color.Black),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Simpan Instance Piped", fontWeight = FontWeight.Bold)
                }
            }
        }

        // Navidrome / Subsonic
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(SonoraColors.SurfaceDark)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Server Musik Pribadi (Navidrome / Subsonic)", style = MaterialTheme.typography.titleMedium, color = SonoraColors.Alabaster)
                val fieldColors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = SonoraColors.SignalCoral,
                    unfocusedBorderColor = SonoraColors.Hairline,
                    focusedTextColor = SonoraColors.Alabaster,
                    unfocusedTextColor = SonoraColors.Alabaster
                )
                OutlinedTextField(value = serverUrl, onValueChange = { serverUrl = it }, label = { Text("URL Server") }, singleLine = true, colors = fieldColors, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = username, onValueChange = { username = it }, label = { Text("Username") }, singleLine = true, colors = fieldColors, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = password, onValueChange = { password = it }, label = { Text("Password") }, visualTransformation = PasswordVisualTransformation(), singleLine = true, colors = fieldColors, modifier = Modifier.weight(1f))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Raw Lossless (FLAC/ALAC)", fontSize = 12.sp, color = SonoraColors.Alabaster)
                    Switch(checked = preferRaw, onCheckedChange = { preferRaw = it })
                }
                Button(
                    onClick = { onSyncNavidrome(NavidromeConfig(serverUrl, username, password, preferRaw, pipedUrl)) },
                    enabled = !syncBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = SonoraColors.Alabaster, contentColor = Color.Black),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (syncBusy) CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    else Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text("  Sinkronkan Server", fontWeight = FontWeight.Bold)
                }
                if (!syncStatusMsg.isNullOrBlank()) {
                    Text(syncStatusMsg, fontSize = 11.sp, color = SonoraColors.StoneMuted)
                }
            }
        }

        // Custom URL
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(SonoraColors.SurfaceDark)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Tambah URL Stream Langsung", style = MaterialTheme.typography.titleMedium, color = SonoraColors.Alabaster)
                val fieldColors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = SonoraColors.SignalCoral,
                    unfocusedBorderColor = SonoraColors.Hairline,
                    focusedTextColor = SonoraColors.Alabaster,
                    unfocusedTextColor = SonoraColors.Alabaster
                )
                OutlinedTextField(value = streamUrl, onValueChange = { streamUrl = it }, label = { Text("URL Audio (.flac / .wav / .mp3)") }, singleLine = true, colors = fieldColors, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = streamTitle, onValueChange = { streamTitle = it }, label = { Text("Judul") }, singleLine = true, colors = fieldColors, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = streamArtist, onValueChange = { streamArtist = it }, label = { Text("Artis") }, singleLine = true, colors = fieldColors, modifier = Modifier.weight(1f))
                }
                Button(
                    onClick = {
                        if (streamUrl.isNotBlank()) {
                            onAddCustomStream(streamTitle, streamArtist, streamUrl, streamCodec, streamSampleRate, 24)
                            streamUrl = ""; streamTitle = ""; streamArtist = ""
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SonoraColors.SignalCoral, contentColor = Color.Black),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.GraphicEq, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text("  Putar & Simpan Stream", fontWeight = FontWeight.Bold)
                }
            }
        }

        if (remoteTracks.isNotEmpty()) {
            items(remoteTracks, key = { "ext_${it.id}" }) { track ->
                TrackListItem(
                    track = track,
                    isActive = currentTrack?.id == track.id,
                    isPlaying = isPlaying,
                    isLiked = track.id in likedIds,
                    downloadProgress = downloadProgress[track.id],
                    onPlay = { onPlayTrack(track, remoteTracks) },
                    onToggleLike = { onToggleLike(track.id) },
                    onDownloadOffline = { onDownloadOffline(track) },
                    onRemoveOffline = { onRemoveOffline(track) }
                )
            }
        }
    }
}
