package com.sonora.hifi.data

/** Runtime mirror of user quality preferences (persisted in PersistedStore). */
object QualitySettings {
    /** 0 = max (no cap). */
    @Volatile
    var downloadKbps: Int = 256

    /** 0 = auto (pick best available). */
    @Volatile
    var streamKbps: Int = 0

    @Volatile
    var downloadWifiOnly: Boolean = false

    fun kbpsFor(label: String): Int = when (label.lowercase()) {
        "max", "auto" -> 0
        else -> label.toIntOrNull() ?: 0
    }
}
