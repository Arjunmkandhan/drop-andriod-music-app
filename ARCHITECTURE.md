# System Architecture & Execution Plan — MusicPlayer2

## 1. High-Level Architecture

The application follows a **unidirectional data flow (UDF)** layered architecture with clear module boundaries so multiple agents can implement features concurrently against shared interfaces.

```text
+-----------------------------------------------------------------------+
|                         JETPACK COMPOSE UI LAYER                      |
|  [SongsScreen]   [PlaylistsScreen]   [YouTubeScreen]   [PlayerSheet]  |
+--------|-----------------|------------------|----------------|--------+
         |                 |                  |                |
         v                 v                  v                v
+-----------------------------------------------------------------------+
|                      VIEWMODELS & UI STATE HOLDERS                    |
|   SongsViewModel   PlaylistViewModel   YouTubeViewModel   PlayerVM    |
+--------|-----------------|------------------|----------------|--------+
         |                 |                  |                |
         v                 v                  v                v
+-----------------------------------------------------------------------+
|                    DOMAIN / REPOSITORY & CONTROLLERS                  |
|  MediaLibraryRepo   PlaylistRepo   YouTubeRepo   PlayerController     |
+--------|-----------------|--------------|---------------|-------------+
         |                 |              |               |
         v                 v              v               v
+-----------------------------------------------------------------------+
|                 DATA SOURCES, SERVICES & OS FRAMEWORK                 |
|  [StorageScanner]  [Room SQLite]  [NewPipe/OkHttp]  [Media3 Service]  |
|  (File.walkTopDown)  (Entities)   [WorkManager + NativeMediaMuxer]    |
+-----------------------------------------------------------------------+
```

---

## 2. Package Structure & Module Ownership

All source files live under `app/src/main/java/com/example/musicplayer/`:

```text
com.example.musicplayer/
├── data/
│   ├── local/
│   │   ├── entity/
│   │   │   ├── MediaItemEntity.kt        # Local audio/video metadata & file path
│   │   │   ├── PlaylistEntity.kt         # Playlist header (id, name, createdAt, updatedAt)
│   │   │   └── PlaylistTrackCrossRef.kt  # Join table with `position: Int`
│   │   ├── dao/
│   │   │   ├── MediaDao.kt               # Queries, search, folder grouping, upsert/delete
│   │   │   └── PlaylistDao.kt            # CRUD + transactional drag-and-drop reorder
│   │   ├── AppDatabase.kt                # Room database singleton
│   │   ├── StorageScanner.kt             # Recursive storage walker + MediaMetadataRetriever
│   │   └── MediaLibraryRepository.kt     # Coordinates scanner + Room Flows
│   └── youtube/
│       ├── OkHttpDownloader.kt           # NewPipe Extractor Downloader implementation
│       ├── YouTubeModels.kt              # Clean domain models for videos & stream options
│       └── YouTubeRepository.kt          # Search, stream manifest extraction, DASH pairing
├── download/
│   ├── NativeMediaMuxer.kt               # Lossless MP4 muxer (android.media.MediaMuxer)
│   ├── MediaDownloadWorker.kt            # WorkManager CoroutineWorker + progress updates
│   └── DownloadRepository.kt             # Enqueues jobs, observes WorkInfo, triggers scan
├── player/
│   ├── PlaybackService.kt                # Media3 MediaSessionService (background + lockscreen)
│   └── PlayerController.kt               # Wraps MediaController (queue, shuffle, loop, seek)
├── ui/
│   ├── navigation/
│   │   └── AppNavGraph.kt                # Bottom bar routes + nested playlist/player routes
│   ├── components/
│   │   ├── MiniPlayerBar.kt              # Docked mini-player above NavigationBar
│   │   ├── FullPlayerSheet.kt            # Expanded player with queue, shuffle, loop controls
│   │   └── PermissionGate.kt             # MANAGE_EXTERNAL_STORAGE + fallback prompt UI
│   ├── songs/
│   │   ├── SongsViewModel.kt
│   │   └── SongsScreen.kt                # All Tracks tab + Folders tab + sort/search
│   ├── playlists/
│   │   ├── PlaylistViewModel.kt
│   │   ├── PlaylistsScreen.kt            # Playlist grid/list + Create dialog
│   │   └── PlaylistDetailScreen.kt       # Drag-and-drop Reorderable list + play controls
│   ├── youtube/
│   │   ├── YouTubeViewModel.kt
│   │   ├── YouTubeScreen.kt              # Segmented tab: Browse vs Downloads
│   │   ├── YouTubePlayerView.kt          # Media3 ExoPlayer surface for ad-free playback
│   │   ├── FormatSelectionSheet.kt       # ModalBottomSheet for 4K/1080p/Audio streams
│   │   └── DownloadsTab.kt               # Active & completed download list with progress
│   └── theme/                            # Existing Color.kt, Theme.kt, Type.kt
└── MainActivity.kt                       # Root Compose host, permission check, Scaffold
```

