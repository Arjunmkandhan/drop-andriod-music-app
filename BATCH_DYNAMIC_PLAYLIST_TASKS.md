# Batch & Dynamic Playlist — Implementation Task Board

> Feature branch: `feat/batch-dynamic-playlists` (created from `main`).
> Product specification: uploaded `implementation plan.md` and issues BATCH-00..BATCH-14.
> Keep each implementation ticket independently buildable and runnable. Work sequentially where edit surfaces overlap; do not start blocked work early.

## Guardrails
- Preserve current local playback, standard playlists, media scanning, YouTube browsing, and single-file downloads.
- Keep the existing `MediaDownloadWorker` and `DownloadRepository` single-item path isolated from batch jobs.
- Zero-login means no Spotify OAuth, Google sign-in, user cookies, or private API keys. Public endpoint extraction is best-effort and may be constrained by upstream changes.
- Playlist scan stores metadata only. Resolve YouTube candidates/expiring stream URLs just-in-time at download.
- `ORDERED` display sorting, `CUSTOM` drag ordering, explicit `SYNC`, and `ARCHIVE/PURGE` are independent concepts.
- Never delete a local file as a side effect of sync. Purging must protect media referenced by other active playlists.
- Use one batch WorkManager job/worker with bounded parallel transfers; serialize/rate-limit NewPipe metadata/search calls independently.
- Any remote manifest that is private, unavailable, rate-limited, or incomplete must abort reconciliation before local DB/filesystem mutation.

## Implementation status note
`IMPLEMENTED — local verification pending` means implementation and focused tests exist, but no Gradle build, lint, instrumentation, CI, or device pass has been claimed. Do not treat it as a verified build or device pass.

## Tickets and dependency order

| ID | Work | Depends on | Build gate |
|---|---|---|---|
| BATCH-00 | Baseline build/tests; validate contracts and provider limitations; finalize architecture/state contracts. No runtime feature code. | — | Existing tests + debug assemble — DONE (equivalent source tree CI passed) |
| BATCH-01 | Pure URL classification, host validation, share-link normalization contract, single-vs-playlist context decision. | 00 | Unit tests + debug assemble |
| BATCH-02 | Public Spotify/YT/YT Music playlist manifest adapters, pagination/completeness and typed provider errors; metadata-only. | 01 | Fixture tests + debug assemble |
| BATCH-03 | Deterministic YouTube candidate ranking and candidate serialization/manual override model. | 01 | Ranking tests + debug assemble |
| BATCH-04 | Room v1→v2 additive migration; dynamic playlist, occurrence manifest, job/item entities and DAOs; archive/order model finalized. | 00, 01 | Migration + DAO tests added; schema v2 committed — IMPLEMENTED, local validation pending |
| BATCH-05 | Safe publisher target directory support and batch media registration; preserve current single download destination. | 00 | Publisher + Room registration tests added — IMPLEMENTED, local validation pending |
| BATCH-06 | Batch repository and durable job/item state machine, idempotence and restart semantics. | 02, 03, 04, 05 | DAO state/recovery tests added — IMPLEMENTED, local validation pending |
| BATCH-07 | Dedicated batch WorkManager worker: bounded downloads, serialized extraction, retries/backoff, rate-limit pause, aggregate notification. | 02, 03, 05, 06 | Worker + cancellation/retry state tests added — IMPLEMENTED, local validation pending |
| BATCH-08 | More hub route and single-song link flow (YT/YT Music existing format sheet; Spotify metadata→ranked YT candidates). | 01, 03 | ViewModel/navigation tests + debug assemble |
| BATCH-09 | Playlist job configuration and detail UI; manifest preview, format/concurrency/Ordered/Dynamic settings, per-item progress/manual retry. | 04, 06, 07, 08 | UI/ViewModel tests + debug assemble |
| BATCH-10 | ORDERED vs CUSTOM vs ordinary sort semantics; playback queue reflects selected display order; no file rename/move. | 04, 09 | DAO/repository tests + debug assemble |
| BATCH-11 | Explicit Dynamic Sync state machine and reconciliation (complete-manifest guard, add/reorder/re-add/archive). | 02, 04, 06, 07, 10 | Sync atomicity/integration tests + debug assemble |
| BATCH-12 | Archive stats and confirm-before-purge with shared media reference protection. | 04, 10, 11 | Filesystem/Room integration tests + debug assemble |
| BATCH-13 | External playlist-folder deletion and integrity recovery without pruning on inaccessible storage/partial scan. | 04, 05, 11, 12 | Recovery tests + debug assemble |
| BATCH-14 | End-to-end regression, API/device matrix, 200-track resilience; post-feature read-only audit delta. | 01..13 | ABANDONED — explicitly excluded by user |

