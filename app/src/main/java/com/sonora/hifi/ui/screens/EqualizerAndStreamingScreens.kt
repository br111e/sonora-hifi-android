package com.sonora.hifi.ui.screens

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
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
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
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
                        text = "10-BAND PARAMETRIC DSP",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = SonoraColors.SignalCoral,
                        letterSpacing = 1.2.sp
                    )
                    Text(
                        text = "Studio Equalizer",
                        style = MaterialTheme.typography.headlineLarge,
                        color = SonoraColors.Alabaster
                    )
                }
                Switch(
                    checked = eqState.enabled,
                    onCheckedChange = onToggleEq,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = SonoraColors.Obsidian,
                        checkedTrackColor = SonoraColors.SignalCoral
                    )
                )
            }
        }

        // Frequency Response Curve Card
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(SonoraColors.SurfaceDark)
                    .border(1.dp, SonoraColors.Hairline, RoundedCornerShape(12.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "KURVA RESPONS • ${eqState.presetName.uppercase()}",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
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
                        .height(92.dp)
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
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Preset Kurasi & Hardware",
                    style = MaterialTheme.typography.titleMedium,
                    color = SonoraColors.Alabaster
                )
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
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (selected) SonoraColors.SignalCoral else SonoraColors.SurfaceDark)
                                .border(
                                    1.dp,
                                    if (selected) SonoraColors.SignalCoral else SonoraColors.Hairline,
                                    RoundedCornerShape(8.dp)
                                )
                                .clickable { onSelectPreset(preset) }
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = preset,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (selected) SonoraColors.Obsidian else SonoraColors.Alabaster
                            )
                        }
                    }
                }
            }
        }

        // 10-Band Hardware Faders
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(SonoraColors.SurfaceDark)
                    .border(1.dp, SonoraColors.Hairline, RoundedCornerShape(12.dp))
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

                // Pre-Amp Control
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "PRE-AMP GAIN",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            color = SonoraColors.StoneMuted
                        )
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
                    .border(1.dp, SonoraColors.Hairline, RoundedCornerShape(12.dp))
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = "Auto-EQ Saat Perangkat Terdeteksi",
                        style = MaterialTheme.typography.titleMedium,
                        color = SonoraColors.Alabaster
                    )
                    Text(
                        text = "Otomatis pilih AirPods Tuning untuk earphone Apple & Car Audio saat terhubung ke mobil (${deviceStatus.deviceName}).",
                        fontSize = 12.sp,
                        color = SonoraColors.StoneMuted
                    )
                }
                Switch(
                    checked = eqState.autoSwitchOnDevice,
                    onCheckedChange = onToggleAutoSwitch,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = SonoraColors.Obsidian,
                        checkedTrackColor = SonoraColors.HardwareLive
                    )
                )
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
fun StreamingScreen(
    config: NavidromeConfig,
    tracks: List<Track>,
    currentTrack: Track?,
    isPlaying: Boolean,
    likedIds: Set<String>,
    downloadProgress: Map<String, Float>,
    syncBusy: Boolean,
    syncStatusMsg: String?,
    onSyncNavidrome: (NavidromeConfig) -> Unit,
    onAddCustomStream: (String, String, String, String, Int, Int) -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onToggleLike: (String) -> Unit,
    onDownloadOffline: (Track) -> Unit,
    onRemoveOffline: (Track) -> Unit
) {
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
            it.sourceType == TrackSourceType.NAVIDROME || it.sourceType == TrackSourceType.CUSTOM_STREAM
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column {
                Text(
                    text = "HI-RES STREAMING & OFFLINE CACHE",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = SonoraColors.SignalCoral,
                    letterSpacing = 1.2.sp
                )
                Text(
                    text = "Server & Stream Hi-Res",
                    style = MaterialTheme.typography.headlineLarge,
                    color = SonoraColors.Alabaster
                )
            }
        }

        // Navidrome / Subsonic Card
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(SonoraColors.SurfaceDark)
                    .border(1.dp, SonoraColors.Hairline, RoundedCornerShape(12.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Server Pribadi (Navidrome / Subsonic)",
                    style = MaterialTheme.typography.titleMedium,
                    color = SonoraColors.Alabaster
                )
                Text(
                    text = "Hubungkan koleksi FLAC/ALAC server pribadimu. Semua lagu stream bisa diunduh untuk diputar offline.",
                    fontSize = 12.sp,
                    color = SonoraColors.StoneMuted
                )

                val fieldColors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = SonoraColors.SignalCoral,
                    unfocusedBorderColor = SonoraColors.Hairline,
                    focusedTextColor = SonoraColors.Alabaster,
                    unfocusedTextColor = SonoraColors.Alabaster
                )

                OutlinedTextField(
                    value = serverUrl,
                    onValueChange = { serverUrl = it },
                    label = { Text("URL Server (contoh: https://music.domain.com)") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it },
                        label = { Text("Username") },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Password") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Prioritaskan Raw Lossless (FLAC/ALAC)",
                        fontSize = 12.sp,
                        color = SonoraColors.Alabaster
                    )
                    Switch(
                        checked = preferRaw,
                        onCheckedChange = { preferRaw = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = SonoraColors.Obsidian,
                            checkedTrackColor = SonoraColors.HiResGold
                        )
                    )
                }

                Button(
                    onClick = {
                        onSyncNavidrome(
                            NavidromeConfig(
                                serverUrl = serverUrl,
                                username = username,
                                password = password,
                                preferRawHiRes = preferRaw
                            )
                        )
                    },
                    enabled = !syncBusy,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SonoraColors.SignalCoral,
                        contentColor = SonoraColors.Obsidian
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (syncBusy) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), color = SonoraColors.Obsidian, strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                    Text("  Sinkronkan Koleksi Server", fontWeight = FontWeight.Bold)
                }

                if (!syncStatusMsg.isNullOrBlank()) {
                    Text(
                        text = syncStatusMsg,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        color = SonoraColors.StoneMuted
                    )
                }
            }
        }

        // Custom Stream URL Card
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(SonoraColors.SurfaceDark)
                    .border(1.dp, SonoraColors.Hairline, RoundedCornerShape(12.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Tambah URL Stream Hi-Res Manual",
                    style = MaterialTheme.typography.titleMedium,
                    color = SonoraColors.Alabaster
                )

                val fieldColors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = SonoraColors.SignalCoral,
                    unfocusedBorderColor = SonoraColors.Hairline,
                    focusedTextColor = SonoraColors.Alabaster,
                    unfocusedTextColor = SonoraColors.Alabaster
                )

                OutlinedTextField(
                    value = streamUrl,
                    onValueChange = { streamUrl = it },
                    label = { Text("URL Audio (.flac / .wav / .mp3 / .m3u8)") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = streamTitle,
                        onValueChange = { streamTitle = it },
                        label = { Text("Judul Lagu") },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = streamArtist,
                        onValueChange = { streamArtist = it },
                        label = { Text("Artis") },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("FLAC" to 96000, "WAV" to 192000, "MP3" to 44100).forEach { (codec, sr) ->
                        val active = streamCodec == codec
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (active) SonoraColors.HiResGold.copy(alpha = 0.2f) else SonoraColors.SurfaceElevated)
                                .border(1.dp, if (active) SonoraColors.HiResGold else SonoraColors.Hairline, RoundedCornerShape(8.dp))
                                .clickable {
                                    streamCodec = codec
                                    streamSampleRate = sr
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "$codec ${sr / 1000}k",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                color = if (active) SonoraColors.HiResGold else SonoraColors.StoneMuted
                            )
                        }
                    }
                }

                Button(
                    onClick = {
                        if (streamUrl.isNotBlank()) {
                            onAddCustomStream(
                                streamTitle,
                                streamArtist,
                                streamUrl,
                                streamCodec,
                                streamSampleRate,
                                if (streamCodec == "MP3") 16 else 24
                            )
                            streamUrl = ""
                            streamTitle = ""
                            streamArtist = ""
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SonoraColors.Alabaster,
                        contentColor = SonoraColors.Obsidian
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.GraphicEq, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text("  Putar & Simpan Stream", fontWeight = FontWeight.Bold)
                }
            }
        }

        if (remoteTracks.isNotEmpty()) {
            item {
                Text(
                    text = "Daftar Stream (${remoteTracks.size})",
                    style = MaterialTheme.typography.headlineMedium,
                    color = SonoraColors.Alabaster
                )
            }
            items(remoteTracks, key = { it.id }) { track ->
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

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}
