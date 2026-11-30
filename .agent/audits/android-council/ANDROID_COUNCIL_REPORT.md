# Android Adversarial Council Audit Report

- **Project:** MusicPlayer2 / Drop Android Music App
- **Repository:** https://github.com/Arjunmkandhan/drop-andriod-music-app
- **Audited branch:** `feat/library-navigation-refresh-settings`
- **Audited commit:** `54071e2ae0e83f86bf32e7b95eb84733640e948f`
- **Audit ID:** `android-council-20261130-001`
- **Date:** 2026-11-30
- **SDK profile:** minSdk 26 / targetSdk 36 / compileSdk 36
- **Toolchain declared:** AGP 9.3.3 / Gradle wrapper 9.5.0 / Kotlin 2.2.10 / Java source-target 17; documented Gradle daemon JDK 21
- **Audit mode:** Read-only static review of GitHub source and configuration
- **Council mode:** Sequential specialist perspectives coordinated in one review context; no independent subagents were available or claimed
- **Scope:** App module, manifest, Gradle/version catalog/wrapper, playback, media scan/database, download/muxing, navigation/settings, existing test inventory, project documentation, and targeted current Android/Play policy references
- **Audit baseline:** No previous `.agent/audits/android-council/` state existed on this branch. New audit initialized.
- **Working-tree evidence:** No local checkout was available. Repository source was read through GitHub. No source mutations were made by the audit.
- **CI evidence:** Commit status API returned no statuses; commit-associated workflow lookup returned no runs. No GitHub Actions workflow directory was present in the inspected repository tree.
- **Execution limits:** No Gradle build, unit tests, lint, instrumented tests, emulator, physical-device test, profiler, or release signing operation was run. Findings are static unless otherwise marked. User previously reported that the recent feature branch builds and works on their device; that is useful smoke-test evidence, not a substitute for the release matrix below.

## 1. Executive Verdict and Health Scorecard

**Verdict: NOT READY TO CUT A GENERAL STABLE RELEASE YET.** The current branch has a coherent single-module Compose architecture and the user-confirmed recent navigation/library/refresh flows are encouraging. However, the checked-in Gradle wrapper is tied to one developer's local Windows ZIP path, the media download path has a partial-file integrity hazard, long-running background download behavior needs Android 15/16 quota testing, broad storage access creates a Play distribution decision, and automated regression coverage is still very limited. These are remediable, but a release candidate should not be declared stable until the Tier 1 issues are addressed and a repeatable build/device validation matrix passes.

| Domain | Status | Evidence basis |
|---|---|---|
| Architecture and lifecycle | At Risk | Media3 service separation is sound; controller is Activity-owned while playback is service-owned; process recreation and external-controller behavior need validation. |
| Performance and resources | Not Assessed / At Risk | Full shared-storage traversal and metadata extraction are potentially expensive; no profiler or device measurements. |
| Security and privacy | At Risk | `MANAGE_EXTERNAL_STORAGE` is declared; backup is enabled with effectively empty/default rules; distribution and data-retention decisions are undocumented. |
| Android OS compatibility | At Risk | targetSdk 36 and dataSync foreground worker meet recent quota-sensitive platform behavior; no API/device matrix run. |
| Data integrity | At Risk | Download writes directly to final destination; database schema currently version 1 with schema export disabled; interruption/migration coverage absent. |
| Edge-case resilience | At Risk | Many failure paths are caught, but cancellation, partial downloads, mux failure, permissions, and process death lack meaningful integration tests. |
| Release engineering | Critical | Gradle wrapper distribution URL is a local file path; no CI status or workflow evidence; release signing/shrinking not exercised. |

### Snapshot and scope caveat

This report audits the feature branch head above, not `main`. It uses the repository's source and configuration as committed at that exact SHA. It does not claim to have reviewed every generated/resource asset or executed behavior on a device. Findings with incomplete call-path evidence are explicitly marked as risks rather than confirmed runtime defects.

## 2. Critical and High-Severity Failure Scenarios

### [REL-001] Fresh clones cannot use the checked-in Gradle wrapper on another machine

- **Category:** Release engineering / Compatibility
- **Severity:** Critical (release blocker)
- **Confidence:** High
- **Evidence status:** Confirmed configuration defect
- **Affected files and symbols:** `gradle/wrapper/gradle-wrapper.properties`; `distributionUrl=file\\:/C\\:/Users/arjun/Downloads/gradle-9.5.0-bin.zip`
- **Reachability:** Every clean checkout that invokes the repository wrapper on a machine without that exact local ZIP path.
- **Trigger:** Clone repository on another Windows machine, Linux/macOS, or CI runner and run `gradlew`.
- **Evidence:** The committed wrapper distribution URL is a machine-local absolute Windows file URI. README and AGENT_PROTOCOL also acknowledge the local-path limitation.
- **Failure mechanism:** Wrapper bootstrap resolves the configured local path -> file is missing on the new machine -> Gradle distribution cannot be loaded -> sync/build/test/release cannot start through the repository wrapper.
- **Impact and blast radius:** Blocks reproducible builds, onboarding, CI, release assembly, and independent verification. Existing developer machine may continue to work because the referenced ZIP exists locally.
- **Root cause:** A local distribution archive was committed instead of a portable official distribution URL.
- **Worst case:** Release is delayed or assembled from a developer-specific environment with no reproducible artifact.
- **Recommended direction:** Replace the local path with the verified official Gradle 9.5.0 distribution URL; verify wrapper JAR integrity and the pinned checksum; have a clean environment bootstrap from scratch.
- **Alternatives:** Pin a compatible preinstalled Gradle in CI only (weaker local reproducibility); retain local distribution only as an explicitly documented developer override (not the checked-in default).
- **Feasibility:** High.
- **Effort and migration risk:** Low; changing wrapper metadata and validating bootstrap. Keep Gradle version aligned with AGP 9.3.3.
- **Overhead of fix:** No runtime overhead; only initial distribution download and cache storage.
- **Risk of doing nothing:** Certain reproducibility failure for all environments without that exact local archive.
- **Verification required:** Clean clone on a machine without the ZIP; `gradlew --version`, `assembleDebug`, `testDebugUnitTest`; verify wrapper checksum and CI.
- **Council verdict:** Adopt now.
- **References:** `gradle/wrapper/gradle-wrapper.properties`; README.md fresh-clone note; AGENT_PROTOCOL.md known issues.