## Ticket status
BATCH-00 through BATCH-03 are DONE and CI-verified as recorded above. BATCH-04 through BATCH-07 implementation is complete; the latest prior CI evidence (#163) passed the JVM verify job and Room/serialization alignment check, while the emulator migration/DAO instrumentation result remained pending. BATCH-08 is implemented: More entry, direct YouTube/YouTube Music track flow, Spotify public metadata lookup, ranked YouTube candidate selection, and reuse of the existing format/download path; focused parser and Compose More-entry tests are added. Its final build/device verification remains pending. BATCH-09 is implemented: public playlist URL preview, complete-manifest guard, import configuration, remote playlist list/detail screens, per-item progress, candidate selection, cancellation, rate-limit resume, and manual retry/restart. The user explicitly requested skipping CI for BATCH-09; no CI, local build, or physical-device pass is claimed for this ticket. BATCH-10 implementation is now present: source order, persisted custom order, temporary title/artist/duration sorts, and playback queues built from the exact displayed occurrence sequence. Focused JVM ordering tests were added. Local unit-test/debug-assemble verification remains pending and CI is skipped at the user's request; BATCH-11 implementation is complete with local verification pending. BATCH-12 and BATCH-13 are implemented with focused tests added; local build/test verification remains pending. BATCH-14 remains abandoned/out of scope per the user's earlier direction.


## BATCH-12 implementation handoff
- Added archived-occurrence statistics: occurrence count, unique mapped files, database-reported byte size, shared references, and safely observable missing files.
- Added a confirmation dialog that presents counts/size and explains that shared files are retained. Cancel closes the dialog without invoking purge.
- Added DynamicPlaylistArchiveRepository. Purge requires full storage access, processes occurrences independently, rechecks archive state, active-job ownership, and media references inside Room transactions, and deletes only canonical child files of the owning playlist directory.
- Active/archived dynamic mappings, ordinary playlist references, other batch-output references, and entries used by active batch jobs are protected. Shared or unmanaged files are detached from this archive mapping but remain in the media library.
- Missing files are cleaned only when a readable ancestor proves the path can be inspected. Failed deletes keep their archive row for retry; successful siblings remain committed.
- Added instrumentation tests for active remote sharing, ordinary playlist sharing, missing files, permission denial, filesystem delete failure/retry, and partial purge.
- Validation: CI, Gradle, lint, and device tests were not run per user request. Local verification remains pending.

## BATCH-13 implementation handoff
- Dynamic playlist directories are stored as canonical paths by the existing import repository. The detail screen now reports AVAILABLE, MISSING, or UNKNOWN; UNKNOWN is used when full storage access is absent.
- A missing directory does not delete playlist metadata or media mappings. The user can explicitly recreate only a path beneath the app-managed Music/MusicPlayer2/DynamicPlaylists root.
- Full scans now track File.walkTopDown failures. Any inaccessible directory or missing full-storage permission marks the scan incomplete, preventing stale-media pruning and preventing the scan from being recorded as a completed full scan.
- Quick scans and denied access continue to perform no stale pruning.
- A completed full scan with full storage access triggers read-only dynamic-playlist integrity diagnostics. Checks cover mismatched job/occurrence ownership, succeeded job items with missing outputs, and invalid occurrence/output media links.
- Added tests for missing-folder reporting without metadata deletion, permission-denied/quick-scan non-pruning, partial-scan non-pruning, and full-scan reporting. Folder repair is constrained to the canonical app-owned root.
- Validation: CI, Gradle, lint, and device tests were not run per user request. Local verification remains pending.

## BATCH-11 implementation handoff
- Dynamic Sync is explicit and user-triggered only. The per-playlist toggle enables the Sync action; no periodic polling or background network sync was introduced.
- `DynamicPlaylistSyncRepository` serializes sync attempts per playlist, verifies the feature toggle, checks the dedicated playlist folder is accessible/writable, rejects an already-active batch job, invokes the existing provider parser and refuses any incomplete/failure result before local mutation.
- `BatchJobRepository.reconcileSyncManifest` validates manifest identity, completeness, count consistency, occurrence-key uniqueness and contiguous source positions before entering a single Room transaction.
- The transaction updates source positions/metadata, preserves custom positions, appends new occurrences to custom order, reactivates archived occurrences, archives occurrences missing from the complete remote manifest, updates the successful-sync timestamp, and creates a `SYNC_ADDITIONS` job only for newly added or reactivated occurrences without a registered local media row.
- Re-added occurrences with an existing media mapping reuse that mapping and do not enqueue a duplicate download. Removed occurrences are archived only; no file is deleted. WorkManager enqueue occurs after commit, and a saved queued job remains recoverable by the existing pending-job reconciliation if enqueue fails.
- Added Android integration coverage for add + source reorder + reactivation + archive in one reconciliation, reuse of an existing media mapping, creation of a job for only the genuinely missing local track, and aborting an incomplete manifest without changing entries or the last-successful-sync timestamp.
- UI: the remote playlist detail screen now shows a Sync action, disables it when Dynamic Sync is off or a sync is already running, shows progress, and reports reconciliation counts. Existing ordering controls and ordinary playlists are unchanged.
- Validation: no CI run per user request. The new instrumentation test and debug assembly have not been executed here. Keep the BATCH-11, BATCH-12, and BATCH-13 locks until local validation is complete. BATCH-14 remains abandoned/out of scope per the user's earlier direction.

## BATCH-04 implementation handoff
- Added the additive Room v1→v2 migration and committed schema v2. Existing local media, ordinary playlists and playlist-track rows remain unchanged by migration.
- Added dynamic playlist, per-occurrence entry, batch job and batch item entities/DAOs. Duplicate remote occurrences remain separate rows; archive state and custom/source order are independent; job creation validates entry ownership and commits parent/items transactionally.
- Added Android instrumentation coverage for populated-v1 migration, occurrence duplicates, archive filtering, custom reorder validation, foreign keys and job/item rollback.
- Source review corrected the batch item unique-index schema definition. A media upsert defect was also fixed: scanner/download updates now UPDATE an existing media row instead of SQLite REPLACE, which could trigger ON DELETE SET NULL and detach dynamic-playlist references.

## BATCH-05 implementation handoff
- Extended DownloadFilePublisher with safe child-directory resolution, portable filename sanitization, same-directory temporary files, collision-safe naming, deterministic source-identity names for retry recovery, strict batch extension validation and optional expected-length validation. Legacy single-download defaults and output directories remain unchanged.
- Added BatchMediaRegistrationRepository. It validates the published file is directly inside the owning playlist directory, then inserts/updates the media row, maps the exact occurrence and records the batch-item output in one Room transaction. Ownership mismatch rolls the transaction back.
- Added publisher unit tests and Android instrumentation tests for registration idempotence, transaction rollback and preservation of the occurrence→media link when an existing media row is updated.

**Validation boundary:** No CI run was initiated or awaited for BATCH-04 through BATCH-07, as explicitly requested. Tests were added but have not been executed in this coding pass. Pull `feat/batch-dynamic-playlists` and complete local build/device validation before starting BATCH-08.

## BATCH-00 current evidence
- Verified source tree and app/runtime entry points against main.
- Confirmed Room v1 schema and duplicate limitation in playlist_tracks.
- Confirmed existing single-download worker and same-directory atomic publisher.
- Confirmed machine-local Gradle wrapper URL and CI's portable Gradle 9.5.0 setup.
- Prior complete CI run #17 passed all steps (unit tests, lint, debug assembly and release assembly) on release/v2.0-stabilization commit b1ef5ba. GitHub compare between main and that release branch reported no changed files, establishing an equivalent app source tree for the baseline.
- Opened draft PR #19 for a fresh docs-branch run; latest run at closeout was still in progress. It contains documentation-only commits, so runtime sources are unchanged from the verified baseline.

## Per-ticket completion requirements
1. Inspect only the ticket's declared file surface plus necessary call sites.
2. Claim its target paths in `SHARED.md` before editing.
3. Add focused tests before or with behavior changes.
4. Run the ticket's build gate; record exact command/output and any skipped device checks.
5. Commit one logical, compiling task using Conventional Commits.
6. Update `TASKS.md`, `SHARED.md`, and `LOGS.md`; release file locks.


## BATCH-02 implementation handoff (verified by Android CI #75)
- Added provider-neutral manifest/occurrence models and a `PlaylistSourceParser` contract. Each playlist occurrence gets a stable key incorporating provider, playlist ID, track identity and duplicate ordinal; source position is stored separately, so reordering does not change occurrence identity and duplicate tracks remain distinct.
- Added a Spotify public embed parser. It reads the public `/embed/playlist/{id}` HTML and its embedded page data only. It does not extract the anonymous web-player token or call undocumented/private Spotify endpoints. The embed's 100-item cap, missing total, malformed entries, and count mismatch produce an INCOMPLETE manifest, never COMPLETE.
- Added a NewPipe-backed YouTube/YouTube Music paginated parser with an injectable page source. It preserves duplicates, verifies page completion/counts, detects empty pages with a next cursor, repeated cursors, extraction errors, and page limits.
- No database, UI, matching, stream URL extraction, or download code changed. Gson was added as the JSON parser dependency.
- Focused fixture/fake tests cover Spotify embed response variants, duplicates, 100-item cap, unknown totals, malformed/empty/private/rate-limited responses, YT/YT Music pagination, duplicates, errors, loops and limits.
- CI run #75 passed `testDebugUnitTest`, `lintDebug`, `assembleDebug`, and `assembleRelease`; issue #6 is closed and BATCH-02 locks are released. Spotify embeds that do not expose a full count or hit the embed item cap remain explicitly INCOMPLETE.


## BATCH-03 implementation handoff (verified by Android CI #86)
- Added YouTubeTrackMatcher with injected search and a production factory that reuses the existing YouTubeRepository.searchVideos API. Existing browse/search/stream behavior remains unchanged.
- Normalizes Unicode diacritics, case and punctuation; ranks by title overlap, artist overlap and duration similarity with dynamic weighting when artist/duration metadata is missing.
- Adds positive evidence for official-audio and Topic-channel candidates, and penalties for live, cover, remix, slowed and karaoke variants unless the source title/artist itself contains that term.
- Candidate ordering is deterministic: score, title similarity, artist similarity, duration difference, candidate ID and URL. Duplicate candidate IDs are collapsed.
- Added a Gson-serializable candidate snapshot with a top-five default, suggested selection, explicit manual candidate override, reset-to-suggestion behavior and validation against unknown candidate IDs.
- Matcher does not resolve expiring stream URLs or enqueue downloads; the top candidate is a suggestion only and a separate user-created job is required to download.
- Tests cover normalization, duration boundaries, score components, negative/positive signals, source-term exemptions, missing metadata, deterministic tie-breaking, duplicate IDs, injected search, failure propagation, manual override and Gson round-trip.
- Android CI run #86 passed: 72 JVM tests (0 failures, 0 skipped), lint 0 errors, debug assembly and release assembly. Issue #7 is closed and BATCH-03 locks are released.
- No live YouTube provider/device smoke test was run.


## BATCH-06 implementation handoff

- Added `BatchJobRepository`: complete-manifest guard, Room-transactional playlist/occurrence/job/item creation, deterministic per-playlist folder identity, duplicate-occurrence preservation, custom-order preservation for later additions, and scoped `entryIds` for future sync-addition jobs.
- Enforces one active job per playlist; repeated active/finished imports are idempotent when their occurrence set is unchanged. A changed manifest cannot mutate an active job's snapshotted item set.
- Exposes candidate selection, failed-item retry, whole-job restart, rate-limit resume, cancellation, and observable job/item flows.
- Added atomic item claiming, retry deadlines, process-interruption recovery, terminal cancellation guards, and startup re-enqueue reconciliation from `MusicPlayerApplication`.
- WorkManager uses one unique request per job and stores only the stable Room job ID in input data.

## BATCH-07 implementation handoff

- Added `PlaylistBatchWorker`: serializes NewPipe extraction/matching while limiting parallel file transfers to the job's 1–5 configured slots.
- YouTube and YouTube Music tracks use their canonical track URLs. Spotify tracks are matched against YouTube; scores below 0.72 pause at `AWAITING_SELECTION` rather than silently downloading a weak match. Candidate snapshots are persisted and explicit selection is supported by BATCH-06 repository APIs.
- Audio is the default format; explicit audio/video format preferences are supported. Adaptive video/audio pairs use the existing native muxer, then the BATCH-05 same-directory atomic publisher and transactional media registration.
- Implements bounded per-item retries, exponential backoff, HTTP 429/Retry-After and NewPipe ReCaptcha cooldown, aggregate progress notifications, temp-file cleanup, and recovery after process interruption.
- Cancellation races are guarded in both Room update queries and the worker. Native muxing now propagates coroutine cancellation instead of converting it to a permanent mux failure.
- Added instrumentation coverage for exclusive claims, retry deadlines, matching recovery, and cancellation state preservation.

**Validation boundary:** per explicit user instruction, CI was not run. Tests were added but not executed; Gradle build, lint, and device behavior remain unverified locally.


## BATCH-06/07 verification update — 2026-12-01
- Implementation review completed against the task board and shared Android/test/debug/review/Git skills.
- Latest Android CI run #163: the `verify` job passed JVM unit tests, lint, debug/release APK assembly, and the Room/Kotlin-serialization runtime alignment preflight.
- The separate `instrumented` job was still `in_progress` on the Room migration and DAO instrumentation task at the latest status check. Do not call Android instrumentation complete until its conclusion is success and results are inspected.
- No physical-device test has been performed in this session. Download-provider behavior, process death under an active real transfer, notification/cancellation UX and real Spotify/YT/YT Music network behavior still require device/manual acceptance.
- BATCH-06/07 status: implementation complete; CI verification partial; instrumentation and device acceptance pending. BATCH-08/09 have not been started and remain blocked.


## BATCH-08 implementation handoff (2026-12-01)
- Added **More → Add song from link** and a dedicated Compose screen with loading, validation/error, candidate-selection, and format-selection states.
- Direct public YouTube and YouTube Music track links use the existing NewPipe stream extraction and `FormatSelectionSheet`; downloads continue through the existing `DownloadRepository`.
- Spotify track links use the public oEmbed endpoint only (no OAuth, cookies, private endpoints, or credentials), then reuse `YouTubeTrackMatcher` to rank up to five public YouTube results. The user explicitly selects a candidate before stream extraction and download.
- YouTube watch links containing both `v` and `list` require an explicit video-vs-playlist choice. This ticket handles the video choice; playlist setup remains BATCH-09.
- Playlist-only URLs are intentionally not imported by this single-song screen. No batch playlist configuration or job-detail UI was added.
- Added Spotify oEmbed parser unit tests and a Compose test for the More-hub navigation callback. Existing URL-classifier and candidate-matcher suites cover the reused contracts.
- Validation: Android CI run #173 is pending/in progress; no local Android build or physical-device test is claimed. BATCH-08 remains in progress until the latest CI build gate completes. BATCH-09 remains blocked and untouched.


## BATCH-09 implementation handoff (2026-12-01)
- Added a **Remote playlists** entry to the existing Playlists tab. It opens a dedicated remote playlist list and an import dialog.
- Import flow classifies the URL with the existing safe share-link resolver, selects the Spotify public embed or NewPipe paginated parser, and renders a metadata/track preview before any batch job is created.
- Only a COMPLETE, pagination-complete manifest enables **Start import**. INCOMPLETE manifests show the reason and remain non-importable, preserving the complete-manifest safety contract.
- Import settings include concurrency (1–5), best audio/M4A/Opus/MP4 format preference, source-order preference and dynamic-sync preference. Preferences are stored on the dynamic playlist. The UI explicitly notes that playback ordering belongs to BATCH-10 and automatic reconciliation belongs to BATCH-11; these settings do not falsely claim those later behaviors are active.
- Added a remote playlist detail view with latest-job status, completed/failed counts, progress bar, per-occurrence status/attempt/error, Spotify candidate selection, retry for an individual failed item, retry remaining, cancel, and rate-limit resume.
- Added Room DAO preference persistence and an Android instrumentation test. Existing worker/repository APIs are reused; no new worker or download pipeline was introduced.
- Validation update: user confirmed `:app:assembleDebug` succeeds after replacing the unavailable `Icons.Rounded.AddLink` reference with the already-imported `Icons.Rounded.Link`. Added `DynamicPlaylistsScreenTest` to cover the empty remote-playlist state and opening the import dialog. The new instrumentation test has not yet been executed; CI remains skipped at the user's request, and full device acceptance is pending.


## BATCH-10 implementation handoff
- Added explicit **Source order** and **Custom order** modes for remote playlist details. Source order reads `source_position`; custom order reads `custom_position` and can be adjusted with per-track move-up/move-down controls. Reordering is committed through the DAO's transactionally validated complete-permutation operation; source positions are never changed.
- Added temporary Title, Artist, and Duration sorts. These are view-only: they do not write either persisted order and they apply to Play All as well as the visible list.
- Added occurrence-aware playback queue construction. The queue follows the exact displayed occurrence order, skips entries without a registered local media file, and preserves repeated occurrences that point to the same media row. The existing PlayerController and Media3 queue are reused; ordinary playlists and the single-download path are unchanged.
- Added JVM tests for source/custom ordering, metadata-sort independence, case-insensitive creator ordering, and unknown-duration placement.
- Validation: no CI run per user instruction. This environment did not run Gradle or device tests; local `testDebugUnitTest` and `assembleDebug` are pending. Keep the BATCH-10 lock until the user confirms the local build/test result.


## V2.1.0 release increment (2026-12-02)
- Current supported remote playlist import size: maximum 100 songs. Any manifest whose declared or observed count exceeds 100 is rejected before a Room playlist/job is created. User-facing preview explains that 100+ song support is deferred.
- Bottom navigation: Songs → Playlists → Browse → Videos → More.
- YouTube browser/playback and normal downloads are separate More destinations. Remote playlist downloads have their own More destination and open the existing per-playlist job detail.
- App version: 2.1.0, versionCode 3. This remains a V2 release.
- Local build/test/device validation pending; CI intentionally not triggered.


## Remediation phase closeout — implementation scope

The integration branch `fix/batch-008-worker-ui-audit` contains the original BATCH-00..13 implementation from `feat/batch-dynamic-playlists`, the Phase 1 corrections (BATCH-001..003), and the BATCH-008 worker/UI audit. BATCH-004/005/006 were already implemented on the feature branch; this closeout additionally moves playlist-related filesystem inspection, folder creation/deletion, and provider parsing onto `Dispatchers.IO` so blocking operations do not execute from Compose/ViewModel main-thread scopes. BATCH-007's dedicated worker, bounded transfers, serialized extraction, retry/backoff, provider cooldown, cancellation handling, and aggregate notifications remain in place. BATCH-008 CI passed on the integration branch. Other previously added tests remain unexecuted in this pass because the user requested that CI not be a gate; no local Gradle/device verification is claimed.

**Implementation phases:** Phase 1 = BATCH-001..003; Phase 2 = BATCH-008 followed by review/hardening of BATCH-005, BATCH-006, and BATCH-004; Phase 3 = BATCH-007. All of these implementation scopes are present on the integration branch. BATCH-14 remains intentionally abandoned/out of scope as previously directed.


## 3.0.0-beta integration handoff — 2026-12-03

- The feature branch includes BATCH-00..13 plus the later library UX work tracked by LIB-01..LIB-09. BATCH-14 remains abandoned/out of scope.
- Android app metadata: `versionName = "3.0.0-beta"`, `versionCode = 4`.
- Room schema v3 is checked in; it adds `playback_history` using the additive v2→v3 migration. Generated snapshot: `app/schemas/com.example.musicplayer.data.local.AppDatabase/3.json`.
- Hosted CI #407/#408 passed on prior workflow commit 9ef9360. CI executes JVM tests, lint, debug/release builds, runtime alignment and instrumentation APK compilation; it does not boot an emulator or run connected tests.
- The final beta commit must receive fresh hosted CI. Local Gradle/device/provider-flow acceptance remains pending and user-owned. Do not claim full feature acceptance or stable release readiness until the user completes that validation.
- User has explicitly authorized merging this branch to `main` as a beta. No stable release tag is implied.
