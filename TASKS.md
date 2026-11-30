# Parallel Implementation Task Board — MusicPlayer2

> **How to use:** Assign non-overlapping tickets to different agents simultaneously (e.g., Claude -> `T-01` & `T-02`, Codex -> `T-04` & `T-05`, Antigravity -> `T-06` & `T-07`). Agents must claim locks in `SHARED.md` before starting.

## Status Legend
* `TODO` — Ready to claim (all prerequisites met)
* `BLOCKED` — Waiting on prerequisite ticket(s)
* `IN_PROGRESS` — Currently locked in `SHARED.md`
* `DONE` — Implemented, compiled, and logged in `SHARED.md`

---

## Phase 8: Library Navigation, Video Library & App Settings (new feature roadmap)

> **Scope guard:** Preserve existing playback, playlist, scanner, YouTube, and download behavior. Reuse the current Room media library and scanner unless a verified gap requires a narrowly scoped change. Each ticket is a separate buildable commit; do not start blocked tickets until their dependencies are DONE.

| ID | Ticket | Target Files | Depends On | Status |
| :--- | :--- | :--- | :--- | :--- |
| **P-01** | **Feature specification & agent handoff plan** — Record the target navigation, screen responsibilities, refresh contract, phase sequence, acceptance criteria, and shared-agent rules in the project docs. No app source changes. | `TASKS.md`, `CONTEXT.md`, `ARCHITECTURE.md`, `AGENT_PROTOCOL.md`, `SHARED.md`, `LOGS.md` | None | `DONE` |
| **T-14** | **Six-destination navigation + More hub** — Change bottom destinations to Songs, Videos, Browse, Playlists, YouTube, More. Add More landing screen with routes to Settings and About; preserve playlist detail navigation and mini-player. Use temporary, clearly labeled destination shells only where the owning ticket is not yet implemented. | `ui/navigation/AppNavGraph.kt`, new `ui/more/*` | P-01 | `DONE` |
| **T-15** | **Move folder browsing to Browse** — Extract the existing folder list and folder drill-down behavior from Songs into a dedicated Browse screen. Keep folder grouping, track listing, and playback actions unchanged; remove the Folders tab from Songs. | `ui/songs/*`, new `ui/browse/*`, `ui/navigation/AppNavGraph.kt` | T-14 | `DONE` |
| **T-16** | **Dedicated Videos library** — Show only `MediaType.VIDEO`; add title search and sort by Recent, Size, Title, Duration with ascending/descending direction. Keep file playback and metadata sourced from the existing repository; add a sync action using the existing library refresh operation. | new `ui/videos/*`, `MainActivity.kt` | T-14 | `DONE` |
| **T-17** | **Settings and About screens** — Add basic music-app preferences (playback, appearance, library behavior) using persisted settings only where the behavior is implemented. About displays the existing app logo, verified app/package/version details, and the supplied attribution “Built by Arjunmkandhan”; do not invent legal/company/support details. | new `ui/settings/*`, new `ui/about/*`, `ui/navigation/AppNavGraph.kt`, `MainActivity.kt`, `player/PlayerController.kt` | T-14 | `DONE (user confirmed build and device behavior)` |
| **T-18** | **Pull-to-refresh across app sections** — Add native swipe-down refresh to Songs, Videos, Browse, Playlists (overview and detail), and YouTube Browse/Downloads. Refresh must call the owning source's real refresh/reload action; static informational screens must not fake a refresh. Prevent duplicate scans and show refresh progress. | affected `ui/*`, existing ViewModels/repositories as needed | T-15, T-16, T-17 | `DONE (user confirmed build and device behavior)` |
| **T-19** | **Regression and acceptance verification** — Verify navigation state/back behavior, audio/video filtering, search/sort direction, folder browsing, sync, refresh, playlists, playback, YouTube downloads, and settings persistence. Add focused tests where feasible and record build/device test evidence. | relevant unit/Compose tests and docs | T-14..T-18 | `DONE (user confirmed build and device acceptance)` |

### Feature acceptance criteria
- Bottom navigation order is exactly: Songs, Videos, Browse, Playlists, YouTube, More.
- Songs lists audio only and retains its current search, sorting, playback, and sync behavior.
- Videos lists video only and supports search plus Recent/Size/Title/Duration sorting in both directions.
- Browse contains the current folder browser with equivalent folder drill-down and playback behavior.
- More opens a hub for Settings and About; About uses verified project metadata and the existing launcher artwork.
- Pull-to-refresh is wired to real refresh/reload operations, with duplicate work guarded and progress visible.
- Existing playlist, player, YouTube browse/download, permission, and scanner behavior remains intact.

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
| **T-13** | **Spotify-Inspired Theme & UI Polish** — Replace amber/cyan palette with semantic Spotify-green dark palette, retain complete light scheme, refine player/navigation and browsing surfaces without changing playback/data behavior. | `ui/theme/*`, `ui/components/*`, `ui/navigation/*`, selected feature screens | T-06..T-10 | `DONE (included in user-confirmed working build)` |

## Phase 6: Branding

| ID | Ticket | Target Files | Depends On | Status |
| :--- | :--- | :--- | :--- | :--- |
| **T-12** | **Apply App Launcher Logo** — Replace the generated launcher icon with the supplied app logo for adaptive and legacy Android launchers. | `app/src/main/AndroidManifest.xml`, `app/src/main/res/drawable-nodpi/app_logo_art.png`, launcher icon resources | None | `DONE` |



## Phase 8: v2.0 Stabilization

| ID | Ticket | Target Files | Status |
|---|---|---|---|
| V2-01 | Quick scan on swipe; full recursive scan on explicit refresh. Lazy discovery, bounded Room batches, safe stale reconciliation. | StorageScanner.kt, LibraryScanScope.kt, MediaLibraryRepository.kt, library screens/ViewModels | IMPLEMENTED — CI/device verification pending |
| V2-02 | Atomic download publication, interruption cleanup, transient retry/backoff, abandoned temp cleanup, mux finalization. | MediaDownloadWorker.kt, DownloadFilePublisher.kt, DownloadRepository.kt, NativeMediaMuxer.kt | IMPLEMENTED — CI/device verification pending |
| V2-03 | Permission-aware Room reconciliation; explicit backup policy; Room schema export. | MediaLibraryRepository.kt, AppDatabase.kt, backup XML, KSP config | IMPLEMENTED — generated schema baseline pending first build |
| V2-04 | Player controller future cleanup and queue restoration; validate playlist reorder permutations. | PlayerController.kt, PlaylistDao.kt, PlaylistViewModel.kt | IMPLEMENTED — device verification pending |
| V2-05 | Add targeted regression tests and Android CI; set app version to 2.0.0. | app/src/test, .github/workflows/android-ci.yml, app/build.gradle.kts | IMPLEMENTED — CI pending |
| V2-06 | Resolve user-specific release decisions. REL-001 intentionally deferred; Play policy checks out of scope for private-use distribution. | REMEDIATION_DECISIONS.md | DECIDED |

**Release gate:** Do not merge into main or call v2.0.0 stable until CI passes, the generated Room v1 schema is committed, and the user confirms local build/device acceptance.