### [DATA-001] Failed or cancelled stream downloads can leave partial files in the public media library

- **Category:** Data integrity / Reliability
- **Severity:** High
- **Confidence:** High
- **Evidence status:** Confirmed implementation hazard; user-visible reachability should be validated
- **Affected files and symbols:** `MediaDownloadWorker.kt` — `downloadToFile()`, `doWork()`, `uniqueFile()`
- **Reachability:** Audio-only and single-stream video branches write directly to a unique final file under shared Music/Movies folders. The adaptive branch writes temporary files under cache before muxing.
- **Trigger:** Network interruption, worker cancellation, storage exhaustion, stream read exception, process kill, or write failure while downloading a single-stream audio/video item.
- **Evidence:** `downloadToFile()` opens `FileOutputStream(targetFile)` on the supplied path. The single-stream branches pass the final unique destination. `finally` removes only adaptive temporary files. There is no general deletion/atomic rename of a partially written final destination on failure.
- **Failure mechanism:** Destination is created -> only part of response is written -> exception/cancellation interrupts the loop -> worker returns failure -> partial destination remains in shared media storage -> user may see/play an incomplete media file through storage scan.
- **Impact and blast radius:** Storage pollution, misleading library entries, failed playback, duplicate-name suffix growth on retry, and user confusion. In the adaptive path, mux failures attempt output cleanup in NativeMediaMuxer, but partial transfer temp cleanup is more complete.
- **Root cause:** Final output is used as the streaming write target before transfer completion is known.
- **Worst case:** Many failed retries create orphaned partial media files and consume user storage.
- **Recommended direction:** Stream to a worker-owned temporary file in the destination filesystem; flush/close and validate response/length where available; atomically rename/move to the final name only after success; delete temporary files on all terminal paths. Handle rename collisions safely.
- **Alternatives:** Keep direct writes but track and delete partials on every exception/cancellation; less robust because process death bypasses catch/finally. A periodic cleanup job adds complexity and should be secondary.
- **Feasibility:** High.
- **Effort and migration risk:** Medium; filesystem behavior and rename semantics must be tested across internal/shared storage and Android versions.
- **Overhead of fix:** Temporary disk space approximately equal to in-progress output; no meaningful CPU cost.
- **Risk of doing nothing:** Partial files remain after interrupted transfers; likelihood rises with large files/unstable networks.
- **Verification required:** Force network disconnect mid-transfer, cancel WorkManager while writing, simulate full storage, kill process, retry, inspect directory and Room/MediaStore scanner visibility.
- **Council verdict:** Adopt now.
- **References:** `MediaDownloadWorker.kt`; `NativeMediaMuxer.kt`.

### [OSWEB-001] Long-running downloads need quota and timeout behavior on Android 15 and 16

- **Category:** Android OS compatibility / Reliability
- **Severity:** High
- **Confidence:** High
- **Evidence status:** Confirmed platform constraint; app-level failure handling unverified
- **Affected files and symbols:** `MediaDownloadWorker.kt` — `setForeground()`, `createForegroundInfo()`; `AndroidManifest.xml` — WorkManager SystemForegroundService with `dataSync`
- **Reachability:** The worker promotes downloads to a foreground `dataSync` service and the app targets API 36.
- **Trigger:** Long/high-resolution download, prolonged mux workflow, repeated downloads, or background quota pressure on Android 15/16.
- **Evidence:** Android documentation states that Android 15+ applies a six-hour-per-24-hour limit to dataSync foreground services for apps targeting API 35+, and Android 16 applies runtime quotas to jobs started from a foreground service, including WorkManager jobs. User-initiated data transfer jobs are an Android-supported alternative for lengthy user-started transfers when interruption is detrimental.
- **Failure mechanism:** Worker/download runs under quota-sensitive execution -> OS quota/timeout interrupts or defers work -> current code must recover from worker stop/interruption and preserve or remove partial data consistently.
- **Impact and blast radius:** Incomplete downloads, delayed completion, confusing progress/history, or repeated work. Not proof that normal short downloads fail.
- **Root cause:** Execution policy has not been demonstrated against target SDK/API-level limits and long-transfer scenarios.
- **Worst case:** A large transfer is interrupted late and leaves no resumable state or a corrupt output.
- **Recommended direction:** Keep WorkManager for appropriately interruptible work; consider User-Initiated Data Transfer Jobs for long, explicitly user-started downloads where the transfer's uninterrupted completion is important. Whichever mechanism is chosen, implement interruption-safe temp files, clear notification/progress states, and deterministic retry semantics.
- **Alternatives:** Continue WorkManager with explicitly bounded/interruption-tolerant transfers and robust retry; this is simpler if all supported download sizes fit the product's expectations.
- **Feasibility:** Medium.
- **Effort and migration risk:** Medium to high if adding a second scheduling mechanism; lower if strengthening WorkManager recovery and setting reasonable transfer limits.
- **Overhead of fix:** More scheduling/state handling and device-specific QA; UIDT has its own eligibility/notification requirements.
- **Risk of doing nothing:** High for very long transfers on newer Android builds; lower for short transfers.
- **Verification required:** Android 15 and 16 device testing; quota/timeout behavior; stop/restart, force-stop, reboot and user cancellation scenarios.
- **Council verdict:** Adopt with guardrails; decide by intended download size and duration.
- **References:** Android Developers foreground service timeout and changes; UIDT and data-transfer options (see Sources).

### [SEC-002] Broad all-files storage access is a release/distribution policy decision

