package com.wltv.tif.ui

import android.content.ComponentName
import android.content.Intent
import android.media.tv.TvContract
import android.media.tv.TvInputInfo
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import androidx.tv.material3.darkColorScheme
import coil.compose.AsyncImage
import com.wltv.tif.bridge.EpgProgram
import com.wltv.tif.bridge.WltvBridge
import com.wltv.tif.bridge.WltvChannel
import com.wltv.tif.bridge.WltvList
import com.wltv.tif.sync.FavoritesStore
import com.wltv.tif.sync.PlayerSession
import com.wltv.tif.tv.WltvTvInputService
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {

    @OptIn(ExperimentalTvMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Color(0xFF4FC3F7),
                    background = Color(0xFF0E1117),
                    surface = Color(0xFF161B22)
                )
            ) {
                WltvHomeScreen()
            }
        }
    }
}

private enum class NavSection {
    FAVORITES,
    SEARCH,
    LIST
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun WltvHomeScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var lists by remember { mutableStateOf<List<WltvList>>(emptyList()) }
    var selectedSection by remember { mutableStateOf(NavSection.LIST) }
    var selectedList by remember { mutableStateOf<WltvList?>(null) }
    var channels by remember { mutableStateOf<List<WltvChannel>>(emptyList()) }
    var epgMap by remember { mutableStateOf<Map<String, List<EpgProgram>>>(emptyMap()) }
    var favorites by remember { mutableStateOf(FavoritesStore.getFavorites(context)) }
    var searchQuery by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(true) }
    var statusLabel by remember { mutableStateOf("Loading lists...") }

    fun loadChannelsForList(list: WltvList) {
        scope.launch {
            isLoading = true
            statusLabel = "Loading ${list.name}..."
            runCatching {
                val loaded = WltvBridge.fetchChannels(context, list.url)
                channels = loaded
                statusLabel = "${list.name} (${loaded.size} channels)"
                isLoading = false

                // Load EPG in background
                val tvgIds = loaded.mapNotNull { it.tvgId.takeIf(String::isNotBlank) }.distinct()
                if (tvgIds.isNotEmpty()) {
                    epgMap = runCatching { WltvBridge.fetchEpgPrograms(context, tvgIds, 3) }
                        .getOrDefault(emptyMap())
                }
            }.onFailure {
                statusLabel = "Error loading ${list.name}: ${it.message}"
                isLoading = false
            }
        }
    }

    LaunchedEffect(Unit) {
        scope.launch { runCatching { WltvBridge.checkHotfix(context) } }
        runCatching {
            val remote = WltvBridge.getRemoteLists(context)
            lists = remote
            val dtt = remote.firstOrNull { it.id == "_dtt_kodi" } ?: remote.firstOrNull()
            if (dtt != null) {
                selectedList = dtt
                selectedSection = NavSection.LIST
                loadChannelsForList(dtt)
            } else {
                isLoading = false
                statusLabel = "No lists available"
            }
        }.onFailure {
            isLoading = false
            statusLabel = "Connection error: ${it.message}"
        }
    }

    val displayedChannels = remember(selectedSection, channels, favorites, searchQuery) {
        val base = when (selectedSection) {
            NavSection.FAVORITES -> favorites
            NavSection.SEARCH -> {
                val q = searchQuery.trim().lowercase()
                if (q.isEmpty()) channels else channels.filter {
                    it.name.lowercase().contains(q) || it.group.lowercase().contains(q)
                }
            }
            NavSection.LIST -> channels
        }
        base
    }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0E1117))
            .padding(20.dp)
    ) {
        // Left Sidebar
        Column(
            modifier = Modifier
                .width(240.dp)
                .fillMaxHeight()
                .padding(end = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "WorldLiveTV",
                color = Color(0xFF4FC3F7),
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)
            )

            SidebarButton(
                label = "Favorites (${favorites.size})",
                icon = Icons.Default.Star,
                selected = selectedSection == NavSection.FAVORITES,
                onClick = {
                    favorites = FavoritesStore.getFavorites(context)
                    selectedSection = NavSection.FAVORITES
                    statusLabel = "Favorites (${favorites.size} channels)"
                }
            )

            SidebarButton(
                label = "Search",
                icon = Icons.Default.Search,
                selected = selectedSection == NavSection.SEARCH,
                onClick = {
                    selectedSection = NavSection.SEARCH
                    statusLabel = "Search in ${selectedList?.name ?: "channels"}"
                }
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(Color(0xFF2B313B))
            )

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                itemsIndexed(lists) { _, list ->
                    SidebarButton(
                        label = list.name,
                        icon = Icons.Default.LiveTv,
                        selected = selectedSection == NavSection.LIST && selectedList?.id == list.id,
                        onClick = {
                            selectedSection = NavSection.LIST
                            selectedList = list
                            loadChannelsForList(list)
                        }
                    )
                }
            }

            SidebarButton(
                label = "Sync Live Channels",
                icon = Icons.Default.Sync,
                selected = false,
                onClick = {
                    val inputId = TvContract.buildInputId(
                        ComponentName(context, WltvTvInputService::class.java)
                    )
                    context.startActivity(
                        Intent(context, SetupActivity::class.java).apply {
                            putExtra(TvInputInfo.EXTRA_INPUT_ID, inputId)
                        }
                    )
                }
            )
        }

        // Right Content Area
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = statusLabel,
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            if (selectedSection == NavSection.SEARCH) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search channel or category...", color = Color.Gray) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = Color(0xFF4FC3F7),
                        unfocusedBorderColor = Color(0xFF30363D)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp)
                )
            }

            if (isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Color(0xFF4FC3F7))
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(displayedChannels) { index, ch ->
                        val isFav = favorites.any { FavoritesStore.keyFor(it) == FavoritesStore.keyFor(ch) }
                        val programs = epgMap[ch.tvgId].orEmpty()
                        ChannelRowCard(
                            channel = ch,
                            programs = programs,
                            isFavorite = isFav,
                            onPlay = {
                                PlayerSession.channels = displayedChannels
                                PlayerSession.epgMap = epgMap
                                PlayerSession.currentIndex = index
                                context.startActivity(Intent(context, PlayerActivity::class.java))
                            },
                            onToggleFavorite = {
                                FavoritesStore.toggleFavorite(context, ch)
                                favorites = FavoritesStore.getFavorites(context)
                            }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun SidebarButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(shape = RoundedCornerShape(8.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (selected) Color(0xFF1F3A52) else Color(0xFF161B22),
            focusedContainerColor = Color(0xFF284B6E),
            contentColor = Color.White,
            focusedContentColor = Color.White
        ),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(BorderStroke(2.dp, Color(0xFF4FC3F7)), shape = RoundedCornerShape(8.dp))
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) Color(0xFF4FC3F7) else Color(0xFF9BA3AF),
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = label,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun ChannelRowCard(
    channel: WltvChannel,
    programs: List<EpgProgram>,
    isFavorite: Boolean,
    onPlay: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    val nowMs = System.currentTimeMillis()
    val currentProg = programs.firstOrNull { nowMs in it.startMs..it.stopMs } ?: programs.firstOrNull()
    val nextProg = programs.firstOrNull { it.startMs > (currentProg?.startMs ?: nowMs) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            onClick = onPlay,
            shape = ClickableSurfaceDefaults.shape(shape = RoundedCornerShape(10.dp)),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = Color(0xFF161B22),
                focusedContainerColor = Color(0xFF212936),
                contentColor = Color.White,
                focusedContentColor = Color.White
            ),
            border = ClickableSurfaceDefaults.border(
                focusedBorder = Border(BorderStroke(2.dp, Color(0xFF4FC3F7)), shape = RoundedCornerShape(10.dp))
            ),
            modifier = Modifier.weight(1f)
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (channel.tvgLogo.isNotBlank()) {
                    AsyncImage(
                        model = channel.tvgLogo,
                        contentDescription = channel.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFF0E1117))
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (channel.tvgChNo.isNotBlank()) {
                            Text(
                                text = channel.tvgChNo,
                                color = Color(0xFF4FC3F7),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(end = 8.dp)
                            )
                        }
                        Text(
                            text = channel.name,
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (channel.group.isNotBlank()) {
                            Text(
                                text = "  •  ${channel.group}",
                                color = Color(0xFF8B949E),
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (currentProg != null && currentProg.title.isNotBlank()) {
                        Text(
                            text = "Now (${formatTime(currentProg.startMs)}-${formatTime(currentProg.stopMs)}): ${currentProg.title}",
                            color = Color(0xFFC9D1D9),
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (nextProg != null && nextProg.title.isNotBlank()) {
                        Text(
                            text = "Next (${formatTime(nextProg.startMs)}): ${nextProg.title}",
                            color = Color(0xFF8B949E),
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        Surface(
            onClick = onToggleFavorite,
            shape = ClickableSurfaceDefaults.shape(shape = RoundedCornerShape(10.dp)),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = Color(0xFF161B22),
                focusedContainerColor = Color(0xFF284B6E),
                contentColor = Color.White,
                focusedContentColor = Color.White
            ),
            border = ClickableSurfaceDefaults.border(
                focusedBorder = Border(BorderStroke(2.dp, Color(0xFF4FC3F7)), shape = RoundedCornerShape(10.dp))
            )
        ) {
            Box(
                modifier = Modifier.padding(14.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isFavorite) Icons.Default.Star else Icons.Outlined.StarBorder,
                    contentDescription = "Favorite",
                    tint = if (isFavorite) Color(0xFFFFD54F) else Color(0xFF8B949E),
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

private fun formatTime(ms: Long): String {
    if (ms <= 0L) return "--:--"
    return SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(ms))
}
