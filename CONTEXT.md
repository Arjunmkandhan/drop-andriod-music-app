# Project Context — MusicPlayer2

## 1. Project Identity & Origin
* **Project Name:** MusicPlayer2
* **Repository Root:** `C:\Users\arjun\AndroidStudioProjects\MusicPlayer2`
* **Android Package / Namespace:** `com.example.musicplayer`
* **Target Platform:** Android-only (Native Kotlin + Jetpack Compose).
* **Architectural Decision Log:**
    * Initially considered cross-platform Dart/Flutter, but pivoted to **100% native Kotlin** to leverage direct POSIX/Java filesystem traversal (`MANAGE_EXTERNAL_STORAGE`), native JVM YouTube extraction (`NewPipeExtractor`), first-party background playback (`Jetpack Media3`), and hardware 4K stream muxing (`android.media.MediaMuxer`) without platform-channel overhead.
    * Distribution is via direct sideloaded APK (not Google Play Store), allowing full device storage scanning (`All files access`) and local YouTube stream downloading.

---

## 2. Core Product Requirements

### Feature A: VLC-Style Full-Storage Media Scanner & Local Player
* Request `MANAGE_EXTERNAL_STORAGE` (with `READ_MEDIA_AUDIO` / `READ_MEDIA_VIDEO` / `READ_EXTERNAL_STORAGE` fallback).
* Recursively traverse internal storage (`Environment.getExternalStorageDirectory()`) to discover all audio files (`.mp3`, `.flac`, `.m4a`, `.wav`, `.ogg`, `.opus`, `.aac`, `.wma`) and locally downloaded videos (`.mp4`, `.mkv`, `.webm`), including files inside folders ignored by Android `MediaStore` (e.g., `.nomedia` directories, messaging caches).
* Extract embedded metadata (title, artist, album, duration, album art) via `MediaMetadataRetriever` and cache results in a local Room (SQLite) database for instant startup, paired with incremental background rescans.
* Provide both an **All Songs** view and a **Folder Browser** view similar to VLC.

### Feature B: Custom Playlists & Full Playback Controls
* Create, rename, and delete custom playlists persisted in Room. Track a real Last Modified timestamp for rename, membership, and reorder changes; show playlist artwork mosaics from the first available local media items.
* Add or remove local songs (and downloaded YouTube tracks) to/from any playlist.
* **Custom Track Ordering:** Drag-and-drop reordering inside playlists (`position` integer column in Room) that immediately updates the active `Media3` playback queue.
* **Playback Modes:** Background playback with lock-screen/notification controls (`MediaSessionService`), seek scrubbing, shuffle toggle, and 3-state repeat/loop cycling (`OFF` -> `LOOP_ALL` -> `LOOP_SINGLE`).

### Feature C: In-App Ad-Free YouTube Browser & Multi-Format Downloader
* Search and browse YouTube videos in-app without ads or API quotas using `NewPipeExtractor`.
* Play YouTube streams directly in-app via `Media3` (`ExoPlayer`) with resolution switching.
* **Multi-Format Download Sheet:** Allow downloading any YouTube video in any available stream format:
    * **Video + Audio:** 4K (2160p), 1440p, 1080p, 720p, 480p, 360p (MP4).
    * **Audio Only:** M4A / Opus at available bitrates (auto-indexed into the Local Songs library upon completion).
    * **Video Only:** Raw adaptive video streams.
* **Download Manager UI:** Real-time progress bars, transfer speeds, status states (`Queued`, `Downloading`, `Muxing`, `Completed`, `Failed`), and pause/cancel actions backed by `WorkManager`.
* Locally downloaded videos and audio files must be playable offline inside the app and addable to playlists.

---

## 3. UI & Navigation Layout

### Current feature-branch navigation
The feature branch `feat/library-navigation-refresh-settings` contains Songs, Videos, Browse, Playlists, YouTube, and More. Songs and Browse have been separated; Videos now has a dedicated video-only library. Settings and About remain placeholders pending T-17. The persistent Mini-Player sits above the bottom navigation.

### Target navigation (implementation sequence tracked in TASKS.md)
* **Bottom destinations, in this exact order:** Songs, Videos, Browse, Playlists, YouTube, More.
* **Songs:** Audio items only; retain current search, sort, playback/context actions, and library sync.
* **Videos:** Video items only; search; sort by Recent, Size, Resolution, Title, Artist, Duration; each sort supports ascending and descending; resolution uses persisted video dimensions and unknown values remain last; library sync.
* **Browse:** Move the existing Songs > Folders experience here. Preserve folder grouping, folder drill-down, and playback actions.
* **Playlists:** Preserve current playlist list, detail, editing, and drag-reorder behavior.
* **YouTube:** Preserve current Browse/Downloads experience and downloader behavior.
* **More:** A hub linking to Settings and About.
* **Settings:** Basic music-app preferences. Persist only settings that have an implemented effect; do not expose nonfunctional controls.
* **About:** Existing launcher logo, verified app name/package/version, and “Built by Arjunmkandhan”. Do not invent publisher, legal, website, or support details.
* **Persistent overlay:** Keep Mini-Player above the bottom NavigationBar and preserve FullPlayerSheet behavior.

