# Sequential Specialist Notes — android-council-20261130-001

## RECON-001
Inspected repository metadata, feature branch head, recent commit history, project docs, source tree, app/Gradle configuration, manifest, SDK/toolchain and test tree. No prior audit workspace. Snapshot 54071e2.

## ARCH-001
Inspected MainActivity, PlaybackService, PlayerController, AppNavGraph, playlist ViewModel/DAO and app settings. Found Activity-owned controller with separate service-owned player; requires lifecycle/reconnect verification, not a confirmed defect. Playlist DAO reorder does not enforce full permutation input.

## PERF-001
Inspected StorageScanner, MediaLibraryRepository, NativeMediaMuxer and project cache notes. Recursive full-tree scan/materialized collection risk; no runtime measurements. IO dispatcher, scan mutex, and metadata finally-release are positive controls.

## SEC-001
Inspected manifest, PermissionGate, storage scanner, backup XML, app settings and download retry preferences. MANAGE_EXTERNAL_STORAGE distribution risk; backup policy not explicit. No hardcoded secrets observed in reviewed high-risk paths; not a full repository secret scan.

## OSWEB-001
Researched official Android docs for targetSdk 36 impact: Android 15+ dataSync foreground-service limit; Android 16 job quotas; UIDT alternative; Google Play all-files access declaration/policy. Also checked Auto Backup and API 37 background-audio future watchlist.

## CHAOS-001
Traced direct-to-final file transfer and adaptive temp/mux flow. Direct final path can survive cancellation/failure. Identified partial media permission reconciliation question: inaccessible audio/video type might be treated as stale globally.

## DATA-001
Inspected Room schema/DAOs, media reconciliation, download repository/worker, muxer and retry tests. Room version 1/exportSchema false; playlist reorder invariants weakly enforced. No migration/integration tests found.

## QA-001
Test tree inventory: DownloadRetrySelectorTest, SongsMediaFilterTest, VideosSortTest, ExampleUnitTest, ExampleInstrumentedTest. No .github workflow tree was found; commit statuses and commit-associated workflow runs returned empty. Tests were not run.

## CRITIC-001
Reviewed all findings for call-path reachability, evidence strength, conditional distribution/API impact, remediation effort and overengineering. Retain basic architecture. Separate confirmed config defects from platform risks and unverified hypotheses. DATA-003 explicitly provisional.
