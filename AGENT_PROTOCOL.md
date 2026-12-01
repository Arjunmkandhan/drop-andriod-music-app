# Agent Protocol — MusicPlayer2

> **READ THIS FIRST.** Every AI agent (Antigravity, Codex, Claude Code, Gemini, etc.)
> MUST read this file before touching any source code. It tells you exactly how to
> get up to speed quickly, what to build next, and how to hand off cleanly.

---

## 1. Fast Onboarding (< 5 min read order)

Read these files IN ORDER. Stop reading a file once you have enough context:

| Order | File | What it tells you |
|-------|------|-------------------|
| 1 | `AGENT_PROTOCOL.md` ← **you are here** | How to work on this project |
| 2 | `LOGS.md` | Chronological change history — fastest way to see what's done |
| 3 | `TASKS.md` | Which tickets are TODO vs DONE — pick your next task |
| 4 | `SHARED.md` | Active module locks + frozen interface contracts |
| 5 | `CONTEXT.md` | Product spec, locked dependency versions |
| 6 | `ARCHITECTURE.md` | Full package layout + subsystem specs |

**Skip reading source files** you are not about to modify. The docs above give you
everything you need to pick up where the last agent left off.

---

## 2. Before You Write Code

```
[ ] Read LOGS.md — understand recent breaking changes
[ ] Read TASKS.md — find a TODO ticket whose dependencies are DONE
[ ] Read SHARED.md § 2 — confirm target files are not LOCKED by another agent
[ ] Claim your lock in SHARED.md § 2 (add your row with status = LOCKED)
[ ] Read ARCHITECTURE.md § for your subsystem — understand the expected shape
[ ] Read the existing files you will touch (skim, do not deep-dive others)
```

---

## 3. Coding Rules (non-negotiable)

| Rule | Detail |
|------|--------|
| **Package** | All Kotlin under `com.example.musicplayer` |
| **Threading** | I/O (File, Room, OkHttp, MediaMuxer) → `Dispatchers.IO` only |
| **UI** | Jetpack Compose + Material 3 (`MusicPlayerTheme`) |
| **Images** | `coil3.compose.AsyncImage` (Coil 3.0.4) |
| **No FFmpeg** | Use `android.media.MediaMuxer` for muxing |
| **No Kotlin Android plugin** | AGP 9.3.3 compiles Kotlin natively — do not add `org.jetbrains.kotlin.android` |
| **No kotlinOptions** | Same reason above |
| **Versions** | Never change `libs.versions.toml` without a [BREAKING CHANGE] log in both SHARED.md and LOGS.md |

---

## 4. After You Write Code

```
[ ] Run: gradlew compileDebugKotlin (or assembleDebug) — must be BUILD SUCCESSFUL
[ ] Update TASKS.md — mark your ticket DONE
[ ] Release lock in SHARED.md § 2 — change status LOCKED → DONE
[ ] Append entry to LOGS.md — use the standard format at top of that file
[ ] Append entry to SHARED.md § 4 handoff log
[ ] Create a clean local Git commit (see § 4.1 below) — never push unless asked
```

### 4.1 Version Control & Git Commit Protocol
- **Check `git status` before starting** so you never mix unrelated uncommitted work.
- **Only commit verified, compiling states** (`.\gradlew.bat compileDebugKotlin` or `assembleDebug` passing). Every commit must serve as a safe rollback point.
- **Use Conventional Commits** (`<type>(<scope>): <imperative summary>`):
  - `feat(scope):` new feature (e.g., `feat(download): add retry and delete actions`)
  - `fix(scope):` bug fix
  - `build(deps):` Gradle, SDK, or dependency changes
  - `refactor(scope):` code cleanup without behavior change
  - `docs(scope):` documentation, `LOGS.md`, `AGENT_PROTOCOL.md` updates
  - `chore(scope):` repo maintenance, `.gitignore`, tooling
- **Keep commits atomic & scoped**: commit one logical feature/fix per commit rather than bundling unrelated changes.
- **Never commit secrets or machine artifacts**: `local.properties`, `*.keystore`, `*.jks`, `.gradle/`, `build/`, `*.apk`, `.gemini/`, `.claude/`.
- **Do NOT push to any remote** unless the user explicitly asks you to push.
- **Milestone tags**: tag verified stable milestones (e.g., `v0.1.0-stable`) so the user can easily reset/checkout a known good state.

---

## 5. Token Budget Management

If you are running low on tokens during a session:

1. **Finish the current file** you are writing (do not leave partial files)
2. **Commit your LOGS.md entry** — this is the most important handoff artifact
3. **Update TASKS.md** — mark your ticket IN_PROGRESS (not DONE if unfinished) so the next agent knows exactly where to resume
4. **Write a "RESUME POINT" comment** at the top of any partially-built file:
   ```kotlin
   // RESUME POINT [AGENT: X] [DATE: YYYY-MM-DD]
   // Built up to: <what is done>
   // Next: <what still needs to be added>
   ```
5. **Update SHARED.md § 4** with a "Session ended mid-task" note

---

## 6. Current Project State (last updated: 2026-11-30)

