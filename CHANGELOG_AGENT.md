# Agent Change Log

## Phase 1 — Remote Playlist and Batch Download Remediation

### BATCH-001 — Partial manifest import and safe additive sync
- **Files:** `PlaylistSourceParser.kt`, `SpotifyEmbedPlaylistParser.kt`, `NewPipePlaylistParser.kt`, `BatchJobRepository.kt`, `DynamicPlaylistSyncRepository.kt`, `DynamicPlaylistViewModel.kt`, `DynamicPlaylistsScreen.kt`.
- **Fallback:** Import non-empty valid provider occurrences (capped at 100); skip invalid/local provider entries; allow incomplete manifests to add/reactivate tracks while suppressing destructive archival and preserving the last successful full-sync timestamp.
- **Regression coverage:** Exact-100 Spotify embed boundary, invalid NewPipe occurrence filtering, incomplete additive sync, and partial-import UI enablement.
- **Verification:** CI run is in progress; final result to be recorded after completion.

### BATCH-002 — Retry terminal partial-download jobs
- **Files:** `BatchJobRepository.kt`, `BatchJobDao.kt`, `BatchJobDaoRecoveryTest.kt`.
- **Fallback:** Re-import of the same whole playlist requeues failed/completed-with-errors work, clears stale retry/error state, and replaces the finished unique WorkManager request. Successful items remain successful.
- **Regression coverage:** DAO restart test verifies FAILED, CANCELLED, AWAITING_SELECTION, and SKIPPED items reset while SUCCEEDED items remain untouched.
- **Verification:** CI run is in progress; final result to be recorded after completion.

### BATCH-003 — Skip valid media and self-heal missing entries
- **Files:** `BatchJobRepository.kt`, `BatchJobDao.kt`, `MediaFileValidationTest.kt`, `DynamicPlaylistSyncReconciliationTest.kt`.
- **Fallback:** Whole-playlist imports skip entries whose linked media row and backing file remain readable/non-empty; stale media references are cleared and queued. Explicit selected-entry requests retain force-redownload behavior. Sync queues every active occurrence still missing valid media.
- **Regression coverage:** File validity tests and sync reconciliation assertions for valid retained media versus missing media.
- **Verification:** CI run is in progress; final result to be recorded after completion.

### BATCH-008 — Worker, publishing, and download-status audit
- **Files:** `PlaylistBatchWorker.kt`, `DownloadFilePublisher.kt` (verified unchanged), `BatchMediaRegistrationRepository.kt` (verified unchanged), `RemotePlaylistDownloadsScreen.kt`, `DynamicPlaylistViewModel.kt`, `BatchJobRepository.kt`, `BatchJobDao.kt`, plus completion-policy and DAO recovery tests.
- **Fallback:** Preserve atomic non-empty temporary-file publication and transactional media registration; classify all-failed jobs as `FAILED`, partial successes as `COMPLETED_WITH_ERRORS`; throttle foreground notifications to at most four updates per second; expose failed-item retry, rate-limit cooldown/resume, and awaiting-selection counts.
- **Regression coverage:** Added completion-state policy tests and a DAO test proving retry resets only failed items.
- **Verification:** Pending ticket CI and Android instrumentation execution.


## Final remediation implementation closeout — 2026-12-02

- **Integration branch:** `fix/batch-008-worker-ui-audit` (based on the complete `feat/batch-dynamic-playlists` implementation, with Phase 1 corrections and BATCH-008 changes).
- **Phase 1:** BATCH-001..003 fixes are included: partial import safety, terminal retry recovery, and valid-media reconciliation/self-healing.
- **Phase 2:** BATCH-008 worker/UI audit is included; the earlier BATCH-004 Room migration/DAO, BATCH-005 safe publisher/registration, and BATCH-006 durable job repository implementations are retained and reviewed.
- **Phase 3:** BATCH-007 bounded worker, serialized extraction, provider cooldown, retry/backoff, cancellation recovery, and aggregate progress are retained.
- **Additional hardening:** Moved playlist directory creation/validation, filesystem integrity/archive inspection and purge, and synchronous provider parsing to `Dispatchers.IO` to avoid blocking the Compose/ViewModel main thread.
- **Verification boundary:** BATCH-008 Android CI run `46882396427` passed. No fresh CI, local Gradle build, or physical-device run was requested/performed for this final closeout. Do not describe the full feature set as locally verified.
- **Excluded:** BATCH-14 remains abandoned/out of scope. No merge to `main` was performed.


## 2026-12-03 — Issue #20: local library and playlist UX (partial)

- Added safe bulk selection/removal to ordinary playlist details; removal changes playlist membership only.
- Added an Artist sort dimension for video metadata (not available as a meaningful field for the Videos screen, so disabled there).
- Reconciles playlist-owned queues on reorder/removal while preserving playback when possible; manual queue insertions are kept separate.
- Added animated wavy seek progress while playing and a static seek line while paused/scrubbing.
- Added local playback-history snapshot persistence, More > History, day grouping, and clear-history confirmation.
- Added fast scrolling to the shared Songs/Videos list, Browse folder list, and History list.
- Remaining acceptance criteria are tracked in TASKS.md and GitHub Issue #20; no full completion claim.
- Android build/tests/device verification remains pending; do not treat GitHub tree validation as a build pass.

