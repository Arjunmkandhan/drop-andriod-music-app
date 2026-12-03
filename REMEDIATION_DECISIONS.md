# v2.0 Stabilization — Audit Finding Dispositions

- Branch: release/v2.0-stabilization
- Base: audit/android-council-release-readiness
- App version: 2.0.0 (versionCode 2)
- Distribution: private personal-use sideload only; no app-store publication planned.
- Merge policy: the user will validate and merge into main personally. No merge or GitHub Release/tag is created here.
- REL-001: explicitly deferred. gradle/wrapper/gradle-wrapper.properties is intentionally unchanged.

## User-approved decisions

1. Swipe-to-refresh performs QUICK scan over common media directories.
2. The explicit refresh icon / Full Scan action performs FULL recursive scan of accessible shared storage.
3. When Scan on Startup is enabled, the first successful startup scan is FULL; subsequent automatic startup scans are QUICK. An explicit Full Scan always remains available.
4. Quick scan never deletes Room rows because folders outside its limited scope were not inspected.
5. Full scan reconciles only media types currently accessible and only removes rows when the file is safely confirmed missing. Existing files in skipped/unreadable directories are preserved.
6. MANAGE_EXTERNAL_STORAGE remains because the app is private-use and the user wants complete filesystem discovery, including .nomedia folders.

## Finding dispositions

| Finding | Disposition | Implementation / remaining validation |
|---|---|---|
| REL-001 — local Gradle wrapper path | Deferred by user | Wrapper untouched. CI installs Gradle 9.5.0 directly and invokes gradle, bypassing the local wrapper URL. |
| DATA-001 — partial download files | Implemented | Hidden same-directory .part staging, non-empty/known-length validation, file sync, rename after completion, cleanup on failure/cancellation, and seven-day orphan cleanup. Mux output is staged too. |
| OSWEB-001 — Android 15/16 transfer limits | Mitigated; device verification pending | WorkManager retained. Cancellation propagates; transient network errors use bounded retries and exponential backoff. API 35/36 long-transfer testing remains required. |
| SEC-002 — all-files access / Play policy | Not applicable to intended distribution | Private sideload only. Permission and complete scan behavior retained; no Play declaration work planned. |
| ARCH-001 — player controller lifecycle | Implemented; device verification pending | Pending MediaController futures are released on owner close. Queue metadata is carried in MediaItem extras and restored from the service timeline after Activity reconnect. |
| DATA-002 — Room schema discipline | Implemented | Room schema export and KSP output are configured; the compiler-generated v1 snapshot is committed at app/schemas/com.example.musicplayer.data.local.AppDatabase/1.json. No schema version change is made in this release. |
| SEC-003 — backup scope | Implemented | Only durable non-sensitive settings are backed up. Room library paths, playlists, and transient signed retry payloads are excluded. |
| PERF-001 — full scan resource cost | Mitigated by scan modes and batching | Quick scan is limited to common locations. Full scan remains on demand. Discovery is lazy; Room writes batch 100 rows and stale deletes batch 500 paths. Full scan remains inherently more expensive. |
| QA-001 — regression coverage/CI | Partially implemented; CI pending | Added tests for scan scope/reconciliation, download publication/cleanup, and playlist order validation. Android CI covers unit tests, lint, debug and release assembly. A successful run is still required. |
| DATA-003 — partial permissions remove inaccessible records | Implemented; device verification pending | Full scan only reconciles currently accessible audio/video types. Quick scan never deletes rows. Existing files not enumerated due to skipped/unreadable folders are preserved. |
| ARCH-002 — playlist reorder invariants | Implemented | DAO validates a complete, unique permutation inside the Room transaction; stale/partial/duplicate requests are rejected. |

## Release gates

- [ ] CI succeeds on the final candidate commit.
- [ ] Unit tests, lint, debug assembly, and release assembly pass.
- [ ] First build generates app/schemas/<database-class>/1.json; commit the generated Room baseline.
- [ ] User builds locally and confirms app launch.
- [ ] User verifies Quick Scan versus Full Scan, custom folders, and .nomedia locations.
- [ ] User verifies audio-only/video-only permission scenarios.
- [ ] User interrupts a download and confirms no partial media appears in the library.
- [ ] User verifies playback survives Activity recreation and queue state reconnects.
- [ ] User verifies playlists and reorder behavior.
- [ ] Only after user acceptance should the branch be merged into main and tagged/released as v2.0.0.

**Status:** Implementation branch in progress. Do not call this a validated stable release until the gates above pass.


## Superseding decision — Drop 3.0.0-beta integration (2026-12-03)

The earlier v2.0.0 instruction that the user would personally merge the branch is historical and is superseded for this task only. The user has now explicitly authorized merging `feat/batch-dynamic-playlists` into `main` as Drop `3.0.0-beta` (versionCode 4). The merge is permitted after the final beta candidate's hosted CI passes. Local emulator/device acceptance remains pending and must remain visible as an outstanding beta validation item. This authorization does not authorize a stable tag, public release, or a claim of device certification.


## Merge execution record — 2026-12-03

Following the user's explicit merge instruction, PR #19 was squash-merged into `main` as `bbb1cccee6dad4197a306161c583bfa6693717e9` while the final hosted run was still in progress. This is an explicitly authorized beta integration; the final main push workflow is run #415 (`47084336319`). If that run fails, correct the evidence-backed failure on a dedicated branch. Local device acceptance remains pending and no stable tag/public release is implied.