- **Category:** Security / Privacy / Android platform policy
- **Severity:** High for Google Play distribution; Medium for sideload-only distribution
- **Confidence:** High
- **Evidence status:** Confirmed manifest request and policy applicability; approval outcome unknown
- **Affected files and symbols:** `app/src/main/AndroidManifest.xml` — `MANAGE_EXTERNAL_STORAGE`; `StorageScanner.kt`; `PermissionGate.kt`
- **Reachability:** App requests broad shared-storage access to recursively discover user media, including media in `.nomedia` folders.
- **Trigger:** Publish/update through Google Play, or user evaluating whether to grant broad storage access.
- **Evidence:** Manifest declares `MANAGE_EXTERNAL_STORAGE`; scanner traverses external shared storage directly. Google Play policy requires a qualifying core use and declaration for all-files access, and states that less broad platform APIs should be used when sufficient. This is a music/media-library use case, but Play eligibility is determined by policy review and actual app functionality—not guaranteed by the app category.
- **Failure mechanism:** Permission fails Play declaration/review or users decline sensitive access -> full-storage scanner cannot provide promised full-library behavior -> app's core local-library experience is degraded or distribution is blocked.
- **Impact and blast radius:** Play rejection/removal risk, lower user trust/conversion, limited library behavior for users who deny it.
- **Root cause:** Current product model chooses full filesystem discovery, while target distribution/Play eligibility is not documented.
- **Worst case:** App cannot ship through Google Play under its current permission strategy.
- **Recommended direction:** Decide distribution target explicitly. For Google Play, document why all-files access is essential to the core media-player feature and prepare the Play Console declaration; evaluate MediaStore and Storage Access Framework alternatives and make folder/hidden-directory limitations explicit.
- **Alternatives:** Sideload/F-Droid style distribution may avoid Play's declaration process but does not remove user privacy obligations. MediaStore narrows access but may not reproduce the full `.nomedia` folder experience.
- **Feasibility:** Medium; depends on product requirement and distribution channel.
- **Effort and migration risk:** Medium to high if moving to a narrower media model; metadata visibility and folder semantics change.
- **Overhead of fix:** Narrower access may require more UX and provider-query complexity, but reduces scope of sensitive access.
- **Risk of doing nothing:** Potential Play publishing rejection; user-facing denial/fallback confusion.
- **Verification required:** Confirm distribution channel; Play Console policy assessment/declaration; test fallback permissions and library coverage by API level.
- **Council verdict:** Investigate further immediately; adopt a channel-specific compliant approach.
- **References:** Google Play All files access policy; Android manage-all-files documentation.

### [ARCH-001] PlayerController is Activity-owned while playback is service-owned; reconnection/process lifecycle needs hardening evidence

- **Category:** Architecture / Lifecycle / Reliability
- **Severity:** Medium
- **Confidence:** Medium
- **Evidence status:** Potential risk
- **Affected files and symbols:** `MainActivity.kt` — controller construction and `onDestroy()`; `PlayerController.kt` — async MediaController connection, `close()`; `PlaybackService.kt`
- **Reachability:** Activity creates a controller tied to appContext and closes it on Activity destruction; the playback service owns ExoPlayer/MediaSession.
- **Trigger:** Rotation/configuration change, Activity recreation, rapid exit/re-entry, process death, service reconnection, or external media-controller lifecycle changes.
- **Evidence:** A controller is created in `onCreate()`, asynchronously connected, and released in `onDestroy()`. Playback is in a separate MediaSessionService. This separation is normal for Android media apps, but correctness under recreation and delayed connection depends on the Media3 controller future/listener lifecycle.
- **Failure mechanism:** Activity is destroyed before the future resolves or while the service is continuing playback -> controller/future/listener state races or is no longer observed -> UI can temporarily show stale/empty state or commands may be no-ops until a new connection.
- **Impact and blast radius:** Player state display or command reliability after recreation; possible resource/listener retention if a pending future outlives owner.
- **Root cause:** Controller connection lifetime and ownership are coupled to Activity rather than a retained app-level holder or lifecycle-aware connection owner.
- **Worst case:** Playback continues in service but UI cannot correctly reconnect or reflect queue/current item after activity recreation.
- **Recommended direction:** Validate Media3's supported lifecycle pattern; use a retained application/session owner or carefully cancel/release pending controller futures and reattach on recreation. Keep playback state authoritative in the service/session.
- **Alternatives:** Current Activity ownership may be sufficient for the single-activity app if pending futures are safely released and repeated lifecycle tests pass.
- **Feasibility:** Medium.
- **Effort and migration risk:** Medium; avoid unnecessary DI/service refactor without reproducing a lifecycle defect.
- **Overhead of fix:** Low runtime cost; some retained-object complexity.
- **Risk of doing nothing:** Medium; rare lifecycle race may create inconsistent playback UI.
- **Verification required:** rotate during pending connect/playback, background/foreground app, dismiss/reopen task, process kill and restore, repeated open/close; inspect Media3 session behavior.
- **Council verdict:** Investigate further; do not refactor solely on architecture preference.
- **References:** `MainActivity.kt`, `PlayerController.kt`, `PlaybackService.kt`.

### [DATA-002] Room schema migration and export discipline are not release-ready

