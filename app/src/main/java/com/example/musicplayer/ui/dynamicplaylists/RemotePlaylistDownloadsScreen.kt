package com.example.musicplayer.ui.dynamicplaylists

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RemotePlaylistDownloadsScreen(
    viewModel: DynamicPlaylistViewModel,
    onBack: () -> Unit,
    onPlaylistClick: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val playlists by viewModel.playlists.collectAsState()
    val jobs by viewModel.jobs.collectAsState()
    val withDownloads = playlists.filter { playlist ->
        jobs.any { it.dynamicPlaylistId == playlist.playlistId }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text("Remote playlist downloads") },
                navigationIcon = {
                    TextButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { padding ->
        if (withDownloads.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxSize().padding(padding).padding(28.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(Icons.Rounded.Download, contentDescription = null,
                    modifier = Modifier.size(44.dp), tint = MaterialTheme.colorScheme.primary)
                Text("No remote playlist downloads", style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold)
                Text("Import a remote playlist from Playlists to see its download progress here.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(withDownloads, key = { it.playlistId }) { playlist ->
                    val playlistJobs = jobs.filter { it.dynamicPlaylistId == playlist.playlistId }
                        .sortedByDescending { it.createdAt }
                    val latest = playlistJobs.first()
                    val jobItems by viewModel.observeItems(latest.jobId).collectAsState(initial = emptyList())
                    val completed = jobItems.count { it.status == com.example.musicplayer.data.local.entity.BatchJobItemStatus.SUCCEEDED }
                    val failed = jobItems.count { it.status == com.example.musicplayer.data.local.entity.BatchJobItemStatus.FAILED }
                    val active = jobItems.count {
                        it.status == com.example.musicplayer.data.local.entity.BatchJobItemStatus.MATCHING ||
                            it.status == com.example.musicplayer.data.local.entity.BatchJobItemStatus.DOWNLOADING
                    }
                    Card(
                        modifier = Modifier.fillMaxWidth().clickable { onPlaylistClick(playlist.playlistId) },
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(playlist.displayName, style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold)
                            Text(latest.status.name.lowercase().replace('_', ' '),
                                color = MaterialTheme.colorScheme.primary,
                                style = MaterialTheme.typography.labelLarge)
                            Text(latest.kind.name.lowercase().replace('_', ' '), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("$completed of ${jobItems.size} tracks downloaded • $active active • $failed failed",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("Open playlist downloads", style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
    }
}