### Refresh interaction contract
* Add native pull-to-refresh to scrollable content screens where a meaningful reload exists.
* Songs, Videos, and Browse trigger the existing library scan/reconciliation operation; guard against duplicate concurrent scans.
* Playlists reload from the observed Room Flow (normally already live); refresh may re-read/re-emit only if an explicit repository operation is required.
* YouTube Browse reloads its feed/search state; Downloads re-reads WorkManager state if required.
* Settings and About are static/preferences surfaces and must not display a fake refresh affordance.
* Show refresh progress and retain existing content while refreshing; surface permission/network failures through existing UI feedback patterns.

### Implementation constraints
* Keep the current `MediaItemModel`, Room schema, `MediaLibraryRepository.refreshLibrary()`, `PlayerController`, playlist, and YouTube contracts unless source inspection proves a change necessary.
* Reuse the existing media repository Flow and scanner. Do not introduce a second media index or duplicate filesystem scan implementation.
* Implement in the ticket order in `TASKS.md`; each ticket must end in a coherent, buildable state and its own Conventional Commit.

* **Theme:** Dark-first Spotify-inspired media UI built with Jetpack Compose and Material 3 (`Theme.MusicPlayer`). Dark palette: green `#1DB954`, bright green `#1ED760`, black `#000000`, base `#121212`, elevated `#181818`, hover `#282828`, white primary text, `#B3B3B3` secondary text, `#535353` structural gray. Green is reserved for primary playback actions and active states. A complete light palette is also defined.
* **Bottom Navigation Bar (3 Primary Tabs):**
    1. `Songs` — All device audio + folder filter + search/sort.
    2. `Playlists` — Custom playlists + auto-playlists + drag-and-drop track ordering.
    3. `YouTube` — Top segmented toggle between **Browse/Search** and **Downloads**.
* **Persistent Overlay:** A docked **Mini-Player** sitting directly above the bottom `NavigationBar`, expanding into a full-screen `ModalBottomSheet` / player screen with album art, seek bar, shuffle, loop mode, and live queue.

---

## 4. Locked Environment & Dependency Versions
* **Build System:** Android Gradle Plugin (AGP) `9.3.3` (built-in Kotlin support; do **not** apply `org.jetbrains.kotlin.android` or `kotlinOptions`), Gradle `9.5.0`, JVM Target `17`.
* **SDKs:** `compileSdk = 36`, `targetSdk = 36`, `minSdk = 26`, Core Library Desugaring enabled (`desugar_jdk_libs_nio:2.1.5`).
* **Kotlin & KSP:** Kotlin `2.2.10`, KSP `2.2.10-2.0.2`.
* **Key Libraries (`gradle/libs.versions.toml`):**
    * `androidx.media3` (`media3-exoplayer`, `media3-session`, `media3-ui`): `1.11.1`
    * `androidx.room` (`room-runtime`, `room-ktx`, `room-compiler`, `room-testing`): `2.8.5`
    * `org.jetbrains.kotlinx:kotlinx-serialization-bom`: `1.8.1` (keeps Room migration JSON and NewPipe runtime on one compatible core version)
    * `androidx.work:work-runtime-ktx`: `2.12.0`
    * `com.github.teamnewpipe:newpipeextractor`: `0.26.5` (via JitPack)
    * `com.squareup.okhttp3:okhttp`: `4.12.0` *(downgraded from 5.5.1 — see SHARED.md `[2026-11-29] ANTIGRAVITY BREAKING CHANGE`; OkHttp 5.x requires compileSdk ≥ 37 which is not yet a stable SDK)*
    * `io.coil-kt.coil3` (`coil-compose`, `coil-network-okhttp`): `3.0.4`
    * `androidx.navigation:navigation-compose`: `2.9.0`
* **ProGuard / Keep Rules:** Located at `app/src/main/keepRules/rules.keep` (must preserve `org.mozilla.javascript.**` for NewPipeExtractor).

### T-16 implementation note
Videos filters the shared Room-backed media Flow strictly on `MediaType.VIDEO`, searches title only, and sorts by Recent, Size, Resolution, Title, Artist, or Duration in ascending or descending order. Video dimensions are persisted from MediaMetadataRetriever; `videoMetadataAttempted` causes the next eligible scan to backfill existing indexed videos once, including marking unsupported extraction attempts so they are not repeated. Resolution uses pixel area and places unknown dimensions last. Sync uses the existing media repository scan/reconciliation. Room schema v4 also adds local playlist `updatedAt`, backfilled from `createdAt` and refreshed on rename, membership, and reorder changes. Playlist overview artwork mosaics use the first available local/downloaded tracks; no external artwork request is introduced. Build verification is pending.


