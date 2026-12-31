package com.sonora.hifi.audio

import android.media.audiofx.BassBoost
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Equalizer
import android.media.audiofx.Virtualizer
import android.os.Build
import android.util.Log
import com.sonora.hifi.model.EqState

/**
 * Native 10-band Hi-Fi Equalizer & Pre-Amp DSP engine.
 * Uses Android's DynamicsProcessing (API 28+) for studio-grade 10-band EQ + Limiter,
 * with automatic fallback to AudioEffect Equalizer + BassBoost on API 26-27.
 */
class AudioEngineDsp {

    private var currentSessionId: Int = 0
    private var dynamicsProcessing: DynamicsProcessing? = null
    private var legacyEqualizer: Equalizer? = null
    private var legacyBassBoost: BassBoost? = null
    private var virtualizer: Virtualizer? = null
    private var lastEqState: EqState = EqState()

    private val centerFrequenciesHz = floatArrayOf(
        31.25f, 62.5f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f
    )
    private val cutoffFrequenciesHz = floatArrayOf(
        45f, 90f, 180f, 360f, 720f, 1400f, 2800f, 5600f, 11200f, 20000f
    )

    @Synchronized
    fun attachToSession(audioSessionId: Int, eqState: EqState) {
        if (audioSessionId == 0) return
        lastEqState = eqState
        if (audioSessionId != currentSessionId) {
            release()
            currentSessionId = audioSessionId
            initEffects(audioSessionId)
        }
        applyEqState(eqState)
    }

    private fun ensureVirtualizer(sessionId: Int) {
        if (virtualizer != null || sessionId == 0) return
        try {
            val v = Virtualizer(0, sessionId)
            v.enabled = lastEqState.enabled && lastEqState.presetName == "Wide Stage"
            virtualizer = v
        } catch (e: Throwable) {
            Log.w("AudioEngineDsp", "Virtualizer init failed: ${e.message}")
        }
    }

    private fun initEffects(sessionId: Int) {
        if (lastEqState.enabled && lastEqState.presetName == "Wide Stage") {
            ensureVirtualizer(sessionId)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                val config = DynamicsProcessing.Config.Builder(
                    DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                    2, // stereo
                    true, 10, // preEq
                    false, 0, // mbc
                    false, 0, // postEq
                    true // limiter
                ).build()

                val dp = DynamicsProcessing(0, sessionId, config)
                val eq = DynamicsProcessing.Eq(true, true, 10)
                for (i in 0 until 10) {
                    val band = DynamicsProcessing.EqBand(true, cutoffFrequenciesHz[i], 0f)
                    eq.setBand(i, band)
                }
                dp.setPreEqAllChannelsTo(eq)

                val limiter = DynamicsProcessing.Limiter(
                    true, true, 0, 2.5f, 45f, 10f, -0.5f, 0f
                )
                dp.setLimiterAllChannelsTo(limiter)
                dp.enabled = lastEqState.enabled
                dynamicsProcessing = dp
                return
            } catch (e: Throwable) {
                Log.w("AudioEngineDsp", "DynamicsProcessing unavailable, falling back: ${e.message}")
            }
        }

        // Fallback for API 26-27 or OEM devices without DynamicsProcessing
        try {
            val eq = Equalizer(0, sessionId)
            eq.enabled = lastEqState.enabled
            legacyEqualizer = eq
            val bb = BassBoost(0, sessionId)
            bb.enabled = lastEqState.enabled
            legacyBassBoost = bb
        } catch (e: Throwable) {
            Log.w("AudioEngineDsp", "Legacy Equalizer init failed: ${e.message}")
        }
    }

    @Synchronized
    fun applyEqState(eqState: EqState) {
        lastEqState = eqState
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            dynamicsProcessing?.let { dp ->
                try {
                    dp.enabled = eqState.enabled
                    dp.setInputGainAllChannelsTo(eqState.preAmpDb.coerceIn(-6f, 6f))
                    val eq = DynamicsProcessing.Eq(true, eqState.enabled, 10)
                    for (i in 0 until 10) {
                        val gain = eqState.bandGainsDb.getOrElse(i) { 0f }.coerceIn(-12f, 12f)
                        eq.setBand(i, DynamicsProcessing.EqBand(true, cutoffFrequenciesHz[i], gain))
                    }
                    dp.setPreEqAllChannelsTo(eq)
                    val wantVirt = eqState.enabled && eqState.presetName == "Wide Stage"
                    if (wantVirt) {
                        ensureVirtualizer(currentSessionId)
                    }
                    virtualizer?.let { v ->
                        try { v.enabled = wantVirt } catch (_: Throwable) {}
                    }
                    return
                } catch (e: Throwable) {
                    Log.w("AudioEngineDsp", "Failed updating DynamicsProcessing: ${e.message}")
                }
            }
        }

        legacyEqualizer?.let { eq ->
            try {
                eq.enabled = eqState.enabled
                val numBands = eq.numberOfBands.toInt()
                val range = eq.bandLevelRange
                val minLevel = range[0].toInt()
                val maxLevel = range[1].toInt()
                for (b in 0 until numBands) {
                    val freqHz = eq.getCenterFreq(b.toShort()) / 1000f
                    val nearestIdx = centerFrequenciesHz.indices.minByOrNull { idx ->
                        kotlin.math.abs(centerFrequenciesHz[idx] - freqHz)
                    } ?: 0
                    val db = eqState.bandGainsDb.getOrElse(nearestIdx) { 0f }
                    val normalized = ((db + 12f) / 24f).coerceIn(0f, 1f)
                    val level = (minLevel + normalized * (maxLevel - minLevel)).toInt().toShort()
                    eq.setBandLevel(b.toShort(), level)
                }
                legacyBassBoost?.let { bb ->
                    bb.enabled = eqState.enabled
                    val subDb = eqState.bandGainsDb.firstOrNull()?.coerceAtLeast(0f) ?: 0f
                    bb.setStrength(((subDb / 12f) * 700f).toInt().toShort())
                }
            } catch (e: Throwable) {
                Log.w("AudioEngineDsp", "Failed updating legacy EQ: ${e.message}")
            }
        }
    }

    @Synchronized
    fun release() {
        try { virtualizer?.release() } catch (_: Throwable) {}
        virtualizer = null
        try { dynamicsProcessing?.release() } catch (_: Throwable) {}
        try { legacyEqualizer?.release() } catch (_: Throwable) {}
        try { legacyBassBoost?.release() } catch (_: Throwable) {}
        dynamicsProcessing = null
        legacyEqualizer = null
        legacyBassBoost = null
        currentSessionId = 0
    }
}
