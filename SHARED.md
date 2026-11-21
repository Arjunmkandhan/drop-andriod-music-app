# Shared Agent Coordination Board (`SHARED.md`)

> **Purpose:** Central synchronization file for concurrent AI coding agents (**Antigravity**, **Codex**, **Claude Code**) working simultaneously on `MusicPlayer2`.
> **Mandatory Rule:** Every agent MUST read this file before modifying any source file, claim a module/file lock before writing code, and update its status + handoff log upon finishing.

---

## 1. Multi-Agent Operating Protocol

1. **Check Locks First:** Never edit a file listed as `LOCKED` by another agent in Section 2.
2. **Claim Before Coding:** Before creating or editing files, add/update your row in **Section 2 (Active Module Locks)** with your agent name, target files, and timestamp.
3. **Respect Frozen Contracts:** Do not rename or alter signatures in **Section 3 (Frozen Interface Contracts)** without posting a `[BREAKING CHANGE]` notice in Section 4 and verifying no active agent is mid-implementation against that contract.
4. **Build Verification:** Before releasing a lock, verify your changes compile cleanly (`./gradlew compileDebugKotlin` or Android Studio build check) and record any new dependencies or edge cases in **Section 4**.
5. **Release Locks:** Change status from `LOCKED` to `DONE` once finished.

---

## 2. Active Module Locks

| Module / Package | Assigned Agent | Status | Locked File Paths | Last Updated |
| :--- | :--- | :--- | :--- | :--- |
| `gradle/` & `AndroidManifest.xml` | Setup / Human | `DONE` | `gradle/libs.versions.toml`, `app/build.gradle.kts`, `AndroidManifest.xml` | 2026-11-21 |
| `data/local/` (Room + Scanner) | *Unassigned* | `AVAILABLE` | `data/local/**` | — |
| `player/` (Media3 Service) | *Unassigned* | `AVAILABLE` | `player/**` | — |
| `data/youtube/` (NewPipe) | *Unassigned* | `AVAILABLE` | `data/youtube/**` | — |
| `download/` (Worker + Muxer) | *Unassigned* | `AVAILABLE` | `download/**` | — |
| `ui/songs/` & `ui/playlists/` | *Unassigned* | `AVAILABLE` | `ui/songs/**`, `ui/playlists/**` | — |
| `ui/youtube/` & `ui/components/` | *Unassigned* | `AVAILABLE` | `ui/youtube/**`, `ui/components/**` | — |
| `ui/navigation/` & `MainActivity.kt` | *Unassigned* | `AVAILABLE` | `ui/navigation/**`, `MainActivity.kt` | — |

---

## 3. Frozen Interface Contracts (Shared Across Agents)

> Agents building UI (`ui/*`) and background services (`player/*`, `download/*`) must code against these exact domain signatures so parallel branches merge cleanly.

```kotlin
package com.example.musicplayer.data.local.entity

enum class MediaType { AUDIO, VIDEO }

data class MediaItemModel(
    val id: Long,
    val filePath: String,
    val folderPath: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val dateAddedSec: Long,
    val mediaType: MediaType,
    val isYouTubeDownload: Boolean = false
)

data class PlaylistModel(
    val playlistId: Long,
    val name: String,
    val trackCount: Int,
    val createdAt: Long
)
```

```kotlin
package com.example.musicplayer.data.youtube

enum class StreamKind { MUXED_VIDEO, VIDEO_ONLY, AUDIO_ONLY }

data class YouTubeVideoItem(
    val videoId: String,
    val url: String,
    val title: String,
    val uploaderName: String,
    val durationSec: Long,
    val viewCount: Long,
    val thumbnailUrl: String
)

data class YouTubeStreamOption(
    val id: String,
    val kind: StreamKind,
    val label: String,          // e.g., "2160p (4K) MP4", "1080p MP4", "M4A 128 kbps"
    val resolution: String?,    // e.g., "2160p", "1080p", null for audio
    val bitrateKbps: Int,
    val extension: String,      // "mp4", "m4a", "webm", "opus"
    val sizeBytes: Long,
    val streamUrl: String,
    val pairedAudioUrl: String? // Non-null for adaptive >=720p video streams needing muxing
)
```

---

## 4. Agent Communication & Handoff Log

*(Append new entries at the bottom using format: `[YYYY-MM-DD HH:MM] [AGENT_NAME] [MODULE] - Message`)*

* **[2026-11-21 22:25] [SETUP] [PROJECT_INIT]** - Configured Gradle (`AGP 9.3.3`, `Kotlin 2.2.10`, `KSP 2.2.10-2.0.2`), added JitPack (`NewPipeExtractor 0.26.5`), `Media3 1.11.1`, `Room 2.8.0`, `WorkManager 2.12.0`, `Coil 3.6.3`, and declared `MANAGE_EXTERNAL_STORAGE` + `PlaybackService` + `SystemForegroundService` in `AndroidManifest.xml`. Ready for parallel Phase 1–3 implementation.