- **Category:** Data integrity / Release engineering
- **Severity:** Medium
- **Confidence:** High
- **Evidence status:** Confirmed configuration gap; future upgrade risk
- **Affected files and symbols:** `AppDatabase.kt` — `version = 1`, `exportSchema = false`
- **Reachability:** Any future shipped schema change that updates the database version; currently no migration exists to inspect.
- **Trigger:** A future release adds/removes/changes a column, index, relation or entity.
- **Evidence:** Room database is version 1 with schema export disabled. No schema JSON history is present in the inspected tree.
- **Failure mechanism:** Schema changes without explicit migration/validation -> existing user database may fail to open or data may be lost if destructive fallback is later added.
- **Impact and blast radius:** User playlists and local library metadata are at risk during upgrades; source media remains on filesystem, but playlist relationships and preferences can be lost.
- **Root cause:** Database schema is not yet treated as a versioned release artifact.
- **Worst case:** App update crashes at database open or silently discards user-created playlist data.
- **Recommended direction:** Enable schema export, check in versioned schema snapshots, add explicit migrations and migration tests before the first schema-changing release. Establish backup/restore policy for user-created metadata.
- **Alternatives:** Defer only if no schema change is planned and explicitly ensure the next schema-changing release includes migration infrastructure before distribution.
- **Feasibility:** High for export/setup now; migration tests depend on actual future schema versions.
- **Effort and migration risk:** Low now; future migrations medium.
- **Overhead of fix:** Small schema artifacts and test fixtures; no meaningful runtime cost.
- **Risk of doing nothing:** Increasing risk with every future database change.
- **Verification required:** Room migration tests from each supported historical schema, including data/playlist integrity.
- **Council verdict:** Adopt with guardrails before any schema evolution.
- **References:** `AppDatabase.kt`; `MediaItemEntity.kt`, playlist entities/DAOs.

### [SEC-003] Backup is enabled without explicit rules for app-private settings and retry metadata

- **Category:** Security / Privacy / Data management
- **Severity:** Medium
- **Confidence:** Medium
- **Evidence status:** Potential risk; actual Auto Backup inclusion and product intent need validation
- **Affected files and symbols:** `AndroidManifest.xml` — `allowBackup=true`, `fullBackupContent`, `dataExtractionRules`; `backup_rules.xml`; `data_extraction_rules.xml`; SharedPreferences in `AppSettingsRepository.kt`, `DownloadRepository.kt`
- **Reachability:** Android Auto Backup/device transfer may include app-private data according to platform defaults and applicable rules.
- **Trigger:** User migrates device, restores app backup, or app begins persisting more sensitive values in private preferences.
- **Evidence:** Backup is enabled. Both rules files contain only empty/default template structures; the data extraction rule has TODO comments. Settings and download retry payload metadata are stored in private SharedPreferences. No credentials are evident in inspected preferences, but URLs/retry payloads and hidden download IDs are included as app data.
- **Failure mechanism:** Implicit backup behavior is not aligned with product retention/privacy expectations -> settings and retry metadata may migrate or restore unexpectedly; future sensitive fields could be included without deliberate review.
- **Impact and blast radius:** Unexpected data restoration, privacy/retention mismatch, stale retry references; currently no evidence of credential leakage.
- **Root cause:** Backup policy has not been intentionally specified per data class.
- **Worst case:** Sensitive values added in a later feature are unintentionally restored to another device/account context.
- **Recommended direction:** Decide what should restore: theme/preferences, playlists/Room DB, transient retry URLs, hidden download history. Add explicit include/exclude rules and test cloud/device transfer. Disable backup only if the app intentionally does not support restore; remember Android 12+ device-to-device behavior caveat.
- **Alternatives:** Keep backup enabled with explicit allowlist/exclusions; disable cloud backup but separately reason about device transfer.
- **Feasibility:** High.
- **Effort and migration risk:** Low to medium.
- **Overhead of fix:** Minimal.
- **Risk of doing nothing:** Uncontrolled future backup scope and confusing restores.
- **Council verdict:** Adopt with guardrails.
- **References:** Android Auto Backup and security recommendations.

### [PERF-001] Full-storage recursive scan can create latency and resource spikes on large devices

- **Category:** Performance / Reliability
- **Severity:** Medium
- **Confidence:** Medium
- **Evidence status:** Potential risk
- **Affected files and symbols:** `StorageScanner.kt` — `discoverFiles()`; `MediaLibraryRepository.kt` — `refreshLibrary()`; `MainActivity.kt` — startup scan callback
- **Reachability:** With all-files access the scanner recursively walks shared storage, materializes discovered files into a list, builds path collections/maps, then reads metadata from changed media.
- **Trigger:** Large storage volumes, many small files, slow SD/USB media, permission edge cases, or repeated manual refresh.
- **Evidence:** `walkTopDown().toList()` materializes all matching files; repository builds full existing path map and discovered path set. Work is dispatched to IO and overlapping scans are guarded with a Mutex, which are positive design choices.
- **Failure mechanism:** Large traversal and simultaneous lists/maps -> elevated I/O, allocations, battery and elapsed time -> UI appears stalled or memory pressure/scan cancellation risk.
- **Impact and blast radius:** Slow library refresh and battery use; possible memory pressure on low-RAM devices. No measurements available.
- **Root cause:** Whole-tree scan/reconciliation is batch-oriented rather than incremental/MediaStore-driven.
- **Worst case:** Very large user storage causes prolonged scan and excessive memory use.
- **Recommended direction:** Profile on small, medium and large libraries first. Consider MediaStore observer/query for standard media and reserve full filesystem traversal for a user-requested folder/hidden-media scan; process reconciliation in bounded batches.
- **Alternatives:** Keep current algorithm if measurements show acceptable memory/time and usage volumes are bounded.
- **Feasibility:** Medium.
- **Effort and migration risk:** Medium to high to change scan architecture; low to measure.
- **Overhead of fix:** MediaStore/cache synchronization complexity; fewer filesystem traversals and lower peak allocations expected.
- **Risk of doing nothing:** Unmeasured performance regression as library size increases.
- **Verification required:** Benchmark cold and warm scan on 1k/10k/50k files; profile heap, CPU, battery and UI frame timing.
- **Council verdict:** Adopt with guardrails: measure before redesign.
- **References:** `StorageScanner.kt`, `MediaLibraryRepository.kt`.

### [QA-001] Automated test coverage does not protect the app's highest-risk user journeys

