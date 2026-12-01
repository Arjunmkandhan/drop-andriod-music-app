package com.example.musicplayer

import android.app.Application
import com.example.musicplayer.download.BatchJobRepository
import com.example.musicplayer.data.youtube.YouTubeRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Process-wide Application entry point.
 * Initializes NewPipe and repairs the Room-commit/WorkManager-enqueue crash window on startup.
 */
class MusicPlayerApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        YouTubeRepository.ensureNewPipeInitialized()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            runCatching { BatchJobRepository(this@MusicPlayerApplication).enqueuePendingJobs() }
        }
    }
}
