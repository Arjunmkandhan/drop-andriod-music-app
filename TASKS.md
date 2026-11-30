# Parallel Implementation Task Board — MusicPlayer2

> **How to use:** Assign non-overlapping tickets to different agents simultaneously (e.g., Claude -> `T-01` & `T-02`, Codex -> `T-04` & `T-05`, Antigravity -> `T-06` & `T-07`). Agents must claim locks in `SHARED.md` before starting.

## Status Legend
* `TODO` — Ready to claim (all prerequisites met)
* `BLOCKED` — Waiting on prerequisite ticket(s)
* `IN_PROGRESS` — Currently locked in `SHARED.md`
* `DONE` — Implemented, compiled, and logged in `SHARED.md`

---

## Phase 1: Local Storage & Room Persistence (`data/local/`)

| ID | Ticket | Target Files | Depends On | Status |
| :--- | :--- | :--- | :--- | :--- |
| **T-01** | **Room Entities, DAOs & Database** — Create `MediaItemEntity`, `PlaylistEntity`, `PlaylistTrackCrossRef` (with `position: Int`), `MediaDao`, `PlaylistDao` (including `@Transaction reorderTracks`), `AppDatabase`, and domain mappers matching `SHARED.md` contracts. | `data/local/entity/*`, `data/local/dao/*`, `data/local/AppDatabase.kt` | None | `DONE` |
| **T-02** | **Full-Storage Scanner & Library Repo** — Implement `StorageScanner.kt` (`File.walkTopDown()` on `Dispatchers.IO`, skipping `/Android/data`, `/Android/obb`, `.thumbnails`, extracting metadata via `MediaMetadataRetriever`) and `MediaLibraryRepository.kt` (diff-sync with Room + folder grouping). | `data/local/StorageScanner.kt`, `data/local/MediaLibraryRepository.kt` | `T-01` | `DONE` |

---

## Phase 2: Background Media3 Playback Engine (`player/`)

| ID | Ticket | Target Files | Depends On | Status |
| :--- | :--- | :--- | :--- | :--- |
| **T-03** | **Media3 Background Service & Controller** — Implement `PlaybackService.kt` (`MediaSessionService` + `ExoPlayer` with `AudioAttributes` & `setHandleAudioBecomingNoisy(true)`) and `PlayerController.kt` exposing `StateFlow` for current track, play/pause, seek, shuffle, `REPEAT_MODE_OFF/ALL/ONE`, and live queue `moveMediaItem`. | `player/PlaybackService.kt`, `player/PlayerController.kt` | None | `DONE` |

---

## Phase 3: Ad-Free YouTube Extraction & 4K Downloader (`data/youtube/`, `download/`)

| ID | Ticket | Target Files | Depends On | Status |
| :--- | :--- | :--- | :--- | :--- |
| **T-04** | **NewPipeExtractor OkHttp Client & Repo** — Implement `OkHttpDownloader.kt` (`Downloader` subclass), `YouTubeModels.kt` (matching `SHARED.md`), and `YouTubeRepository.kt` (`searchVideos` + `getStreamOptions` pairing >=720p video-only streams with best M4A audio URL). | `data/youtube/OkHttpDownloader.kt`, `data/youtube/YouTubeModels.kt`, `data/youtube/YouTubeRepository.kt` | None | `DONE` |
| **T-05** | **Native 4K MediaMuxer & WorkManager Downloader** — Implement `NativeMediaMuxer.kt` (`MediaExtractor` + `MediaMuxer` lossless MP4 merge), `MediaDownloadWorker.kt` (`CoroutineWorker` with `FOREGROUND_SERVICE_TYPE_DATA_SYNC` progress updates), and `DownloadRepository.kt` (saves audio to `/Music/MusicPlayer2`, videos to `/Movies/MusicPlayer2`, triggers library insert). | `download/NativeMediaMuxer.kt`, `download/MediaDownloadWorker.kt`, `download/DownloadRepository.kt` | `T-02`, `T-04` | `DONE` |
| **T-11** | **Resilient Multi-Format Download Retry** — Persist the source video and selected format identity, refresh expiring stream URLs before retrying, and preserve audio-only, muxed, and paired adaptive video downloads. | `download/DownloadRepository.kt`, `ui/youtube/YouTubeViewModel.kt`, `ui/youtube/YouTubeScreen.kt`, focused tests | `T-04`, `T-05`, `T-09` | `DONE` |

