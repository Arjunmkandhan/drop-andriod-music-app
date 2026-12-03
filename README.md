# Drop — Android Music Player

A native Android music player built with **Kotlin** and **Jetpack Compose**. Drop brings your on-device music library, custom playlists, background playback, an in-app YouTube browser, and a multi-format download manager into one application.

> **App version:** `3.0.0-beta` (versionCode `4`). Beta candidate, not a stable release. Supports Android 8.0 (API 26) and newer. YouTube extraction depends on NewPipe Extractor and may be affected by upstream changes.

## Features

### Local music library
- Scans shared device storage for local audio and video files.
- Browse tracks in an **All Tracks** view or navigate by **Folders**.
- Search by track title, artist, or album.
- Sort by title, artist, duration, date added, and file size.
- Extracts embedded metadata such as title, artist, album, and duration.
- Caches the library in a local Room database and incrementally updates changed files on rescans.
- Supports common audio formats: MP3, FLAC, M4A, WAV, OGG, OPUS, AAC, and WMA.
- Recognizes video formats including MP4, MKV, WebM, AVI, MOV, 3GP, and M4V.

### Music playback
- Powered by AndroidX Media3 ExoPlayer.
- Background playback through a MediaSessionService.
- Media notification, lock-screen, headset, Bluetooth, and Android system media controls.
- Mini-player and expanded player interface.
- Seek bar, play/pause, previous/next, and live playback queue.
- Shuffle and repeat modes: off, repeat all, and repeat one.
- Play next, add to queue, and reorder the active queue.
- Automatically pauses playback when audio output becomes noisy (for example, when headphones are disconnected).

### Playlists
- Create, rename, and delete custom playlists.
- Add tracks from the local library and remove tracks from a playlist.
- Play all tracks or shuffle a playlist.
- Drag and drop tracks to change their order.
- Playlist data and ordering are persisted locally with Room.
- Reordering is synchronized with the active playback queue when that queue represents the playlist.

### Remote and dynamic playlists
- Import public YouTube, YouTube Music and Spotify playlists without provider sign-in.
- Preview manifests, configure batch downloads, and choose ranked YouTube candidates for Spotify tracks.
- Durable batch jobs support per-item progress, retry, rate-limit cooldown/resume, cancellation and restart recovery.
- Source order, custom order and metadata sorting remain separate; playback follows the displayed occurrence order.
- Explicit remote sync, archive handling, confirmation-based purge and folder-integrity recovery.

### Playback history and library controls
- Persist audio/video playback history with day grouping and clear-history support.
- Multi-select Songs/Videos and bulk add to playlists; removing playlist membership does not delete media.
- Sort/reorder Videos and ordinary playlists, with accessible custom-order controls.
- Fast-scroll long library, folder, playlist and history lists.

### YouTube browse and playback
- Search YouTube and load a discovery/trending feed in the app.
- Browse video thumbnails, titles, uploader names, durations, and view counts.
- Play extracted streams inside the app with Media3 ExoPlayer.
- Switch between available video stream qualities.
- No YouTube Data API key is configured or required by the extraction implementation; NewPipe Extractor performs the extraction.

### Downloads
- Inspect available video and audio stream formats before downloading.
- Download available muxed video streams (audio and video in one stream).
- Download adaptive video-only streams with a separate audio stream when the extractor supplies a compatible pair.
- Download audio-only formats such as M4A and Opus when available.
- High-resolution adaptive downloads are combined into an MP4 using Android's native MediaExtractor and MediaMuxer APIs; the app does not re-encode the downloaded tracks.
- Downloads run through WorkManager and continue as background work with a foreground notification.
- The Downloads screen shows queued, downloading, muxing, completed, failed, and cancelled states, with progress and byte counts.
- Cancel active downloads, retry failed/cancelled downloads when retry information is available, remove entries, and clear finished history.
- Completed audio is saved under `Music/MusicPlayer2/`; completed video is saved under `Movies/MusicPlayer2/`.
- Completed files are inserted into the local library so they can be played offline and added to playlists.

## Tech stack