- **Category:** Quality / Reliability
- **Severity:** High
- **Confidence:** High
- **Evidence status:** Confirmed test inventory gap
- **Affected files and symbols:** `app/src/test`, `app/src/androidTest`; tests currently include download retry selection, Songs media filter, Videos sorting, generic arithmetic sample, and generic app-context instrumented sample.
- **Reachability:** All major subsystems are shipped but have little or no targeted integration/UI test coverage in the inspected test tree.
- **Trigger:** Regression in scanning, Room persistence, playback service reconnection, playlist mutations, refresh behavior, downloads, muxing, permissions, navigation or error recovery.
- **Evidence:** Three feature-focused JVM test classes plus two Android sample tests were found. No substantive tests were found for StorageScanner/MediaLibraryRepository, Room migrations/DAOs, MediaDownloadWorker/NativeMediaMuxer, Media3 service/controller, permissions, or Compose navigation flows.
- **Failure mechanism:** Behavior changes escape fast automated checks -> only manual testing catches regressions -> release confidence depends heavily on a limited device smoke test.
- **Impact and blast radius:** High regression risk because core app functionality spans storage APIs, media codecs, services, permissions and background scheduling.
- **Root cause:** Test strategy is feature-helper focused rather than user-journey/integration focused.
- **Worst case:** An app update breaks playback or corrupts downloaded media for a subset of devices while unit tests remain green.
- **Recommended direction:** Add focused tests in risk order: download temp/finalization and cancellation; muxer failure cleanup; Room playlist/migration integrity; scanner permission and partial traversal; Media3 reconnect and audio focus; navigation/permissions/refresh Compose UI flows.
- **Alternatives:** If time constrained, start with the top 5 invariants and a documented manual device matrix rather than broad low-value UI tests.
- **Feasibility:** High incrementally.
- **Effort and migration risk:** Medium; need fakes and Android integration fixtures.
- **Overhead of fix:** Test maintenance and CI time; improves regression detection.
- **Risk of doing nothing:** Continued reliance on manual validation and high risk of silent regression.
- **Verification required:** Unit/instrumented suite in CI and execution on representative API levels/device types.
- **Council verdict:** Adopt now.
- **References:** Test tree at audited SHA; relevant subsystem files.

### [ARCH-002] Playlist and queue ordering need explicit invariants around queue membership changes

- **Category:** Architecture / Data integrity
- **Severity:** Low to Medium
- **Confidence:** Medium
- **Evidence status:** Potential risk
- **Affected files and symbols:** `PlaylistDao.kt` — `reorderTracks()`; `PlaylistViewModel.kt` — `reorderTracks()`; `PlayerController.kt` — `moveMediaItem()`
- **Reachability:** Playlist reorder persists positions for supplied media IDs; ViewModel mirrors the reorder into live Media3 queue when ID sets match.
- **Trigger:** Stale UI order, track added/removed during reorder, malformed ID list, or non-contiguous/partial ordered IDs reaching DAO.
- **Evidence:** DAO transaction updates every supplied ID's position but does not itself validate that supplied IDs exactly match all rows in that playlist. ViewModel checks set equality against the active playback queue, not against the playlist's current DB membership before mutation.
- **Failure mechanism:** A stale or incomplete list can update a subset of persisted positions; gaps or duplicate position values may remain depending on caller data.
- **Impact and blast radius:** Playlist order inconsistency in edge cases; normal UI drag-and-drop likely supplies a complete displayed order.
- **Root cause:** DAO exposes a low-level reorder contract without enforcing complete membership and uniqueness.
- **Worst case:** User sees unstable ordering after concurrent edit or stale-state submission.
- **Recommended direction:** Validate playlist membership/unique IDs in the same transaction or use a DAO operation that derives current membership and applies an explicit permutation. Add concurrency/reorder tests.
- **Alternatives:** Retain current behavior if UI layer is proven to submit an exact complete order and mutations cannot overlap.
- **Feasibility:** High.
- **Effort and migration risk:** Low to medium.
- **Overhead of fix:** One query/validation per reorder; negligible.
- **Risk of doing nothing:** Low-frequency ordering inconsistency.
- **Verification required:** Reorder while add/remove operations are in flight; invalid/duplicate/partial ID lists; verify unique contiguous position invariants.
- **Council verdict:** Defer/watch or adopt with guardrails.

## 3. Architecture and Design Critique

### Current strengths

- Single-activity Compose host with repositories and ViewModels provides a reasonably understandable vertical structure for a one-module app.
- Media3 `MediaSessionService` owns ExoPlayer/MediaSession and supports system media controls; this is the right general platform abstraction for background playback.
- WorkManager is a reasonable baseline for interruptible and deferrable background tasks.
- Room is used as a local metadata/playlists source of truth; filesystem media remains external.
- YouTube extraction and native MediaMuxer work are separated from composable UI.
- Recent feature work added focused pure helper tests for sorting/filtering/retry selection.

### Design decisions to retain unless measurement says otherwise

| Current approach | Benefits | Limitation / alternative | Decision |
|---|---|---|---|
| Single app module | Small mental model, straightforward packaging | Boundaries can blur as features grow; multi-module split adds build/configuration cost | Retain for v1 release; extract only when build/test ownership or reuse justifies it |
| Media3 MediaSessionService | Platform-native playback lifecycle, lock screen and headset integration | Controller reconnect/process recreation must be verified | Retain; harden lifecycle only if a reproducible gap exists |
| Room for metadata and playlists | Reactive flows, transactions, local queries | Schema exports/migrations not prepared | Retain; add migration discipline |
| WorkManager for downloads | Persistent scheduling and observable work states | Not ideal for every long user-initiated transfer under recent quotas | Retain for interruptible work; evaluate UIDT for lengthy explicit downloads |
| Full filesystem scan | Finds hidden and `.nomedia` media folders | Broad permission and whole-tree I/O cost | Preserve only if full VLC-like semantics are a core requirement; compare MediaStore/SAF trade-offs |
| NewPipe Extractor + OkHttp | No app-specific API key/backend required | Upstream extraction compatibility is outside app control | Retain with dependency monitoring, clear failure UX and retry tests |