---

## 3. Detailed Subsystem Specifications

### 3.1 Full-Storage Scanner & Room Database (`data/local/`)
* **Entities:**
    * `MediaItemEntity`: `id: Long (PK, autoGenerate)`, `filePath: String (Unique Index)`, `folderPath: String`, `title: String`, `artist: String`, `album: String`, `durationMs: Long`, `sizeBytes: Long`, `dateAddedSec: Long`, `mediaType: MediaType` (`AUDIO` or `VIDEO`), `isYouTubeDownload: Boolean`, nullable `videoWidthPx` / `videoHeightPx`, and `videoMetadataAttempted` for one-time legacy metadata backfill.
    * `PlaylistEntity`: `playlistId: Long (PK, autoGenerate)`, `name: String`, `createdAt: Long`, and `updatedAt: Long` (backfilled from creation time and updated on rename, membership, and reorder mutations).
    * `PlaylistTrackCrossRef`: `playlistId: Long`, `mediaId: Long`, `position: Int` (Composite PK `["playlistId", "mediaId"]` + Index on `playlistId`).
* **Scanner Algorithm (`StorageScanner.kt`):**
    1. Check `Environment.isExternalStorageManager()`.
    2. Walk `Environment.getExternalStorageDirectory()` using `File.walkTopDown()` on `Dispatchers.IO`, skipping hidden system directories (`/Android/data`, `/Android/obb`, `.thumbnails`) to prevent permission exceptions and junk audio assets.
    3. Match extensions: Audio (`mp3`, `flac`, `m4a`, `wav`, `ogg`, `opus`, `aac`, `wma`) and Downloaded Videos (only inside app's download folder or user-selected folders, or tagged `VIDEO`).
    4. Diff discovered paths against existing `filePath` entries in Room: only run `MediaMetadataRetriever` on **new or modified** files, and batch-delete stale Room rows whose files no longer exist on disk.
* **Playlist Reordering (`PlaylistDao.kt`):**
    * `@Transaction suspend fun reorderTracks(playlistId: Long, orderedMediaIds: List<Long>)` updates `position = index` for each track atomically.

### 3.2 Media3 Background Playback Engine (`player/`)
* **`PlaybackService.kt`:**
    * Extends `MediaSessionService`.
    * Builds `ExoPlayer` configured with `AudioAttributes` (`USAGE_MEDIA`, `CONTENT_TYPE_MUSIC`) and `setHandleAudioBecomingNoisy(true)` (auto-pauses when headphones disconnect).
    * Exposes a `MediaSession` so Android SystemUI, lock screen, and Bluetooth devices control playback automatically.
* **`PlayerController.kt`:**
    * Connects asynchronously to `PlaybackService` via `MediaController.Builder`.
    * Exposes reactive `StateFlow` properties: `currentMediaItem`, `isPlaying`, `currentPositionMs`, `durationMs`, `shuffleEnabled`, `repeatMode` (`Player.REPEAT_MODE_OFF`, `Player.REPEAT_MODE_ALL`, `Player.REPEAT_MODE_ONE`), and `activeQueue`.
    * Syncs live playlist drag-and-drop edits via `mediaController.moveMediaItem(fromIndex, toIndex)`.

### 3.3 Ad-Free YouTube Extraction (`data/youtube/`)
* **`OkHttpDownloader.kt`:**
    * Implements `org.schabi.newpipe.extractor.downloader.Downloader` using a shared `OkHttpClient` with desktop/mobile browser User-Agent headers.
    * Initialized once in `Application.onCreate()` (or lazy singleton) via `NewPipe.init(OkHttpDownloader.instance)`.
* **`YouTubeRepository.kt`:**
    * `searchVideos(query: String): Result<List<YouTubeVideoItem>>` via `ServiceList.YouTube.getSearchExtractor(query)`.
    * `getStreamOptions(videoUrl: String): Result<YouTubeStreamBundle>` via `StreamInfo.getInfo(ServiceList.YouTube, videoUrl)`:
        * Extracts **Muxed Streams** (`videoStreams` — typically 360p MP4 with audio).
        * Extracts **Adaptive Video-Only Streams** (`videoOnlyStreams` — 4K/2160p, 1440p, 1080p, 720p, 480p; filters best H.264/MP4 or VP9/WebM per resolution).
        * Extracts **Audio-Only Streams** (`audioStreams` — M4A/AAC and Opus/WebM sorted by `averageBitrate`).

### 3.4 Multi-Format Downloader & Native 4K Muxer (`download/`)
* **Stream Selection Logic:**
    * **Audio Only:** Downloads selected audio stream directly to `/storage/emulated/0/Music/MusicPlayer2/<sanitized_title>.<ext>`.
    * **Muxed Video (<=360p):** Downloads directly to `/storage/emulated/0/Movies/MusicPlayer2/<sanitized_title>.mp4`.
    * **High-Res DASH Video (720p / 1080p / 1440p / 4K):**
        1. Downloads the chosen `videoOnlyStream` (preferring `MediaFormat.MPEG_4` / H.264 or compatible AVC1 track for `MediaMuxer`) to `context.cacheDir/vid_<workId>.mp4`.
        2. Downloads the highest-bitrate `M4A` audio stream to `context.cacheDir/aud_<workId>.m4a`.
        3. Invokes `NativeMediaMuxer.mux(videoCacheFile, audioCacheFile, finalOutputFile)` using `MediaExtractor` + `android.media.MediaMuxer` (`MUXER_OUTPUT_MPEG_4`) to copy sample buffers losslessly without re-encoding.
        4. Deletes both temporary cache files and triggers `MediaLibraryRepository.insertDownloadedMedia(finalOutputFile)` so the file appears immediately in the app's local library.
* **Resilience (`MediaDownloadWorker.kt`):**
    * Extends `CoroutineWorker`, promotes itself to a foreground notification via `setForeground(ForegroundInfo(...))` (`FOREGROUND_SERVICE_TYPE_DATA_SYNC`), and emits progress (`progressPercent`, `bytesDownloaded`, `totalBytes`, `stage`) via `setProgress(...)`.

---

## 4. Phased Execution Plan for Agents

| Phase | Target Package | Deliverable | Verification Criteria |
| :--- | :--- | :--- | :--- |
| **Phase 1: Storage & DB** | `data/local/` | Room entities, DAOs, `AppDatabase`, `StorageScanner`, `MediaLibraryRepository` | Grants `MANAGE_EXTERNAL_STORAGE`, scans device storage on `Dispatchers.IO`, persists tracks and playlists in SQLite. |
| **Phase 2: Audio Engine** | `player/` | `PlaybackService` + `PlayerController` | Plays local MP3/FLAC/MP4 in background, survives Activity destruction, supports shuffle, `REPEAT_MODE_ONE`/`ALL`, and queue moves. |
| **Phase 3: YouTube & Muxer** | `data/youtube/`, `download/` | `OkHttpDownloader`, `YouTubeRepository`, `NativeMediaMuxer`, `MediaDownloadWorker` | Searches YouTube without API keys, extracts 4K/1080p/M4A streams, downloads with progress, muxes 4K MP4 cleanly. |
| **Phase 4: Local & Playlist UI** | `ui/songs/`, `ui/playlists/`, `ui/components/` | `SongsScreen` (All + Folders), `PlaylistsScreen`, `PlaylistDetailScreen` (drag-reorder), `MiniPlayerBar`, `FullPlayerSheet` | Users can browse folders, create playlists, drag-reorder songs, and control playback from mini/full player. |
| **Phase 5: YouTube & App Wiring** | `ui/youtube/`, `ui/navigation/`, `MainActivity.kt` | `YouTubeScreen` (Browse + Downloads), `FormatSelectionSheet`, `AppNavGraph` | End-to-end flow: search YouTube -> watch ad-free -> download 4K/M4A -> play offline or add to playlist. |

---

## Planned Feature Architecture — Library Navigation Refresh (2026-11-30)

This section describes the approved target, not code that already exists. Track implementation state in `TASKS.md`.

| Destination | Responsibility | Existing source / boundary |
|---|---|---|
| Songs | Audio-only library, search, sort, sync, playback | `MediaLibraryRepository.mediaItems`; filter `MediaType.AUDIO` |
| Videos | Video-only library, search, multi-key/direction sort, sync, video playback | Same media Flow; filter `MediaType.VIDEO` |
| Browse | Existing folder list and folder drill-down moved out of Songs | Existing `folderPath` metadata and scanner output |
| Playlists | Existing playlist management and detail routes | Existing `PlaylistViewModel` / Room DAO; preserve contracts |
| YouTube | Existing feed, playback, downloads | Existing YouTube ViewModel/repository and WorkManager |
| More | Entry point for Settings and About | Navigation-only hub |
| Settings | User preferences with actual behavior | Add a small preferences boundary only for settings implemented in this feature |
| About | App identity and verified metadata | Android package metadata + existing launcher artwork |

### Refresh ownership
Refresh belongs to the screen's state owner, not a global UI callback. Local media screens call the existing `MediaLibraryRepository.refreshLibrary()` through their ViewModel and share a duplicate-scan guard. YouTube screens reload through `YouTubeViewModel` actions and WorkManager observation. Room-backed playlists remain flow-driven. Static Settings/About screens do not pretend to refresh.

### Navigation invariants
- Keep playlist detail as a nested route and keep it selected under Playlists.
- Keep MiniPlayerBar and FullPlayerSheet outside individual destination content so they survive tab changes.
- Tab switching uses save/restore state and does not reset a screen's search or scroll state unexpectedly.
- More is a navigation hub; Settings and About are child destinations reachable from it and have a clear back path.
- Avoid changing data contracts, playback queue semantics, download payloads, or Room schema for navigation-only work.


### T-15 implementation status (feature branch)
Folder browsing is now rendered by `ui/browse/BrowseScreen.kt`. It reuses `SongsViewModel` and the existing shared library state rather than introducing a second repository or scanner. The reusable folder list, track list, and playlist dialog remain in `ui/songs/SongsScreen.kt` and are exposed for Browse to reuse. Songs no longer renders the Folders segmented control. This source change is committed on `feat/library-navigation-refresh-settings`; build verification remains pending.


### T-16 implementation status (feature branch)
The Videos destination uses `ui/videos/VideosViewModel.kt` and `VideosScreen.kt`. It filters the existing `MediaLibraryRepository.mediaItems` Flow to `MediaType.VIDEO`, searches by title, and sorts by Recent, Size, Resolution, Title, Artist, or Duration in either direction. Resolution sorts by pixel area and keeps unknown dimensions last. Sync delegates to the existing `refreshLibrary()` operation. Video playback, queue actions, and playlist insertion reuse `PlayerController` and `PlaylistDao`. Room v4 persists width/height metadata and a one-time scan-attempt flag so existing indexed videos are backfilled on the next eligible scan. MainActivity owns the ViewModel and AppNavGraph renders it at Videos. Build verification remains pending.


## App preferences (T-17)

- `AppSettingsRepository` persists simple app preferences in app-private SharedPreferences; no new dependency or Room schema migration is required.
- Appearance supports System default, Dark, and Light using the existing semantic Material 3 palettes.
- Playback defaults (shuffle and repeat) are applied when a new queue starts; changing a default does not interrupt the active queue.
- Library startup scanning can be enabled or disabled; manual library sync remains available from library screens.


## Pull-to-refresh ownership (T-18)

- Songs and Browse call `SongsViewModel.refreshLibrary()`; Videos calls `VideosViewModel.refreshLibrary()`. All three use `MediaLibraryRepository.refreshLibrary()` and the existing scanner/Room diff reconciliation.
- `MediaLibraryRepository` uses a non-blocking `Mutex.tryLock()` guard. A refresh request received while a scan is already running returns an `alreadyRunning` result rather than queuing a duplicate full-storage scan.
- Playlists overview and detail re-read the relevant Room Flow once on demand; their existing observed Flows remain responsible for live UI updates.
- YouTube Browse repeats the current search or reloads trending through `YouTubeRepository`. Downloads queries WorkManager's tagged work snapshot while the screen continues observing the WorkManager Flow.
- Settings and About are static screens and intentionally have no pull-to-refresh gesture.


## Roadmap closeout — 2026-11-30
T-13 and T-14 through T-19 are complete in the user's confirmed working build. The Songs ViewModel now exposes an audio-only Songs projection while preserving the full media stream for Browse. Focused tests cover mixed audio/video input and video-only libraries. No further feature ticket is currently specified; the next change should begin with an agreed scope and acceptance criteria.



## v2.0 library scan strategy — 2026-11-30

The local library exposes two scan scopes:
- QUICK: bounded traversal of common media directories, used by pull-to-refresh. It never deletes Room rows because files outside those directories were not inspected.
- FULL: recursive traversal of all accessible shared storage, used by the explicit Full Scan action. It reconciles only currently accessible media types and only removes safely confirmed missing paths.

The scanner produces a lazy sequence rather than materializing every discovered file. Room updates are upserted in batches of 100; stale path deletion is chunked in batches of 500. Full scan remains the only way to discover media in arbitrary custom folders or unlisted hidden directories. When Scan on Startup is enabled, the first successful startup scan is full and later automatic startups are quick; explicit Full Scan remains recursive.

## v2.0 reliability boundaries — 2026-11-30

- Download output is staged in a hidden same-directory .part file and renamed to its final media name only after successful transfer or mux. Work cancellation is propagated; transient network errors use bounded WorkManager retries.
- Room schema export is enabled and schema output is configured at app/schemas. The compiler-generated v1 schema baseline is committed at app/schemas/com.example.musicplayer.data.local.AppDatabase/1.json; schema v4 adds video dimensions, a metadata-attempt flag, and playlist `updated_at` (v4 snapshot pending final hosted KSP export).
- Backup is allowlisted to drop_app_settings.xml; library paths, playlists, and transient signed retry URLs are excluded.
- PlayerController releases pending MediaController futures and reconstructs the active queue from metadata preserved in the MediaSession timeline.
- Playlist DAO rejects reorder inputs that are not complete, unique permutations of the playlist's current track IDs.


## Startup scan completion state — 2026-11-30

LibraryScanStateRepository stores whether a full scan has completed in a separate app-private SharedPreferences file. Startup uses FULL until that flag is successfully recorded, then QUICK on later launches. The state file is excluded from backup so a restored installation performs its own initial full scan. Explicit Full Scan is never downgraded.


## Drop 3.0.0-beta architecture snapshot — 2026-12-03

The current beta extends the single-module Compose/Room/Media3 application with three connected feature areas:

- **Remote playlists:** `data/source` parses public provider manifests; `data/youtube` ranks YouTube candidates; Room entities/DAOs persist dynamic playlist occurrences and batch jobs; `BatchJobRepository` and `PlaylistBatchWorker` coordinate durable, bounded downloads; `ui/linkimport` and `ui/dynamicplaylists` expose import, job, sync, archive and integrity flows.
- **Playback history:** `PlaybackHistoryEntity`, `PlaybackHistoryDao` and the `MIGRATION_2_3` Room migration persist audio/video playback snapshots; `ui/history` displays day-grouped history.
- **Library/queue UX:** Songs/Videos multi-select and bulk playlist operations, custom sorting/reordering, queue reconciliation, scroll-to-top and reusable fast-scrolling components build on existing Room and Media3 ownership.

Current app metadata is `3.0.0-beta` / versionCode 4; Room schema is v4 after the additive v3→v4 video-dimensions and playlist-modification migration. Hosted CI runs JVM tests, lint, debug/release assembly, dependency alignment and Android instrumentation APK compilation. It does not execute instrumentation tests or launch an emulator. Local device acceptance remains pending; this is a beta, not a stable certification.
