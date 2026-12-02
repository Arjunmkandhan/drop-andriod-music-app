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
