package com.wltv.tif.ui

import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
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
import com.wltv.tif.player.ExoPlayerBuilder
import com.wltv.tif.sync.ChannelBlacklist
import com.wltv.tif.sync.FavoritesStore
import com.wltv.tif.sync.OrderStore
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class UnifiedChannel(
    val listId: String,
    val listName: String,
    val channel: WltvChannel
)

sealed class UiRow {
    data class Separator(val listId: String, val title: String, val count: Int) : UiRow()
    data class ChannelItem(val item: UnifiedChannel, val globalIndex: Int) : UiRow()
}

private enum class NavMode {
    ALL_LISTS,
    FAVORITES,
    TV_GUIDE,
    SEARCH
}

class MainActivity : ComponentActivity() {

    private var player: ExoPlayer? = null
    private var showMenuOverlay by mutableStateOf(true)
    private var showOsd by mutableStateOf(false)
    private var hasActiveVideo by mutableStateOf(false)
    private var isBuffering by mutableStateOf(false)
    private var currentPlayingIndex by mutableIntStateOf(-1)
    private var zapSignal by mutableIntStateOf(0)
    private var favToggleSignal by mutableIntStateOf(0)
    private var osdJob: Job? = null

    @OptIn(UnstableApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        player = ExoPlayerBuilder.createFastPlayer(this)

        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Color(0xFF4FC3F7),
                    background = Color(0xFF0D1117),
                    surface = Color(0xFF161B22)
                )
            ) {
                WltvUnifiedApp(
                    player = player!!,
                    showMenuOverlay = showMenuOverlay,
                    showOsd = showOsd,
                    hasActiveVideo = hasActiveVideo,
                    isBuffering = isBuffering,
                    currentPlayingIndex = currentPlayingIndex,
                    zapSignal = zapSignal,
                    favToggleSignal = favToggleSignal,
                    onSetOverlay = { showMenuOverlay = it },
                    onSetBuffering = { isBuffering = it },
                    onVideoStarted = { idx ->
                        currentPlayingIndex = idx
                        hasActiveVideo = true
                        showMenuOverlay = false
                        revealOsdTemporarily()
                    },
                    onShowOsd = { revealOsdTemporarily() }
                )
            }
        }
    }

    private fun revealOsdTemporarily() {
        showOsd = true
        osdJob?.cancel()
        osdJob = kotlinx.coroutines.MainScope().launch {
            delay(4500)
            showOsd = false
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (!showMenuOverlay && hasActiveVideo) {
            when (keyCode) {
                KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_CHANNEL_UP -> {
                    zapSignal -= 1
                    revealOsdTemporarily()
                    return true
                }
                KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_CHANNEL_DOWN -> {
                    zapSignal += 1
                    revealOsdTemporarily()
                    return true
                }
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_INFO -> {
                    if (showOsd) showOsd = false else revealOsdTemporarily()
                    return true
                }
                KeyEvent.KEYCODE_DPAD_RIGHT -> {
                    favToggleSignal += 1
                    revealOsdTemporarily()
                    return true
                }
                KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_MENU -> {
                    showMenuOverlay = true
                    return true
                }
            }
        } else if (showMenuOverlay && hasActiveVideo && keyCode == KeyEvent.KEYCODE_BACK) {
            showMenuOverlay = false
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onStop() {
        super.onStop()
        player?.pause()
    }

    override fun onDestroy() {
        osdJob?.cancel()
        player?.release()
        player = null
        super.onDestroy()
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun WltvUnifiedApp(
    player: ExoPlayer,
    showMenuOverlay: Boolean,
    showOsd: Boolean,
    hasActiveVideo: Boolean,
    isBuffering: Boolean,
    currentPlayingIndex: Int,
    zapSignal: Int,
    favToggleSignal: Int,
    onSetOverlay: (Boolean) -> Unit,
    onSetBuffering: (Boolean) -> Unit,
    onVideoStarted: (Int) -> Unit,
    onShowOsd: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var lists by remember { mutableStateOf<List<WltvList>>(emptyList()) }
    var unifiedChannels by remember { mutableStateOf<List<UnifiedChannel>>(emptyList()) }
    var epgIcons by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var epgPrograms by remember { mutableStateOf<Map<String, List<EpgProgram>>>(emptyMap()) }
    var favorites by remember { mutableStateOf(FavoritesStore.getFavorites(context)) }
    var navMode by remember { mutableStateOf(NavMode.ALL_LISTS) }
    var activeListId by remember { mutableStateOf("") }
    var searchQuery by remember { mutableStateOf("") }
    var editOrderMode by remember { mutableStateOf(false) }
    var detailChannel by remember { mutableStateOf<WltvChannel?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var statusLabel by remember { mutableStateOf("Loading WorldLiveTV...") }
    var tuneJob by remember { mutableStateOf<Job?>(null) }
    var lastHandledZap by remember { mutableIntStateOf(0) }
    var lastHandledFav by remember { mutableIntStateOf(0) }

    fun markChannelDead(ch: WltvChannel) {
        val key = ChannelBlacklist.keyFor(ch.broadcaster, ch.channel, ch.channelId)
        ChannelBlacklist.hide(context, key)
        unifiedChannels = unifiedChannels.filterNot {
            ChannelBlacklist.keyFor(it.channel.broadcaster, it.channel.channel, it.channel.channelId) == key
        }
    }

    @OptIn(UnstableApi::class)
    fun playChannelAt(index: Int) {
        if (unifiedChannels.isEmpty()) return
        val safeIdx = ((index % unifiedChannels.size) + unifiedChannels.size) % unifiedChannels.size
        val target = unifiedChannels[safeIdx].channel
        onVideoStarted(safeIdx)
        onSetBuffering(true)

        tuneJob?.cancel()
        tuneJob = scope.launch {
            val resolved = WltvBridge.resolveChannel(
                context = context,
                broadcaster = target.broadcaster,
                channel = target.channel,
                listName = target.listName,
                groupId = target.groupId,
                channelId = target.channelId
            )
            if (resolved.error.isNotBlank() || resolved.url.isBlank()) {
                onSetBuffering(false)
                markChannelDead(target)
                Toast.makeText(context, "Offline channel hidden: ${target.name}", Toast.LENGTH_SHORT).show()
                return@launch
            }
            val source = ExoPlayerBuilder.buildMediaSource(resolved)
            player.stop()
            player.setMediaSource(source)
            player.prepare()
            player.playWhenReady = true
        }
    }

    // Listen for player state & errors (auto-hide dead streams)
    LaunchedEffect(player) {
        player.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                onSetBuffering(playbackState == Player.STATE_BUFFERING)
            }

            override fun onPlayerError(error: PlaybackException) {
                onSetBuffering(false)
                unifiedChannels.getOrNull(currentPlayingIndex)?.channel?.let { broken ->
                    markChannelDead(broken)
                    Toast.makeText(context, "Removed broken channel: ${broken.name}", Toast.LENGTH_SHORT).show()
                }
            }
        })
    }

    // Handle Up/Down zap signals from Activity
    LaunchedEffect(zapSignal) {
        if (zapSignal != lastHandledZap && unifiedChannels.isNotEmpty()) {
            val delta = zapSignal - lastHandledZap
            lastHandledZap = zapSignal
            playChannelAt(currentPlayingIndex + delta)
        }
    }

    // Handle Right-button favorite toggle during playback
    LaunchedEffect(favToggleSignal) {
        if (favToggleSignal != lastHandledFav) {
            lastHandledFav = favToggleSignal
            unifiedChannels.getOrNull(currentPlayingIndex)?.channel?.let { ch ->
                FavoritesStore.toggleFavorite(context, ch)
                favorites = FavoritesStore.getFavorites(context)
            }
        }
    }

    // Initial load: hotfix + all lists + all channels + EPG icons & programs
    LaunchedEffect(Unit) {
        scope.launch { runCatching { WltvBridge.checkHotfix(context) } }

        runCatching {
            val rawLists = WltvBridge.getRemoteLists(context)
            val orderedLists = OrderStore.applyListOrder(context, rawLists)
            lists = orderedLists
            activeListId = orderedLists.firstOrNull()?.id.orEmpty()

            // Fetch all lists in parallel
            val loadedPerList = coroutineScope {
                orderedLists.map { list ->
                    async {
                        val chs = runCatching { WltvBridge.fetchChannels(context, list.url) }
                            .getOrDefault(emptyList())
                        list to chs
                    }
                }.awaitAll()
            }

            val combined = ArrayList<UnifiedChannel>()
            for ((list, chs) in loadedPerList) {
                for (ch in chs) {
                    val key = ChannelBlacklist.keyFor(ch.broadcaster, ch.channel, ch.channelId)
                    if (!ChannelBlacklist.isHidden(context, key)) {
                        combined.add(UnifiedChannel(list.id, list.name, ch))
                    }
                }
            }

            // Apply custom channel ordering if saved
            val orderedChannels = OrderStore.applyChannelOrder(context, combined.map { it.channel })
            val byKey = combined.associateBy { FavoritesStore.keyFor(it.channel) }
            val finalUnified = orderedChannels.mapNotNull { byKey[FavoritesStore.keyFor(it)] }

            unifiedChannels = finalUnified
            isLoading = false
            statusLabel = "All Channels (${finalUnified.size})"

            // Load EPG icons (fixes DTT logos!) & EPG programs
            val tvgIds = finalUnified.mapNotNull { it.channel.tvgId.takeIf(String::isNotBlank) }.distinct()
            if (tvgIds.isNotEmpty()) {
                val bundle = runCatching { WltvBridge.fetchEpgData(context, tvgIds, 8) }.getOrNull()
                if (bundle != null) {
                    epgIcons = bundle.icons
                    epgPrograms = bundle.programs
                }
            }
        }.onFailure {
            isLoading = false
            statusLabel = "Error loading lists: ${it.message}"
        }
    }

    // Build UI rows (with list separators for ALL_LISTS)
    val uiRows = remember(unifiedChannels, navMode, favorites, searchQuery) {
        when (navMode) {
            NavMode.ALL_LISTS -> {
                val rows = ArrayList<UiRow>()
                val grouped = unifiedChannels.withIndex().groupBy { it.value.listId }
                for ((listId, items) in grouped) {
                    val listName = items.firstOrNull()?.value?.listName ?: listId
                    rows.add(UiRow.Separator(listId, listName, items.size))
                    for (indexed in items) {
                        rows.add(UiRow.ChannelItem(indexed.value, indexed.index))
                    }
                }
                rows
            }
            NavMode.FAVORITES -> {
                favorites.mapIndexed { idx, fav ->
                    val globalIdx = unifiedChannels.indexOfFirst {
                        FavoritesStore.keyFor(it.channel) == FavoritesStore.keyFor(fav)
                    }.takeIf { it >= 0 } ?: idx
                    UiRow.ChannelItem(UnifiedChannel("fav", "Favorites", fav), globalIdx)
                }
            }
            NavMode.SEARCH -> {
                val q = searchQuery.trim().lowercase()
                unifiedChannels.withIndex()
                    .filter {
                        q.isEmpty() ||
                            it.value.channel.name.lowercase().contains(q) ||
                            it.value.channel.group.lowercase().contains(q) ||
                            it.value.listName.lowercase().contains(q)
                    }
                    .map { UiRow.ChannelItem(it.value, it.index) }
            }
            NavMode.TV_GUIDE -> {
                unifiedChannels.withIndex()
                    .filter { epgPrograms[it.value.channel.tvgId]?.isNotEmpty() == true }
                    .map { UiRow.ChannelItem(it.value, it.index) }
            }
        }
    }

    fun logoFor(ch: WltvChannel): String {
        return ch.tvgLogo.ifBlank { epgIcons[ch.tvgId].orEmpty() }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // LAYER 1: Fullscreen Live Video Player
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    this.player = player
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        if (isBuffering && hasActiveVideo) {
            CircularProgressIndicator(
                color = Color(0xFF4FC3F7),
                modifier = Modifier.align(Alignment.Center)
            )
        }

        // Bottom OSD when menu overlay is hidden
        val playingItem = unifiedChannels.getOrNull(currentPlayingIndex)
        AnimatedVisibility(
            visible = !showMenuOverlay && showOsd && playingItem != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(24.dp)
        ) {
            if (playingItem != null) {
                val ch = playingItem.channel
                val progs = epgPrograms[ch.tvgId].orEmpty()
                val nowMs = System.currentTimeMillis()
                val cur = progs.firstOrNull { nowMs in it.startMs..it.stopMs } ?: progs.firstOrNull()
                val isFav = favorites.any { FavoritesStore.keyFor(it) == FavoritesStore.keyFor(ch) }
                val logo = logoFor(ch)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xD912161E))
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (logo.isNotBlank()) {
                        AsyncImage(
                            model = logo,
                            contentDescription = ch.name,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .size(56.dp)
                                .clip(RoundedCornerShape(8.dp))
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${if (ch.tvgChNo.isNotBlank()) "${ch.tvgChNo} • " else ""}${ch.name} (${playingItem.listName})",
                            color = Color.White,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (cur != null && cur.title.isNotBlank()) {
                            Text(
                                text = "${formatTime(cur.startMs)}-${formatTime(cur.stopMs)}  ${cur.title}",
                                color = Color(0xFF4FC3F7),
                                fontSize = 15.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (cur.desc.isNotBlank()) {
                                Text(
                                    text = cur.desc,
                                    color = Color(0xFFC9D1D9),
                                    fontSize = 13.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Text(
                            text = "UP/DOWN: Zap All  •  BACK/LEFT: Channels  •  RIGHT: Favorite",
                            color = Color(0xFF8B949E),
                            fontSize = 11.sp,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                    Text(
                        text = if (isFav) "★" else "☆",
                        color = if (isFav) Color(0xFFFFD54F) else Color.Gray,
                        fontSize = 28.sp,
                        modifier = Modifier.padding(start = 12.dp)
                    )
                }
            }
        }

        // LAYER 2: Semi-transparent TV Menu Overlay (video keeps playing underneath!)
        AnimatedVisibility(
            visible = showMenuOverlay,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .background(if (hasActiveVideo) Color(0xC80D1117) else Color(0xFF0D1117))
                    .padding(20.dp)
            ) {
                // LEFT SIDEBAR
                Column(
                    modifier = Modifier
                        .width(260.dp)
                        .fillMaxHeight()
                        .padding(end = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF1F3A52)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.LiveTv,
                                contentDescription = null,
                                tint = Color(0xFF4FC3F7),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "WorldLiveTV",
                            color = Color(0xFF4FC3F7),
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    SidebarItem(
                        label = "Favorites (${favorites.size})",
                        icon = Icons.Default.Star,
                        badgeColor = Color(0xFFFFD54F),
                        selected = navMode == NavMode.FAVORITES,
                        onClick = {
                            favorites = FavoritesStore.getFavorites(context)
                            navMode = NavMode.FAVORITES
                            statusLabel = "Favorites (${favorites.size})"
                        }
                    )

                    SidebarItem(
                        label = "TV Guide (EPG)",
                        icon = Icons.Default.CalendarMonth,
                        badgeColor = Color(0xFF81C784),
                        selected = navMode == NavMode.TV_GUIDE,
                        onClick = {
                            navMode = NavMode.TV_GUIDE
                            statusLabel = "TV Guide (EPG)"
                        }
                    )

                    SidebarItem(
                        label = "Search All Lists",
                        icon = Icons.Default.Search,
                        badgeColor = Color(0xFF4FC3F7),
                        selected = navMode == NavMode.SEARCH,
                        onClick = {
                            navMode = NavMode.SEARCH
                            statusLabel = "Search across ${unifiedChannels.size} channels"
                        }
                    )

                    SidebarItem(
                        label = if (editOrderMode) "Done Reordering" else "Reorder Lists / Channels",
                        icon = Icons.Default.SwapVert,
                        badgeColor = if (editOrderMode) Color(0xFFFF8A65) else Color(0xFF9BA3AF),
                        selected = editOrderMode,
                        onClick = { editOrderMode = !editOrderMode }
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(Color(0xFF2B313B))
                    )

                    // LISTS WITH NAME + ICON/LOGO (acting as section jumpers into the unified list)
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        itemsIndexed(lists) { idx, list ->
                            val (icon, color) = listBadgeFor(list.id)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Box(modifier = Modifier.weight(1f)) {
                                    SidebarItem(
                                        label = list.name,
                                        icon = icon,
                                        badgeColor = color,
                                        selected = navMode == NavMode.ALL_LISTS && activeListId == list.id,
                                        onClick = {
                                            navMode = NavMode.ALL_LISTS
                                            activeListId = list.id
                                            statusLabel = "All Channels (${unifiedChannels.size})"
                                            val sepIdx = uiRows.indexOfFirst {
                                                it is UiRow.Separator && it.listId == list.id
                                            }
                                            if (sepIdx >= 0) {
                                                scope.launch { listState.scrollToItem(sepIdx) }
                                            }
                                        }
                                    )
                                }
                                if (editOrderMode) {
                                    SmallIconBtn(Icons.Default.ArrowUpward) {
                                        if (idx > 0) {
                                            val mutable = lists.toMutableList()
                                            mutable.add(idx - 1, mutable.removeAt(idx))
                                            lists = mutable
                                            OrderStore.saveListOrder(context, mutable)
                                        }
                                    }
                                    SmallIconBtn(Icons.Default.ArrowDownward) {
                                        if (idx < lists.lastIndex) {
                                            val mutable = lists.toMutableList()
                                            mutable.add(idx + 1, mutable.removeAt(idx))
                                            lists = mutable
                                            OrderStore.saveListOrder(context, mutable)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // RIGHT CONTENT AREA
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    Text(
                        text = statusLabel,
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(bottom = 10.dp)
                    )

                    if (navMode == NavMode.SEARCH) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Search across all lists...", color = Color.Gray) },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = Color(0xFF4FC3F7),
                                unfocusedBorderColor = Color(0xFF30363D)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 10.dp)
                        )
                    }

                    if (isLoading) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = Color(0xFF4FC3F7))
                        }
                    } else {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            itemsIndexed(uiRows) { _, row ->
                                when (row) {
                                    is UiRow.Separator -> {
                                        val (icon, color) = listBadgeFor(row.listId)
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(top = 12.dp, bottom = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = icon,
                                                contentDescription = null,
                                                tint = color,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = "${row.title} (${row.count})",
                                                color = color,
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(1.dp)
                                                    .background(Color(0xFF2B313B))
                                            )
                                        }
                                    }
                                    is UiRow.ChannelItem -> {
                                        val ch = row.item.channel
                                        val isFav = favorites.any { FavoritesStore.keyFor(it) == FavoritesStore.keyFor(ch) }
                                        val progs = epgPrograms[ch.tvgId].orEmpty()
                                        ChannelRowCard(
                                            channel = ch,
                                            logoUrl = logoFor(ch),
                                            programs = progs,
                                            isTvGuideMode = navMode == NavMode.TV_GUIDE,
                                            isFavorite = isFav,
                                            editOrderMode = editOrderMode && navMode == NavMode.ALL_LISTS,
                                            onPlay = { playChannelAt(row.globalIndex) },
                                            onInfo = { detailChannel = ch },
                                            onToggleFavorite = {
                                                FavoritesStore.toggleFavorite(context, ch)
                                                favorites = FavoritesStore.getFavorites(context)
                                            },
                                            onMoveUp = {
                                                val idx = row.globalIndex
                                                if (idx > 0) {
                                                    val mutable = unifiedChannels.toMutableList()
                                                    mutable.add(idx - 1, mutable.removeAt(idx))
                                                    unifiedChannels = mutable
                                                    OrderStore.saveChannelOrder(context, mutable.map { it.channel })
                                                }
                                            },
                                            onMoveDown = {
                                                val idx = row.globalIndex
                                                if (idx < unifiedChannels.lastIndex) {
                                                    val mutable = unifiedChannels.toMutableList()
                                                    mutable.add(idx + 1, mutable.removeAt(idx))
                                                    unifiedChannels = mutable
                                                    OrderStore.saveChannelOrder(context, mutable.map { it.channel })
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // LAYER 3: Detailed EPG / Program Description Modal
        detailChannel?.let { ch ->
            val progs = epgPrograms[ch.tvgId].orEmpty()
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xCC000000))
                    .padding(48.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth(0.75f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF161B22))
                        .padding(24.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${ch.name} — TV Guide",
                            color = Color(0xFF4FC3F7),
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Surface(
                            onClick = { detailChannel = null },
                            shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
                            colors = ClickableSurfaceDefaults.colors(
                                containerColor = Color(0xFF212936),
                                focusedContainerColor = Color(0xFF284B6E),
                                contentColor = Color.White
                            ),
                            border = ClickableSurfaceDefaults.border(
                                focusedBorder = Border(BorderStroke(2.dp, Color(0xFF4FC3F7)), shape = RoundedCornerShape(8.dp))
                            )
                        ) {
                            Text("Close", modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    if (progs.isEmpty()) {
                        Text("No EPG data available for this channel.", color = Color.Gray)
                    } else {
                        LazyColumn(
                            modifier = Modifier.height(340.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            itemsIndexed(progs) { _, p ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(0xFF0E1117))
                                        .padding(12.dp)
                                ) {
                                    Text(
                                        text = "${formatTime(p.startMs)} - ${formatTime(p.stopMs)}   ${p.title}",
                                        color = Color.White,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    if (p.desc.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = p.desc,
                                            color = Color(0xFFC9D1D9),
                                            fontSize = 13.sp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun listBadgeFor(listId: String): Pair<ImageVector, Color> {
    val id = listId.lowercase()
    return when {
        id == "_dtt_kodi" -> Icons.Default.Tv to Color(0xFF4FC3F7)
        id.contains("regional") -> Icons.Default.Public to Color(0xFF81C784)
        id.contains("pluto") -> Icons.Default.Movie to Color(0xFFFFD54F)
        id.contains("samsung") -> Icons.Default.LiveTv to Color(0xFF64B5F6)
        id.contains("rakuten") -> Icons.Default.Movie to Color(0xFFE57373)
        id.contains("radio") -> Icons.Default.Radio to Color(0xFFBA68C8)
        else -> Icons.Default.LiveTv to Color(0xFF90CAF9)
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun SidebarItem(
    label: String,
    icon: ImageVector,
    badgeColor: Color,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (selected) Color(0xFF1F3A52) else Color(0xCC161B22),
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
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(badgeColor.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = badgeColor,
                    modifier = Modifier.size(15.dp)
                )
            }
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
private fun SmallIconBtn(icon: ImageVector, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color(0xCC161B22),
            focusedContainerColor = Color(0xFF284B6E),
            contentColor = Color.White
        ),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(BorderStroke(2.dp, Color(0xFF4FC3F7)), shape = RoundedCornerShape(8.dp))
        )
    ) {
        Box(modifier = Modifier.padding(10.dp), contentAlignment = Alignment.Center) {
            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(16.dp))
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun ChannelRowCard(
    channel: WltvChannel,
    logoUrl: String,
    programs: List<EpgProgram>,
    isTvGuideMode: Boolean,
    isFavorite: Boolean,
    editOrderMode: Boolean,
    onPlay: () -> Unit,
    onInfo: () -> Unit,
    onToggleFavorite: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit
) {
    val nowMs = System.currentTimeMillis()
    val currentProg = programs.firstOrNull { nowMs in it.startMs..it.stopMs } ?: programs.firstOrNull()
    val nextProg = programs.firstOrNull { it.startMs > (currentProg?.startMs ?: nowMs) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Surface(
            onClick = onPlay,
            shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = Color(0xCC161B22),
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
                if (logoUrl.isNotBlank()) {
                    AsyncImage(
                        model = logoUrl,
                        contentDescription = channel.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFF0E1117))
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                } else {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFF0E1117)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Tv, contentDescription = null, tint = Color(0xFF4FC3F7))
                    }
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
                        if (currentProg.desc.isNotBlank()) {
                            Text(
                                text = currentProg.desc,
                                color = Color(0xFF9BA3AF),
                                fontSize = 12.sp,
                                maxLines = if (isTvGuideMode) 3 else 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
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

        SmallIconBtn(Icons.Default.Info, onClick = onInfo)

        Surface(
            onClick = onToggleFavorite,
            shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = Color(0xCC161B22),
                focusedContainerColor = Color(0xFF284B6E),
                contentColor = Color.White
            ),
            border = ClickableSurfaceDefaults.border(
                focusedBorder = Border(BorderStroke(2.dp, Color(0xFF4FC3F7)), shape = RoundedCornerShape(10.dp))
            )
        ) {
            Box(modifier = Modifier.padding(12.dp), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (isFavorite) Icons.Default.Star else Icons.Outlined.StarBorder,
                    contentDescription = "Favorite",
                    tint = if (isFavorite) Color(0xFFFFD54F) else Color(0xFF8B949E),
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        if (editOrderMode) {
            SmallIconBtn(Icons.Default.ArrowUpward, onClick = onMoveUp)
            SmallIconBtn(Icons.Default.ArrowDownward, onClick = onMoveDown)
        }
    }
}

private fun formatTime(ms: Long): String {
    if (ms <= 0L) return "--:--"
    return SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(ms))
}
