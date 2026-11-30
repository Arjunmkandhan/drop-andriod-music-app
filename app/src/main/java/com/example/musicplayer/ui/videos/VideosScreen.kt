package com.example.musicplayer.ui.videos

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.musicplayer.data.local.entity.MediaItemModel
import com.example.musicplayer.player.PlayerController
import com.example.musicplayer.ui.songs.AddToPlaylistDialog
import com.example.musicplayer.ui.songs.LibraryTracksList

@Composable
fun VideosScreen(viewModel:VideosViewModel,playerController:PlayerController,modifier:Modifier=Modifier){
    val state by viewModel.uiState.collectAsState()
    val currentPlaying by playerController.currentMediaItem.collectAsState()
    val isPlaying by playerController.isPlaying.collectAsState()
    val snackbarHostState=remember{SnackbarHostState()}
    var videoForPlaylistDialog by remember{mutableStateOf<MediaItemModel?>(null)}
    LaunchedEffect(state.statusMessage){
        val message=state.statusMessage?:return@LaunchedEffect
        snackbarHostState.showSnackbar(message);viewModel.clearStatusMessage()
    }
    Box(modifier.fillMaxSize()){
        Column(Modifier.fillMaxSize()){
            Row(Modifier.fillMaxWidth().padding(start=16.dp,end=8.dp,top=12.dp,bottom=4.dp),
                verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween){
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
                    Text("Videos",style=MaterialTheme.typography.headlineMedium,fontWeight=FontWeight.Bold)
                    Surface(shape=RoundedCornerShape(12.dp),color=MaterialTheme.colorScheme.surfaceVariant){
                        Text(state.videos.size.toString(),style=MaterialTheme.typography.labelMedium,
                            color=MaterialTheme.colorScheme.primary,modifier=Modifier.padding(horizontal=10.dp,vertical=4.dp))
                    }
                }
                IconButton(onClick=viewModel::refreshLibrary,enabled=!state.isScanning){
                    Icon(Icons.Rounded.Refresh,contentDescription="Sync video library",tint=MaterialTheme.colorScheme.primary)
                }
            }
            if(state.isScanning)LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp),color=MaterialTheme.colorScheme.primary)
            OutlinedTextField(
                value=state.searchQuery,onValueChange=viewModel::onSearchQueryChange,
                placeholder={Text("Search videos by title...")},leadingIcon={Icon(Icons.Rounded.Search,null)},
                trailingIcon={if(state.searchQuery.isNotEmpty())IconButton(onClick={ { viewModel.onSearchQueryChange("") } }){Icon(Icons.Rounded.Clear,"Clear search")}},
                singleLine=true,shape=RoundedCornerShape(16.dp),
                colors=OutlinedTextFieldDefaults.colors(
                    focusedContainerColor=MaterialTheme.colorScheme.surface,unfocusedContainerColor=MaterialTheme.colorScheme.surface,
                    focusedBorderColor=MaterialTheme.colorScheme.primary,unfocusedBorderColor=MaterialTheme.colorScheme.outline.copy(alpha=.5f)
                ),
                modifier=Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=6.dp)
            )
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                LazyRow(Modifier.weight(1f),contentPadding=PaddingValues(horizontal=16.dp,vertical=6.dp),
                    horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    items(VideoSortOrder.entries){order->
                        FilterChip(selected=state.sortOrder==order,onClick={viewModel.onSortOrderChange(order)},label={Text(order.label)},
                            colors=FilterChipDefaults.filterChipColors(selectedContainerColor=MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor=MaterialTheme.colorScheme.onPrimaryContainer))
                    }
                }
                IconButton(onClick=viewModel::toggleSortDirection,modifier=Modifier.padding(end=8.dp)){
                    Icon(if(state.sortDirection==VideoSortDirection.ASCENDING)Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward,
                        contentDescription="Sort ${state.sortDirection.toggled().label.lowercase()}",tint=MaterialTheme.colorScheme.primary)
                }
            }
            if (state.videos.isEmpty()) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text("No videos found", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Sync your library to discover local video files.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Button(onClick = viewModel::refreshLibrary, enabled = !state.isScanning) {
                        Text("Sync video library")
                    }
                }
            } else {
                LibraryTracksList(
                    tracks=state.videos,currentTrackId=currentPlaying?.id,isPlaying=isPlaying,
                    onPlay={viewModel.playVideo(it,state.videos)},onPlayNext=viewModel::playNext,
                    onAddToQueue=viewModel::addToQueue,onAddToPlaylist={videoForPlaylistDialog=it},
                    onScanRequested=viewModel::refreshLibrary
                )
            }
        }
        SnackbarHost(snackbarHostState,Modifier.align(Alignment.BottomCenter).padding(bottom=12.dp))
    }
    videoForPlaylistDialog?.let{video->
        AddToPlaylistDialog(trackTitle=video.title,playlists=state.playlists,
            onSelectPlaylist={playlist->viewModel.addToPlaylist(playlist.playlistId,playlist.name,video.id);videoForPlaylistDialog=null},
            onDismiss={videoForPlaylistDialog=null})
    }
}