### ✅ Done (All Planned Phases T-01..T-10 Implemented & Verified via `assembleDebug`)
- Build system (AGP 9.3.3, Kotlin 2.2.10, KSP 2.2.10-2.0.2, OkHttp 4.12.0, Compose BOM 2025.02.00)
- Room DB — entities, DAOs, AppDatabase (T-01)
- StorageScanner + MediaLibraryRepository (T-02)
- PlaybackService + PlayerController — Media3 (T-03)
- YouTube extraction — `OkHttpDownloader`, `YouTubeModels`, `YouTubeRepository` (T-04)
- Background downloads & 4K muxing — `NativeMediaMuxer`, `MediaDownloadWorker`, `DownloadRepository` (T-05)
- Core UI components — `PermissionGate`, `MediaArtwork` (12 MB LRU cache + equalizer), `MiniPlayerBar`, `FullPlayerSheet` (T-06)
- Songs & Folders UI — `SongsViewModel`, `SongsScreen` (T-07)
- Playlists & drag-reorder UI — `PlaylistViewModel`, `PlaylistsScreen`, `PlaylistDetailScreen` (T-08)
- YouTube Hub & Downloads UI — `YouTubeViewModel`, `YouTubeScreen`, `YouTubePlayerView`, `FormatSelectionSheet`, `DownloadsTab` (T-09)
- App Entry & Navigation — `MusicPlayerApplication`, `AppNavGraph`, `MainActivity` (T-10)

### ⏭️ Recommended Next Steps
- Emulator / physical-device QA: All Files Access grant flow, `.nomedia` scanning, drag-reorder persistence, live YouTube extraction & 1080p/4K `MediaMuxer` download.
- Unit & Compose UI tests (`app/src/test/` and `app/src/androidTest/`).

### ⚠️ Known Issues / Breaking Changes
- OkHttp locked at 4.12.0 (NOT 5.x) — see LOGS.md 2026-11-29 23:32 entry
- Compose BOM locked at 2025.02.00 — do not upgrade without Kotlin 2.4+
- Gradle wrapper reads from local file: `C:\Users\arjun\Downloads\gradle-9.5.0-bin.zip`
- compileSdk = 36, do NOT bump to 37 yet
- `NewPipeExtractor 0.26.5`: `Downloader` overrides `execute(Request)` (NOT `get`/`post`), and `Stream.content` + `VideoStream.getResolution()` replace deprecated `getUrl()`/`resolution` fields.

### 🗺️ Quick File Map (Zero-Discovery Reference)
- `MusicPlayerApplication.kt` → calls `YouTubeRepository.ensureNewPipeInitialized()`
- `MainActivity.kt` → constructs `AppDatabase`, repos, `PlayerController`, ViewModels; wraps `AppNavGraph` in `PermissionGate`
- `ui/components/MediaArtwork.kt` → `LocalMediaArtwork` (LRU-cached embedded art), `EqualizerIndicator`, `formatDurationMs`, `formatBytes`
- `ui/youtube/YouTubePlayerView.kt` → dedicated lifecycle-aware `ExoPlayer` using `MergingMediaSource` for adaptive HD/4K streams
- `download/DownloadRepository.kt` → attaches `title:` / `label:` WorkManager tags and persists retry payloads + dismissed IDs in `download_state_prefs` `SharedPreferences`; retry refreshes selected YouTube stream URLs so multi-format downloads remain retryable after URL expiry
- `app/src/main/res/drawable-nodpi/app_logo_art.png` → supplied launcher logo; used by adaptive Android 8+ and legacy bitmap icons

---

## 7. Dependency Quick Reference

```toml
# Key versions (gradle/libs.versions.toml)
agp            = "9.3.3"
kotlin         = "2.2.10"
ksp            = "2.2.10-2.0.2"
composeBom     = "2025.02.00"
media3         = "1.11.1"
room           = "2.8.5"
work           = "2.12.0"
coil           = "3.0.4"          # Use coil3.compose.AsyncImage
okhttp         = "4.12.0"         # NOT 5.x — requires compileSdk 37
newpipe        = "0.26.5"
navigation     = "2.9.0"
kotlinxSerialization = "1.8.1" # Align Room migration JSON/core runtime ABI
desugar        = "2.1.5"
```

---

## 8. UI Design System

The app uses a **dark-first VLC-inspired** Material 3 theme:
- Theme entry point: `ui/theme/MusicPlayerTheme` (see `ui/theme/Theme.kt`)
- Color palette: dark background, accent orange/amber for playback controls
- All screens are Compose-only — no XML layouts
- Navigation target: 6-tab `NavigationBar` (Songs | Videos | Browse | Playlists | YouTube | More); T-14 is implemented on the feature branch but awaits local build verification. MiniPlayer remains above it
- Component library lives in `ui/components/` — reuse before creating new composables


---

## 9. Shared-Project Agent Coordination (Required)

This repository is worked on by multiple independent AI agents. Keep handoffs concise and actionable:
- Read the startup docs and current `TASKS.md` ticket before exploring unrelated source.
- Work only on the ticket claimed in `SHARED.md`; respect file locks and frozen contracts.
- Use a dedicated feature/fix branch. Make one small, coherent Conventional Commit per completed phase or ticket; do not bundle unrelated work.
- Keep each intermediate commit runnable/buildable where practical. Never mark a ticket DONE without the stated verification; record unavailable build/device checks honestly.
- After each ticket, update `TASKS.md`, release/update the lock in `SHARED.md`, and append a short entry to `LOGS.md` with changed paths, behavior, validation, and the exact next ticket.
- Save durable decisions in the relevant Markdown file, not only in chat. Prefer a short source-of-truth note over duplicated long explanations.
- Do not guess at app identity, legal/company details, behavior, or test results. Verify from repository evidence or leave the detail unspecified.
- Before starting a later ticket, reread only the latest log entry, task row, relevant lock/contract, and the files named by the handoff.
