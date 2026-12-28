package com.cdgapp.plexoh.ui.screens.shorts

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.cdgapp.plexoh.data.local.WatchLaterEntity
import com.cdgapp.plexoh.data.local.YouTubeHistoryEntity
import com.cdgapp.plexoh.data.preferences.FollowedYouTubeChannel
import com.cdgapp.plexoh.ui.theme.PlexohColors

@Composable
internal fun YouTubeHubNavigationDrawerSheet(
    activeSection: YouTubeHubDrawerSection,
    followedCount: Int,
    savedCount: Int,
    historyCount: Int,
    onSelectSection: (YouTubeHubDrawerSection) -> Unit,
    onOpenSettings: () -> Unit,
    onExitHub: () -> Unit
) {
    ModalDrawerSheet(
        drawerContainerColor = Color(0xEE121212),
        drawerContentColor = Color.White,
        modifier = Modifier.widthIn(max = 300.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFAEEA00),
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = Color(0xFF08141A),
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "YouTube Hub",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Menú principal",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFAAAAAA)
                    )
                }
                IconButton(onClick = onExitHub) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Salir de YouTube Hub",
                        tint = Color(0xFFAAAAAA)
                    )
                }
            }

            HorizontalDivider(
                color = Color(0xFF282828),
                modifier = Modifier.padding(vertical = 8.dp)
            )

            val drawerItemColors = NavigationDrawerItemDefaults.colors(
                selectedContainerColor = Color(0xFFAEEA00),
                selectedIconColor = Color(0xFF08141A),
                selectedTextColor = Color(0xFF08141A),
                selectedBadgeColor = Color(0xFF08141A),
                unselectedContainerColor = Color.Transparent,
                unselectedIconColor = Color(0xFFAAAAAA),
                unselectedTextColor = Color.White,
                unselectedBadgeColor = Color(0xFFAAAAAA)
            )

            NavigationDrawerItem(
                label = { Text("Videos", fontWeight = FontWeight.Medium) },
                selected = activeSection == YouTubeHubDrawerSection.VIDEOS,
                onClick = { onSelectSection(YouTubeHubDrawerSection.VIDEOS) },
                icon = { Icon(Icons.Rounded.VideoLibrary, contentDescription = null) },
                colors = drawerItemColors
            )
            NavigationDrawerItem(
                label = { Text("Shorts", fontWeight = FontWeight.Medium) },
                selected = activeSection == YouTubeHubDrawerSection.SHORTS,
                onClick = { onSelectSection(YouTubeHubDrawerSection.SHORTS) },
                icon = { Icon(Icons.Rounded.PlayCircle, contentDescription = null) },
                colors = drawerItemColors
            )
            NavigationDrawerItem(
                label = { Text("Canales", fontWeight = FontWeight.Medium) },
                selected = activeSection == YouTubeHubDrawerSection.CHANNELS,
                onClick = { onSelectSection(YouTubeHubDrawerSection.CHANNELS) },
                icon = { Icon(Icons.Rounded.Subscriptions, contentDescription = null) },
                badge = if (followedCount > 0) {
                    { Text(followedCount.toString(), style = MaterialTheme.typography.labelSmall) }
                } else null,
                colors = drawerItemColors
            )
            NavigationDrawerItem(
                label = { Text("Guardados", fontWeight = FontWeight.Medium) },
                selected = activeSection == YouTubeHubDrawerSection.SAVED,
                onClick = { onSelectSection(YouTubeHubDrawerSection.SAVED) },
                icon = { Icon(Icons.Rounded.Bookmark, contentDescription = null) },
                badge = if (savedCount > 0) {
                    { Text(savedCount.toString(), style = MaterialTheme.typography.labelSmall) }
                } else null,
                colors = drawerItemColors
            )
            NavigationDrawerItem(
                label = { Text("Historial", fontWeight = FontWeight.Medium) },
                selected = activeSection == YouTubeHubDrawerSection.HISTORY,
                onClick = { onSelectSection(YouTubeHubDrawerSection.HISTORY) },
                icon = { Icon(Icons.Rounded.History, contentDescription = null) },
                badge = if (historyCount > 0) {
                    { Text(historyCount.toString(), style = MaterialTheme.typography.labelSmall) }
                } else null,
                colors = drawerItemColors
            )

            Spacer(modifier = Modifier.weight(1f))
            HorizontalDivider(
                color = Color(0xFF282828),
                modifier = Modifier.padding(vertical = 8.dp)
            )

            NavigationDrawerItem(
                label = { Text("Configuración", fontWeight = FontWeight.Medium) },
                selected = false,
                onClick = onOpenSettings,
                icon = { Icon(Icons.Rounded.Settings, contentDescription = null) },
                colors = drawerItemColors
            )
        }
    }
}

