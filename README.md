# Sonora Hi-Fi

Native Android music player built with Kotlin, Jetpack Compose, and AndroidX Media3 (ExoPlayer) designed for lossless local playback, Hi-Res streaming, parametric EQ, and hardware-aware audio routing.

## Features

- **Hi-Res Audio Pipeline**: Media3 `ExoPlayer` with `DefaultAudioSink` float PCM output enabled (`24-bit / 96 kHz` & `48 kHz` WAV, FLAC, ALAC, OPUS, AAC, MP3) and live decoder telemetry.
- **Offline Playback & Caching**:
  - Scans local device storage (`MediaStore.Audio.Media`) for lossless and compressed audio files.
  - Downloads remote stream tracks to local storage for offline listening.
  - Includes 4 built-in 24-bit WAV studio master tracks ready for immediate offline playback.
- **Hi-Res Streaming**:
  - **Navidrome / Subsonic** REST API (`v1.16.1`) client supporting raw lossless streaming (`format=raw`).
  - Manual custom stream URL import.
- **10-Band Parametric Equalizer**:
  - Powered by Android `DynamicsProcessing` (API 28+) with 10 frequency bands (`31 Hz` – `16 kHz`), Pre-Amp gain, and output limiter, with fallback to `Equalizer` + `BassBoost` on API 26–27.
  - Includes presets (`Studio Flat`, `AirPods Tuning`, `Car Audio`, `Warm Vinyl`, `Vocal & Akustik`, `Bass Precision`) and optional Auto-EQ switching.
- **Apple Earphone & Car Audio Detection**:
  - Detects USB-C/wired EarPods, external USB DACs, Bluetooth A2DP/BLE audio devices, and Apple hardware (including BLE `0x004C` battery packet parsing when permitted).
  - Detects Car Bluetooth head units (`AUDIO_VIDEO_CAR_AUDIO`) and Android Auto (`UI_MODE_TYPE_CAR` + `MediaLibraryService`), with a high-contrast **Car Cockpit Mode** UI.

## Tech Stack

- **Language**: Kotlin 2.0.21
- **UI**: Jetpack Compose + Material 3
- **Media**: AndroidX Media3 (`media3-exoplayer`, `media3-session`, `media3-datasource-okhttp`)
- **Networking**: OkHttp 4.12
- **Serialization**: `kotlinx.serialization`

## Building

```bash
./gradlew assembleDebug
```

The debug APK will be generated at `app/build/outputs/apk/debug/app-debug.apk`.