---

## Phase 4: Compose UI — Local Library, Playlists & Player (`ui/`)

| ID | Ticket | Target Files | Depends On | Status |
| :--- | :--- | :--- | :--- | :--- |
| **T-06** | **Permission Gate & Persistent Player UI** — Build `PermissionGate.kt` (`MANAGE_EXTERNAL_STORAGE` settings launcher + `READ_MEDIA_AUDIO` fallback), `MiniPlayerBar.kt`, and `FullPlayerSheet.kt` (album art, seek bar, shuffle, 3-state loop toggle, draggable queue). | `ui/components/PermissionGate.kt`, `ui/components/MiniPlayerBar.kt`, `ui/components/FullPlayerSheet.kt` | `T-03` | `DONE` |
| **T-07** | **Songs Screen (All Tracks + Folders)** — Build `SongsViewModel.kt` and `SongsScreen.kt` with VLC-style segmented filter (`All Songs` vs `Folders`), search bar, sort menu (Title, Date, Duration, Size), and track context actions (*Play*, *Play Next*, *Add to Playlist*). | `ui/songs/SongsViewModel.kt`, `ui/songs/SongsScreen.kt` | `T-02`, `T-03` | `DONE` |
| **T-08** | **Playlists & Drag-and-Drop Reorder Screen** — Build `PlaylistViewModel.kt`, `PlaylistsScreen.kt` (create/rename/delete playlists), and `PlaylistDetailScreen.kt` with drag-and-drop track reordering persisted to Room and synced with `PlayerController`. | `ui/playlists/PlaylistViewModel.kt`, `ui/playlists/PlaylistsScreen.kt`, `ui/playlists/PlaylistDetailScreen.kt` | `T-02`, `T-03` | `DONE` |

---

## Phase 5: Compose UI — YouTube Hub & App Navigation (`ui/youtube/`, `ui/navigation/`)

| ID | Ticket | Target Files | Depends On | Status |
| :--- | :--- | :--- | :--- | :--- |
| **T-09** | **Ad-Free YouTube Browser, Player & Downloads UI** — Build `YouTubeViewModel.kt`, `YouTubeScreen.kt` (segmented `Browse` / `Downloads` tabs), `YouTubePlayerView.kt` (Media3 video surface + quality selector), `FormatSelectionSheet.kt` (4K/1080p/720p/M4A/Opus), and `DownloadsTab.kt` (live progress & cancel/retry). | `ui/youtube/*` | `T-03`, `T-04`, `T-05` | `DONE` |
| **T-10** | **Root Navigation & MainActivity Wiring** — Build `AppNavGraph.kt` (3-tab bottom `NavigationBar`: `Songs`, `Playlists`, `YouTube`), wire ViewModels and repositories in `MainActivity.kt`, and verify end-to-end flows. | `ui/navigation/AppNavGraph.kt`, `MainActivity.kt` | `T-06`, `T-07`, `T-08`, `T-09` | `DONE` |

## Phase 7: UI Design Refresh

| ID | Ticket | Target Files | Depends On | Status |
| :--- | :--- | :--- | :--- | :--- |
| **T-13** | **Spotify-Inspired Theme & UI Polish** — Replace amber/cyan palette with semantic Spotify-green dark palette, retain complete light scheme, refine player/navigation and browsing surfaces without changing playback/data behavior. | `ui/theme/*`, `ui/components/*`, `ui/navigation/*`, selected feature screens | T-06..T-10 | `IN_PROGRESS` (implementation complete; build verification pending) |

## Phase 6: Branding

| ID | Ticket | Target Files | Depends On | Status |
| :--- | :--- | :--- | :--- | :--- |
| **T-12** | **Apply App Launcher Logo** — Replace the generated launcher icon with the supplied app logo for adaptive and legacy Android launchers. | `app/src/main/AndroidManifest.xml`, `app/src/main/res/drawable-nodpi/app_logo_art.png`, launcher icon resources | None | `DONE` |