| Area | Technology |
| --- | --- |
| Language | Kotlin 2.2.10 |
| Android build | Android Gradle Plugin 9.3.3, Gradle wrapper, Kotlin DSL |
| UI | Jetpack Compose, Material 3, Material Icons |
| Navigation | Navigation Compose 2.9.0 |
| Playback | AndroidX Media3 ExoPlayer, MediaSession, Media3 UI 1.11.1 |
| Local persistence | Room 2.8.5 (SQLite), KSP |
| Background work | WorkManager 2.12.0 |
| YouTube extraction | NewPipe Extractor 0.26.5 |
| HTTP networking | OkHttp 4.12.0 |
| Image loading | Coil 3.0.4 with OkHttp network support |
| Async/state | Kotlin Coroutines, Flow, AndroidX Lifecycle |
| Native media processing | Android MediaExtractor and MediaMuxer APIs |
| Testing | JUnit 4, AndroidX Test, Espresso, Compose UI testing |

Dependency versions are declared in `gradle/libs.versions.toml`.

## Project architecture

The app is organized by responsibility under `app/src/main/java/com/example/musicplayer/`:

```text
com.example.musicplayer/
├── MainActivity.kt
├── MusicPlayerApplication.kt
├── data/
│   ├── local/
│   │   ├── dao/             # Room DAOs
│   │   ├── entity/          # Room entities and app-facing models
│   │   ├── AppDatabase.kt
│   │   ├── MediaLibraryRepository.kt
│   │   └── StorageScanner.kt
│   └── youtube/
│       ├── OkHttpDownloader.kt
│       ├── YouTubeModels.kt
│       └── YouTubeRepository.kt
├── download/
│   ├── DownloadRepository.kt
│   ├── DownloadRetrySelector.kt
│   ├── MediaDownloadWorker.kt
│   └── NativeMediaMuxer.kt
├── player/
│   ├── PlaybackService.kt
│   └── PlayerController.kt
└── ui/
    ├── components/          # Mini/full player, permissions, artwork
    ├── navigation/          # Bottom navigation and destinations
    ├── playlists/           # Playlist screens and ViewModel
    ├── songs/               # Local library screens and ViewModel
    ├── theme/               # Compose color, typography, and theme
    └── youtube/             # Browse, player, formats, downloads
```

### How the main pieces work together

- **Local library:** `StorageScanner` discovers media files and reads metadata. `MediaLibraryRepository` compares the scan with Room records and updates only new/changed items.
- **Persistence:** Room stores media metadata, playlists, and playlist-track ordering. The original media files remain on device storage.
- **Playback:** `PlayerController` exposes playback state to the UI and communicates with the Media3 `PlaybackService`.
- **YouTube:** `YouTubeRepository` uses NewPipe Extractor to search and resolve stream options. The UI uses Media3 to play a selected stream.
- **Downloads:** `DownloadRepository` schedules jobs with WorkManager. `MediaDownloadWorker` fetches stream data, reports progress, and calls `NativeMediaMuxer` when separate audio/video tracks need to be combined.

## Requirements

- Android Studio with support for the project's Android Gradle Plugin version.
- JDK 21. The repository includes Gradle daemon JVM toolchain configuration targeting Java 21.
- Android SDK Platform 36.
- Android SDK Build-Tools compatible with API 36.
- A physical Android device or emulator running **Android 8.0 (API 26) or later**.
- Internet access for Gradle dependency resolution and YouTube browsing/downloads.
- Device storage containing media files to populate the local library.

The Android module currently declares:

| Setting | Value |
| --- | --- |
| Application ID / namespace | `com.example.musicplayer` |
| Minimum SDK | 26 (Android 8.0) |
| Compile SDK | 36 |
| Target SDK | 36 |
| Version name | 3.0.0-beta |
| Version code | 4 |
| Java compatibility | 17 |
| Gradle daemon JVM | 21 |

## Getting started

### 1. Clone the repository

```bash
git clone https://github.com/Arjunmkandhan/drop-andriod-music-app.git
cd drop-andriod-music-app
```

### 2. Open in Android Studio

1. Open Android Studio.
2. Select **Open** and choose the cloned repository directory.
3. Allow Android Studio to sync the Gradle project.
4. Install Android SDK Platform 36 when prompted.
5. Use a JDK 21 runtime for the Gradle daemon.

> **Fresh-clone note — Gradle wrapper:** The current `gradle/wrapper/gradle-wrapper.properties` in this repository points to a local Windows ZIP path (`C:\\Users\\arjun\\Downloads\\gradle-9.5.0-bin.zip`). That path is specific to the original development machine and will not work on another computer unless the same file exists there. Before building on a fresh machine, change `distributionUrl` to a valid Gradle 9.5.0 distribution URL, for example `https\\://services.gradle.org/distributions/gradle-9.5.0-bin.zip`, or configure the project with a locally installed compatible Gradle distribution. Do not commit a machine-specific wrapper path.

### 3. Build and run

