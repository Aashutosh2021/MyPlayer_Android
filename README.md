<div align="center">

<img src="docs/ic_launcher-playstore.png" alt="MyPlayer Logo" width="128" height="128" />

# 🎵 MyPlayer (Android)

![Platform](https://img.shields.io/badge/Platform-Android%20(API%2028--36)-3DDC84?style=for-the-badge&logo=android&logoColor=white)
![Version](https://img.shields.io/badge/Version-v7.8%20(vc84)-D2F83A?style=for-the-badge&labelColor=1A2216&logoColor=black)
![Kotlin](https://img.shields.io/badge/Kotlin-2.0+-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)
![UI](https://img.shields.io/badge/UI-Jetpack%20Compose-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white)
![Architecture](https://img.shields.io/badge/Architecture-Clean%20%2B%20MVVM%20%2B%20UDF-FF6F00?style=for-the-badge)
![License](https://img.shields.io/badge/License-MIT-blue?style=for-the-badge)

<p align="center">
  <b>A state-of-the-art, high-performance Android music player crafted with Jetpack Compose, AndroidX Media3, on-device ONNX AI stem separation, and custom C++ DSP audio processing. Designed for locked 120 FPS fluid navigation, instant YouTube Music streaming, 4-Stem AI separation with an interactive Manual 3D Stage & recordable 1-finger gesture paths, Crimson UI & Color Picker, Studio Master acoustic enhancements, Apple-grade AutoMix crossfade, album-art Home Widgets, offline synchronized lyrics & artwork, DualBud playback, and multi-device SyncPlay.</b>
</p>

<p align="center">
  <a href="https://github.com/Aashutosh2021/MyPlayer_Android/releases/latest">
    <img src="https://img.shields.io/badge/Download-Latest%20APK%20(v7.8%20vc84)-D2F83A?style=for-the-badge&labelColor=12160E&logo=android&logoColor=white" alt="Download Latest Release" />
  </a>
  <a href="https://github.com/Aashutosh2021/Myplayer_Windows">
    <img src="https://img.shields.io/badge/Windows%20Desktop-MyPlayer%20v7.5--vc77-0078D6?style=for-the-badge&logo=windows&logoColor=white" alt="MyPlayer for Windows" />
  </a>
</p>

<p align="center">
  Looking for desktop? Check out <a href="https://github.com/Aashutosh2021/Myplayer_Windows"><b>MyPlayer for Windows</b></a> (<a href="https://github.com/Aashutosh2021/Myplayer_Windows/releases/latest">Latest Windows Release</a>).
</p>

</div>

---

## 🌟 What's New in v7.8 (vc84)

- **🎨 Material 3 Expressive Theme & 3-Step Pure Black AMOLED**: Upgraded `AppUiTheme.ORIGINAL` with a pure-Kotlin tonal-spot color engine (`#FFA726` default warm amber seed, opaque tonal containers, `StudioExpressiveShapes`, 15-token typography scale, borderless tonal cards across Home/Library/Search/Trending/Artist/Playlist Detail) and an exact 3-step `#000000 / #141414 / #1F1F1F` AMOLED ladder while preserving `FloatingNavBar`, `MiniPlayer`, `CRIMSON_POSTER`, and `LIQUID_GLASS`.
- **🎬 12 Merged Now Playing Styles & 4 Sliders**: Unified 6 MyPlayer signature styles with 6 Studio designs (`CLASSIC`, `FULL_ART`, `RECORD`, `CASSETTE`, `RADIO`, `VIDEO` with `VideoArtFinder` lookup) and 4 animated seekbars (`CAPSULE`, `WAVY`, `SLIM`, `SQUIGGLY`), plus fixed stale `pointerInput` seek closures and Light+AMOLED contrast.
- **🛡️ Mid-Song Auto-Pause & MiniPlayer Flicker Fixes**: Eliminated the MiniPlayer style flicker loop and translucent bleed-through; prevented `SimpleCache` `itag` splice poisoning in `RenewingDataSource`, made Bluetooth `KEYCODE_MEDIA_PLAY` strictly play-only, reverted `audioTrackPlaybackParams` default to `false`, diff-guarded live audio policy updates, added `14s` stall watchdog re-checks, and added 2-sample confirmation for `ZeroVolumePlaybackObserver`.
- **⚙️ Full End-to-End Settings & Backend Wiring**: Wired `MusicAlarmScheduler`/`Receiver` (exact alarms + boot/time reschedule), M3U/CSV `MultiSourcePlaylistImporter` (matching tracks into real playlists), full `BackupRestoreManager` (Studio settings + alarms + pre-restore preview dialog), `SavedAccountsStore` multi-account switcher & logout choice dialog, real cache dirs (`audio_streams` / `image_cache`) + Clear Downloads, dedicated Updater + multi-release GitHub Changelog viewer, custom Last.fm API credentials, `GitHubAutoEqCatalog` fallback, `saveDataOnMobile`, `persistentQueue`, `similarContent`, `swipeToRemoveSong`, `enableLandscapeScaling`, Android Auto browsing sections, BetterLyrics V2 warmup, and Now Playing **Hide Song / Block Artist** actions.

### Previous v7.5 (vc81) Highlights (Retained)

- **🎨 Modern Studio Settings Design & `Look & Feel` Live Preview**: Redesigned the Settings hub (account card, search pill, 3 quick toggles `Auto/Dark/Light | Dynamic | Pure black`, 6 grouped cards) using MyPlayer's own theme colors (Dark, Light, Pure Black, Crimson, Liquid Glass). Added `Look & Feel` with live phone-mockup preview (`Theme | Player | Mini-player | Lyrics | Home`), 7-style `Player theme` carousel, 2×2 `Slider style` picker, customizable 3-slot Mini-player buttons (12 actions), and Expressive sub-screens for Content, Lyrics, AI Translation, Romanization, Android Auto, Connection (Proxy + DoH + latency test), Privacy, Storage, Alarm, Discord Advanced, Scrobbling, Updater, and Bug Report.
- **🧩 Expanded Lyrics, Translation & Multi-Source Import APIs**: Added OkHttp/`org.json`/DOM ports of `EnhancedTTMLParser`, `PaxsenixLyricsProvider`, `LyricsPlusEnhancedProvider` (Binimum + 4 mirrors), `BetterLyricsV2Client`, pure-Kotlin offline `OfflineRomanizers` (Hindi/Punjabi/Korean/Cyrillic), AI translation services (`DeepL`, `Mistral`, `OpenRouter`), `MultiSourcePlaylistImporter` (Spotify, Apple Music, JioSaavn, Deezer, Gaana), `NetworkRouteDns` (DoH/Proxy), `GitHubAutoEqCatalog`, `VideoArtFinder`, `SavedAccountsStore`, and `MusicAlarmStore`.
- **↕️ Smooth Playlist Drag-to-Reorder & Edge Auto-Scroll**: Switched `PlaylistDetailScreen` song keys from `"${s.id}_$index"` to stable `s.id` so swaps never cancel the drag gesture, anchored row position to the viewport across MixIt connectors, and added smooth frame-by-frame edge auto-scrolling until finger release.
- **🧠 Smart Reco v2 — Collaborative Discovery & Persistent Anti-Repeat**: Added disk-persisted `RecommendationHistory` (7-day served / 14-day skipped cooldowns plus permanent track & artist blacklists) and `RecentPlaybackWindow` (7-day TTL, 60-track cap). Integrated `CollaborativeDiscoverySource` (ListenBrainz Weekly Exploration/Jams, public LB-Radio, Last.fm similar/top tracks with 30m cache) blended 2:1 with YouTube Radio alongside `DiscoveryMode` (`FAMILIAR`, `BALANCED`, `FRESH_DISCOVERY`) while keeping category/mood/genre isolation intact.
- **⚡ Faster Room DB & Zero-Alloc Audio DSP**: Enabled SQLite WAL `onOpen` performance PRAGMAs (`synchronous=NORMAL`, `temp_store=MEMORY`, cache tuning) and reduced per-sample overhead in `LastWaveDspAudioProcessor`, `MasterAudioDspProcessor` (`KotlinEq`), and `SpatialAudioProcessor` (reusable `surroundFrame` buffer).

### Previous v7.5 (vc80) Highlights (Retained)

- **⚡ Instant Playback Startup (No More ~1-Minute Wait)**: Switched primary direct YouTube stream resolution to the `VISIONOS` client with cached `visitorData` (`sw.js_data`) and matching `User-Agent` alignment, upgraded `NewPipeExtractor` to `v0.26.5` (Java 11 compatible) with bounded failover timeouts, lowered initial streaming chunks to `256 KB` (`1 MB` steady-state), and removed redundant pre-resolution / double-retry delays across Search, Artist Hub, and error recovery.
- **🛡️ Eliminated Spontaneous Auto-Pauses**: Tokenized `onStreamResolving` pause calls against `playbackActionToken` so delayed pauses cannot interrupt newly started tracks, aligned default Crossfade (`al_auto_xfade`) to **Off** (matching `AudioPlaybackStore`), fixed unpromoted crossfade EOF stalling, improved AudioFocus handoff order, and added a `350ms` debounce to `ZeroVolumePlaybackObserver`.
- **📦 Android 10 / 11 "App not installed" Fix & Smaller APK**: Enabled compressed native library packaging (`extractNativeLibs="true"`), shrinking the signed release APK from **~53.9 MB to 30.73 MB** (`arm64-v8a` + `armeabi-v7a`). Moved in-app updater downloads out of `Android/data/` into internal `cacheDir/myplayer_updates` with strict byte-count, ZIP structure, and `getPackageArchiveInfo` checks before installing, plus fail-fast release signing validation.
- **🎯 Pure Category / Mood / Genre Isolation**: Playing a specific category (`Energize`, `Chill`, `Sad`, `Party`, `Workout`, etc.) from Home, Hotlist, Search popup, or Vibe-Check popup now plays strictly category-matched songs without mixing saved user taste or replaying recently heard tracks first (while keeping normal search/Home `"All"` playback and taste learning completely unchanged).

### Previous v7.4 Highlights (Retained)

- **🎛️ On-Device 4-Stem AI Separation (HTDemucs ONNX)**: Separate any song locally into **Vocals, Drums, Bass, and Music & BG** with real-time per-stem volume faders, solo/mute toggles, foreground separation service, and smart disk caching in Stem Studio.
- **🌐 Interactive Manual 3D Stem Stage & Dual Manual 8D Editor**: Position every stem in a live **3D Sims-style stage** with horizontal azimuth, elevation, and distance cues — or switch anytime to the classic **Manual 8D** radar & path editor without losing either workflow.
- **☝️ Recordable 1-Finger 3D Gesture Paths & Saved Custom Presets**: Teach any stem custom **Flat (L-R / Front-Back)** or **Up ↕ Down** motion with a single finger gesture, play it back in **Ping-Pong** or **Loop** mode with adjustable speed and glowing 3D motion trails, and save/load named custom 3D presets (`StemGesturePresetStore`).
- **🎨 Live Custom Color Picker**: Customize accents and theme surfaces in real time from **Settings → Appearance** alongside **Original Smooth UI** and **Neo-Brutalist Crimson UI** with zero restart.
- **🎤 Artist Hub & Curated Developer Playlists**: Added dedicated **Artist Detail Hub** screens with artist top tracks, albums, and related discovery directly from Search, plus curated **Developer Playlists** on Home.
- **⚡ Smart Playback Essentials & AutoSense Loudness**: Added **Zero-Volume Auto-Pause & Auto-Resume**, **Bluetooth Audio Codec Monitor**, **AutoSense Dynamic Loudness** audio processor, enhanced **Sleep Timer**, and a built-in **Ringtone Cutter**.
- **🖼️ Redesigned Album-Art Home Widgets, Quick Tiles & App Shortcuts**: Added frosted album-art-adaptive **Compact Pill (4×1)**, **Square (2×2)**, and **Wide (4×2)** home screen widgets with play/pause, skip, shuffle, and repeat controls, plus **Quick Settings Tiles** (Playback & Identify Song) and launcher shortcuts.
- **🛡️ Lyrics Engine v2, Lossless Crash Diagnostics & Hardening**: Rebuilt multi-provider lyrics matching & script conversion, hardened release crash telemetry with readable Kotlin source/line numbers and atomic pending-log queue flushing, and stabilized YouTube/Spotify playlist imports, deep links, and queue ordering.

### Previous v7.2 Highlights (Retained)

- **🔌 Bit-Perfect USB DAC & USB Exclusive Routing Fix**: Queries actual DAC `AudioMixerAttributes` to dynamically match stream sample rates and PCM bit depths (`44.1 / 48 / 96 / 192 kHz`), handles USB DAC hot-plug/unplug, pins `ExoPlayer.setPreferredAudioDevice` when USB Exclusive is enabled, and cleanly bypasses all software DSP processors (EQ/Clarity DSP, Spatial, Reverb, Loudness, VolumeSink) and Android `LoudnessEnhancer`.
- **🗂️ Separated Normal, YouTube & Spotify Playlists + Music-Only Filter**: Added Room v7 (`MIGRATION_6_7`) `source` & `externalId` columns to separate manually created playlists from YouTube Music and Spotify playlists (preventing custom playlists from disappearing during sync), and filtered out non-music YouTube video playlists on import.
- **🔊 Audio Focus & Screen-Off Playback Fix**: Fixed audio focus handling and automatic `RenewingDataSource` / `PlaybackSourceResolver` renewal so streams survive screen-off and Doze transitions without stalling.
- **🔍 Search History & Settings Song History**: Search now shows recent **Search History** with Clear All confirmation, while the 15-day played songs list moved into **Settings → Listening history & Replay → Song History** (with tap-to-play, per-item removal, and Clear All).
- **🔔 Push Notifications & HTTP 429 Relief**: Switched Firestore notification queries to server-ordered `:runQuery`, split system notification / popup / read tracking state, deferred `seen` marking until permission & onboarding allow display, and eliminated HTTP 429 polling storms.

### Previous v6.9 Highlights (Retained)

- **🎨 Explore Moods & Genres Library + 50% User Taste Mix**: Added MyPlayer Mood & Genre detail carousels and full playlist subscreens, fetched dedicated mood/genre cover art (fixing duplicate trending song posters on Explore tiles), and blended personalized User Taste + Bollywood/Indian shelves 50/50 with global YouTube Music playlists.
- **🔀 Automatic-Only Crossfade & Skip Stability Fixes**: Restricted dual-deck crossfade strictly to automatic end-of-track transitions so manual Next/Previous skips and song taps switch immediately without overlap; fixed duplicate `SkipToNextRequested` triggers, ignored premature `STATE_ENDED` during crossfade, and scoped single-item repeat interception.
- **🖼️ Offline Artwork & Synced `.LRC` Lyrics Fixes**: Saved local `filesDir/artwork/<id>.jpg` posters and `filesDir/lyrics/<id>.lrc` + companion `.lrc` files for both downloads and MP3/M4A exports, added SAF custom-folder & Unicode `.lrc` lookup, backfilled missing artwork/lyrics for existing downloads, and fixed offline poster resolution across queue playback.
- **🛡️ Clean Release Error Messages & Smaller APK**: Stripped native C++ developer logs and internal exception details from release UI errors, and removed unused code/assets/dependencies plus `x86_64` ABI bloat to slim the release APK down to ~18.2 MB.

### Previous v6.8 Highlights (Retained)

- **🔀 Dual-Deck Full-DSP Crossfade & Blend Manual Skips**: Overlapping dual-deck transitions promote the incoming track only once buffered (`STATE_READY`), run isolated 64-bit EQ/Clarity/Spatial/Reverb DSP per deck, keep combined equal-power loudness constant (eliminating end/start silence dips), and add 5 Crossmix styles (`SilkBlend`, `BassSwap`, `FilterSweep`, `Dampen`, `EqualPower`) in Audio Lab.
- **⬇️ In-App APK Updater & Beta Channel**: Downloads and installs MyPlayer updates directly inside the app with ABI-matched release selection, progress notifications, 24-hour snooze, and optional Beta/Nightly toggle in Settings -> About.
- **📚 Redesigned Library, Home Speed Dial & Morphing Navigation**: Updated Library hub (Listening Experience card, Liked, Downloads, Local Files, Replay, Playlists), Speed Dial & Trending Hotlist, and floating morphing bottom navigation bar.
- **📺 Android TV Edition & Mobile Remote**: Added dedicated Android TV interface (`TvMainActivity` / `TvMainScreen`), adaptive TV launcher banner, and built-in QR remote control server.
- **🎧 AutoEq, SponsorBlock, DLNA Cast & Bit-Perfect USB DAC**: Added headphone AutoEq profiles, SponsorBlock segment skipping, Wi-Fi DLNA speaker casting, Bit-Perfect USB DAC routing, and Nostr online Listen Together rooms.
- **📂 Single-Folder Local Scanner & MP3/M4A Storage Export**: Pick a dedicated local music folder, enjoy reliable playlist track ordering/persistence, and export tracks as `.mp3` / `.m4a` files alongside offline caching.
- **🧹 Release Streamlining**: Removed legacy ANC and Live Radio modules and restricted experimental Multi-Output & Song Recognizer tools to debug builds for cleaner release playback stability.

### Previous v6.6 Highlights (Retained)

- **▶️ YouTube Music Login & Account Sync**: Sign in with your YouTube / YouTube Music account in Settings to automatically import your saved playlists, liked songs, and listening taste.
- **✨ Personalized YouTube AI Recommendations**: Blends your personal YouTube Music Home mixes, Liked tracks, and live Up-Next radio directly into MyPlayer's 128-D on-device AI recommendation engine.
- **📥 One-Tap YouTube & Spotify Playlist Link Import**: Paste any YouTube, YouTube Music, or Spotify playlist URL in Library or Settings to import the entire playlist instantly.
- **🔗 Direct YouTube Link Search & 9-Second Rolling Chunk Engine**: Instant stream resolution with progressive chunking and resilient buffering.
- **🎛️ Studio Master DSP & Audio Lab**: High-precision 10-band ISO equalizer, Studio Master clarity preset, dynamic sub-bass, 1.22x stereo widener, analog air exciter, and ReplayGain volume normalization.
- **🔀 Apple-Grade AutoMix & DJ Crossfade**: Seamless DJ transitions between songs with equal-power volume curves, automatic gapless silence trimming, and customizable transition durations.
- **🖼️ 100% Offline HD Posters & Artwork**: Auto-saves HD artwork (`filesDir/artwork/<videoId>.jpg` and companion `<song>.jpg`) during download, with instant `<1ms` offline fallback and zero battery waste.
- **📜 Offline Synced Lyrics & Companion `.LRC`**: Auto-saves synced `.lrc` companion files alongside downloaded tracks, SQLite Room caching with case-insensitive title/artist matching, and embedded ID3v2/MP4 lyrics extraction.
- **🔁 Infinite Repeat-One & Priority Routing**: Guard reset ensures seamless single-track looping; local downloaded tracks always take #1 playback priority over network caches.
- **🌙 True Dark Mode & Theme-Adaptive Docked Nav**: Dark aesthetic on initial launch, theme-adaptive floating pill navigation bar docked within Scaffold to prevent content overlap.

---

## ✨ Highlights & Key Features

### 🎧 Listening & Audio Engine
- **4-Stem AI Separation & 3D Gesture Stage**: Real-time on-device HTDemucs ONNX stem splitting (Vocals, Drums, Bass, Music & BG) with an interactive 3D Sims-style stage, classic Manual 8D path editor, 1-finger recordable gesture paths, and saved custom 3D presets.
- **Smart Playback Essentials**: Zero-Volume Auto-Pause & Auto-Resume, AutoSense dynamic loudness normalization, Bluetooth audio codec monitoring, and built-in Ringtone Cutter.
- **DualBud — Dual Audio Player**: Play two independent audio streams simultaneously—one in your left earbud and another in your right earbud with dedicated volume faders and scrubbers.
- **Studio Master DSP & 10-Band EQ**: Custom C++ and Media3 audio processors delivering audiophile sound clarity, analog presence, virtual surround spatialization, and customizable EQ presets.
- **Spotify-Style Progressive Chunking**: Audio streams buffer in rolling 9-second segments, saving up to 80% mobile data while guaranteeing instant startup even on weak cellular reception.
- **Unified Hybrid Playback**: Seamlessly browse, queue, and play both local on-device files and YouTube Music streams through a single unified Media3 ExoPlayer core.

### 🎨 Visuals & Personalization
- **6 Signature Now Playing Styles**:
  1. **Radial Dial**: Interactive 270° circular seek arc with gyroscope tilt and glowing aura rings.
  2. **Turntable Vinyl**: Realistic rotating vinyl disc animation with needle arm physics.
  3. **Editorial Poster**: Minimalist full-bleed magazine cover typography and soft gradient ambient lighting.
  4. **Timeline Waveform**: Dynamic audio waveform visualizer with scrubbable timeline cues.
  5. **Lyrics Stage**: Immersive karaoke-style synchronized lyrics view with auto-centering.
  6. **Classic Modern**: Clean Material 3 card layout with quick transport controls.
- **Dual Live UI Themes & Custom Color Picker**: Switch instantly between Original Smooth UI and Neo-Brutalist Crimson UI with Color Studio presets and a live custom Color Picker.
- **Album-Art Home Widgets & Quick Tiles**: Frosted album-art-adaptive Pill (4×1), Square (2×2), and Wide (4×2) widgets plus Android Quick Settings tiles and launcher shortcuts.
- **Electric Neon Lime & Dark Olive Aesthetic**: Custom design tokens featuring true-black backgrounds (`#12160E`), card surfaces (`#1A2216`), and vibrant electric neon lime accents (`#D2F83A`).
- **Real-Time Synchronized Lyrics**: Powered by LRCLIB with silky-smooth auto-scrolling, manual line seeking, custom lyric editor, and multi-script transliteration (Original, Latin, Devanagari).

### 🌐 Connectivity & Library Tools
- **SyncPlay (Multi-Device Listening)**: Host or join synchronized listening rooms over local Wi-Fi via Network Service Discovery (NSD) or direct IP to listen together in real-time.
- **Smart Offline Downloads**: High-speed multi-threaded audio downloader with companion `.lrc` and HD `.jpg` poster archiving for complete offline independence.
- **Smart Backup & Restore**: One-tap JSON backup and restore for playlists, favorites, play history, and equalizer presets across any Android device.
- **Intelligent Recommendations**: Contextual next-track discovery engine surfacing relevant songs based on current genre, artist, and playback habits.
- **Zero Ads, Zero Tracking**: 100% free and open-source forever. No accounts required, no telemetry, no banner ads, no subscriptions.

---

## 📸 Screenshots

<div align="center">
  <table align="center" width="100%">
    <tr>
      <td align="center" width="25%">
        <b>Home &amp; Radial Arc</b><br/><br/>
        <img src="docs/screenshots/home_screen.jpg" alt="Home Screen" width="95%" />
      </td>
      <td align="center" width="25%">
        <b>Radial Now Playing</b><br/><br/>
        <img src="docs/screenshots/nowplaying.jpg" alt="Now Playing" width="95%" />
      </td>
      <td align="center" width="25%">
        <b>Custom Themes</b><br/><br/>
        <img src="docs/screenshots/custom_player.jpg" alt="Custom Player Themes" width="95%" />
      </td>
      <td align="center" width="25%">
        <b>Studio Equalizer</b><br/><br/>
        <img src="docs/screenshots/equalizer.jpg" alt="Equalizer & Sound FX" width="95%" />
      </td>
    </tr>
    <tr>
      <td align="center" width="25%">
        <b>Direct Link Search</b><br/><br/>
        <img src="docs/screenshots/search_screen.jpg" alt="Search Screen" width="95%" />
      </td>
      <td align="center" width="25%">
        <b>Music Library</b><br/><br/>
        <img src="docs/screenshots/library.jpg" alt="Library Screen" width="95%" />
      </td>
      <td align="center" width="25%">
        <b>Playlists &amp; Queue</b><br/><br/>
        <img src="docs/screenshots/playlist_screen.jpg" alt="Playlist Screen" width="95%" />
      </td>
      <td align="center" width="25%">
        <b>Offline Downloads</b><br/><br/>
        <img src="docs/screenshots/downloads_screen.jpg" alt="Downloads Screen" width="95%" />
      </td>
    </tr>
    <tr>
      <td align="center" width="25%">
        <b>Settings &amp; Audio Lab</b><br/><br/>
        <img src="docs/screenshots/setting_screen.jpg" alt="Settings Screen" width="95%" />
      </td>
      <td align="center" width="25%">
        <b>Trending Hotlist</b><br/><br/>
        <img src="docs/screenshots/hotlist_screen.jpg" alt="Hotlist Screen" width="95%" />
      </td>
      <td align="center" width="50%" colspan="2">
        <b>Miniplayer &amp; Persistent Navigation</b><br/><br/>
        <img src="docs/screenshots/miniplayer_nav.jpg" alt="Miniplayer and Navigation Bar" width="95%" />
      </td>
    </tr>
  </table>
</div>

---

## 🏗️ Architecture & Technology Stack

MyPlayer is engineered following **Clean Architecture** principles and the **MVVM** pattern with strict Unidirectional Data Flow (UDF).

| Layer | Technologies / Libraries |
| :--- | :--- |
| **Language** | [Kotlin 2.0+](https://kotlinlang.org/) (Coroutines, StateFlow, Channel) |
| **UI Toolkit** | [Jetpack Compose](https://developer.android.com/jetpack/compose) with Material 3, Custom Tokens & Strong Skipping Mode |
| **Runtime Optimization** | [AndroidX Baseline Profiles](https://developer.android.com/topic/performance/baselineprofiles/overview) (AOT compilation for locked 120 FPS) |
| **Audio Core** | [AndroidX Media3](https://developer.android.com/guide/topics/media/media3) 1.3+ (`ExoPlayer`, `MediaSession`, `MediaController`) |
| **DSP Audio Engine** | Native **C++17** via CMake & NDK, custom `AudioProcessor` chain (ISO EQ, Spatializer, AutoSense Loudness, ReplayGain) |
| **On-Device AI Stems** | **ONNX Runtime** (HTDemucs 4-Stem Separation) + Custom 3D/8D Spatial Stem Mixer |
| **Dependency Injection** | [Hilt](https://developer.android.com/training/dependency-injection/hilt-android) / Dagger with KSP |
| **Local Persistence** | [Room Database](https://developer.android.com/training/data-storage/room) & Jetpack DataStore Preferences |
| **Networking** | [OkHttp3](https://square.github.io/okhttp/) & Custom HTTP Range Chunk DataSources |
| **Streaming Extraction** | [NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor) & [Mozilla Rhino](https://github.com/mozilla/rhino) JS Engine |
| **Image Loading** | [Coil Compose](https://coil-kt.github.io/coil/) (Hardware Bitmaps, Memory & Custom Disk Caching) |
| **Background Work** | [AndroidX WorkManager](https://developer.android.com/topic/libraries/architecture/workmanager) (Expedited Foreground Downloads) |
| **Multi-Device Sync** | Local Network Service Discovery (NSD) & TCP Socket Sync Barrier |

---

## 📁 Repository Structure

```text
MyPlayer_Android/
├── app/
│   ├── src/
│   │   ├── main/
│   │   │   ├── cpp/                 # Native C++17 DSP audio filters & CMake build script
│   │   │   ├── java/com/myplayer/app/
│   │   │   │   ├── aria/            # AI Assistant voice & automation connector SDK
│   │   │   │   ├── data/            # Room DAOs, Entities, Repositories, Innertube & Lyrics APIs
│   │   │   │   ├── di/              # Hilt Dependency Injection modules (PlayerModule, DatabaseModule)
│   │   │   │   ├── dualbud/         # Dual-channel audio routing & independent earbud mixer
│   │   │   │   ├── myplayerfx/      # Studio Master DSP, Equalizer, Reverb, Spatializer, ReplayGain
│   │   │   │   ├── playback/        # Media3 MusicController, PlaybackService, Crossfade, Chunking
│   │   │   │   ├── security/        # Play Integrity & runtime security verification
│   │   │   │   ├── stems/           # On-device 4-stem AI separation, 3D Sims stage, 8D paths & presets
│   │   │   │   ├── sync/            # Multi-device Wi-Fi synchronized playback (Sync Play)
│   │   │   │   ├── telemetry/       # Crash & error telemetry client
│   │   │   │   ├── tile/            # Android Quick Settings tiles (Playback & Song ID)
│   │   │   │   ├── ui/              # Compose screens (Home, Player, Artist Hub, Search, Settings, Downloads)
│   │   │   │   ├── widget/          # Album-art-adaptive Home Screen Widgets (Pill, Square, Wide)
│   │   │   │   └── util/            # Offline album art fetchers, tag helpers, image utils
│   │   │   └── res/                 # Vector drawables, mipmaps, XML configurations
│   │   └── test/                    # Comprehensive unit tests (DAOs, Artwork, Playback, Queue)
│   └── build.gradle.kts             # App build configuration (compileSdk 36, targetSdk 36, minSdk 28)
├── docs/                            # Architectural design documents & user guides
│   └── screenshots/                 # High-resolution app screenshots
├── gradle/                          # Gradle wrapper and version catalog (libs.versions.toml)
├── CONTRIBUTING.md                  # Open-source contribution guidelines
├── LICENSE                          # MIT Open Source License
└── README.md
```

---

## 🚀 Getting Started

### Prerequisites

- **Android Studio** Ladybug (2024.2.1+) or newer
- **JDK 17** or **JDK 21** (or Android Studio Embedded JBR)
- Android SDK configuration:
  - `compileSdk`: **36**
  - `minSdk`: **28** (Android 9.0 Pie)
  - `targetSdk`: **36** (Android 15+)
  - **CMake 3.22.1** and Android NDK (installed automatically via SDK Manager)

### Clone & Build

1. Clone the repository:
   ```bash
   git clone https://github.com/Aashutosh2021/MyPlayer_Android.git
   cd MyPlayer_Android
   ```

2. Open the project in Android Studio, or build via Gradle command line:
   ```bash
   ./gradlew assembleDebug
   ```

3. Build the production release APK with full R8 optimization:
   ```bash
   ./gradlew assembleRelease
   ```

4. Run the unit test suite:
   ```bash
   ./gradlew testDebugUnitTest
   ```

---

## ☕ Support Development

MyPlayer is developed as an independent, 100% free and open-source project with **no ads, no paywalls, and no tracking**.

If you enjoy using MyPlayer, consider supporting ongoing development:

- **UPI ID (GPay / PhonePe / Paytm)**: `gaashutoshgupta52-22@okaxis`
- Or use the in-app **"Buy Me a Coffee"** section located under **Settings**.

---

## 🤝 Contributing

Contributions are warmly welcome! Whether reporting a bug, proposing new features, or improving documentation:

1. Check open issues or start a GitHub discussion.
2. Fork the repository and create your feature branch:
   ```bash
   git checkout -b feature/amazing-feature
   ```
3. Commit your changes and ensure all tests pass:
   ```bash
   ./gradlew testDebugUnitTest
   ```
4. Submit a Pull Request targeting `main`.

Please review our [Contribution Guidelines](CONTRIBUTING.md) for details on code style and clean architecture practices.

---

## 📄 License

This project is licensed under the [MIT License](LICENSE).
