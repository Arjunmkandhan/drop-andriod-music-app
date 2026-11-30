# Audit Blackboard — android-council-20261130-001

## Snapshot
- Branch: `feat/library-navigation-refresh-settings`
- SHA: `54071e2ae0e83f86bf32e7b95eb84733640e948f`
- Audit is static/read-only; no previous audit state found.
- Council ran sequentially, not as separately spawned subagents.

## Evidence and findings

### [REL-001] Wrapper path
- **Type:** FINDING
- **Severity:** Critical / **Confidence:** High
- Wrapper properties uses `file:/C:/Users/arjun/Downloads/gradle-9.5.0-bin.zip`.
- README independently documents fresh-clone failure.
- Adopt portable distribution URL and verify clean bootstrap.

### [DATA-001] Partial download artifact
- **Type:** FINDING
- **Severity:** High / **Confidence:** High
- MediaDownloadWorker passes public final destination directly into downloadToFile for audio-only and single video.
- Exceptions/cancellation are caught at worker layer; only adaptive temp files are deleted in finally.
- Use temp + validate + atomic publish.

### [OSWEB-001] New OS transfer constraints
- **Type:** EVIDENCE
- Android 15+ dataSync timeout and Android 16 foreground-started job quotas apply to targetSdk 36 usage.
- **CROSS-PING -> [CHAOS]:** Validate worker stop/retry and partial file behavior.
- **CROSS-PING -> [QA]:** Include API 35/36 interruption tests.

### [SEC-002] Broad filesystem access
- **Type:** EVIDENCE
- Manifest asks for MANAGE_EXTERNAL_STORAGE; scanner intentionally recursively enumerates shared external storage.
- Google Play requires use-case eligibility/declaration; the product's actual distribution target is unknown.
- Avoid asserting rejection; require a shipping-channel decision.

### [DATA-003] Partial permission reconciliation
- **Type:** QUESTION
- StorageAccess distinguishes audioAllowed/videoAllowed; discovered list filters by only granted type(s).
- MediaLibraryRepository compares all existing paths against discovered paths and deletes all stale paths without visible per-type scope.
- **CROSS-PING -> [CHAOS]:** Revoke video permission after video rows are indexed, retain audio permission, refresh. Do rows disappear?
- **Status:** Strongly inferred; needs exact reproduction before definitive severity.

### [QA-001] Regression net
- **Type:** FINDING
- 3 non-placeholder JVM feature test classes found; generic sample tests only elsewhere.
- No substantive targeted tests found for scan reconciliation, DB migration, Worker cancellation, muxer, Media3 lifecycle, permissions, Compose navigation.
- No workflow directory, no commit statuses, no commit-associated CI runs.

### [ARCH-001] Controller ownership
- **Type:** QUESTION
- Activity constructs/releases PlayerController; separate MediaSessionService owns player.
- This can be valid but needs recreation/pending-connection checks before refactor.

### [SEC-003] Backup rules
- **Type:** FINDING
- allowBackup=true with default/template rules; settings/retry SharedPreferences observed.
- Need explicit user-data restore policy and tests.

### [PERF-001] Scanner scale
- **Type:** FINDING
- walkTopDown().toList() plus full path map/set materialization; IO dispatcher and Mutex reduce some risks.
- Static risk only; profile before redesign.

## Critique
- Retain current single-module architecture and MediaSessionService unless measured/tested evidence says otherwise.
- Fix atomic download publishing and wrapper first.
- No builds, tests, lint, emulator or device runs were performed.