After the wrapper distribution URL has been made available on your machine, you can build from the repository root.

**Windows PowerShell:**

```powershell
.\\gradlew.bat assembleDebug
```

**macOS / Linux:**

```bash
chmod +x ./gradlew
./gradlew assembleDebug
```

Run the app from Android Studio using the **app** run configuration and a connected device or emulator.

To install an already-built debug APK using ADB:

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

### Useful Gradle tasks

| Command | Purpose |
| --- | --- |
| `./gradlew tasks` | List available Gradle tasks |
| `./gradlew assembleDebug` | Build the debug APK |
| `./gradlew installDebug` | Build and install on a connected device |
| `./gradlew testDebugUnitTest` | Run local JVM unit tests |
| `./gradlew connectedDebugAndroidTest` | Run instrumented tests on a device/emulator |
| `./gradlew lint` | Run Android lint checks |
| `./gradlew clean` | Delete generated build outputs |

On Windows, use `gradlew.bat` in place of `./gradlew`.

## First launch and permissions

The app needs media access to build the on-device library.

- On Android 11 (API 30) and newer, the app offers an **All files access** settings flow for its full-storage scanning behavior.
- If that access is not granted, the permission UI offers the available media-read permissions as a fallback. The library will then be limited to media the granted permissions allow.
- Android 13 (API 33) and newer use `READ_MEDIA_AUDIO` and `READ_MEDIA_VIDEO` for the fallback path.
- Older supported Android versions use `READ_EXTERNAL_STORAGE`.
- The app may request notification permission on Android 13+; notification permission is optional in the app code, but notifications are used to show background download progress and media playback controls.

Grant the requested permission in the app/system settings, then refresh the library from the Songs screen.

## Where files are saved

YouTube downloads are stored in shared external storage:

| Download type | Location |
| --- | --- |
| Audio | `Internal storage/Music/MusicPlayer2/` |
| Video | `Internal storage/Movies/MusicPlayer2/` |

The app uses unique filenames when a file with the same name already exists. Downloaded media is also registered in the local Room library after the download completes.

## Testing

The repository includes:
- Local JVM tests under `app/src/test/`.
- Instrumented Android tests under `app/src/androidTest/`.

Run unit tests with:

```bash
./gradlew testDebugUnitTest
```

Run instrumented tests with a connected device or emulator:

```bash
./gradlew connectedDebugAndroidTest
```

## Important notes and limitations

- **YouTube compatibility:** NewPipe Extractor is a third-party project. YouTube can change its website or streaming behavior, which can temporarily break search or stream extraction. Keep the extractor dependency updated when needed.
- **Network dependency:** YouTube search, stream resolution, and downloads require a working internet connection. Local playback works with files already on the device.
- **Available formats vary:** Resolution, codecs, container formats, and audio bitrates depend on each video's available streams. The UI presents the options returned by the extractor; it cannot guarantee that every video has 4K, M4A, or every other format.
- **Adaptive stream muxing:** Combining separate audio/video tracks relies on Android's native MP4 muxer and compatible tracks. A stream pair that is not supported by the device's muxer may fail.
- **Storage access:** Full-storage access is a sensitive Android permission. The app provides a runtime fallback, but the library scan will be more limited without broad access.
- **No bundled media:** The repository does not include music files or downloaded YouTube media. Use media you own or are authorized to access and download, and follow YouTube's terms and applicable copyright laws.
- **No backend account:** The inspected app implementation uses on-device Room storage and direct extraction/network requests; no app-specific remote backend or sign-in flow is configured.

## Contributing

1. Fork the repository.
2. Create a feature branch: `git checkout -b feat/your-feature`.
3. Make your changes and add or update tests where appropriate.
4. Run the relevant Gradle tests and checks.
5. Open a pull request with a clear summary and testing notes.

See [AGENTS.md](AGENTS.md), [AGENT_PROTOCOL.md](AGENT_PROTOCOL.md), and [ARCHITECTURE.md](ARCHITECTURE.md) for repository-specific development and architecture guidance.

## License

No license file was present in the repository at the time this README was prepared. Unless a license is added, the project remains under the default copyright restrictions; do not assume it is open source or that reuse, redistribution, or modification is permitted.


## Beta verification boundary

Hosted GitHub Actions runs JVM unit tests, Android lint, debug/release APK assembly, Room/serialization dependency checks, and compiles the Android instrumentation-test APK. It does not launch emulators or execute connected tests. Local emulator/physical-device acceptance remains required; report defects before treating the app as stable.
