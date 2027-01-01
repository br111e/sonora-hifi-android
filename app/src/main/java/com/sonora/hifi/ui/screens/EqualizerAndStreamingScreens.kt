package com.sonora.hifi.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sonora.hifi.audio.DolbyAtmos
import com.sonora.hifi.model.AudioDeviceStatus
import com.sonora.hifi.model.EqPresets
import com.sonora.hifi.model.EqState
import com.sonora.hifi.model.NavidromeConfig
import com.sonora.hifi.model.Track
import com.sonora.hifi.model.TrackSourceType
import com.sonora.hifi.ui.components.AnalogEqFader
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

    val switchColors = SwitchDefaults.colors(
        checkedThumbColor = SonoraColors.CardCream,
        checkedTrackColor = SonoraColors.VelvetInk,
        checkedBorderColor = SonoraColors.VelvetInk,
        uncheckedThumbColor = if (SonoraColors.isDark) SonoraColors.StoneMuted else SonoraColors.CardCream,
        uncheckedTrackColor = SonoraColors.LineWarm,
        uncheckedBorderColor = SonoraColors.LineWarm
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(SonoraColors.Linen),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Equalizer",
                        style = MaterialTheme.typography.headlineLarge,
                        color = SonoraColors.DeepInk
                    )
                    Text(
                        text = "${deviceStatus.deviceName.uppercase()} · 10-BAND DSP",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        letterSpacing = 0.6.sp,
                        color = SonoraColors.StoneMuted
                    )
                }
                Switch(
                    checked = eqState.enabled,
                    onCheckedChange = onToggleEq,
                    colors = switchColors
                )
            }
        }

        // Dusty Sky Dolby Atmos (efek sistem HP) card
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(SonoraColors.SkyBg)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = "Dolby Atmos (Sistem HP)",
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = SonoraColors.SkyInk
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(if (dolbyStatus.enabled) SonoraColors.SageDot else SonoraColors.StoneMuted)
                            )
                            Text(
                                text = dolbyStatus.label,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp,
                                color = if (dolbyStatus.enabled) SonoraColors.SageInk else SonoraColors.SkyInk.copy(alpha = 0.78f)
                            )
                        }
                    }
                }
                Text(
                    text = "Dolby Atmos diatur oleh HP. ${androidx.compose.ui.res.stringResource(id = com.sonora.hifi.R.string.app_name)} mendukung Dolby/Spatial sistem saat aktif — matikan EQ 10-band agar tidak dobel.",
                    fontSize = 11.5.sp,
                    color = SonoraColors.SkyInk.copy(alpha = 0.8f),
                    lineHeight = 16.sp
                )
                Button(
                    onClick = { DolbyAtmos.openSoundSettings(ctx) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SonoraColors.CardCream,
                        contentColor = SonoraColors.SkyInk
                    ),
                    shape = RoundedCornerShape(99.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Text("Buka Pengaturan Suara HP", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                }
            }
        }

        // Response Curve Card
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(SonoraColors.CardCream)
                    .border(1.dp, SonoraColors.LineWarm, RoundedCornerShape(20.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "RESPONSE CURVE",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.5.sp,
                        letterSpacing = 0.9.sp,
                        color = SonoraColors.StoneMuted
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(if (eqState.enabled) SonoraColors.SageDot else SonoraColors.StoneDim)
                        )
                        Text(
                            text = if (eqState.enabled) "ACTIVE" else "BYPASS",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (eqState.enabled) SonoraColors.SageInk else SonoraColors.StoneDim
                        )
                    }
                }

                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(92.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(SonoraColors.TrackBox)
                        .padding(horizontal = 12.dp, vertical = 12.dp)
                ) {
                    val midY = size.height * 0.5f
                    drawLine(
                        color = SonoraColors.LineWarm.copy(alpha = 0.8f),
                        start = Offset(0f, size.height * 0.2f),
                        end = Offset(size.width, size.height * 0.2f),
                        strokeWidth = 1f
                    )
                    drawLine(
                        color = SonoraColors.LineStrong,
                        start = Offset(0f, midY),
                        end = Offset(size.width, midY),
                        strokeWidth = 1.2.dp.toPx()
                    )
                    drawLine(
                        color = SonoraColors.LineWarm.copy(alpha = 0.8f),
                        start = Offset(0f, size.height * 0.8f),
                        end = Offset(size.width, size.height * 0.8f),
                        strokeWidth = 1f
                    )

                    val pts = eqState.bandGainsDb.mapIndexed { idx, db ->
                        val x = (idx.toFloat() / (eqState.bandGainsDb.size - 1)) * size.width
                        val norm = ((db + 12f) / 24f).coerceIn(0f, 1f)
                        val y = size.height - norm * size.height
                        Offset(x, y)
                    }

                    if (pts.size >= 2) {
                        val linePath = Path().apply {
                            moveTo(pts[0].x, pts[0].y)
                            for (i in 0 until pts.size - 1) {
                                val p0 = pts[i]
                                val p1 = pts[i + 1]
                                val cx = (p0.x + p1.x) * 0.5f
                                cubicTo(cx, p0.y, cx, p1.y, p1.x, p1.y)
                            }
                        }
                        if (eqState.enabled) {
                            val fillPath = Path().apply {
                                addPath(linePath)
                                lineTo(pts.last().x, size.height)
                                lineTo(pts.first().x, size.height)
                                close()
                            }
                            drawPath(
                                path = fillPath,
                                brush = Brush.verticalGradient(
                                    colors = listOf(
                                        SonoraColors.Clay.copy(alpha = 0.22f),
                                        SonoraColors.PeachBg.copy(alpha = 0.05f)
                                    )
                                )
                            )
                        }
                        drawPath(
                            path = linePath,
                            color = if (eqState.enabled) SonoraColors.Clay else SonoraColors.StoneDim,
                            style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
                        )
                        pts.forEach { p ->
                            drawCircle(
                                color = if (eqState.enabled) SonoraColors.VelvetInk else SonoraColors.StoneDim,
                                radius = 3.dp.toPx(),
                                center = p
                            )
                        }
                    }
                }
            }
        }

        // Preset Pills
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
                            .clip(RoundedCornerShape(99.dp))
                            .background(if (selected) SonoraColors.VelvetInk else SonoraColors.CardCream)
                            .border(
                                width = 1.dp,
                                color = if (selected) SonoraColors.VelvetInk else SonoraColors.LineWarm,
                                shape = RoundedCornerShape(99.dp)
                            )
                            .clickable { onSelectPreset(preset) }
                            .padding(horizontal = 14.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = preset,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (selected) SonoraColors.CardCream else SonoraColors.StoneMuted
                        )
                    }
                }
            }
        }

        // 10-Band Clay Faders + Pre-Amp
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(SonoraColors.CardCream)
                    .border(1.dp, SonoraColors.LineWarm, RoundedCornerShape(20.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                        Text(
                            "PRE-AMP",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 9.5.sp,
                            letterSpacing = 0.8.sp,
                            color = SonoraColors.StoneMuted
                        )
                        Text(
                            text = "${if (eqState.preAmpDb > 0f) "+" else ""}${(eqState.preAmpDb * 10).roundToInt() / 10f} dB",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (eqState.enabled) SonoraColors.Clay else SonoraColors.StoneDim
                        )
                    }
                    val preAmpNorm = ((eqState.preAmpDb + 6f) / 12f).coerceIn(0f, 1f)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(26.dp)
                            .pointerInput(eqState.enabled) {
                                if (!eqState.enabled) return@pointerInput
                                detectTapGestures { offset ->
                                    val norm = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                                    val db = -6f + norm * 12f
                                    onUpdatePreAmp((db * 2f).roundToInt() / 2f)
                                }
                            }
                            .pointerInput(eqState.enabled) {
                                if (!eqState.enabled) return@pointerInput
                                detectHorizontalDragGestures { change, _ ->
                                    change.consume()
                                    val norm = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                                    val db = -6f + norm * 12f
                                    onUpdatePreAmp((db * 2f).roundToInt() / 2f)
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val trackH = 4.dp.toPx()
                            val trackY = (size.height - trackH) * 0.5f
                            val radius = trackH * 0.5f
                            val midX = size.width * 0.5f
                            val thumbX = (preAmpNorm * size.width).coerceIn(6.dp.toPx(), size.width - 6.dp.toPx())
                            drawRoundRect(
                                color = SonoraColors.LineWarm,
                                topLeft = Offset(0f, trackY),
                                size = Size(size.width, trackH),
                                cornerRadius = CornerRadius(radius, radius)
                            )
                            drawLine(
                                color = SonoraColors.LineStrong,
                                start = Offset(midX, 4.dp.toPx()),
                                end = Offset(midX, size.height - 4.dp.toPx()),
                                strokeWidth = 1.2.dp.toPx()
                            )
                            val fillStart = minOf(midX, thumbX)
                            val fillW = kotlin.math.abs(thumbX - midX)
                            drawRoundRect(
                                color = if (eqState.enabled) SonoraColors.Clay else SonoraColors.StoneDim,
                                topLeft = Offset(fillStart, trackY),
                                size = Size(fillW, trackH),
                                cornerRadius = CornerRadius(radius, radius)
                            )
                            drawCircle(
                                color = SonoraColors.CardCream,
                                radius = 7.dp.toPx(),
                                center = Offset(thumbX, size.height * 0.5f)
                            )
                            drawCircle(
                                color = if (eqState.enabled) SonoraColors.VelvetInk else SonoraColors.StoneDim,
                                radius = 5.dp.toPx(),
                                center = Offset(thumbX, size.height * 0.5f)
                            )
                        }
                    }
                }
            }
        }

        // Auto-EQ Hardware Card
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(SonoraColors.CardCream)
                    .border(1.dp, SonoraColors.LineWarm, RoundedCornerShape(20.dp))
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = "Auto-EQ Hardware",
                        style = MaterialTheme.typography.titleMedium,
                        color = SonoraColors.DeepInk
                    )
                    Text(
                        text = "Otomatis sesuaikan preset untuk earphone Apple & audio mobil.",
                        fontSize = 11.5.sp,
                        color = SonoraColors.StoneMuted
                    )
                }
                Switch(
                    checked = eqState.autoSwitchOnDevice,
                    onCheckedChange = onToggleAutoSwitch,
                    colors = switchColors
                )
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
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

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = SonoraColors.Clay,
        unfocusedBorderColor = SonoraColors.LineWarm,
        focusedTextColor = SonoraColors.DeepInk,
        unfocusedTextColor = SonoraColors.DeepInk,
        focusedLabelColor = SonoraColors.Clay,
        unfocusedLabelColor = SonoraColors.StoneMuted,
        cursorColor = SonoraColors.VelvetInk,
        focusedContainerColor = SonoraColors.Linen,
        unfocusedContainerColor = SonoraColors.Linen
    )

    val switchColors = SwitchDefaults.colors(
        checkedThumbColor = SonoraColors.CardCream,
        checkedTrackColor = SonoraColors.VelvetInk,
        uncheckedThumbColor = SonoraColors.CardCream,
        uncheckedTrackColor = SonoraColors.LineWarm
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(SonoraColors.Linen),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IconButton(onClick = onClose) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Kembali",
                        tint = SonoraColors.DeepInk
                    )
                }
                Text(
                    text = "Sumber Stream Eksternal",
                    style = MaterialTheme.typography.headlineMedium,
                    color = SonoraColors.DeepInk
                )
            }
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(SonoraColors.CardCream)
                    .border(1.dp, SonoraColors.LineWarm, RoundedCornerShape(20.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Streaming Bebas Iklan (Piped API)", style = MaterialTheme.typography.titleMedium, color = SonoraColors.DeepInk)
                Text(
                    text = "Streaming bebas iklan sudah aktif otomatis (instance publik dengan fallback bergantian) — kolom di bawah hanya untuk instance Piped kustom.",
                    fontSize = 12.sp,
                    color = SonoraColors.StoneMuted
                )
                OutlinedTextField(
                    value = pipedUrl,
                    onValueChange = { pipedUrl = it },
                    label = { Text("URL Instance Piped") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = { onSavePipedUrl(pipedUrl) },
                    shape = RoundedCornerShape(99.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SonoraColors.VelvetInk,
                        contentColor = SonoraColors.CardCream
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Simpan Instance Piped", fontWeight = FontWeight.Bold)
                }
            }
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(SonoraColors.CardCream)
                    .border(1.dp, SonoraColors.LineWarm, RoundedCornerShape(20.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Server Musik Pribadi (Navidrome / Subsonic)", style = MaterialTheme.typography.titleMedium, color = SonoraColors.DeepInk)
                OutlinedTextField(value = serverUrl, onValueChange = { serverUrl = it }, label = { Text("URL Server") }, singleLine = true, shape = RoundedCornerShape(14.dp), colors = fieldColors, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = username, onValueChange = { username = it }, label = { Text("Username") }, singleLine = true, shape = RoundedCornerShape(14.dp), colors = fieldColors, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = password, onValueChange = { password = it }, label = { Text("Password") }, visualTransformation = PasswordVisualTransformation(), singleLine = true, shape = RoundedCornerShape(14.dp), colors = fieldColors, modifier = Modifier.weight(1f))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Raw Lossless (FLAC/ALAC)", fontSize = 12.sp, color = SonoraColors.DeepInk)
                    Switch(
                        checked = preferRaw,
                        onCheckedChange = { preferRaw = it },
                        colors = switchColors
                    )
                }
                Button(
                    onClick = { onSyncNavidrome(NavidromeConfig(serverUrl, username, password, preferRaw, pipedUrl)) },
                    enabled = !syncBusy,
                    shape = RoundedCornerShape(99.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SonoraColors.VelvetInk,
                        contentColor = SonoraColors.CardCream
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (syncBusy) CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = SonoraColors.CardCream)
                    else Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text("  Sinkronkan Server", fontWeight = FontWeight.Bold)
                }
                if (!syncStatusMsg.isNullOrBlank()) {
                    Text(syncStatusMsg, fontSize = 11.sp, color = SonoraColors.StoneMuted)
                }
            }
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(SonoraColors.CardCream)
                    .border(1.dp, SonoraColors.LineWarm, RoundedCornerShape(20.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Tambah URL Stream Langsung", style = MaterialTheme.typography.titleMedium, color = SonoraColors.DeepInk)
                OutlinedTextField(value = streamUrl, onValueChange = { streamUrl = it }, label = { Text("URL Audio (.flac / .wav / .mp3)") }, singleLine = true, shape = RoundedCornerShape(14.dp), colors = fieldColors, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = streamTitle, onValueChange = { streamTitle = it }, label = { Text("Judul") }, singleLine = true, shape = RoundedCornerShape(14.dp), colors = fieldColors, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = streamArtist, onValueChange = { streamArtist = it }, label = { Text("Artis") }, singleLine = true, shape = RoundedCornerShape(14.dp), colors = fieldColors, modifier = Modifier.weight(1f))
                }
                Button(
                    onClick = {
                        if (streamUrl.isNotBlank()) {
                            onAddCustomStream(streamTitle, streamArtist, streamUrl, streamCodec, streamSampleRate, 24)
                            streamUrl = ""; streamTitle = ""; streamArtist = ""
                        }
                    },
                    shape = RoundedCornerShape(99.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SonoraColors.VelvetInk,
                        contentColor = SonoraColors.CardCream
                    ),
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
