# Agent Operating Rules — MusicPlayer2

> **Scope:** Mandatory rules for **Antigravity**, **Claude Code**, **OpenAI Codex**, and any automated coding assistant operating in this repository.

## 1. Mandatory Startup Sequence
Before creating, editing, or deleting any file:
1. Read `AGENT_PROTOCOL.md` (agent onboarding guide, current state summary, token-budget protocol).
2. Read `LOGS.md` (chronological change log — fastest way to see recent breaking changes).
3. Read `CONTEXT.md` (product scope, target platform, locked versions).
4. Read `ARCHITECTURE.md` (package layout, layer responsibilities, data flow).
5. Read `SHARED.md` (active module locks, frozen domain models, handoff log).
6. Read `TASKS.md` (pick an `UNCLAIMED` ticket whose dependencies are `DONE`).
7. **Claim your lock** in `SHARED.md` (Section 2) before touching source code.

## 2. Build System & Toolchain Guardrails (AGP 9.3.3)
* **Do NOT add `org.jetbrains.kotlin.android` or `kotlinOptions { ... }`** to `app/build.gradle.kts`. AGP `9.3.3` compiles Kotlin `2.2.10` natively; adding legacy Kotlin plugin blocks breaks Gradle sync.
* **Do NOT change dependency versions** in `gradle/libs.versions.toml` unless fixing a verified compiler error and logging `[BREAKING CHANGE]` in `SHARED.md`.
* **Keep `app/src/main/keepRules/rules.keep` intact** whenever updating R8/ProGuard rules (`org.mozilla.javascript.**` must remain kept for `NewPipeExtractor`).
* **Do NOT introduce `ffmpeg-kit`** or native C/C++ FFmpeg binaries. Use Android's built-in `android.media.MediaExtractor` + `android.media.MediaMuxer` for lossless MP4 audio/video merging.

## 3. Kotlin, Concurrency & Android API Standards
* **Namespace:** All Kotlin packages must reside under `com.example.musicplayer`.
* **Threading:** Never perform `File.walkTopDown()`, `MediaMetadataRetriever`, Room queries, `OkHttp` network calls, or `MediaMuxer` operations on `Dispatchers.Main`. Always wrap I/O in `withContext(Dispatchers.IO)`.
* **Storage Scanning:** Handle both `Environment.isExternalStorageManager()` (`MANAGE_EXTERNAL_STORAGE` on Android 11+) and fallback `READ_MEDIA_AUDIO` / `READ_EXTERNAL_STORAGE` gracefully without crashing if permission is denied.
* **Foreground Services (Android 15/16+):**
    * `PlaybackService` (`MediaSessionService`) uses `foregroundServiceType="mediaPlayback"` and releases `ExoPlayer` + `MediaSession` in `onDestroy()`.
    * `MediaDownloadWorker` (`WorkManager`) uses `foregroundServiceType="dataSync"` via `setForeground(...)`. Never launch foreground services from `BOOT_COMPLETED`.
* **UI Stack:** Use Jetpack Compose + Material 3 (`Theme.MusicPlayer`) and Coil 3 (`coil3.compose.AsyncImage`) for album art and YouTube thumbnails.

## 4. Definition of Done & Handoff
Before marking any ticket `DONE` in `TASKS.md` and releasing your lock in `SHARED.md`:
1. Ensure zero unresolved references or syntax errors in modified files.
2. Verify compilation via `./gradlew compileDebugKotlin` (or `.\gradlew.bat assembleDebug`).
3. Append a concise summary of created/modified files and any notes to `LOGS.md` and Section 4 of `SHARED.md`.
4. Create an atomic, Conventional-Commits local Git commit (`feat(scope): ...` / `fix(scope): ...`) on the verified state so the user always has a clean rollback point. Never commit secrets, `local.properties`, or build outputs, and never push to a remote unless explicitly asked.