Avoid a broad architecture rewrite before stable release. The main risks found are specific operational contracts (portable build, atomic downloads, platform quota recovery, permissions, database migration and test coverage), not evidence that the entire architecture must be replaced.

## 4. Performance, Memory, CPU, Battery, and Storage

### Static risk hypotheses

1. **Full storage scan:** whole-tree traversal and collection materialization may have high peak memory and I/O cost on large media libraries. IO dispatcher and scan Mutex are good mitigations, not proof of acceptable performance.
2. **Metadata reads:** changed files are individually passed through MediaMetadataRetriever; release/resource cleanup appears in a finally path. Benchmark how many files change on rescan.
3. **Download buffering:** network stream is copied with a 16 KiB buffer and progress emitted every 512 KiB; this is a reasonable allocation strategy. Large files still require temporary/final storage management.
4. **Muxing buffer:** NativeMediaMuxer allocates one ByteBuffer with at least 1 MiB and may increase it to track max input sizes. On devices with high-resolution media formats, measure memory and codec behavior.
5. **Image cache:** project docs describe a 12 MB LRU artwork cache. Inspect cache behavior on low-memory devices; no runtime measurement made.
6. **Battery:** repeated full-storage scan, frequent metadata access, network retries and long downloads can consume battery. No power profile was taken.

### Required measurements before v2 performance changes

- Cold start to first useful screen.
- First scan and incremental rescan for small/medium/large libraries.
- Heap high-water mark and GC during scan and album-art scrolling.
- CPU time and UI frame timing during browse/scroll/player transitions.
- Download throughput, retry behavior, temp disk peak, mux duration and battery drain.
- Playback continuity after screen off, route changes and app process recreation.

No numeric performance claims are made.

## 5. Security, Privacy, Android OS, and Dependency Health

### Storage and privacy

The all-files access permission is part of the current product design because the scanner intentionally discovers nested/hidden media folders. It is also a policy-sensitive permission. Decide whether this is a sideload-first release or Google Play release before declaring the permission acceptable. If Play is the target, complete the declaration/eligibility review and test a narrow-access fallback.

### Backup policy

Backup is enabled. Empty/default rule files should be replaced with an explicit product decision. Determine whether app preferences, playlist metadata, download retry URLs and hidden work IDs should restore. Do not assume a harmless current preference set means future data will remain harmless.

### Dependency/toolchain snapshot

| Component | Declared version |
|---|---:|
| Android Gradle Plugin | 9.3.3 |
| Gradle wrapper | 9.5.0 |
| Kotlin | 2.2.10 |
| KSP | 2.2.10-2.0.2 |
| Compose BOM | 2025.02.00 |
| Media3 | 1.11.1 |
| Room | 2.8.0 |
| WorkManager | 2.12.0 |
| Coil | 3.0.4 |
| OkHttp | 4.12.0 |
| NewPipe Extractor | 0.26.5 |
| Navigation Compose | 2.9.0 |
| Desugar NIO | 2.1.5 |

No vulnerability or compatibility assertion is made for these versions without a version-specific advisory check. The dependency set should be scanned with official release notes/advisory sources as part of release CI; avoid opportunistic upgrades in the stabilization phase.

### Android target/API notes

- targetSdk 36 makes Android 15+ dataSync foreground-service limits relevant and Android 16 foreground-started job quota behavior relevant.
- The Media3 service uses `foregroundServiceType=mediaPlayback` and declares the corresponding permission. This is directionally correct for background media playback.
- Android 17 (API 37) background-audio hardening is a future compatibility watch item, not a present targetSdk 36 release blocker. Media3 MediaSessionService is the platform-recommended direction; verify current Media3 support as API 37 rollout approaches.
- No exact API matrix was dynamically tested.

## 6. Lifecycle, Network, Offline, Background Work, and Data Integrity

### Playback

Playback is separated into a MediaSessionService, but PlayerController is created per Activity and released in Activity.onDestroy. Verify session reconnect and state restoration around configuration/process recreation. Confirm audio focus behavior on Android 8–16, interruptions, Bluetooth route changes, headset unplug, and notification controls. Local media playback should remain functional without network access.

### Downloads and network

The download worker uses OkHttp with a 30-second connect/read timeout shared with NewPipe. It checks non-success HTTP responses and checks `isStopped` in the transfer loop. The transfer is not resumable in the inspected code; retries can refresh YouTube stream URLs for adaptive choices. A cancellation/exception cleanup gap remains for final output files.

Test:
- DNS/timeouts, airplane mode, captive portal, 429/5xx, expired signed media URL.
- HTTP success with unknown/incorrect content length.
- cancellation between video and audio adaptive transfer.
- storage full while writing/muxing.
- worker retry after app process death/reboot.
- simultaneous downloads and destination filename collisions.

### Library and database

The scan path reconciles Room records against a discovered path set. Permission denial is represented, but behavior must be tested when only one of audio/video permissions is granted; ensure a partial permission state does not cause records from the inaccessible media type to be treated as stale and deleted. This is a specific release verification point because `StorageScanner.StorageAccess` tracks audio/video permissions separately while repository reconciliation currently derives stale paths from the complete discovery result.

**Potential additional concern:** When fallback permission allows audio but not video (or vice versa), the discovery set only includes the permitted type, while stale-path reconciliation compares it against all existing records. If previously indexed files of the denied type remain in Room, this scan can mark those inaccessible items as stale and delete their metadata. This is a high-confidence code-path concern that must be confirmed by inspecting the exact current repository implementation and testing mixed permission grants before remediation. Track as **DATA-003 (High, strongly inferred)** until verified. Recommended behavior is to preserve records for media types that were not accessible during the scan; only reconcile a type when that type was actually scanned.

## 7. Testing and Verification Gaps

### Existing test inventory at audited SHA

