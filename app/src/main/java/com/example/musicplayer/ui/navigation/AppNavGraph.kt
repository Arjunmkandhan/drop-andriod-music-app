package com.example.musicplayer.ui.navigation

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.OndemandVideo
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.musicplayer.player.PlayerController
import com.example.musicplayer.ui.components.FullPlayerSheet
import com.example.musicplayer.ui.components.MiniPlayerBar
import com.example.musicplayer.ui.playlists.PlaylistDetailScreen
import com.example.musicplayer.ui.playlists.PlaylistViewModel
import com.example.musicplayer.ui.playlists.PlaylistsScreen
import com.example.musicplayer.ui.songs.SongsScreen
import com.example.musicplayer.ui.songs.SongsViewModel
import com.example.musicplayer.ui.youtube.YouTubeScreen
import com.example.musicplayer.ui.youtube.YouTubeViewModel

private enum class TopTab(
    val route: String,
    val label: String,
    val icon: ImageVector,
) {
    SONGS("songs", "Songs", Icons.Rounded.MusicNote),
    PLAYLISTS("playlists", "Playlists", Icons.AutoMirrored.Rounded.QueueMusic),
    YOUTUBE("youtube", "YouTube", Icons.Rounded.OndemandVideo),
}

private const val ROUTE_PLAYLIST_DETAIL = "playlist_detail/{playlistId}"

/**
 * Root Compose navigation host featuring the 3-tab bottom bar (`Songs`, `Playlists`, `YouTube`),
 * nested playlist detail route, persistent [MiniPlayerBar], and expandable [FullPlayerSheet].
 */
@Composable
fun AppNavGraph(
    songsViewModel: SongsViewModel,
    playlistViewModel: PlaylistViewModel,
    youTubeViewModel: YouTubeViewModel,
    playerController: PlayerController,
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    var showFullPlayer by remember { mutableStateOf(false) }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            Column {
                MiniPlayerBar(
                    playerController = playerController,
                    onExpand = { showFullPlayer = true },
                )
                NavigationBar(
                    containerColor = com.example.musicplayer.ui.theme.SpotifyBlack,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    tonalElevation = 0.dp,
                ) {
                    TopTab.entries.forEach { tab ->
                        val selected = currentDestination?.hierarchy?.any {
                            it.route == tab.route ||
                                (tab == TopTab.PLAYLISTS && it.route == ROUTE_PLAYLIST_DETAIL)
                        } == true

                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(tab.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                            ),
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = TopTab.SONGS.route,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            composable(TopTab.SONGS.route) {
                SongsScreen(
                    viewModel = songsViewModel,
                    playerController = playerController,
                )
            }

            composable(TopTab.PLAYLISTS.route) {
                PlaylistsScreen(
                    viewModel = playlistViewModel,
                    onPlaylistClick = { playlistId ->
                        navController.navigate("playlist_detail/$playlistId")
                    },
                )
            }

            composable(
                route = ROUTE_PLAYLIST_DETAIL,
                arguments = listOf(navArgument("playlistId") { type = NavType.LongType }),
            ) { entry ->
                val playlistId = entry.arguments?.getLong("playlistId") ?: return@composable
                PlaylistDetailScreen(
                    playlistId = playlistId,
                    viewModel = playlistViewModel,
                    onBack = { navController.popBackStack() },
                )
            }

            composable(TopTab.YOUTUBE.route) {
                YouTubeScreen(viewModel = youTubeViewModel)
            }
        }
    }

    if (showFullPlayer) {
        FullPlayerSheet(
            playerController = playerController,
            onDismiss = { showFullPlayer = false },
        )
    }
}