@Composable
internal fun YouTubeHubChannelsSectionView(
    channels: List<FollowedYouTubeChannel>,
    hasMiniPlayer: Boolean,
    onSelectChannel: (FollowedYouTubeChannel) -> Unit,
    onUnfollow: (FollowedYouTubeChannel) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().background(Color(0xFF0F0F0F)),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = if (hasMiniPlayer) 96.dp else 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "channels_header") {
            Text(
                text = "Canales seguidos (${channels.size})",
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                fontWeight = FontWeight.Bold
            )
        }
        if (channels.isEmpty()) {
            item(key = "channels_empty") {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF181818)),
                    border = BorderStroke(1.dp, Color(0xFF282828)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Aún no sigues ningún canal. Toca Seguir en cualquier Video o Short para añadirlo aquí.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFFAAAAAA),
                        modifier = Modifier.padding(18.dp)
                    )
                }
            }
        } else {
            itemsIndexed(channels, key = { idx, ch -> "${ch.url}_$idx" }) { _, channel ->
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF181818)),
                    border = BorderStroke(1.dp, Color(0xFF282828)),
                    onClick = { onSelectChannel(channel) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (!channel.avatarUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = channel.avatarUrl,
                                contentDescription = channel.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(44.dp).clip(CircleShape)
                            )
                        } else {
                            Surface(
                                shape = CircleShape,
                                color = Color(0xFFAEEA00).copy(alpha = 0.25f),
                                modifier = Modifier.size(44.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = channel.name.take(1).uppercase(),
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = channel.name,
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Ver videos del canal",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFAAAAAA)
                            )
                        }
                        IconButton(onClick = { onUnfollow(channel) }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Dejar de seguir", tint = Color(0xFFAAAAAA))
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun YouTubeHubSavedSectionView(
    items: List<WatchLaterEntity>,
    hasMiniPlayer: Boolean,
    onPlayItem: (Int) -> Unit,
    onDeleteItem: (String) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().background(Color(0xFF0F0F0F)),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = if (hasMiniPlayer) 96.dp else 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "saved_header") {
            Text(
                text = "Guardados en YouTube Hub (${items.size})",
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                fontWeight = FontWeight.Bold
            )
        }
        if (items.isEmpty()) {
            item(key = "saved_empty") {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF181818)),
                    border = BorderStroke(1.dp, Color(0xFF282828)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No tienes videos guardados todavía. Usa Guardar o la playlist en Videos y Shorts.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFFAAAAAA),
                        modifier = Modifier.padding(18.dp)
                    )
                }
            }
        } else {
            itemsIndexed(items, key = { idx, entry -> "${entry.id}_$idx" }) { index, entry ->
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF181818)),
                    border = BorderStroke(1.dp, Color(0xFF282828)),
                    onClick = { onPlayItem(index) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFF212121),
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Rounded.PlayArrow,
                                    contentDescription = "Reproducir",
                                    tint = PlexohColors.ElectricCyan
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = entry.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = listOfNotNull(
                                    entry.playlistName.takeIf { it.isNotBlank() },
                                    entry.resolution?.takeIf { it.isNotBlank() }
                                ).joinToString(" · "),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFAAAAAA),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = { onDeleteItem(entry.id) }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Eliminar", tint = Color(0xFFAAAAAA))
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun YouTubeHubHistorySectionView(
    history: List<YouTubeHistoryEntity>,
    hasMiniPlayer: Boolean,
    onPlayEntry: (YouTubeHistoryEntity) -> Unit,
    onClearHistory: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().background(Color(0xFF0F0F0F)),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = if (hasMiniPlayer) 96.dp else 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "history_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Historial (${history.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
                if (history.isNotEmpty()) {
                    TextButton(onClick = onClearHistory) {
                        Text("Limpiar todo", color = PlexohColors.ElectricCyan)
                    }
                }
            }
        }
        if (history.isEmpty()) {
            item(key = "history_empty") {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF181818)),
                    border = BorderStroke(1.dp, Color(0xFF282828)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Tu historial de YouTube Hub está vacío.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFFAAAAAA),
                        modifier = Modifier.padding(18.dp)
                    )
                }
            }
        } else {
            itemsIndexed(history, key = { idx, entry -> "${entry.sourceUrl}_$idx" }) { _, entry ->
                val durationMs = (entry.durationSeconds * 1000L).coerceAtLeast(1L)
                val progress = if (entry.durationSeconds > 0L) {
                    (entry.positionMillis.toFloat() / durationMs).coerceIn(0f, 1f)
                } else 0f
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF181818)),
                    border = BorderStroke(1.dp, Color(0xFF282828)),
                    onClick = { onPlayEntry(entry) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .width(110.dp)
                                .aspectRatio(16f / 9f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.Black)
                        ) {
                            AsyncImage(
                                model = entry.thumbnailUrl,
                                contentDescription = entry.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            if (progress > 0.02f) {
                                LinearProgressIndicator(
                                    progress = { progress },
                                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(3.dp),
                                    color = PlexohColors.ElectricCyan,
                                    trackColor = Color.Black.copy(alpha = 0.6f)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = entry.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = entry.author,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFAAAAAA),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}