- `DownloadRetrySelectorTest`: verifies selecting matching fresh URLs for stream kinds and not substituting a different stream.
- `SongsMediaFilterTest`: verifies audio-only Songs projection and order.
- `VideosSortTest`: verifies sort directions and case-insensitive title ordering.
- `ExampleUnitTest`: sample arithmetic assertion.
- `ExampleInstrumentedTest`: sample application package name assertion.

The actual tests were inspected but not executed.

### High-priority missing automated coverage

1. MediaLibraryRepository partial-permission reconciliation and scan cancellation.
2. StorageScanner inaccessible directories, `.nomedia`, malformed files and metadata-retriever cleanup.
3. MediaDownloadWorker partial-write cleanup, cancellation, disk-full and atomic publish.
4. NativeMediaMuxer missing tracks, unsupported codec, large sample buffer, muxer stop/release and output cleanup.
5. Room migration, playlist uniqueness/ordering, and transaction invariants.
6. Media3 session connection/disconnection, lifecycle recreation, audio focus and queue updates.
7. Compose user journeys for permissions, navigation, playback, downloads, empty/error/retry and refresh.
8. Release variant assembly, R8/minification, signing configuration and artifact inspection.

### Manual device matrix (minimum)

- Android 8/API 26 (min supported baseline).
- Android 13/API 33 (granular media permission path).
- Android 14/API 34 (background transfer scheduling behavior).
- Android 15/API 35 (dataSync foreground service timeout).
- Android 16/API 36 (target platform quotas).
- At least one low-memory device and one device with a large media library.
- Test both all-files granted and fallback granular permissions; test audio-only and video-only grants.
- Test Bluetooth/headset, screen off, notification denial, storage full, offline, and app process recreation.

## 8. Feasibility and Trade-off Matrix

| ID | Finding | Proposed direction | Feasibility | Effort | Fix overhead/drawbacks | Risk if ignored | Council verdict |
|---|---|---|---|---|---|---|---|
| REL-001 | Machine-local Gradle distribution | Portable wrapper URL + checksum | High | Low | First bootstrap download | Certain clean-clone build failure | Adopt now |
| DATA-001 | Partial final download files | Temp + validate + atomic publish | High | Medium | Extra temporary disk space | Corrupt/orphaned media | Adopt now |
| OSWEB-001 | DataSync/WorkManager quotas | Test recovery; consider UIDT for long user-started transfers | Medium | Medium–High | More scheduling/notification complexity | Long transfers interrupted | Adopt with guardrails |
| SEC-002 | MANAGE_EXTERNAL_STORAGE | Distribution decision and Play declaration or narrower API | Medium | Medium–High | Possible feature semantics change | Play distribution blocked | Investigate now |
| ARCH-001 | Activity-owned player controller | Test reconnect; retain if passes | Medium | Medium | Avoid overengineering | UI/session desync in lifecycle edge cases | Investigate further |
| DATA-002 | Room schema discipline | Export schema + migration tests | High | Low now | Schema artifacts and ongoing test maintenance | Future data loss/crash | Adopt with guardrails |
| SEC-003 | Default backup policy | Explicit include/exclude rules | High | Low–Medium | Backup UX/policy decision | Unintended restores | Adopt with guardrails |
| PERF-001 | Whole-tree scan scale | Profile, then batch/MediaStore if needed | Medium | Low measurement; higher redesign | More data-source complexity | Slow scans/memory spikes | Measure first |
| QA-001 | Thin regression tests | Prioritize critical invariants + CI | High | Medium | Test upkeep/CI time | Regressions escape | Adopt now |
| DATA-003 | Partial permission can delete inaccessible media metadata | Preserve unscanned media types | High | Medium | More nuanced reconciliation state | Library entries may disappear after permission changes | Investigate/verify now |
| ARCH-002 | Playlist reorder input invariants | Validate complete permutation | High | Low–Medium | Extra DAO check | Inconsistent edge-case order | Defer/watch |

## 9. Worst-Case Scenario Analysis

| Scenario | Preconditions and failure chain | Current handling visible in source | Outcome / confidence | Verification |
|---|---|---|---|---|
| Clean clone cannot build | Local wrapper file URI is absent -> Gradle bootstrap fails | README warns about it | Confirmed / High | Clean clone with no local ZIP |
| Download interrupted mid-stream | Writes to final shared path -> worker stops -> partial file remains | Checks `isStopped`; final path cleanup not universal | Strongly inferred / High | Cancel/network drop and inspect folder |
| Long transfer on Android 15/16 | dataSync foreground work hits quota/time limit -> worker stops | WorkManager worker and foreground info exist; resume semantics unverified | Platform constraint confirmed / High | Android 15/16 long transfer tests |
| User denies or partially grants media access | Incomplete discovery result reconciled against all known rows | StorageAccess splits audio/video but repository stale set is global | Potential metadata deletion / High | Test audio-only/video-only grants after a full scan |
| Process dies while audio plays | Activity controller is released/recreated while service owns player | MediaSessionService supports background playback | Unknown state reconnect / Medium | Process recreation and session rebind |
| Storage fills during download | FileOutputStream throws after partial output | Worker catches error; final path may remain | Strongly inferred / High | Fill storage or inject failing output |
| Room schema changes later | Database version changes without migration infrastructure | Version 1, exportSchema false | Future upgrade risk / High | Migration test from released schema |
| Play review rejects broad storage access | MANAGE_EXTERNAL_STORAGE request deemed not eligible | Core use may justify but no declaration evidence | Distribution risk / High | Policy review/declaration |
| Device backup restores stale transient download metadata | Empty/default rules with backup enabled | Preferences persisted; policy unspecified | Possible / Medium | Backup/restore test |
| Large library scan | Recursive full traversal and complete in-memory collections | IO dispatcher and mutex | Performance risk / Medium | Device profiling at large library sizes |

## 10. Prioritized Action Roadmap

### Tier 1 — Release blockers / before first stable candidate

