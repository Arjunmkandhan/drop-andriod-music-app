package com.example.musicplayer

import android.app.Application
import com.example.musicplayer.data.youtube.YouTubeRepository

/**
 * Process-wide [Application] entry point.
 * Ensures NewPipeExtractor's singleton [Downloader] is registered once before any extraction call.
 */
class MusicPlayerApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        YouTubeRepository.ensureNewPipeInitialized()
    }
}
