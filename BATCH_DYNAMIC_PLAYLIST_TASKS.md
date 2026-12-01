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

## Tickets and dependency order

| ID | Work | Depends on | Build gate |
|---|---|---|---|
| BATCH-00 | Baseline build/tests; validate contracts and provider limitations; finalize architecture/state contracts. No runtime feature code. | — | Existing tests + debug assemble — DONE (equivalent source tree CI passed) |
| BATCH-01 | Pure URL classification, host validation, share-link normalization contract, single-vs-playlist context decision. | 00 | Unit tests + debug assemble |
| BATCH-02 | Public Spotify/YT/YT Music playlist manifest adapters, pagination/completeness and typed provider errors; metadata-only. | 01 | Fixture tests + debug assemble |
| BATCH-03 | Deterministic YouTube candidate ranking and candidate serialization/manual override model. | 01 | Ranking tests + debug assemble |
| BATCH-04 | Room v1→v2 additive migration; dynamic playlist, occurrence manifest, job/item entities and DAOs; archive/order model finalized. | 00, 01 | Migration + DAO tests; schema v2 exported |
| BATCH-05 | Safe publisher target directory support and batch media registration; preserve current single download destination. | 00 | Publisher tests + debug assemble |
| BATCH-06 | Batch repository and durable job/item state machine, idempotence and restart semantics. | 02, 03, 04, 05 | State/DAO tests + debug assemble |
| BATCH-07 | Dedicated batch WorkManager worker: bounded downloads, serialized extraction, retries/backoff, rate-limit pause, aggregate notification. | 02, 03, 05, 06 | Worker tests + debug assemble |
| BATCH-08 | More hub route and single-song link flow (YT/YT Music existing format sheet; Spotify metadata→ranked YT candidates). | 01, 03 | ViewModel/navigation tests + debug assemble |
| BATCH-09 | Playlist job configuration and detail UI; manifest preview, format/concurrency/Ordered/Dynamic settings, per-item progress/manual retry. | 04, 06, 07, 08 | UI/ViewModel tests + debug assemble |
| BATCH-10 | ORDERED vs CUSTOM vs ordinary sort semantics; playback queue reflects selected display order; no file rename/move. | 04, 09 | DAO/repository tests + debug assemble |
| BATCH-11 | Explicit Dynamic Sync state machine and reconciliation (complete-manifest guard, add/reorder/re-add/archive). | 02, 04, 06, 07, 10 | Sync atomicity/integration tests + debug assemble |
| BATCH-12 | Archive stats and confirm-before-purge with shared media reference protection. | 04, 10, 11 | Filesystem/Room integration tests + debug assemble |
| BATCH-13 | External playlist-folder deletion and integrity recovery without pruning on inaccessible storage/partial scan. | 04, 05, 11, 12 | Recovery tests + debug assemble |
| BATCH-14 | End-to-end regression, API/device matrix, 200-track resilience; post-feature read-only audit delta. | 01..13 | Unit tests, lint, assemble, device acceptance, audit |

## Ticket status
BATCH-00 is DONE. BATCH-01 is IN_PROGRESS: `SourceUrlClassifier.kt` and `SourceUrlClassifierTest.kt` are on the feature branch. The classifier validates HTTP(S), rejects deceptive/untrusted hosts, handles Spotify/YouTube/YouTube Music track and playlist URLs, exposes video-plus-playlist ambiguity, identifies RD*/LM/WL system lists, and supports bounded one-hop share redirects through an injected resolver. Tests cover URL parsing and redirect boundaries. The latest code commit has no reported CI run yet, and this environment has no Gradle installation or Android SDK, so test/build verification remains pending. BATCH-05 is eligible but intentionally not started. BATCH-04 and BATCH-08 remain blocked by BATCH-01.

## BATCH-00 current evidence\n- Verified source tree and app/runtime entry points against main.\n- Confirmed Room v1 schema and duplicate limitation in playlist_tracks.\n- Confirmed existing single-download worker and same-directory atomic publisher.\n- Confirmed machine-local Gradle wrapper URL and CI's portable Gradle 9.5.0 setup.\n- Prior complete CI run #17 passed all steps (unit tests, lint, debug assembly and release assembly) on release/v2.0-stabilization commit b1ef5ba. GitHub compare between main and that release branch reported no changed files, establishing an equivalent app source tree for the baseline.\n- Opened draft PR #19 for a fresh docs-branch run; latest run at closeout was still in progress. It contains documentation-only commits, so runtime sources are unchanged from the verified baseline.\n\n## Per-ticket completion requirements
1. Inspect only the ticket's declared file surface plus necessary call sites.
2. Claim its target paths in `SHARED.md` before editing.
3. Add focused tests before or with behavior changes.
4. Run the ticket's build gate; record exact command/output and any skipped device checks.
5. Commit one logical, compiling task using Conventional Commits.
6. Update `TASKS.md`, `SHARED.md`, and `LOGS.md`; release file locks.