## Settings and About (T-17)

Settings are stored by `AppSettingsRepository` in app-private SharedPreferences. Implemented preferences are theme mode, default shuffle/repeat for newly started queues, and automatic library scanning on startup. About reads the installed app label, package name, version name, and version code from Android PackageManager and displays the existing `app_logo_art` artwork with the supplied attribution.


## Latest feature handoff — T-18

T-17 Settings/About has been confirmed working by the user. T-18 adds native Material 3 pull-to-refresh to Songs, Videos, Browse, Playlists overview/detail, and YouTube Browse/Downloads. Existing sync/scanner behavior is preserved, and the shared media repository rejects overlapping scans. Static Settings/About screens intentionally remain non-refreshable. Source changes are committed; Gradle build and on-device gesture verification are pending. Next ticket is T-19 regression/acceptance verification after the user confirms T-18 builds and works.


## Latest roadmap status — 2026-11-30
The six-destination navigation, Browse separation, dedicated Videos library, Settings/About, pull-to-refresh, and regression/acceptance work (T-14 through T-19) have been confirmed by the user as working. The Spotify-inspired theme refresh (T-13) is also included in the user-confirmed working build. The current roadmap is complete; define the next product priority and a new ticket before beginning further implementation.



## v2.0 stabilization handoff — 2026-11-30

The user approved a private-use v2.0 stabilization branch and explicitly requested:
- Leave REL-001 / gradle-wrapper.properties unchanged.
- No app-store/Google Play compliance work; app is for personal sideload use.
- Pull-to-refresh = Quick Scan over common media directories.
- Explicit refresh icon / Full Scan button = full recursive scan of accessible shared storage.
- Keep full scan for custom and .nomedia locations.
- User will validate and merge to main personally.

Implementation branch: release/v2.0-stabilization, based on audit/android-council-release-readiness. App version is 2.0.0 / versionCode 2.

Implemented: two scan modes, lazy scanner sequence and batched Room reconciliation; safe permission-aware stale deletion; temp-file download publication/cancellation/retries; mux finalization; explicit backup allowlist; Room schema export configuration; PlayerController pending-future cleanup and queue restoration; playlist reorder validation; focused tests; Android CI workflow.

Remaining gates:
1. Latest GitHub Actions run must complete successfully. Earlier attempts failed before Gradle execution at Android SDK setup; workflow has since been updated to setup-android v4.
2. First successful KSP build generates app/schemas/<database-class>/1.json; commit this actual compiler-generated schema before any future schema migration.
3. User must pull the branch, run local build and test Quick Scan, Full Scan, partial permissions, download cancellation, playback reconnection, and playlists.
4. Do not merge or tag v2.0.0 until user confirms acceptance.

REL-001 remains intentionally unchanged. Do not change it unless the user later requests it.


## v2.0 stabilization update — 2026-11-30
- Startup scan behavior: first successful full scan only, then quick automatic startup scans. Manual Full Scan remains recursive.
- Room v1 generated schema snapshot is committed at app/schemas/com.example.musicplayer.data.local.AppDatabase/1.json.
- REL-001 remains intentionally untouched; Play Store distribution is out of scope.
- CI complete-gate status is still pending. User local build/device acceptance is also pending; do not merge/tag until both are satisfied.


## Drop 3.0.0-beta release handoff — 2026-12-03

- App version: `3.0.0-beta`; Android `versionCode = 4`.
- Beta integrates batch/dynamic playlists, ordinary library and playlist UX, playback history, and hosted Android CI.
- Room database schema is v4. `MIGRATION_2_3` creates playback history; additive `MIGRATION_3_4` adds video dimensions, the one-time metadata-attempt flag, and local playlist `updated_at`. The v4 schema snapshot is to be generated and checked in from the final hosted KSP build.
- Hosted CI runs JVM tests, lint, debug/release APK assembly, Room/serialization alignment and instrumentation APK compilation only; it does not boot emulators or execute connected tests.
- Runs #407/#408 passed on prior workflow commit `9ef9360e6291b188877852617c99b5e50bdc06f7`; fresh CI is required for the final beta commit.
- User authorized merging this branch to `main` as a beta despite local device acceptance remaining pending. Do not call this stable or device-verified; no stable tag/release is created here.


## Main integration status — 2026-12-03

Drop `3.0.0-beta` (versionCode 4) is now integrated into `main` by PR #19 squash merge `bbb1cccee6dad4197a306161c583bfa6693717e9`. Main hosted CI run #415 is pending. Local emulator/physical-device acceptance and provider end-to-end testing remain user-owned and pending; this is a beta integration only.
