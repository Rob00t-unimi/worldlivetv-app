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
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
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
import com.wltv.tif.sync.LocalDataCache
import com.wltv.tif.sync.LogoCache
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
    TV_GUIDE
}

class MainActivity : ComponentActivity() {

    private var player: ExoPlayer? = null
    private var showMenuOverlay by mutableStateOf(true)
    private var showOsd by mutableStateOf(false)
    private var hasActiveVideo by mutableStateOf(false)
    private var isBuffering by mutableStateOf(false)
    private var currentPlayingIndex by mutableIntStateOf(-1)
    private var zapSignal by mutableIntStateOf(0)
    private var osdProgramOffset by mutableIntStateOf(0)
    private var modalOpen by mutableStateOf(false)
    private var movingActive by mutableStateOf(false)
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
                    osdProgramOffset = osdProgramOffset,
                    onModalStateChanged = { modalOpen = it },
                    onMovingStateChanged = { movingActive = it },
                    onSetBuffering = { isBuffering = it },
                    onVideoStarted = { idx ->
                        currentPlayingIndex = idx
                        osdProgramOffset = 0
                        hasActiveVideo = true
                        showMenuOverlay = false
                        revealOsdTemporarily()
                    }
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

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN && !showMenuOverlay && hasActiveVideo) {
            if (event.keyCode == KeyEvent.KEYCODE_MENU ||
                event.keyCode == KeyEvent.KEYCODE_TV_CONTENTS_MENU ||
                event.keyCode == KeyEvent.KEYCODE_MEDIA_TOP_MENU ||
                event.keyCode == KeyEvent.KEYCODE_BACK
            ) {
                showMenuOverlay = true
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (!showMenuOverlay && hasActiveVideo) {
            when (keyCode) {
                // Up increases channel number (+1), Down decreases channel number (-1)
                KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_CHANNEL_UP -> {
                    zapSignal += 1
                    revealOsdTemporarily()
                    return true
                }
                KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_CHANNEL_DOWN -> {
                    zapSignal -= 1
                    revealOsdTemporarily()
                    return true
                }
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_INFO -> {
                    if (showOsd) showOsd = false else revealOsdTemporarily()
                    return true
                }
                KeyEvent.KEYCODE_DPAD_RIGHT -> {
                    osdProgramOffset += 1
                    revealOsdTemporarily()
                    return true
                }
                KeyEvent.KEYCODE_DPAD_LEFT -> {
                    if (osdProgramOffset > 0) {
                        osdProgramOffset -= 1
                        revealOsdTemporarily()
                    }
                    return true
                }
                KeyEvent.KEYCODE_MENU -> {
                    showMenuOverlay = true
                    return true
                }
            }
        } else if (showMenuOverlay && hasActiveVideo && !modalOpen && !movingActive && keyCode == KeyEvent.KEYCODE_BACK) {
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
    osdProgramOffset: Int,
    onModalStateChanged: (Boolean) -> Unit,
    onMovingStateChanged: (Boolean) -> Unit,
    onSetBuffering: (Boolean) -> Unit,
    onVideoStarted: (Int) -> Unit
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val tvGuideListState = rememberLazyListState()
    val imageLoader = remember { LogoCache.getLoader(context) }

    var allRemoteLists by remember { mutableStateOf<List<WltvList>>(emptyList()) }
    var enabledListIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var unifiedChannels by remember { mutableStateOf<List<UnifiedChannel>>(emptyList()) }
    var epgIcons by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var epgPrograms by remember { mutableStateOf<Map<String, List<EpgProgram>>>(emptyMap()) }
    var favorites by remember { mutableStateOf(FavoritesStore.getFavorites(context)) }
    var navMode by remember { mutableStateOf(NavMode.ALL_LISTS) }
    var activeListId by remember { mutableStateOf("") }
    var searchQuery by remember { mutableStateOf("") }

    // Long-press OK reorder state
    var movingListId by remember { mutableStateOf<String?>(null) }
    var movingChannelKey by remember { mutableStateOf<String?>(null) }

    // Modals
    var detailChannel by remember { mutableStateOf<WltvChannel?>(null) }
    var showSettingsModal by remember { mutableStateOf(false) }
    var autoHideBroken by remember { mutableStateOf(OrderStore.isAutoHideBrokenEnabled(context)) }

    var isLoading by remember { mutableStateOf(true) }
    var statusLabel by remember { mutableStateOf("Loading WorldLiveTV...") }
    var tuneJob by remember { mutableStateOf<Job?>(null) }
    var scheduledSwitchJob by remember { mutableStateOf<Job?>(null) }
    var autoPlayedInitial by remember { mutableStateOf(false) }
    var lastHandledZap by remember { mutableIntStateOf(0) }

    val visibleLists = remember(allRemoteLists, enabledListIds) {
        allRemoteLists.filter { enabledListIds.contains(it.id) }
    }

    val activeUnifiedChannels = remember(unifiedChannels, enabledListIds) {
        unifiedChannels.filter { enabledListIds.contains(it.listId) }
    }

    LaunchedEffect(detailChannel, showSettingsModal) {
        onModalStateChanged(detailChannel != null || showSettingsModal)
    }

    LaunchedEffect(movingListId, movingChannelKey) {
        onMovingStateChanged(movingListId != null || movingChannelKey != null)
    }

    fun markChannelDead(ch: WltvChannel) {
        if (!autoHideBroken) return
        val key = ChannelBlacklist.keyFor(ch.broadcaster, ch.channel, ch.channelId)
        ChannelBlacklist.hide(context, key)
        unifiedChannels = unifiedChannels.filterNot {
            ChannelBlacklist.keyFor(it.channel.broadcaster, it.channel.channel, it.channel.channelId) == key
        }
    }

    @OptIn(UnstableApi::class)
    fun playChannelAt(index: Int) {
        if (activeUnifiedChannels.isEmpty()) return
        val safeIdx = ((index % activeUnifiedChannels.size) + activeUnifiedChannels.size) % activeUnifiedChannels.size
        val target = activeUnifiedChannels[safeIdx].channel
        OrderStore.saveLastChannelKey(context, FavoritesStore.keyFor(target))
        searchQuery = "" // Auto-clear search after selecting a channel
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

    LaunchedEffect(player) {
        player.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                onSetBuffering(playbackState == Player.STATE_BUFFERING)
            }

            override fun onPlayerError(error: PlaybackException) {
                onSetBuffering(false)
                activeUnifiedChannels.getOrNull(currentPlayingIndex)?.channel?.let { broken ->
                    markChannelDead(broken)
                    Toast.makeText(context, "Removed broken channel: ${broken.name}", Toast.LENGTH_SHORT).show()
                }
            }
        })
    }

    fun scheduleAutoSwitch(ch: WltvChannel, prog: EpgProgram) {
        val delayMs = prog.startMs - System.currentTimeMillis()
        if (delayMs <= 0L) {
            val idx = activeUnifiedChannels.indexOfFirst {
                FavoritesStore.keyFor(it.channel) == FavoritesStore.keyFor(ch)
            }
            if (idx >= 0) playChannelAt(idx)
            return
        }
        scheduledSwitchJob?.cancel()
        scheduledSwitchJob = scope.launch {
            delay(delayMs)
            val idx = activeUnifiedChannels.indexOfFirst {
                FavoritesStore.keyFor(it.channel) == FavoritesStore.keyFor(ch)
            }
            if (idx >= 0) {
                Toast.makeText(context, "Auto-switching to ${ch.name}", Toast.LENGTH_SHORT).show()
                playChannelAt(idx)
            }
        }
        Toast.makeText(
            context,
            "Auto-switch scheduled: ${ch.name} at ${formatTime(prog.startMs)}",
            Toast.LENGTH_LONG
        ).show()
    }

    LaunchedEffect(zapSignal) {
        if (zapSignal != lastHandledZap && activeUnifiedChannels.isNotEmpty()) {
            val delta = zapSignal - lastHandledZap
            lastHandledZap = zapSignal
            playChannelAt(currentPlayingIndex + delta)
        }
    }

    // Initial load: show disk cache IMMEDIATELY (<0.1s), then refresh in background
    LaunchedEffect(Unit) {
        val cachedLists = LocalDataCache.loadLists(context)
        val cachedChannels = LocalDataCache.loadChannels(context)
        val cachedEpg = LocalDataCache.loadEpg(context)

        if (cachedLists.isNotEmpty()) {
            val orderedCachedLists = OrderStore.applyListOrder(context, cachedLists)
            allRemoteLists = orderedCachedLists
            enabledListIds = OrderStore.getEnabledListIds(context, orderedCachedLists)
            activeListId = orderedCachedLists.firstOrNull { enabledListIds.contains(it.id) }?.id.orEmpty()
        }
        if (cachedChannels.isNotEmpty()) {
            val filtered = cachedChannels.filterNot {
                ChannelBlacklist.isHidden(context, ChannelBlacklist.keyFor(it.channel.broadcaster, it.channel.channel, it.channel.channelId))
            }
            unifiedChannels = filtered
            isLoading = false
            statusLabel = "All Channels (${filtered.count { enabledListIds.contains(it.listId) }})"
        }
        if (cachedEpg != null) {
            epgIcons = cachedEpg.icons
            epgPrograms = cachedEpg.programs
        }

        scope.launch { runCatching { WltvBridge.checkHotfix(context) } }

        runCatching {
            val rawLists = WltvBridge.getRemoteLists(context)
            LocalDataCache.saveLists(context, rawLists)
            val orderedLists = OrderStore.applyListOrder(context, rawLists)
            allRemoteLists = orderedLists
            enabledListIds = OrderStore.getEnabledListIds(context, orderedLists)
            if (activeListId.isBlank()) {
                activeListId = orderedLists.firstOrNull { enabledListIds.contains(it.id) }?.id.orEmpty()
            }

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

            val orderedChannels = OrderStore.applyChannelOrder(context, combined.map { it.channel })
            val byKey = combined.associateBy { FavoritesStore.keyFor(it.channel) }
            val finalUnified = orderedChannels.mapNotNull { byKey[FavoritesStore.keyFor(it)] }

            unifiedChannels = finalUnified
            LocalDataCache.saveChannels(context, finalUnified)
            isLoading = false
            statusLabel = "All Channels (${finalUnified.count { enabledListIds.contains(it.listId) }})"

            val tvgIds = finalUnified.mapNotNull { it.channel.tvgId.takeIf(String::isNotBlank) }.distinct()
            if (tvgIds.isNotEmpty()) {
                val bundle = runCatching { WltvBridge.fetchEpgData(context, tvgIds, 50) }.getOrNull()
                if (bundle != null) {
                    epgIcons = bundle.icons
                    epgPrograms = bundle.programs
                    LocalDataCache.saveEpg(context, bundle)
                }
            }
        }.onFailure {
            isLoading = false
            if (unifiedChannels.isEmpty()) {
                statusLabel = "Error loading lists: ${it.message}"
            }
        }
    }

    // Auto-start on last watched channel once activeUnifiedChannels is composed
    LaunchedEffect(activeUnifiedChannels) {
        if (!autoPlayedInitial && activeUnifiedChannels.isNotEmpty()) {
            val lastKey = OrderStore.getLastChannelKey(context)
            if (!lastKey.isNullOrBlank()) {
                val idx = activeUnifiedChannels.indexOfFirst { FavoritesStore.keyFor(it.channel) == lastKey }
                if (idx >= 0) {
                    autoPlayedInitial = true
                    playChannelAt(idx)
                }
            }
        }
    }

    // Background channel cleaner: tests channels in throttled batches and removes dead ones
    LaunchedEffect(isLoading, autoHideBroken) {
        if (!isLoading && autoHideBroken && activeUnifiedChannels.isNotEmpty()) {
            val snapshot = activeUnifiedChannels.toList()
            for (batch in snapshot.chunked(4)) {
                if (!autoHideBroken) break
                val deadKeys = coroutineScope {
                    batch.map { item ->
                        async {
                            val ok = WltvBridge.checkChannelAlive(context, item.channel)
                            if (!ok) ChannelBlacklist.keyFor(item.channel.broadcaster, item.channel.channel, item.channel.channelId) else null
                        }
                    }.awaitAll().filterNotNull()
                }
                if (deadKeys.isNotEmpty()) {
                    for (k in deadKeys) ChannelBlacklist.hide(context, k)
                    val deadSet = deadKeys.toSet()
                    unifiedChannels = unifiedChannels.filterNot {
                        ChannelBlacklist.keyFor(it.channel.broadcaster, it.channel.channel, it.channel.channelId) in deadSet
                    }
                }
                delay(250)
            }
        }
    }

    // Build UI rows respecting enabled lists + search filter
    val uiRows = remember(activeUnifiedChannels, navMode, favorites, searchQuery, epgPrograms) {
        val q = searchQuery.trim().lowercase()
        when (navMode) {
            NavMode.ALL_LISTS -> {
                val rows = ArrayList<UiRow>()
                val filtered = if (q.isEmpty()) {
                    activeUnifiedChannels.withIndex().toList()
                } else {
                    activeUnifiedChannels.withIndex().filter {
                        it.value.channel.name.lowercase().contains(q) ||
                            it.value.channel.group.lowercase().contains(q) ||
                            it.value.listName.lowercase().contains(q)
                    }
                }
                val grouped = filtered.groupBy { it.value.listId }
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
                favorites
                    .filter { fav ->
                        !ChannelBlacklist.isHidden(context, ChannelBlacklist.keyFor(fav.broadcaster, fav.channel, fav.channelId))
                    }
                    .filter {
                        q.isEmpty() ||
                            it.name.lowercase().contains(q) ||
                            it.group.lowercase().contains(q)
                    }
                    .mapIndexed { idx, fav ->
                        val globalIdx = activeUnifiedChannels.indexOfFirst {
                            FavoritesStore.keyFor(it.channel) == FavoritesStore.keyFor(fav)
                        }.takeIf { it >= 0 } ?: idx
                        UiRow.ChannelItem(UnifiedChannel("fav", "Favorites", fav), globalIdx)
                    }
            }
            NavMode.TV_GUIDE -> {
                activeUnifiedChannels.withIndex()
                    .filter { epgPrograms[it.value.channel.tvgId]?.isNotEmpty() == true }
                    .filter {
                        q.isEmpty() ||
                            it.value.channel.name.lowercase().contains(q) ||
                            it.value.listName.lowercase().contains(q)
                    }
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
        // LAYER 1: Fullscreen Live Video Player (keepScreenOn enabled)
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    keepScreenOn = true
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
        val playingItem = activeUnifiedChannels.getOrNull(currentPlayingIndex)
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
                val currentIdx = progs.indexOfFirst { nowMs in it.startMs..it.stopMs }.let { if (it >= 0) it else 0 }
                val targetIdx = (currentIdx + osdProgramOffset).coerceIn(0, (progs.size - 1).coerceAtLeast(0))
                val displayedProg = progs.getOrNull(targetIdx)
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
                            model = LogoCache.lowResRequest(context, logo),
                            imageLoader = imageLoader,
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
                            text = "${if (ch.tvgChNo.isNotBlank()) "${ch.tvgChNo} • " else ""}${ch.name}",
                            color = Color.White,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (displayedProg != null && displayedProg.title.isNotBlank()) {
                            Text(
                                text = displayedProg.title,
                                color = Color(0xFF4FC3F7),
                                fontSize = 15.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            ProgramTimeProgressRow(displayedProg, nowMs)
                            val cleanDesc = cleanEpgDesc(displayedProg.desc)
                            if (cleanDesc.isNotBlank()) {
                                Text(
                                    text = cleanDesc,
                                    color = Color(0xFFC9D1D9),
                                    fontSize = 13.sp,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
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

        // LAYER 2: Semi-transparent TV Menu Overlay (video keeps playing underneath)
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
                    .onPreviewKeyEvent { ev ->
                        if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false

                        // Intercept D-pad when moving a list via long-press OK
                        val mListId = movingListId
                        if (mListId != null) {
                            val idx = allRemoteLists.indexOfFirst { it.id == mListId }
                            when (ev.key) {
                                Key.DirectionUp -> {
                                    if (idx > 0) {
                                        val mutable = allRemoteLists.toMutableList()
                                        mutable.add(idx - 1, mutable.removeAt(idx))
                                        allRemoteLists = mutable
                                        OrderStore.saveListOrder(context, mutable)
                                    }
                                    return@onPreviewKeyEvent true
                                }
                                Key.DirectionDown -> {
                                    if (idx in 0 until allRemoteLists.lastIndex) {
                                        val mutable = allRemoteLists.toMutableList()
                                        mutable.add(idx + 1, mutable.removeAt(idx))
                                        allRemoteLists = mutable
                                        OrderStore.saveListOrder(context, mutable)
                                    }
                                    return@onPreviewKeyEvent true
                                }
                                Key.DirectionCenter, Key.Enter, Key.Back -> {
                                    movingListId = null
                                    return@onPreviewKeyEvent true
                                }
                                else -> return@onPreviewKeyEvent true
                            }
                        }

                        // Intercept D-pad when moving a channel via long-press OK
                        val mChKey = movingChannelKey
                        if (mChKey != null) {
                            val idx = unifiedChannels.indexOfFirst {
                                FavoritesStore.keyFor(it.channel) == mChKey
                            }
                            when (ev.key) {
                                Key.DirectionUp -> {
                                    if (idx > 0) {
                                        val mutable = unifiedChannels.toMutableList()
                                        mutable.add(idx - 1, mutable.removeAt(idx))
                                        unifiedChannels = mutable
                                        OrderStore.saveChannelOrder(context, mutable.map { it.channel })
                                    }
                                    return@onPreviewKeyEvent true
                                }
                                Key.DirectionDown -> {
                                    if (idx in 0 until unifiedChannels.lastIndex) {
                                        val mutable = unifiedChannels.toMutableList()
                                        mutable.add(idx + 1, mutable.removeAt(idx))
                                        unifiedChannels = mutable
                                        OrderStore.saveChannelOrder(context, mutable.map { it.channel })
                                    }
                                    return@onPreviewKeyEvent true
                                }
                                Key.DirectionCenter, Key.Enter, Key.Back -> {
                                    movingChannelKey = null
                                    return@onPreviewKeyEvent true
                                }
                                else -> return@onPreviewKeyEvent true
                            }
                        }
                        false
                    }
            ) {
                // LEFT SIDEBAR
                Column(
                    modifier = Modifier
                        .width(260.dp)
                        .fillMaxHeight()
                        .padding(end = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "WorldLiveTV",
                        color = Color(0xFF4FC3F7),
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                    )

                    // Visually distinct Favorites & TV Guide quick-pills
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SpecialFeaturePill(
                            label = "Favorites",
                            sub = "${favorites.size}",
                            icon = Icons.Default.Star,
                            accent = Color(0xFFFFD54F),
                            selected = navMode == NavMode.FAVORITES,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                favorites = FavoritesStore.getFavorites(context)
                                navMode = NavMode.FAVORITES
                                statusLabel = "Favorites (${favorites.size})"
                            }
                        )
                        SpecialFeaturePill(
                            label = if (navMode == NavMode.TV_GUIDE) "Channels List" else "TV Guide",
                            sub = if (navMode == NavMode.TV_GUIDE) "List" else "EPG",
                            icon = if (navMode == NavMode.TV_GUIDE) Icons.Default.LiveTv else Icons.Default.CalendarMonth,
                            accent = Color(0xFF81C784),
                            selected = navMode == NavMode.TV_GUIDE,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                if (navMode == NavMode.TV_GUIDE) {
                                    navMode = NavMode.ALL_LISTS
                                    statusLabel = "All Channels (${activeUnifiedChannels.size})"
                                } else {
                                    navMode = NavMode.TV_GUIDE
                                    statusLabel = "TV Guide (EPG)"
                                }
                            }
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(Color(0xFF2B313B))
                    )

                    if (movingListId != null || movingChannelKey != null) {
                        Text(
                            text = "Move mode: UP/DOWN to move, OK to lock",
                            color = Color(0xFFFFB74D),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }

                    // LISTS WITH NAME + REAL/FALLBACK LOGO (long-press OK to reorder)
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        itemsIndexed(visibleLists) { _, list ->
                            val (icon, color) = listBadgeFor(list.id)
                            val logoUrl = LogoCache.listLogoUrl(list.id, list.name)
                            val isMoving = movingListId == list.id
                            SidebarListItem(
                                label = list.name,
                                logoUrl = logoUrl,
                                fallbackIcon = icon,
                                badgeColor = color,
                                imageLoader = imageLoader,
                                selected = navMode == NavMode.ALL_LISTS && activeListId == list.id,
                                isMoving = isMoving,
                                onClick = {
                                    activeListId = list.id
                                    if (navMode == NavMode.FAVORITES) {
                                        navMode = NavMode.ALL_LISTS
                                    }
                                    if (navMode == NavMode.TV_GUIDE) {
                                        val guideRows = uiRows.filterIsInstance<UiRow.ChannelItem>()
                                        val targetIdx = guideRows.indexOfFirst { it.item.listId == list.id }
                                        if (targetIdx >= 0) {
                                            scope.launch { tvGuideListState.scrollToItem(targetIdx) }
                                        }
                                    } else {
                                        statusLabel = "All Channels (${activeUnifiedChannels.size})"
                                        val sepIdx = uiRows.indexOfFirst {
                                            it is UiRow.Separator && it.listId == list.id
                                        }
                                        if (sepIdx >= 0) {
                                            scope.launch { listState.scrollToItem(sepIdx) }
                                        }
                                    }
                                },
                                onLongClick = {
                                    movingChannelKey = null
                                    movingListId = list.id
                                }
                            )
                        }
                    }

                    // Settings button to toggle visible lists
                    SidebarListItem(
                        label = "Settings (Lists)",
                        logoUrl = null,
                        fallbackIcon = Icons.Default.Settings,
                        badgeColor = Color(0xFF9BA3AF),
                        imageLoader = imageLoader,
                        selected = false,
                        isMoving = false,
                        onClick = { showSettingsModal = true },
                        onLongClick = {}
                    )
                }

                // RIGHT CONTENT AREA (with Search Channel bar at the top)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = statusLabel,
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Search channel", color = Color.Gray, fontSize = 13.sp) },
                            leadingIcon = {
                                Icon(
                                    Icons.Default.Search,
                                    contentDescription = null,
                                    tint = Color(0xFF4FC3F7),
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = Color(0xFF4FC3F7),
                                unfocusedBorderColor = Color(0xFF30363D),
                                focusedContainerColor = Color(0xCC161B22),
                                unfocusedContainerColor = Color(0xCC161B22)
                            ),
                            modifier = Modifier
                                .width(260.dp)
                                .onPreviewKeyEvent { ev ->
                                    if (ev.type == KeyEventType.KeyDown) {
                                        when (ev.key) {
                                            Key.DirectionDown -> {
                                                focusManager.moveFocus(FocusDirection.Down)
                                                return@onPreviewKeyEvent true
                                            }
                                            Key.DirectionLeft -> {
                                                focusManager.moveFocus(FocusDirection.Left)
                                                return@onPreviewKeyEvent true
                                            }
                                            Key.Back -> {
                                                focusManager.moveFocus(FocusDirection.Down)
                                                return@onPreviewKeyEvent true
                                            }
                                            else -> {}
                                        }
                                    }
                                    false
                                }
                        )
                    }

                    if (isLoading) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = Color(0xFF4FC3F7))
                        }
                    } else if (navMode == NavMode.TV_GUIDE) {
                        TvGuideTimelineGrid(
                            channels = uiRows.filterIsInstance<UiRow.ChannelItem>(),
                            epgPrograms = epgPrograms,
                            listState = tvGuideListState,
                            logoFor = ::logoFor,
                            imageLoader = imageLoader,
                            onPlay = { globalIdx -> playChannelAt(globalIdx) },
                            onScheduleProgram = { ch, prog -> scheduleAutoSwitch(ch, prog) }
                        )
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
                                        val logoUrl = LogoCache.listLogoUrl(row.listId, row.title)
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(top = 12.dp, bottom = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            if (logoUrl != null) {
                                                AsyncImage(
                                                    model = LogoCache.lowResRequest(context, logoUrl),
                                                    imageLoader = imageLoader,
                                                    contentDescription = row.title,
                                                    contentScale = ContentScale.Fit,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            } else {
                                                Icon(
                                                    imageVector = icon,
                                                    contentDescription = null,
                                                    tint = color,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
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
                                        val chKey = FavoritesStore.keyFor(ch)
                                        val isFav = favorites.any { FavoritesStore.keyFor(it) == chKey }
                                        val progs = epgPrograms[ch.tvgId].orEmpty()
                                        val isMoving = movingChannelKey == chKey
                                        ChannelRowCard(
                                            channel = ch,
                                            logoUrl = logoFor(ch),
                                            imageLoader = imageLoader,
                                            programs = progs,
                                            isTvGuideMode = navMode == NavMode.TV_GUIDE,
                                            isFavorite = isFav,
                                            isMoving = isMoving,
                                            onPlay = { playChannelAt(row.globalIndex) },
                                            onLongClick = {
                                                if (navMode == NavMode.ALL_LISTS) {
                                                    movingListId = null
                                                    movingChannelKey = chKey
                                                }
                                            },
                                            onInfo = { detailChannel = ch },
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
            }
        }

        // LAYER 3A: Detailed EPG / Program Description Modal (isolated Dialog window!)
        detailChannel?.let { ch ->
            val closeFocus = remember { FocusRequester() }
            LaunchedEffect(ch) {
                runCatching { closeFocus.requestFocus() }
            }
            val progs = epgPrograms[ch.tvgId].orEmpty()
            Dialog(
                onDismissRequest = { detailChannel = null },
                properties = DialogProperties(usePlatformDefaultWidth = false)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xBB000000))
                        .padding(48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth(0.78f)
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
                                    contentColor = Color.White,
                                    focusedContentColor = Color.White
                                ),
                                border = ClickableSurfaceDefaults.border(
                                    focusedBorder = Border(BorderStroke(2.dp, Color(0xFF4FC3F7)), shape = RoundedCornerShape(8.dp))
                                ),
                                modifier = Modifier.focusRequester(closeFocus)
                            ) {
                                Text("Close", color = Color.White, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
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
                                    val isFuture = p.startMs > System.currentTimeMillis()
                                    Surface(
                                        onClick = {
                                            if (isFuture) {
                                                scheduleAutoSwitch(ch, p)
                                            }
                                        },
                                        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
                                        colors = ClickableSurfaceDefaults.colors(
                                            containerColor = Color(0xFF0E1117),
                                            focusedContainerColor = Color(0xFF212936),
                                            contentColor = Color.White,
                                            focusedContentColor = Color.White
                                        ),
                                        border = ClickableSurfaceDefaults.border(
                                            focusedBorder = Border(BorderStroke(2.dp, Color(0xFF4FC3F7)), shape = RoundedCornerShape(8.dp))
                                        ),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp)) {
                                            Text(
                                                text = "${formatTime(p.startMs)} - ${formatTime(p.stopMs)}   ${p.title}${if (isFuture) "  [OK: Auto-Switch]" else ""}",
                                                color = Color.White,
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            val cleanDesc = cleanEpgDesc(p.desc)
                                            if (cleanDesc.isNotBlank()) {
                                                Spacer(modifier = Modifier.height(4.dp))
                                                Text(
                                                    text = cleanDesc,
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

        // LAYER 3B: Settings Modal (isolated Dialog window + fixed focusedContentColor!)
        if (showSettingsModal) {
            val closeFocus = remember { FocusRequester() }
            LaunchedEffect(Unit) {
                runCatching { closeFocus.requestFocus() }
            }
            Dialog(
                onDismissRequest = { showSettingsModal = false },
                properties = DialogProperties(usePlatformDefaultWidth = false)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xBB000000))
                        .padding(48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth(0.65f)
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
                                text = "Visible Lists",
                                color = Color(0xFF4FC3F7),
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Surface(
                                onClick = { showSettingsModal = false },
                                shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
                                colors = ClickableSurfaceDefaults.colors(
                                    containerColor = Color(0xFF212936),
                                    focusedContainerColor = Color(0xFF284B6E),
                                    contentColor = Color.White,
                                    focusedContentColor = Color.White
                                ),
                                border = ClickableSurfaceDefaults.border(
                                    focusedBorder = Border(BorderStroke(2.dp, Color(0xFF4FC3F7)), shape = RoundedCornerShape(8.dp))
                                ),
                                modifier = Modifier.focusRequester(closeFocus)
                            ) {
                                Text("Done", color = Color.White, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                            }
                        }
                    Spacer(modifier = Modifier.height(12.dp))
                    Surface(
                        onClick = {
                            val next = !autoHideBroken
                            autoHideBroken = next
                            OrderStore.setAutoHideBrokenEnabled(context, next)
                        },
                        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
                        colors = ClickableSurfaceDefaults.colors(
                            containerColor = Color(0xFF0E1117),
                            focusedContainerColor = Color(0xFF212936),
                            contentColor = Color.White,
                            focusedContentColor = Color.White
                        ),
                        border = ClickableSurfaceDefaults.border(
                            focusedBorder = Border(BorderStroke(2.dp, Color(0xFF4FC3F7)), shape = RoundedCornerShape(8.dp))
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (autoHideBroken) Icons.Default.CheckBox else Icons.Default.CheckBoxOutlineBlank,
                                contentDescription = null,
                                tint = if (autoHideBroken) Color(0xFF81C784) else Color.Gray
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(text = "Auto-hide unavailable channels", color = Color.White, fontSize = 16.sp)
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    LazyColumn(
                        modifier = Modifier.height(290.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                            itemsIndexed(allRemoteLists) { _, list ->
                                val enabled = enabledListIds.contains(list.id)
                                Surface(
                                    onClick = {
                                        val next = enabledListIds.toMutableSet()
                                        if (enabled) next.remove(list.id) else next.add(list.id)
                                        enabledListIds = next
                                        OrderStore.saveEnabledListIds(context, next)
                                        statusLabel = "All Channels (${unifiedChannels.count { next.contains(it.listId) }})"
                                    },
                                    shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
                                    colors = ClickableSurfaceDefaults.colors(
                                        containerColor = Color(0xFF0E1117),
                                        focusedContainerColor = Color(0xFF212936),
                                        contentColor = Color.White,
                                        focusedContentColor = Color.White
                                    ),
                                    border = ClickableSurfaceDefaults.border(
                                        focusedBorder = Border(BorderStroke(2.dp, Color(0xFF4FC3F7)), shape = RoundedCornerShape(8.dp))
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = if (enabled) Icons.Default.CheckBox else Icons.Default.CheckBoxOutlineBlank,
                                            contentDescription = null,
                                            tint = if (enabled) Color(0xFF4FC3F7) else Color.Gray
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Text(text = list.name, color = Color.White, fontSize = 16.sp)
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

@Composable
private fun ProgramTimeProgressRow(prog: EpgProgram, nowMs: Long) {
    val duration = (prog.stopMs - prog.startMs).coerceAtLeast(1L)
    val progress = ((nowMs - prog.startMs).toFloat() / duration.toFloat()).coerceIn(0f, 1f)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = formatTime(prog.startMs),
            color = Color(0xFF8B949E),
            fontSize = 11.sp
        )
        LinearProgressIndicator(
            progress = { progress },
            color = Color(0xFF4FC3F7),
            trackColor = Color(0xFF30363D),
            modifier = Modifier
                .weight(1f)
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
        )
        Text(
            text = formatTime(prog.stopMs),
            color = Color(0xFF8B949E),
            fontSize = 11.sp
        )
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
private fun SpecialFeaturePill(
    label: String,
    sub: String,
    icon: ImageVector,
    accent: Color,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (selected) accent.copy(alpha = 0.25f) else Color(0xCC1C2430),
            focusedContainerColor = accent.copy(alpha = 0.35f),
            contentColor = Color.White
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border(BorderStroke(1.dp, accent.copy(alpha = 0.45f)), shape = RoundedCornerShape(10.dp)),
            focusedBorder = Border(BorderStroke(2.dp, accent), shape = RoundedCornerShape(10.dp))
        ),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.height(4.dp))
            Text(text = label, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(text = sub, fontSize = 10.sp, color = accent)
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun SidebarListItem(
    label: String,
    logoUrl: String?,
    fallbackIcon: ImageVector,
    badgeColor: Color,
    imageLoader: coil.ImageLoader,
    selected: Boolean,
    isMoving: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val borderColor = if (isMoving) Color(0xFFFFB74D) else Color(0xFF4FC3F7)
    Surface(
        onClick = onClick,
        onLongClick = onLongClick,
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = when {
                isMoving -> Color(0xFF4A3219)
                selected -> Color(0xFF1F3A52)
                else -> Color(0xCC161B22)
            },
            focusedContainerColor = Color(0xFF284B6E),
            contentColor = Color.White,
            focusedContentColor = Color.White
        ),
        border = ClickableSurfaceDefaults.border(
            border = if (isMoving) Border(BorderStroke(2.dp, Color(0xFFFFB74D)), shape = RoundedCornerShape(8.dp)) else Border.None,
            focusedBorder = Border(BorderStroke(2.dp, borderColor), shape = RoundedCornerShape(8.dp))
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
                if (logoUrl != null) {
                    AsyncImage(
                        model = LogoCache.lowResRequest(LocalContext.current, logoUrl),
                        imageLoader = imageLoader,
                        contentDescription = label,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(18.dp)
                    )
                } else {
                    Icon(
                        imageVector = fallbackIcon,
                        contentDescription = null,
                        tint = badgeColor,
                        modifier = Modifier.size(15.dp)
                    )
                }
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
private fun ChannelRowCard(
    channel: WltvChannel,
    logoUrl: String,
    imageLoader: coil.ImageLoader,
    programs: List<EpgProgram>,
    isTvGuideMode: Boolean,
    isFavorite: Boolean,
    isMoving: Boolean,
    onPlay: () -> Unit,
    onLongClick: () -> Unit,
    onInfo: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    val nowMs = System.currentTimeMillis()
    val currentProg = programs.firstOrNull { nowMs in it.startMs..it.stopMs } ?: programs.firstOrNull()
    val nextProg = programs.firstOrNull { it.startMs > (currentProg?.startMs ?: nowMs) }
    val borderColor = if (isMoving) Color(0xFFFFB74D) else Color(0xFF4FC3F7)

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Surface(
            onClick = onPlay,
            onLongClick = onLongClick,
            shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = if (isMoving) Color(0xFF4A3219) else Color(0xCC161B22),
                focusedContainerColor = Color(0xFF212936),
                contentColor = Color.White,
                focusedContentColor = Color.White
            ),
            border = ClickableSurfaceDefaults.border(
                border = if (isMoving) Border(BorderStroke(2.dp, Color(0xFFFFB74D)), shape = RoundedCornerShape(10.dp)) else Border.None,
                focusedBorder = Border(BorderStroke(2.dp, borderColor), shape = RoundedCornerShape(10.dp))
            ),
            modifier = Modifier.weight(1f)
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (logoUrl.isNotBlank()) {
                    AsyncImage(
                        model = LogoCache.lowResRequest(LocalContext.current, logoUrl),
                        imageLoader = imageLoader,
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
                            text = "Now: ${currentProg.title}",
                            color = Color(0xFFC9D1D9),
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        ProgramTimeProgressRow(currentProg, nowMs)
                        val cleanDesc = cleanEpgDesc(currentProg.desc)
                        if (cleanDesc.isNotBlank()) {
                            Text(
                                text = cleanDesc,
                                color = Color(0xFF9BA3AF),
                                fontSize = 12.sp,
                                maxLines = 5,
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

                if (currentProg != null && currentProg.icon.isNotBlank()) {
                    Spacer(modifier = Modifier.width(10.dp))
                    AsyncImage(
                        model = LogoCache.lowResRequest(LocalContext.current, currentProg.icon),
                        imageLoader = imageLoader,
                        contentDescription = currentProg.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(width = 64.dp, height = 84.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFF0E1117))
                    )
                }
            }
        }

        if (programs.isNotEmpty()) {
            Surface(
                onClick = onInfo,
                shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
                colors = ClickableSurfaceDefaults.colors(
                    containerColor = Color(0xCC161B22),
                    focusedContainerColor = Color(0xFF284B6E),
                    contentColor = Color.White,
                    focusedContentColor = Color.White
                ),
                border = ClickableSurfaceDefaults.border(
                    focusedBorder = Border(BorderStroke(2.dp, Color(0xFF4FC3F7)), shape = RoundedCornerShape(10.dp))
                )
            ) {
                Box(modifier = Modifier.padding(12.dp), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Info, contentDescription = "Info", modifier = Modifier.size(20.dp))
                }
            }
        }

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
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun TvGuideTimelineGrid(
    channels: List<UiRow.ChannelItem>,
    epgPrograms: Map<String, List<EpgProgram>>,
    listState: androidx.compose.foundation.lazy.LazyListState,
    logoFor: (WltvChannel) -> String,
    imageLoader: coil.ImageLoader,
    onPlay: (Int) -> Unit,
    onScheduleProgram: (WltvChannel, EpgProgram) -> Unit
) {
    val context = LocalContext.current
    val nowMs = System.currentTimeMillis()
    val halfHourMs = 30L * 60L * 1000L
    val baseSlotMs = (nowMs / halfHourMs) * halfHourMs
    val sharedHScroll = rememberScrollState()

    var focusedChannel by remember { mutableStateOf<WltvChannel?>(channels.firstOrNull()?.item?.channel) }
    var focusedProgram by remember {
        mutableStateOf(
            channels.firstOrNull()?.item?.channel?.let { epgPrograms[it.tvgId]?.firstOrNull() }
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Top Focus Banner with program poster/image, full info & progress bar
        focusedProgram?.let { fp ->
            val fCh = focusedChannel
            val posterUrl = fp.icon.ifBlank { fCh?.let { logoFor(it) }.orEmpty() }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(116.dp)
                    .padding(bottom = 10.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xDD161B22))
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (posterUrl.isNotBlank()) {
                    AsyncImage(
                        model = LogoCache.lowResRequest(context, posterUrl),
                        imageLoader = imageLoader,
                        contentDescription = fp.title,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .size(86.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF0E1117))
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${fCh?.name ?: ""}  •  ${fp.title}",
                        color = Color(0xFF4FC3F7),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    ProgramTimeProgressRow(fp, nowMs)
                    val cleanDesc = cleanEpgDesc(fp.desc)
                    if (cleanDesc.isNotBlank()) {
                        Text(
                            text = cleanDesc,
                            color = Color(0xFFC9D1D9),
                            fontSize = 12.sp,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Synchronized Time Slot Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Channel",
                color = Color(0xFF8B949E),
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.width(190.dp)
            )
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(sharedHScroll),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                for (slotIdx in 0..9) {
                    val slotStart = baseSlotMs + slotIdx * halfHourMs
                    Box(
                        modifier = Modifier
                            .width(180.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFF1F2633))
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = if (slotIdx == 0) "Now (${formatTime(slotStart)})" else formatTime(slotStart),
                            color = if (slotIdx == 0) Color(0xFF4FC3F7) else Color(0xFFC9D1D9),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Channel + synchronized horizontal EPG schedule rows
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            itemsIndexed(channels) { _, row ->
                val ch = row.item.channel
                val progs = epgPrograms[ch.tvgId].orEmpty()
                val logo = logoFor(ch)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        onClick = { onPlay(row.globalIndex) },
                        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
                        colors = ClickableSurfaceDefaults.colors(
                            containerColor = Color(0xCC161B22),
                            focusedContainerColor = Color(0xFF284B6E),
                            contentColor = Color.White,
                            focusedContentColor = Color.White
                        ),
                        border = ClickableSurfaceDefaults.border(
                            focusedBorder = Border(BorderStroke(2.dp, Color(0xFF4FC3F7)), shape = RoundedCornerShape(8.dp))
                        ),
                        modifier = Modifier
                            .width(182.dp)
                            .height(74.dp)
                            .onFocusChanged {
                                if (it.isFocused) {
                                    focusedChannel = ch
                                    focusedProgram = progs.firstOrNull { p -> nowMs in p.startMs..p.stopMs } ?: progs.firstOrNull()
                                }
                            }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (logo.isNotBlank()) {
                                AsyncImage(
                                    model = LogoCache.lowResRequest(context, logo),
                                    imageLoader = imageLoader,
                                    contentDescription = ch.name,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.size(34.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                            }
                            Text(
                                text = ch.name,
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    // Shared horizontalScroll keeps ALL channel rows aligned to the time header!
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(sharedHScroll),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        for (p in progs) {
                            val isCurrent = nowMs in p.startMs..p.stopMs
                            val durMin = ((p.stopMs - p.startMs) / 60_000L).coerceIn(20L, 180L)
                            val cardWidth = (durMin * 6f).coerceIn(180f, 540f).dp
                            Surface(
                                onClick = { onScheduleProgram(ch, p) },
                                shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
                                colors = ClickableSurfaceDefaults.colors(
                                    containerColor = if (isCurrent) Color(0xFF1F3A52) else Color(0xCC161B22),
                                    focusedContainerColor = Color(0xFF284B6E),
                                    contentColor = Color.White,
                                    focusedContentColor = Color.White
                                ),
                                border = ClickableSurfaceDefaults.border(
                                    focusedBorder = Border(BorderStroke(2.dp, Color(0xFF4FC3F7)), shape = RoundedCornerShape(8.dp))
                                ),
                                modifier = Modifier
                                    .width(cardWidth)
                                    .height(74.dp)
                                    .onFocusChanged {
                                        if (it.isFocused) {
                                            focusedChannel = ch
                                            focusedProgram = p
                                        }
                                    }
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(8.dp),
                                    verticalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "${formatTime(p.startMs)} - ${formatTime(p.stopMs)}",
                                        color = if (isCurrent) Color(0xFF4FC3F7) else Color(0xFF8B949E),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = p.title,
                                        color = Color.White,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (isCurrent) {
                                        val progFrac = ((nowMs - p.startMs).toFloat() / (p.stopMs - p.startMs).coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                                        LinearProgressIndicator(
                                            progress = { progFrac },
                                            color = Color(0xFF4FC3F7),
                                            trackColor = Color(0xFF30363D),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(3.dp)
                                        )
                                    } else {
                                        val cleanDesc = cleanEpgDesc(p.desc)
                                        if (cleanDesc.isNotBlank()) {
                                            Text(
                                                text = cleanDesc,
                                                color = Color(0xFF9BA3AF),
                                                fontSize = 11.sp,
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
            }
        }
    }
}

private fun cleanEpgDesc(desc: String): String {
    return desc.replace(Regex("(?i)\\s*[-–]?\\s*\\bepg\\s+by\\s+[^\\n\\r]*"), "").trim()
}

private fun formatTime(ms: Long): String {
    if (ms <= 0L) return "--:--"
    return SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(ms))
}
