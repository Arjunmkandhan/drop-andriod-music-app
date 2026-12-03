# Batch & Dynamic Playlist — Architecture and Baseline Decisions

**Status:** BATCH-00 architecture contract  
**Branch:** feat/batch-dynamic-playlists  
**Base:** main at ad51f167fff47a5ce6fbcc35c5beb3f57f31b406  
**Scope:** Evidence and planning only; no runtime feature code.

## 1. Outcome and non-goals

Add a link-driven workflow under More for public Spotify, YouTube and YouTube Music links. Song links use a single-song flow. Playlist links can be imported as durable batch jobs, downloaded into dedicated folders, displayed in source/custom/metadata order, and explicitly reconciled with their public remote source.

Constraints:
- No OAuth, Spotify/Google sign-in, user cookies, private API keys or private-playlist access.
- No silent remote polling. The user clarified that pressing Sync initiates reconciliation. The Dynamic Sync toggle enables/disables that action; it does not schedule periodic polling.
- Ordered is a local display/queue sort; it does not contact the provider.
- Remote removal archives/hides an entry but never deletes its file.
- Archive purge is a separate explicit confirmation.
- Existing user playlists and single-download behavior must remain compatible.
- Never rename or move files to represent order.

## 2. Verified repository baseline

### Application structure
- Kotlin Android app, single Activity, Jetpack Compose navigation.
- App ID com.example.musicplayer; minSdk 26, compileSdk/targetSdk 36, version 2.0.0.
- Room 2.8.0 database music_player.db, schema version 1; exported snapshot at app/schemas/com.example.musicplayer.data.local.AppDatabase/1.json.
- Existing Room tables: media_items, playlists, playlist_tracks.
- media_items.file_path is unique and identifies a local file.
- playlist_tracks primary key is (playlist_id, media_id); duplicate occurrences of the same media item in one playlist cannot be represented.
- PlaylistDao.observeTracks returns media entities ordered by playlist_tracks.position; reorder is transactional and validated.
- More currently contains Settings and About.
- YouTubeRepository uses NewPipeExtractor 0.26.5 for search, trending and stream options. It has no playlist manifest API yet.
- DownloadRepository enqueues one MediaDownloadWorker per single download and stores retry metadata in SharedPreferences.
- MediaDownloadWorker writes temp files, uses DownloadFilePublisher, then best-effort registers the output through MediaLibraryRepository.insertDownloadedMedia.
- DownloadFilePublisher supports caller-selected directories and same-directory temporary publication; the existing worker chooses the standard Music/Movies app directory.
- MediaLibraryRepository has a scan mutex, bounded Room batches and permission-aware full-scan reconciliation. Quick scans do not delete rows. This scanner is not a remote playlist sync mechanism.