1. **REL-001:** Make Gradle wrapper portable and verify bootstrap from a clean clone.
2. **DATA-001:** Ensure partial/incomplete downloads are never published at final filenames; validate and atomically publish completed files.
3. **DATA-003:** Verify mixed/partial media permission behavior. Preserve inaccessible media types during reconciliation; do not delete records for types not actually scanned.
4. **QA-001:** Add automated tests around the above invariants and configure CI for clean build, unit tests, lint and release assembly.
5. **SEC-002:** Decide Google Play versus sideload distribution and close the all-files permission strategy before public distribution.
6. **OSWEB-001:** Verify WorkManager and download recovery on API 35/36; document accepted maximum/expected download duration and interruption semantics.

### Tier 2 — Before v2.0 merge to main

1. **DATA-002:** Add Room schema export and a tested migration policy.
2. **SEC-003:** Define explicit Auto Backup/device-transfer policy.
3. **ARCH-001:** Exercise MediaSession reconnect, process recreation, and lifecycle cleanup; change ownership only if the tests demonstrate a defect.
4. **QA-001:** Add core Compose/device acceptance tests, permission matrix, playback routing, download cancellation and muxer test fixtures.
5. Create a signed release candidate, inspect generated APK/AAB, R8 behavior, manifest merger output, permissions, versionCode/versionName, and signing setup.

### Tier 3 — Watchlist / evidence-driven optimization

1. **PERF-001:** Profile full-storage scan and album-art cache; redesign to MediaStore/batching only if measurements justify the trade-off.
2. **ARCH-002:** Enforce playlist reorder invariants if concurrency or stale UI submission is reachable.
3. Track NewPipe/YouTube extraction compatibility and dependency advisories; do not upgrade dependencies speculatively during stabilization.
4. Monitor Android 17/API 37 background audio changes before raising targetSdk to 37.

## 11. Disagreements, Assumptions, and Limitations

- **No independent agent execution:** The skill asks for independent specialist perspectives where native subagents are genuinely available. This review was conducted sequentially in one context. It must not be represented as multiple independently spawned agents or a consensus among independent reviewers.
- **No dynamic verification:** Gradle, lint, JVM/instrumented tests, emulator/device tests, profiler, release packaging and signing were not run. Static evidence cannot prove absence of runtime defects or performance problems.
- **No local working-tree inspection:** GitHub connector access provided committed files; it did not expose a local checkout or uncommitted user changes. The audit did not modify the application repository through source writes.
- **Feature branch, not main:** Audit conclusions apply to the feature branch SHA recorded above.
- **Partial-permission stale-row issue (DATA-003):** The repository's stale-row reconciliation should be checked carefully against separately granted audio/video access before final severity is locked. Do not silently treat this as a reproduced failure.
- **Play permission outcome:** This report does not predict Google's decision for this app. The app's core purpose may support broad local media access; eligibility and declaration must be assessed against current policy.
- **Performance:** No CPU, RAM, battery, thermal, startup, scan-time, playback-latency or APK-size measurement exists in this audit.
- **External-service dependency:** NewPipe Extractor depends on upstream YouTube changes; no upstream outage test was performed.
- **Release definition:** The meaning of stable release (sideload, Play internal testing, public Play, GitHub release) remains an explicit product decision.
- **Council dissent:** Retain the single-module architecture and MediaSessionService for now; no evidence supports a large modularization or playback rewrite as a v1 release prerequisite.

## 12. Sources

All external sources accessed 2026-11-30. Platform claims below are limited to the exact documented behavior.

1. **Android Developers — Foreground service timeout behavior**  
   https://developer.android.com/develop/background-work/services/fgs/timeout  
   Documents Android 15+ dataSync/mediaProcessing time limits, including the six-hour-per-24-hour limit for the applicable foreground-service types.

2. **Android Developers — Changes to foreground services**  
   https://developer.android.com/develop/background-work/services/fgs/changes  
   Documents Android 16 (API 36) foreground-started job runtime quotas and Android 15 foreground-service restrictions.

3. **Android Developers — User-initiated data transfer jobs**  
   https://developer.android.com/develop/background-work/uidt  
   Documents UIDT jobs for long-duration, user-started transfers such as file downloads.

4. **Android Developers — Data transfer background task options**  
   https://developer.android.com/develop/background-work/background-tasks/data-transfer-options  
   Compares WorkManager, user-initiated data transfer jobs and foreground services; distinguishes interruptible work from transfers where interruption is detrimental.

5. **Google Play Console Help — Use of all files access (MANAGE_EXTERNAL_STORAGE) permission**  
   https://support.google.com/googleplay/android-developer/answer/10467955  
   Documents Google Play restrictions, declaration and policy-compliant alternatives for the all-files access permission.

6. **Android Developers — Manage all files on a storage device**  
   https://developer.android.com/training/data-storage/manage-all-files  
   Documents the platform permission and capabilities of MANAGE_EXTERNAL_STORAGE.

7. **Android Developers — Back up user data with Auto Backup**  
   https://developer.android.com/identity/data/autobackup  
   Documents Auto Backup defaults and configuration via allowBackup.

8. **Android Developers — Security recommendations for backups**  
   https://developer.android.com/privacy-and-security/risks/backup-best-practices  
   Recommends excluding particularly sensitive app data from backup or ensuring appropriate encryption.

9. **Android Developers — Manage audio focus**  
   https://developer.android.com/media/optimize/audio-focus  
   Documents Android 15+ audio-focus eligibility requirements and audio focus behavior. Used as a compatibility test consideration, not a confirmed defect in the inspected Media3 configuration.

10. **Android Developers — Background audio hardening (Android 17)**  
    https://developer.android.com/about/versions/17/changes/bg-audio  
    Future watchlist for API 37 background audio interaction requirements; not presented as an API 36 blocker.

---

## Audit completion statement

The declared static review scope is complete with the above limitations. The report does not certify the app as bug-free or production-ready. The next release step is **Phase 2 remediation based on this report**, starting with Tier 1 and preserving one-ticket-at-a-time review/build/device acceptance. Do not begin optional player-experience features until the stable-release gates have passed.