## 2026-12-03 — Issue #20 local library UX completion checkpoint (verification pending)

- Fixed FastScroller.kt Boolean/Float state mismatch reported by the user.
- Added selection mode and bulk add-to-playlist in Songs and Videos; bulk DAO append is transactional and deduplicated.
- Added Videos Artist and persisted Custom sort with accessible move up/down controls; added all sort dimensions to ordinary playlist detail with persisted Custom order using Room's existing positions.
- Added active Songs/Videos tab re-tap-to-top, playlist-detail fast scrolling, and shuffle-aware queue successor selection.
- Added focused unit/instrumentation tests for custom ordering, fast-scroller bounds, bulk playlist insertion, queue fallback and History migration/DAO behavior.
- Latest source commit: 0c9bbc759425aea54d82c2c490b3f3d82047f535. KSP schema v3 and latest-head build/test/device verification remain pending. Do not mark Issue #20 complete until generated schema and required checks are reviewed.

## 2026-12-03 — Playlist detail compiler correction (verification pending)

- Fixed the missing-`else` Kotlin compiler error in `PlaylistDetailScreen.kt` by making the drag modifier conditional explicit and disabling drag gestures while selection mode is active.
- Root cause and validation limitations are documented in `LOGS.md`; implementation commit: `b0af6712ad44aaf6fee9120a7befd957723e7c7b`. No build or CI was run at the user's request.


## CI-01 — Comprehensive Android verification workflow
- Replaced the one-emulator Android verification path with a full JVM/build gate and an Android instrumentation matrix for API 35 and API 36.
- JVM/build gate runs every `testDebugUnitTest` test, `lintDebug`, `assembleDebug`, and `assembleRelease`, with Gradle `--continue` so independent verification tasks can report results.
- Instrumentation gate runs the full `connectedDebugAndroidTest` suite on both emulator API levels and retains the Room/Kotlin-serialization runtime alignment preflight.
- CI prints the complete JVM/instrumentation test-class inventory and uploads reports, Room schema outputs, and instrumentation artifacts even after failures.
- The expanded workflow was pushed in commit `df797ad103892f687a13fb9a2764effc6ff6fc64`; CI runs #401 (push) and #402 (pull_request) started on that exact code commit and were still running at handoff. No pass is claimed before all jobs complete successfully.
- Fixed the first observed compile blocker from prior CI run #399: imported Material 3 `TextButton` in `VideosScreen.kt`.
- Coverage limitation: current checked-in tests still do not exercise every complete user journey or real provider/device behavior. CI runs all existing tests; the remaining gaps are explicitly recorded in TASKS/LOGS for future focused test additions and manual device acceptance.


## CI-01 — Android emulator runner TCG fallback correction (2026-12-03)
- Investigated failed runs #401 (push) and #402 (pull_request) on `df797ad103892f687a13fb9a2764effc6ff6fc64`.
- Confirmed both JVM/build jobs passed: complete JVM tests, lint, debug assembly and release assembly.
- Both API 35/36 instrumentation jobs failed before executing tests because the emulator was launched with acceleration disabled and emulator 37.3.10 requires explicit `ANDROID_I_WANT_MY_TCG=yes` to use software CPU emulation.
- Added that environment variable to the emulator-runner step only. No app source/dependencies/Gradle wrapper changed.
- Fresh CI run required to verify emulator startup and instrumentation results; keep CI-01 and LIB-01..LIB-09 verification pending.


### CI-01 — TCG fallback correction pushed (2026-12-03)
- Commit: `1f0fef3fdb893feb3206de6d0eb38cd09ec6a1fd`.
- Enabled `ANDROID_I_WANT_MY_TCG=yes` on the emulator runner to permit software CPU emulation when GitHub's Linux VM has no KVM accelerator.
- New verification runs #403 (push) and #404 (pull_request) started on the implementation SHA. JVM/build job is running; instrumentation acceptance is pending.


### CI-01 — MoreScreen instrumentation compile correction (2026-12-03)
- Runs #403/#404 on `1f0fef3fdb893feb3206de6d0eb38cd09ec6a1fd` passed JVM tests, lint, debug/release builds and emulator startup, but API 35/36 instrumentation compilation failed because `MoreScreenTest` omitted the required `onHistoryClick` argument.
- Added `onHistoryClick = {}` to the existing test fixture. No production behavior or dependency changed.
- Fresh push and pull_request CI required. Keep verification pending; physical-device/manual and exhaustive end-to-end coverage are not claimed.