### Build and CI
- gradle-wrapper.properties uses a machine-local file URL: file:/C:/Users/arjun/Downloads/gradle-9.5.0-bin.zip. This is not portable.
- .github/workflows/android-ci.yml installs Gradle 9.5.0 directly and runs on pushes to main/release/** and pull requests targeting main.
- CI command: gradle :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleRelease.
- Declared versions include AGP 9.3.3, Kotlin 2.2.10, KSP 2.2.10-2.0.2, Room 2.8.0, WorkManager 2.12.0, NewPipeExtractor 0.26.5, OkHttp 4.12.0, compileSdk 36.
- Historical success in LOGS.md is not fresh baseline evidence. The BATCH-00 CI run on PR #19 must be recorded before this ticket is closed.

## 3. Recommended architecture

Keep the current single-download pipeline isolated. Add provider-neutral playlist import, dedicated Room persistence, a batch repository and a dedicated worker.

| Component | Responsibility |
|---|---|
| URL classifier | Validate URL/host and classify provider plus song/playlist intent |
| Provider adapters | Resolve public playlist metadata into a complete ordered manifest |
| YouTube matcher | Rank candidate videos; support user override |
| Dynamic playlist repository | Own source metadata, occurrence manifest, active mappings and sync transaction |
| Batch job repository | Create/resume idempotent jobs and own item state |
| Batch WorkManager worker | Execute one job with bounded transfers and aggregate progress |
| File publisher | Atomically publish complete output in the playlist folder |
| Media library repository | Register and observe local media |
| Compose/ViewModels | URL input, candidate selection, job configuration/progress, sorting, Sync and archive confirmation |

### Critical flow
1. User pastes a link.
2. Classifier distinguishes source and intent. A YouTube URL with both video ID and playlist ID must ask whether to open the video or create a playlist job.
3. Song links open single-track flow. YouTube/YT Music can reuse current stream selection/download. Spotify track metadata must be mapped to ranked YouTube candidates.
4. Playlist adapter resolves a complete metadata-only manifest. Do not store expiring googlevideo stream URLs during import.
5. User reviews the ordered manifest and creates a job.
6. Persist job and per-occurrence items before enqueueing one unique WorkManager request.
7. Worker resolves fresh streams just-in-time, downloads to playlist folder, atomically publishes, registers media and updates item state.
8. UI observes Room; in-memory queues are not authoritative.
9. If Dynamic Sync is enabled, user presses Sync. Fetch and validate the entire manifest before any local mutation.

## 4. Persistence contract (finalized in BATCH-04)

Do not overload playlist_tracks for remote playlist occurrences. Preserve existing user-created playlists.

### dynamic_playlists
One row per locally managed remote playlist:
- local primary key;
- provider enum SPOTIFY/YOUTUBE/YOUTUBE_MUSIC;
- remote playlist ID and canonical public URL;
- user-editable local name and canonical dedicated directory path;
- independent ordered_enabled and dynamic_sync_enabled flags;
- created/updated/last-successful-sync timestamps.
- Unique provider + remote playlist ID, unless later product decision explicitly allows duplicate local representations.

### dynamic_playlist_entries
One row per remote occurrence, not one row per unique song:
- local entry ID and dynamic playlist foreign key;
- provider source item ID where available;
- duplicate ordinal and occurrence key, unique within a playlist;
- zero-based source_position and independent custom_position;
- title, artist/creator, duration, canonical source track URL and match metadata;
- nullable media_id after local file registration;
- state, archived_at and last_seen_in_remote_at.
- Index by playlist/source position, playlist/custom position, media ID and state.

A playlist may contain the same track more than once. The existing (playlist_id, media_id) key collapses duplicates, so dynamic UI and player queue must read occurrence rows. Repeated occurrences may point to the same media_id. If the provider exposes no stable occurrence ID, derive occurrence_key from source item identity plus deterministic duplicate ordinal. Reordering indistinguishable duplicates is inherently ambiguous without provider occurrence IDs.

### batch_jobs
- UUID job ID, owning dynamic playlist, initial-import/sync-additions kind.
- queued/running/paused-rate-limited/completed/completed-with-errors/failed/cancelled status.
- concurrency limit 1..5 (proposed default 2).
- bounded max item attempts (proposed default 3).
- format/quality preferences, timestamps and last error.
- WorkManager input contains only the stable job ID; Room remains the source of truth.

### batch_job_items
- job item ID, job ID, dynamic playlist entry ID.
- pending/matching/awaiting-selection/queued/downloading/retry-wait/succeeded/failed/skipped/cancelled status.
- attempt count, typed last error, next retry time.
- selected canonical YouTube video identity and stable format preference.
- output media ID/path after registration.
- unique job + entry pair to prevent duplicate work.

Never persist signed stream URLs in Room, WorkManager Data or long-lived preferences. Persist canonical source/video identity and requested format, then re-extract fresh stream URLs for each attempt.

### Files and media ownership
- Each dynamic playlist has a dedicated folder. `DownloadFilePublisher.resolveTargetDirectory` treats the playlist name as one sanitized path component, canonicalizes the result, and rejects symlink/path escapes outside the selected media root.
- Track filenames are sanitized and bounded. Existing single-download callers retain their original target-directory and collision behavior. Batch callers can require a supported media extension, validate expected output length, and supply a stable source identity. The identity hash gives the same source a deterministic path across retries while distinct source identities with the same title receive different paths.
- Temporary output is created in the target directory. Publication rejects missing/empty/known-partial files and only renames a complete file into place. If a playlist folder disappears while a temporary file is being written, publication fails; it does not silently publish outside the folder.
- `BatchMediaRegistrationRepository` validates that the final file is directly inside the owning playlist folder. It upserts the media row, maps the exact occurrence, and records the batch item's output ID/path in one Room transaction. A job/entry ownership mismatch rolls back all database writes.
- Media updates use UPDATE/INSERT-IGNORE rather than SQLite REPLACE, because REPLACE deletes the prior row and can trigger ON DELETE SET NULL on occurrence references.
- If Room registration fails after a successful publish, the deterministic source-identity path can be reused and registered on retry without downloading another copy.
- Purge checks every active user-playlist and dynamic-playlist reference before deleting a physical file. Shared media is unmapped from this archived occurrence but retained on disk.

## 5. Ordering, Sync and archive are separate concepts

| Control | Meaning | Network? | File deletion? |
|---|---|---:|---:|
| Ordered ON | Display/queue by source_position | No | No |
| Ordered OFF | Selected custom/ordinary sort | No | No |
| Custom sort | Drag order by custom_position | No | No |
| Dynamic Sync OFF | Disable explicit Sync | No | No |
| Dynamic Sync ON + press Sync | Fetch and reconcile complete remote manifest | Yes | No |
| Remote removal + successful Sync | Archive/hide occurrence | Yes | No |
| Remote re-add + successful Sync | Unarchive occurrence; reuse file if present, otherwise download | Yes | No |
| Delete archived files + confirm | Purge eligible unreferenced archived media | No | Yes |

### Sync transaction
1. Acquire per-playlist sync lease/mutex.
2. Verify Dynamic Sync is enabled and local folder/storage is accessible.
3. Fetch every remote page and validate completeness before mutation.
4. Private/deleted/unavailable/rate-limited/malformed/incomplete response aborts without changing manifest, order, archive state or files.
5. In one Room transaction: upsert metadata/positions, unarchive reappearing items, archive removed items and create job items for additions.
6. Enqueue worker after DB commit. A reconciler repairs crash between commit and enqueue using unique job identity.
7. Never treat timeout, 429, ReCaptcha, partial page or malformed empty response as deletion.

## 6. Batch worker and retry contract

- Dedicated PlaylistBatchWorker; do not enqueue one MediaDownloadWorker per track.
- One WorkManager request per job; Room owns item state.
- Bound byte transfers to 1..5, proposed default 2.
- Serialize or conservatively rate-limit NewPipe metadata/search/stream extraction separately from byte transfers.
- One failed item must not discard sibling progress.
- Retry classified transient errors only, with bounded attempts/backoff. Permanent errors require user action.
- 429/ReCaptcha pauses the batch; do not immediately retry all queued items.
- Manual retry/rematch affects only the selected item unless user restarts the job.
- One aggregate foreground notification; per-item progress in Room.
- On process death, WorkManager stop, network loss or storage exhaustion, recover from persisted item state and inspect temp/final files before retrying.
- Do not claim exactly-once execution. Use idempotent item identity, deterministic output naming, unique work, temp cleanup and reconciliation to make publication effectively-once where possible.

## 7. Public provider capability matrix

This is a hypothesis, not a guarantee of current upstream behavior. BATCH-02 must prove each capability with fixtures and controlled live smoke tests before it is labelled fully supported.

| Source | Song link | Public playlist metadata | Initial confidence and limitations |
|---|---|---|---|
| YouTube | Existing NewPipe stream path | NewPipe playlist adapter to add | Medium; exhaust pagination; age/region restrictions, deleted/private videos, throttling and ReCaptcha may block extraction |
| YouTube Music | NewPipe URL support must be tested | Separate YT Music playlist tests required | Low until proven; music.youtube.com and music-specific list IDs may differ |
| Spotify | No direct media stream; public metadata then YouTube matching | Public embed/metadata extraction is best-effort | Low/partial; supported Spotify Web API normally requires an access token; public embed may cap/omit tracks; public endpoints/HTML may change or rate-limit |
| Spotify track → YouTube | Metadata + ranked YouTube search | N/A | Medium/partial; heuristic mismatch risk for covers, live, remixes, languages and title collisions |

### Provider gates
- Do not claim Spotify support for arbitrary playlist sizes until >100-item no-login completeness is demonstrated. If the public embed is partial, communicate the limit and refuse to establish a sync baseline from incomplete data.
- Private/unavailable playlists are typed errors, never empty playlists.
- Test YT Music separately from standard YouTube.
- Keep provider adapters isolated from persistence, worker and UI contracts.

## 8. Failure and risk register

| Risk | Impact | Required mitigation |
|---|---|---|
| Spotify endpoint changes/caps | Missing tracks; false removals | Completeness marker, cap detection, >100 item test; abort partial sync |
| YT Music extractor unsupported | Import fails | Separate adapter, fixtures, explicit unsupported state |
| YouTube 429/ReCaptcha | Batch stalls or repeated blocks | Global extractor limiter, pause/cooldown, no retry storm |
| Wrong YouTube candidate | Wrong audio | Conservative match threshold, user selection/rematch |
| Duplicate remote songs | Missing occurrences | Occurrence key and duplicate tests |
| Identical duplicates reordered | Ambiguous matching | Duplicate ordinal; document limitation |
| Expiring stream URLs | Retry fails | Persist canonical video ID/URL; re-extract each attempt |
| Codec/container mismatch | Mux fails or unusable output | Validate format, typed error, supported alternative |
| Disk full/permission revoked | Partial file or job failure | Same-folder temp, cleanup, permission check |
| Crash after file publish before DB commit | Orphan/duplicate file | Deterministic path and startup reconciliation |
| Crash after sync commit before enqueue | Pending items never start | Job reconciler and unique work |
| Two jobs target same entry | Duplicate output | Unique job-item and per-entry lease/output identity |
| Folder removed externally | Zombie playlist | Recoverable unavailable/repair state; do not prune on denied access |
| Playlist becomes private | False archive-all | Complete fetch before local changes |
| File shared by another playlist | Data loss on purge | Reference-aware purge |
| Scanner removes local media row | Broken mapping | Keep occurrence truth separate; integrity repair |
| Android background/FGS limits | Long batch pauses/stops | Persisted checkpoints, resumable work, device tests |
| Excessive concurrency | Rate limits/resource pressure | 1..5 transfer cap; default 2; separate extraction limit |
| Path traversal/collision | Overwrite or escape folder | Sanitize components, canonical containment, collision-safe naming |
| Notification permission denied | No OS progress notification | In-app Room progress remains authoritative |

## 9. State transitions

### Job
- QUEUED → RUNNING.
- RUNNING → PAUSED_RATE_LIMITED on 429/ReCaptcha/cooldown.
- PAUSED_RATE_LIMITED → QUEUED/RUNNING after cooldown or explicit resume.
- RUNNING → COMPLETED when all items succeeded or were intentionally skipped.
- RUNNING → COMPLETED_WITH_ERRORS when work is exhausted but permanent item failures remain.
- RUNNING → FAILED for unrecoverable job-level failures.
- QUEUED/RUNNING/PAUSED → CANCELLED on explicit cancellation.
- Worker stop/process death is not terminal; persisted state must be resumable.

### Item
- PENDING → MATCHING when a candidate is required.
- MATCHING → AWAITING_SELECTION when confidence is low or user choice is needed.
- MATCHING → QUEUED when matching policy accepts a candidate.
- AWAITING_SELECTION → QUEUED after user selection.
- QUEUED → DOWNLOADING when claimed.
- DOWNLOADING → SUCCEEDED only after atomic publish and media registration/mapping.
- DOWNLOADING → RETRY_WAIT → QUEUED for retryable errors within attempt budget.
- DOWNLOADING → FAILED for permanent errors or exhausted attempts.
- PENDING/QUEUED/RETRY_WAIT → CANCELLED on job cancellation.
- FAILED → MATCHING/QUEUED only via explicit manual retry/rematch.
- Remote removal marks the playlist occurrence ARCHIVED; it does not delete media or rewrite job history.

Validate transitions in repository layer; UI cannot write arbitrary status.

## 10. Rollout and compatibility

1. BATCH-00: baseline and contract.
2. BATCH-01/02/03: URL/provider/matching layers, no Room or existing download behavior changes.
3. BATCH-04: additive Room v1→v2 migration with populated-v1 migration test.
4. BATCH-05: publisher target directory while preserving existing defaults.
5. BATCH-06/07: durable jobs and separate worker.
6. BATCH-08/09: More and job UI.
7. BATCH-10/11/12/13: ordering, sync, archive purge and folder recovery.
8. BATCH-14: regression and post-feature audit.

Every ticket requires focused tests, testDebugUnitTest, assembleDebug (plus lint/schema checks when applicable), Conventional Commit and TASKS/SHARED/LOGS updates. Never mark DONE on source inspection alone.

Rollback must not delete user files or downgrade Room schema. Provider failures should disable/mark only the affected adapter; local playlists and current YouTube browser/download must continue working.

## 11. Open decisions / proof required

1. Spotify >100 tracks: no-login completeness not established; adapter must prove it or communicate partial support and reject incomplete sync baseline.
2. YT Music: prove NewPipe support for music.youtube.com and playlist ID variants.
3. Match threshold: BATCH-03 defines conservative threshold; low confidence waits for user choice.
4. Retry default: proposed 3 automatic attempts per item.
5. Duplicate identity: duplicate ordinal is fallback; exact identity of indistinguishable duplicates after remote reorder cannot be guaranteed.
6. Folder deletion: BATCH-13 should prefer unavailable/repair state over deleting metadata or media when storage access is uncertain.
7. Archive purge: purge only this playlist's archived files when unreferenced elsewhere; display shared references and preserve shared files.

## 12. Evidence paths

- app/build.gradle.kts; gradle/libs.versions.toml; gradle/wrapper/gradle-wrapper.properties; .github/workflows/android-ci.yml
- app/src/main/java/com/example/musicplayer/data/local/AppDatabase.kt
- app/schemas/com.example.musicplayer.data.local.AppDatabase/1.json
- app/src/main/java/com/example/musicplayer/data/local/entity/MediaItemEntity.kt
- app/src/main/java/com/example/musicplayer/data/local/entity/PlaylistEntity.kt
- app/src/main/java/com/example/musicplayer/data/local/entity/PlaylistTrackCrossRef.kt
- app/src/main/java/com/example/musicplayer/data/local/dao/PlaylistDao.kt
- app/src/main/java/com/example/musicplayer/data/local/MediaLibraryRepository.kt
- app/src/main/java/com/example/musicplayer/data/youtube/YouTubeRepository.kt
- app/src/main/java/com/example/musicplayer/data/youtube/OkHttpDownloader.kt
- app/src/main/java/com/example/musicplayer/download/DownloadRepository.kt
- app/src/main/java/com/example/musicplayer/download/MediaDownloadWorker.kt
- app/src/main/java/com/example/musicplayer/download/DownloadFilePublisher.kt
- app/src/main/java/com/example/musicplayer/download/BatchMediaRegistrationRepository.kt
- app/src/androidTest/java/com/example/musicplayer/download/BatchMediaRegistrationRepositoryTest.kt
- app/src/main/java/com/example/musicplayer/ui/more/MoreScreen.kt
- app/src/main/java/com/example/musicplayer/ui/navigation/AppNavGraph.kt
- app/src/main/java/com/example/musicplayer/MainActivity.kt


## 13. BATCH-01 implementation note — URL classification

The provider-neutral classifier lives in `app/src/main/java/com/example/musicplayer/data/source/SourceUrlClassifier.kt` with deterministic tests in `app/src/test/java/com/example/musicplayer/data/source/SourceUrlClassifierTest.kt`.

- Recognized providers/hosts: Spotify (`open.spotify.com`, `spotify.com`, `www.spotify.com`, `spotify.link`), YouTube (`youtube.com`, `www.youtube.com`, `m.youtube.com`, `youtu.be`) and YouTube Music (`music.youtube.com`). Matching is exact-host based; lookalike suffixes are not trusted.
- Only HTTP(S) URLs without embedded credentials and with default ports are accepted. Spotify track/playlist IDs and YouTube video/list IDs are shape-validated. Tracking parameters are ignored when creating canonical URLs.
- YouTube URLs with both a video ID and a list ID produce a distinct `TrackWithPlaylistContext` result so the caller must ask which intent is desired. System lists beginning `RD`, `LM`, or `WL` are separated from user playlists.
- Spotify short links use an injected one-hop redirect resolver. Automatic HTTP redirects are disabled; each hop is validated against the same provider allowlist, with a default maximum of five (hard maximum ten), loop detection, and cancellation propagation.
- URL classification cannot determine whether a playlist is private, deleted, or region-restricted. That is a provider-resolution result in BATCH-02, not a URL inference. Such errors must remain typed and must never be converted into an empty manifest.
- Validation status at implementation handoff: unit tests authored; no fresh CI run is associated with the latest code commit yet. Do not mark BATCH-01 DONE until `testDebugUnitTest` and `assembleDebug` pass.


## 14. BATCH-02 implementation note — playlist manifests

- The shared contract is `PlaylistSourceParser`, `PlaylistManifest`, `PlaylistTrackOccurrence`, typed `PlaylistSourceError`, and explicit COMPLETE/INCOMPLETE status. Occurrence identity includes the zero-based source position, so the same remote track appearing twice is not collapsed.
- Spotify is read from the public `open.spotify.com/embed/playlist/{id}` HTML page's `__NEXT_DATA__` entity only. No OAuth, cookies, app keys, anonymous access token extraction, or undocumented Spotify API calls are used. Spotify's embed data is treated as capped at 100; when the total is unknown or exceeds fetched entries, the result is INCOMPLETE and cannot be used for reconciliation.
- YouTube and YouTube Music use NewPipe Extractor 0.26.5 `PlaylistInfo` / `getMoreItems` pagination through the existing initialized downloader. Page cursors are opaque to the shared paginator. Pagination errors, repeated cursors, empty pages with continuation, count mismatches, invalid items and page limits all yield INCOMPLETE.
- No expiring stream URLs are requested. Only stable track metadata and canonical watch URLs are retained. Private/unavailable, not-found, rate-limit, network and extraction errors are distinct.
- Tests use fixed Spotify HTML fixtures and fake page sources; live provider availability remains subject to upstream changes and needs a device/network smoke test after CI.


## 13. BATCH-06/07 implementation notes

- `BatchJobRepository` is the only intended entry point for creating and controlling batch jobs. It rejects incomplete manifests and writes playlist metadata, occurrence rows, the parent job, and all item rows inside a Room transaction. WorkManager enqueue happens only after that transaction commits.
- A stable provider/playlist-derived directory name prevents duplicate playlist imports from creating different folders. Existing occurrence rows keep their media mapping, archive reactivation and custom position; new occurrences append after the existing custom-order range.
- Only one active job may exist per dynamic playlist. Repeated requests for the same occurrence set reuse the active or latest completed job. A changed occurrence set cannot mutate an active job's snapshotted item list.
- WorkManager uses unique work named from the durable job ID. Startup reconciliation re-enqueues Room jobs left queued/running/paused if the process stopped between database commit and WorkManager scheduling.
- Item claims are conditional SQL updates that increment attempt count exactly once. Retry deadlines are persisted in Room; interrupted DOWNLOADING/MATCHING items are returned to resumable states. Cancellation updates are guarded so a late worker cannot overwrite CANCELLED.
- `PlaylistBatchWorker` serializes NewPipe matching and stream extraction across all in-process playlist workers while running up to the configured 1–5 transfers concurrently per job. A shared provider cooldown is persisted across process restarts; per-job cooldown/attempt state remains in Room. Spotify match results are stored on the occurrence; matches below 0.72 require explicit selection. Stream URLs remain transient and are never persisted.
- Audio is the default. A video preference can select adaptive video+audio and use `NativeMediaMuxer`; every output is published through the deterministic BATCH-05 publisher and registered transactionally against the exact occurrence.
- HTTP 429 and NewPipe ReCaptcha errors enter PAUSED_RATE_LIMITED/RETRY_WAIT; numeric Retry-After seconds are honored. Transient network/5xx errors use bounded exponential item retry. Aggregate completed-item progress is exposed through WorkManager progress and the foreground notification.
- Successful completion and `lastSuccessfulSyncAt` are committed together. Durable error messages redact URLs and common query-token values; signed media stream URLs are never persisted.
- Matching-review and interrupted-matching states do not consume the download retry budget. Interrupted downloads do consume an attempt because the transfer had started.
- Adaptive mux options are exposed only when a compatible MP4 video codec and M4A audio pair exist. Without that pair, the worker falls back to audio or a muxed stream rather than producing a silent video or attempting an unsupported Opus/VP9/AV1 MP4 mux.
- Tests added in `BatchJobDaoStateTest` cover atomic claims, attempt counts, retry deadlines, interrupted matching recovery and cancellation state preservation. These tests have not been executed; no CI/build result is claimed because the user explicitly asked to skip CI.


## 3.0.0-beta integration status — 2026-12-03

BATCH-00..13 implementation and the related remediation/library UX changes are integrated on `feat/batch-dynamic-playlists`. BATCH-14 remains abandoned/out of scope. The app is versioned `3.0.0-beta` (versionCode 4); Room schema v3 adds playback history through `MIGRATION_2_3`. Hosted CI runs #407/#408 passed on workflow commit `9ef9360e6291b188877852617c99b5e50bdc06f7`; fresh CI is required for the final beta version/docs/schema commit. Instrumentation sources are compiled into a test APK only; local emulator/device execution and provider end-to-end testing remain pending. The user authorized merging to main as a beta, not a stable release.
