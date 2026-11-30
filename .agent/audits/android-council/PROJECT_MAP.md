# Project Map — MusicPlayer2 (Audit Snapshot)

- **Audit ID:** android-council-20261130-001
- **Repository:** Arjunmkandhan/drop-andriod-music-app
- **Branch / SHA:** feat/library-navigation-refresh-settings / 54071e2ae0e83f86bf32e7b95eb84733640e948f
- **Repository structure:** Single Android application module `:app`, Kotlin + Jetpack Compose, one Gradle root project.

## Toolchain and platform

| Setting | Value |
|---|---|
| minSdk | 26 |
| targetSdk | 36 |
| compileSdk | 36 |
| AGP | 9.3.3 |
| Gradle wrapper | 9.5.0 |
| Kotlin | 2.2.10 |
| Java source/target | 17 |
| Documented Gradle daemon JDK | 21 |
| Compose BOM | 2025.02.00 |
| Media3 | 1.11.1 |
| Room | 2.8.0 |
| WorkManager | 2.12.0 |
| Coil | 3.0.4 |
| OkHttp | 4.12.0 |
| NewPipe Extractor | 0.26.5 |

## Major paths and responsibilities

| Path | Responsibility |
|---|---|
| `app/src/main/AndroidManifest.xml` | INTERNET/network/media/storage/notification/foreground service permissions; MainActivity and PlaybackService declarations |
| `app/src/main/java/com/example/musicplayer/MainActivity.kt` | Single Activity; creates Room/repositories/controller/ViewModels; themes and permission gate |
| `MusicPlayerApplication.kt` | NewPipe initialization |
| `data/local/AppDatabase.kt` | Room database singleton, schema version 1, exportSchema false |
| `data/local/StorageScanner.kt` | Shared external storage traversal and MediaMetadataRetriever metadata extraction |
| `data/local/MediaLibraryRepository.kt` | Scanner/Room reconciliation, media flows and download registration |
| `data/local/dao/MediaDao.kt` | Media query/search/upsert/delete |
| `data/local/dao/PlaylistDao.kt` | Playlist CRUD, ordered media joins, transactions |
| `data/youtube/OkHttpDownloader.kt` | NewPipe Downloader adapter and shared OkHttpClient |
| `data/youtube/YouTubeRepository.kt` | Search/trending, stream selection and extraction |
| `download/DownloadRepository.kt` | WorkManager queue/history/retry metadata |
| `download/MediaDownloadWorker.kt` | Foreground dataSync transfer, progress and file persistence |
| `download/NativeMediaMuxer.kt` | Android MediaExtractor/MediaMuxer remuxing |
| `player/PlaybackService.kt` | MediaSessionService and ExoPlayer ownership |
| `player/PlayerController.kt` | MediaController connection, UI state flows and playback queue commands |
| `ui/navigation/AppNavGraph.kt` | Songs, Videos, Browse, Playlists, YouTube and More navigation |
| `ui/components/PermissionGate.kt` | All-files and granular media permission UX |
| `ui/settings/AppSettingsRepository.kt` | SharedPreferences-backed theme/playback defaults/startup scan setting |
| `app/src/test` | Three feature-focused JVM test classes plus generic sample test |
| `app/src/androidTest` | Generic sample context test |

## Runtime data flow

- Local scan: PermissionGate -> SongsViewModel.refreshLibrary -> MediaLibraryRepository -> StorageScanner -> Room MediaDao -> StateFlow UI projections.
- Playback: UI/ViewModels -> PlayerController -> MediaController -> PlaybackService MediaSession/ExoPlayer.
- YouTube: YouTubeViewModel -> YouTubeRepository -> NewPipe Extractor -> OkHttpDownloader.
- Download: YouTubeViewModel -> DownloadRepository -> WorkManager -> MediaDownloadWorker -> OkHttp stream copy -> optional NativeMediaMuxer -> MediaLibraryRepository -> Room.
- Playlists: Compose screens -> PlaylistViewModel -> PlaylistDao -> Room entities and cross-reference.

## Permissions and components observed

- INTERNET, ACCESS_NETWORK_STATE.
- MANAGE_EXTERNAL_STORAGE.
- READ_MEDIA_AUDIO, READ_MEDIA_VIDEO.
- READ_EXTERNAL_STORAGE up to API 32.
- POST_NOTIFICATIONS.
- FOREGROUND_SERVICE, FOREGROUND_SERVICE_MEDIA_PLAYBACK, FOREGROUND_SERVICE_DATA_SYNC.
- PlaybackService is not exported and declares mediaPlayback.
- WorkManager SystemForegroundService is merged with dataSync type.
- MainActivity is exported as launcher.
- No app-defined broadcast receiver or ContentProvider was found in inspected manifest.

## Scope and deferred areas

The audit inspected primary execution paths and release configuration. Some UI leaf composables/resources, every asset, all transitive dependency metadata, generated output, and all platform variants were not exhaustively reviewed. Dynamic runtime checks were not run. See final report for precise findings and limitations.
