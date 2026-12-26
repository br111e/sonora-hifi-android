package com.sonora.hifi.audio

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Build
import android.provider.Settings

/**
 * Real system Dolby Atmos / Spatial Audio support.
 *
 * Android exposes no public API to toggle a vendor's Dolby Atmos effect — the user enables it
 * in the phone's sound settings. What an app CAN do (and what we do here):
 *  - mark playback AudioAttributes as spatialization-friendly (SPATIALIZATION_BEHAVIOR_AUTO)
 *  - report the platform Spatializer state (API 32+) so the UI can show it
 *  - deep-link into the system sound settings where Dolby Atmos / Spatial Audio is switched on
 */
object DolbyAtmos {

    data class Status(
        val supported: Boolean,
        val enabled: Boolean,
        val label: String
    )

    fun status(context: Context): Status {
        if (Build.VERSION.SDK_INT < 32) {
            return Status(false, false, "Butuh Android 12L+ untuk Spatial Audio")
        }
        return try {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val sp = am.spatializer
            val available = sp.isAvailable
            val enabled = try { sp.isEnabled } catch (_: Throwable) { false }
            val label = when {
                !available -> "Tidak didukung perangkat ini"
                enabled -> "Aktif — audio diproses Dolby/Spatial sistem"
                else -> "Tersedia — belum aktif di pengaturan suara HP"
            }
            Status(available, enabled, label)
        } catch (t: Throwable) {
            Status(false, false, "Tidak didukung perangkat ini")
        }
    }

    /** Opens the phone's Sound settings (tempat toggle Dolby Atmos / Spatial Audio). */
    fun openSoundSettings(context: Context): Boolean {
        return try {
            val intent = Intent(Settings.ACTION_SOUND_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Throwable) {
            false
        }
    }
}
