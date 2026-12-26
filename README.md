# Sonora Hi-Fi

Native Android music player built with Kotlin, Jetpack Compose, and AndroidX Media3 (ExoPlayer) featuring a fluid Spotify-inspired interface, ad-free streaming, offline downloads, 10-band parametric EQ, and Apple/Car hardware detection.

## Features

- **Ad-Free Streaming & Discovery**:
  - Built-in **Audius Open Music** streaming (trending tracks, playlists, genre browse, live search, high-res album art, zero ads).
  - Optional **Piped API** support for ad-free YouTube Music search & playback, plus **Navidrome / Subsonic** (`v1.16.1`) and custom stream URLs.
- **Offline Playback & Caching**:
  - 1-tap download of streamed tracks for offline listening.
  - Local device audio scanner (`MediaStore.Audio.Media`) for `FLAC`, `ALAC`, `WAV`, `MP3`, `AAC`, and `OPUS`.
  - Bundled 24-bit WAV studio master tracks (`24-bit / 96 kHz` & `48 kHz`) ready offline.
- **10-Band Parametric Equalizer**:
  - Powered by Android `DynamicsProcessing` (API 28+) with 10 bands (`31 Hz` – `16 kHz`), Pre-Amp gain, limiter, and fallback to `Equalizer` + `BassBoost` on API 26–27.
  - Presets (`Studio Flat`, `AirPods Tuning`, `Car Audio`, `Warm Vinyl`, `Vocal & Akustik`, `Bass Precision`) with Auto-EQ switching.
- **Apple Earphone & Car Audio Detection**:
  - Detects USB-C/wired EarPods, external USB DACs, Bluetooth A2DP/BLE audio devices, and Apple hardware (with BLE `0x004C` battery packet support).
  - Detects Car Bluetooth head units (`AUDIO_VIDEO_CAR_AUDIO`) and Android Auto (`UI_MODE_TYPE_CAR` + `MediaLibraryService`), with a high-contrast **Car Cockpit Mode**.

## Building

```bash
./gradlew assembleDebug
```

## Third-party / Attribution

- `innertube/` module adapted from [xvly0/Sonora](https://github.com/xvly0/Sonora) (GPL-3.0) — InnerTube (YouTube Music) client.
- [TeamNewPipe/NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor) (GPL-3.0) — stream extraction fallback.
- This project is licensed under the GNU General Public License v3.0 (see `LICENSE`).