## CI-01 — Move emulator and instrumentation execution to local testing (2026-12-03)
- Per user direction, removed Android emulator execution from GitHub Actions because hosted emulator runs are unreliable.
- CI continues to run all JVM unit tests, lint, debug/release APK assembly, and Room/serialization dependency alignment.
- Added `:app:assembleDebugAndroidTest` so instrumentation test sources still compile and package into a test APK; CI does not boot an emulator or execute connected tests.
- User owns local app installation and emulator/device testing. LIB-01..LIB-09 remains pending local acceptance; fix any bugs the user reports.
- Fresh CI verification of the revised workflow is pending.


### CI-01 — Hosted workflow run started (2026-12-03)
- Workflow/docs commit: `9ef9360e6291b188877852617c99b5e50bdc06f7`.
- Verified the committed workflow contains no emulator runner, API 35/36 matrix, TCG setting, or `connectedDebugAndroidTest`; it does run `:app:assembleDebugAndroidTest` to compile the instrumentation test APK.
- Push run #407 (`47081055573`) and PR run #408 (`47081065088`) started. Both are still in the hosted JVM/build job; no result is claimed yet.


## Drop 3.0.0-beta — 2026-12-03

- Set `app/build.gradle.kts` to `versionName = "3.0.0-beta"` and `versionCode = 4`.
- Added compiler-generated Room schema v3 for additive playback-history migration. Source: successful hosted build artifact from run #407; identity hash `715cd0e910a65c0a891cd79b18a75d63`.
- Updated README, CONTEXT, TASKS, SHARED and LOGS; dedicated beta release notes added. Historical v2 release notes and static audit snapshots remain archival.
- Hosted CI runs #407/#408 passed on prior workflow commit `9ef9360e6291b188877852617c99b5e50bdc06f7`; fresh CI is required for final beta commit.
- User authorized merge to main as beta. Local emulator/physical-device acceptance remains pending; no stable release/tag is created.


## Drop 3.0.0-beta merged to main — 2026-12-03

- PR #19 squash-merged into `main` as `bbb1cccee6dad4197a306161c583bfa6693717e9`.
- Main push CI run #415 (`47084336319`) is pending. It covers hosted JVM/build checks and instrumentation APK compilation, not emulator execution.
- App version is `3.0.0-beta` / versionCode 4; Room schema v3 is included.
- Local emulator/device/provider end-to-end acceptance remains pending with the user. This merge is beta integration only, not stable release certification.

## 2026-12-03 — UIX-08 mobile-android-ui-ux skill application (verification pending)

- Read the complete canonical `mobile-android-ui-ux/SKILL.md` and all three references: UX patterns/gestures, design tokens/audit, and modular UI architecture. Applied the skill's action hierarchy, visible selection alternative, contextual item actions, safe deletion, real feedback, stable sort semantics, and feature-owned state/data boundaries.
- Playlist collections now show four-item artwork mosaics derived from actual local/downloaded media, with a semantic placeholder when no artwork is available. Remote playlist item menus provide Open, Sync now (when enabled/not already syncing), Enable/Disable Dynamic Sync, and confirmed Delete.
- Local and remote single/bulk playlist deletion use consequence-aware confirmation. Local selection has a visible Select items entry, checked-state controls, tab-scoped selection, and Back/Close exit. Local mutation feedback is surfaced through the existing snackbar.
- Added Room v3→v4 migration: nullable video width/height, one-time video metadata-attempt flag for legacy backfill, and local playlist `updated_at` backfilled from `created_at`. Playlist rename, membership, and reorder update the timestamp. Local Last Modified sorting now uses `updatedAt`.
- Video Resolution sort uses pixel area, deterministic title tie-breaks, and keeps missing dimensions last in either direction. Video rows display available resolution. Existing indexed videos are re-read once on the next eligible library scan.
- Added regression coverage for resolution sorting, local Last Modified sorting, local/remote artwork query ordering, playlist modification timestamps, and v3→v4 migration data preservation.
- **Verification:** Hosted CI intentionally deferred until the end of implementation per user instruction. No local Gradle build, emulator, device, or connected instrumentation execution performed. Room schema v4 snapshot must be collected from the final hosted KSP artifact and reviewed.
- **Remaining:** Run one final hosted CI on the complete implementation; inspect the generated v4 schema artifact; append exact results and release the UIX-08 lock. Browse Date Modified remains an approximation based on date-added metadata; folder-container selection and remote playlist-detail track selection remain out of scope.

- **Final CI compile correction:** Run #47120246454 exposed a declaration-order error in the new tab-scoped selection reset effect. Moved the effect below its state declarations in commit `c32d75903773be4abb83177248378589b19b2e20`. The run is recorded as failed; a fresh final hosted CI is required on the corrected head. No emulator/device checks were run.

- **Room KSP export race correction:** Final attempt #47120813178 exposed concurrent debug/release KSP writes truncating the new Room schema v4 JSON. The CI Gradle command now uses `--no-parallel --max-workers=1` so schema export runs sequentially. A fresh final hosted CI is required on this workflow change; no device/emulator execution was performed.
