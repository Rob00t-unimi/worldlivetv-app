package com.wltv.tif.ui

import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.material.icons.filled.Restore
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
import androidx.compose.runtime.Immutable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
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
import com.wltv.tif.bridge.ResolvedStream
import com.wltv.tif.bridge.WltvBridge
import com.wltv.tif.bridge.WltvChannel
import com.wltv.tif.bridge.WltvList
import com.wltv.tif.player.ExoPlayerBuilder
import com.wltv.tif.player.TimeshiftManager
import com.wltv.tif.sync.ChannelBlacklist
import com.wltv.tif.sync.FavoritesStore
import com.wltv.tif.sync.HomeChannelManager
import com.wltv.tif.sync.HomeChannelMode
import com.wltv.tif.sync.LocalDataCache
import com.wltv.tif.sync.LogoCache
import com.wltv.tif.sync.OrderStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar

// Modern sleek TV Color Tokens
private val BgObsidianGlass = Color(0xE8090C10)
private val BgObsidianSolid = Color(0xFF090C10)
private val CardSurface = Color(0xCC121721)
private val CardFocused = Color(0xFF1B2A3E)
private val CardSelected = Color(0xFF162436)
private val AccentCyan = Color(0xFF38BDF8)
private val AccentGold = Color(0xFFFBBF24)
private val AccentEmerald = Color(0xFF34D399)
private val AccentOrange = Color(0xFFFB923C)
private val TextPrimary = Color(0xFFF8FAFC)
private val TextSecondary = Color(0xFFB8C4D4)
private val DividerSubtle = Color(0x28FFFFFF)

@Immutable
data class UnifiedChannel(
    val listId: String,
    val listName: String,
    val channel: WltvChannel,
    val uniqueKey: String = "${listId}|${channel.broadcaster}|${channel.channel}|${channel.channelId}"
)

@Immutable
sealed class UiRow(val stableKey: String, val contentType: Int) {
    data class Separator(val listId: String, val title: String, val count: Int) :
        UiRow("sep_$listId", 0)

    data class ChannelItem(val item: UnifiedChannel, val globalIndex: Int) :
        UiRow("ch_${item.uniqueKey}", 1)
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
    private var isPaused by mutableStateOf(false)
    private var isTimeshiftPlaying by mutableStateOf(false)
    private var currentResolvedStream: ResolvedStream? = null
    private var currentPlayingIndex by mutableIntStateOf(-1)
    private var zapSignal by mutableIntStateOf(0)
    private var osdProgramOffset by mutableIntStateOf(0)
    private var modalOpen by mutableStateOf(false)
    private var movingActive by mutableStateOf(false)
    private var pendingDeepLinkKey by mutableStateOf<String?>(null)
    private var osdJob: Job? = null

    @OptIn(UnstableApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        pendingDeepLinkKey = intent?.data?.getQueryParameter("key")

        player = ExoPlayerBuilder.createFastPlayer(this).also {
            ExoPlayerBuilder.applySubtitles(
                it,
                OrderStore.isSubtitlesEnabled(this),
                OrderStore.getSubtitleLanguage(this)
            )
        }

        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = AccentCyan,
                    background = BgObsidianSolid,
                    surface = CardSurface
                )
            ) {
                WltvUnifiedApp(
                    player = player!!,
                    showMenuOverlay = showMenuOverlay,
                    showOsd = showOsd,
                    hasActiveVideo = hasActiveVideo,
                    isBuffering = isBuffering,
                    isPaused = isPaused,
                    isTimeshiftPlaying = isTimeshiftPlaying,
                    currentPlayingIndex = currentPlayingIndex,
                    zapSignal = zapSignal,
                    osdProgramOffset = osdProgramOffset,
                    pendingDeepLinkKey = pendingDeepLinkKey,
                    onDeepLinkHandled = { pendingDeepLinkKey = null },
                    onModalStateChanged = { modalOpen = it },
                    onMovingStateChanged = { movingActive = it },
                    onSetBuffering = { isBuffering = it },
                    onSetPaused = { isPaused = it },
                    onStreamResolved = { stream ->
                        currentResolvedStream = stream
                        isTimeshiftPlaying = false
                    },
                    onVideoStarted = { idx ->
                        currentPlayingIndex = idx
                        osdProgramOffset = 0
                        isPaused = false
                        isTimeshiftPlaying = false
                        hasActiveVideo = true
                        showMenuOverlay = false
                        revealOsdTemporarily()
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val key = intent.data?.getQueryParameter("key")
        if (!key.isNullOrBlank()) {
            pendingDeepLinkKey = key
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
                KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                    val p = player
                    if (p != null) {
                        if (p.isPlaying || p.playWhenReady) {
                            pauseLiveWithTimeshift()
                        } else {
                            resumeLiveWithTimeshift()
                        }
                    }
                    return true
                }
                KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                    pauseLiveWithTimeshift()
                    return true
                }
                KeyEvent.KEYCODE_MEDIA_PLAY -> {
                    resumeLiveWithTimeshift()
                    return true
                }
                KeyEvent.KEYCODE_MEDIA_REWIND -> {
                    player?.let { p ->
                        if (p.isCurrentMediaItemSeekable) {
                            val target = (p.currentPosition - 15_000L).coerceAtLeast(0L)
                            p.seekTo(target)
                            revealOsdTemporarily()
                        }
                    }
                    return true
                }
                KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
                    player?.let { p ->
                        if (p.isCurrentMediaItemSeekable) {
                            val dur = p.duration
                            val target = if (dur > 0L) (p.currentPosition + 15_000L).coerceAtMost(dur) else p.currentPosition + 15_000L
                            p.seekTo(target)
                            revealOsdTemporarily()
                        }
                    }
                    return true
                }
                KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_BACK -> {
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

    private fun pauseLiveWithTimeshift() {
        player?.pause()
        isPaused = true
        showOsd = true
        osdJob?.cancel()
        currentResolvedStream?.let { TimeshiftManager.startRecording(this, it) }
    }

    @OptIn(UnstableApi::class)
    private fun resumeLiveWithTimeshift() {
        val p = player ?: return
        val pausedMs = if (TimeshiftManager.getPauseStartedMs() > 0L) {
            System.currentTimeMillis() - TimeshiftManager.getPauseStartedMs()
        } else 0L
        val localPlaylistUrl = TimeshiftManager.getLocalPlaylistUrl()
        if (!TimeshiftManager.isTimeshiftActive() && pausedMs > 12_000L && localPlaylistUrl != null) {
            val tsStream = ResolvedStream(
                url = localPlaylistUrl,
                title = currentResolvedStream?.title ?: "Timeshift",
                manifestType = "hls",
                licenseKey = "",
                streamHeaders = emptyMap(),
                manifestHeaders = emptyMap()
            )
            val source = ExoPlayerBuilder.buildMediaSource(tsStream)
            p.setMediaSource(source)
            p.seekTo(0L)
            p.prepare()
            p.playWhenReady = true
            TimeshiftManager.markTimeshiftPlayback(true)
            isTimeshiftPlaying = true
        } else {
            p.play()
        }
        isPaused = false
        revealOsdTemporarily()
    }

    override fun onStop() {
        super.onStop()
        player?.pause()
    }

    override fun onDestroy() {
        osdJob?.cancel()
        TimeshiftManager.stopAndCleanup(this)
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
    isPaused: Boolean,
    isTimeshiftPlaying: Boolean,
    currentPlayingIndex: Int,
    zapSignal: Int,
    osdProgramOffset: Int,
    pendingDeepLinkKey: String?,
    onDeepLinkHandled: () -> Unit,
    onModalStateChanged: (Boolean) -> Unit,
    onMovingStateChanged: (Boolean) -> Unit,
    onSetBuffering: (Boolean) -> Unit,
    onSetPaused: (Boolean) -> Unit,
    onStreamResolved: (ResolvedStream?) -> Unit,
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
    var favorites by remember { mutableStateOf<List<WltvChannel>>(emptyList()) }
    var navMode by remember { mutableStateOf(NavMode.ALL_LISTS) }
    var activeListId by remember { mutableStateOf("") }
    var searchQuery by remember { mutableStateOf("") }

    var movingListId by remember { mutableStateOf<String?>(null) }
    var movingChannelKey by remember { mutableStateOf<String?>(null) }
    var suppressMoveExitKeyUp by remember { mutableStateOf(false) }

    var detailChannel by remember { mutableStateOf<WltvChannel?>(null) }
    var detailChannelFullEpg by remember { mutableStateOf<List<EpgProgram>>(emptyList()) }
    var showSettingsModal by remember { mutableStateOf(false) }
    var autoHideBroken by remember { mutableStateOf(OrderStore.isAutoHideBrokenEnabled(context)) }
    var appLanguage by remember { mutableStateOf(OrderStore.getAppLanguage(context)) }
    val s = remember(appLanguage) { appStrings(appLanguage) }
    var subtitlesEnabled by remember { mutableStateOf(OrderStore.isSubtitlesEnabled(context)) }
    var subtitleLang by remember { mutableStateOf(OrderStore.getSubtitleLanguage(context)) }
    var homeFavoritesEnabled by remember { mutableStateOf(OrderStore.isHomeFavoritesEnabled(context)) }
    var homeConfigVersion by remember { mutableIntStateOf(0) }

    var isLoading by remember { mutableStateOf(true) }
    var statusLabel by remember { mutableStateOf(s.loading) }
    var forceRefreshTrigger by remember { mutableIntStateOf(0) }
    var tuneJob by remember { mutableStateOf<Job?>(null) }
    var scheduledSwitchJob by remember { mutableStateOf<Job?>(null) }
    var autoPlayedInitial by remember { mutableStateOf(false) }
    var lastHandledZap by remember { mutableIntStateOf(0) }

    // Fast O(1) favorite key lookup
    val favoriteKeySet = remember(favorites) {
        favorites.mapTo(HashSet()) { FavoritesStore.keyFor(it) }
    }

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

    // Load full 50-item EPG on demand only when opening a channel's Info modal
    LaunchedEffect(detailChannel) {
        val ch = detailChannel
        if (ch == null) {
            detailChannelFullEpg = emptyList()
        } else {
            detailChannelFullEpg = epgPrograms[ch.tvgId].orEmpty()
            val full = runCatching { WltvBridge.fetchChannelFullEpg(context, ch.tvgId, 50) }.getOrNull()
            if (!full.isNullOrEmpty()) {
                detailChannelFullEpg = full
            }
        }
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
        if (searchQuery.isNotEmpty()) searchQuery = ""
        TimeshiftManager.stopAndCleanup(context)
        onStreamResolved(null)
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
                Toast.makeText(context, s.unavailableFmt(target.name), Toast.LENGTH_SHORT).show()
                return@launch
            }
            onStreamResolved(resolved)
            val source = ExoPlayerBuilder.buildMediaSource(resolved)
            player.stop()
            player.setMediaSource(source)
            player.prepare()
            player.playWhenReady = true
        }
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
                Toast.makeText(context, s.switchingToFmt(ch.name), Toast.LENGTH_SHORT).show()
                playChannelAt(idx)
            }
        }
        Toast.makeText(
            context,
            s.autoSwitchFmt(ch.name, formatTimeFast(prog.startMs)),
            Toast.LENGTH_SHORT
        ).show()
    }

    LaunchedEffect(player) {
        player.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                onSetBuffering(playbackState == Player.STATE_BUFFERING)
            }

            override fun onTracksChanged(tracks: Tracks) {
                if (subtitlesEnabled) {
                    ExoPlayerBuilder.ensureSubtitleTrackSelected(player, true, subtitleLang)
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
                    // Recover gracefully after a long pause on a live stream
                    player.seekToDefaultPosition()
                    player.prepare()
                    player.playWhenReady = true
                    onSetPaused(false)
                    return
                }
                onSetBuffering(false)
                activeUnifiedChannels.getOrNull(currentPlayingIndex)?.channel?.let { broken ->
                    markChannelDead(broken)
                }
            }
        })
    }

    LaunchedEffect(zapSignal) {
        if (zapSignal != lastHandledZap && activeUnifiedChannels.isNotEmpty()) {
            val delta = zapSignal - lastHandledZap
            lastHandledZap = zapSignal
            playChannelAt(currentPlayingIndex + delta)
        }
    }

    // Off-main-thread disk cache load; skip heavy network + XML parsing if cache is < 6h old
    LaunchedEffect(forceRefreshTrigger) {
        if (forceRefreshTrigger == 0) {
            favorites = withContext(Dispatchers.IO) { FavoritesStore.getFavorites(context) }

            val (cachedLists, cachedChannels, cachedEpg) = withContext(Dispatchers.IO) {
                Triple(
                    LocalDataCache.loadLists(context),
                    LocalDataCache.loadChannels(context),
                    LocalDataCache.loadEpg(context)
                )
            }

            if (cachedLists.isNotEmpty()) {
                val orderedCachedLists = OrderStore.applyListOrder(context, cachedLists)
                allRemoteLists = orderedCachedLists
                enabledListIds = OrderStore.getEnabledListIds(context, orderedCachedLists)
                activeListId = orderedCachedLists.firstOrNull { enabledListIds.contains(it.id) }?.id.orEmpty()
            }
            if (cachedChannels.isNotEmpty()) {
                val filtered = withContext(Dispatchers.Default) {
                    cachedChannels.filterNot {
                        ChannelBlacklist.isHidden(context, ChannelBlacklist.keyFor(it.channel.broadcaster, it.channel.channel, it.channel.channelId))
                    }
                }
                unifiedChannels = filtered
                isLoading = false
                statusLabel = s.channelsCountFmt(filtered.count { enabledListIds.contains(it.listId) })
            }
            if (cachedEpg != null) {
                epgIcons = cachedEpg.icons
                epgPrograms = cachedEpg.programs
            }

            // If cache is valid and fresh (< 6 hours) and already has >5 EPG items per channel, skip heavy network M3U8 + XMLTV parsing!
            val fresh = withContext(Dispatchers.IO) { LocalDataCache.isCacheFresh(context, 6) }
            val hasExtendedEpg = (cachedEpg?.programs?.values?.maxOfOrNull { it.size } ?: 0) > 5
            if (fresh && cachedLists.isNotEmpty() && cachedChannels.isNotEmpty() && cachedEpg != null && hasExtendedEpg) {
                return@LaunchedEffect
            }
        } else {
            statusLabel = s.refreshing
        }

        scope.launch(Dispatchers.IO) { runCatching { WltvBridge.checkHotfix(context) } }

        runCatching {
            val rawLists = WltvBridge.getRemoteLists(context)
            withContext(Dispatchers.IO) { LocalDataCache.saveLists(context, rawLists) }
            val orderedLists = OrderStore.applyListOrder(context, rawLists)
            allRemoteLists = orderedLists
            enabledListIds = OrderStore.getEnabledListIds(context, orderedLists)
            if (activeListId.isBlank()) {
                activeListId = orderedLists.firstOrNull { enabledListIds.contains(it.id) }?.id.orEmpty()
            }

            val loadedPerList = coroutineScope {
                orderedLists.map { list ->
                    async(Dispatchers.IO) {
                        val chs = runCatching { WltvBridge.fetchChannels(context, list.url) }
                            .getOrDefault(emptyList())
                        list to chs
                    }
                }.awaitAll()
            }

            val finalUnified = withContext(Dispatchers.Default) {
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
                orderedChannels.mapNotNull { byKey[FavoritesStore.keyFor(it)] }
            }

            unifiedChannels = finalUnified
            withContext(Dispatchers.IO) { LocalDataCache.saveChannels(context, finalUnified) }
            isLoading = false
            statusLabel = s.channelsCountFmt(finalUnified.count { enabledListIds.contains(it.listId) })

            val tvgIds = withContext(Dispatchers.Default) {
                finalUnified.mapNotNull { it.channel.tvgId.takeIf(String::isNotBlank) }.distinct()
            }
            if (tvgIds.isNotEmpty()) {
                val bundle = runCatching { WltvBridge.fetchEpgData(context, tvgIds, 16) }.getOrNull()
                if (bundle != null) {
                    epgIcons = bundle.icons
                    epgPrograms = bundle.programs
                    withContext(Dispatchers.IO) { LocalDataCache.saveEpg(context, bundle) }
                }
            }
        }.onFailure {
            isLoading = false
            if (unifiedChannels.isEmpty()) {
                statusLabel = "Connection error"
            }
        }
    }

    // Handle deep-link playback from Android TV Home Screen Preview Programs
    LaunchedEffect(pendingDeepLinkKey, activeUnifiedChannels) {
        val key = pendingDeepLinkKey
        if (!key.isNullOrBlank() && activeUnifiedChannels.isNotEmpty()) {
            val idx = activeUnifiedChannels.indexOfFirst { FavoritesStore.keyFor(it.channel) == key }
            if (idx >= 0) {
                autoPlayedInitial = true
                onDeepLinkHandled()
                playChannelAt(idx)
            }
        }
    }

    // Sync Android TV Home Screen Preview Channels when data, EPG, or Home settings change
    LaunchedEffect(isLoading, homeConfigVersion, favorites.size, unifiedChannels.size, epgPrograms.size, epgIcons.size) {
        if (!isLoading && allRemoteLists.isNotEmpty() && unifiedChannels.isNotEmpty()) {
            delay(400)
            withContext(Dispatchers.IO) {
                HomeChannelManager.syncHomeChannels(
                    context = context,
                    lists = allRemoteLists,
                    channels = unifiedChannels,
                    favorites = favorites,
                    epgPrograms = epgPrograms,
                    epgIcons = epgIcons
                )
            }
        }
    }

    // Auto-start on last watched channel once activeUnifiedChannels is ready
    LaunchedEffect(activeUnifiedChannels.isNotEmpty()) {
        if (!autoPlayedInitial && pendingDeepLinkKey.isNullOrBlank() && activeUnifiedChannels.isNotEmpty()) {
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

    // Low-priority background channel cleaner: ONLY runs while menu is closed & video is playing smoothly
    LaunchedEffect(isLoading, autoHideBroken) {
        if (!isLoading && autoHideBroken && activeUnifiedChannels.isNotEmpty()) {
            delay(30_000)
            val snapshot = activeUnifiedChannels.toList()
            for (batch in snapshot.chunked(4)) {
                if (!autoHideBroken) break
                while (showMenuOverlay || isBuffering) delay(2000)
                val deadKeys = ArrayList<String>()
                for (item in batch) {
                    if (!autoHideBroken) break
                    while (showMenuOverlay || isBuffering) delay(2000)
                    val ok = WltvBridge.checkChannelAlive(context, item.channel)
                    if (!ok) {
                        val k = ChannelBlacklist.keyFor(item.channel.broadcaster, item.channel.channel, item.channel.channelId)
                        ChannelBlacklist.hide(context, k)
                        deadKeys.add(k)
                    }
                    delay(400)
                }
                if (deadKeys.isNotEmpty()) {
                    val deadSet = deadKeys.toHashSet()
                    unifiedChannels = unifiedChannels.filterNot {
                        ChannelBlacklist.keyFor(it.channel.broadcaster, it.channel.channel, it.channel.channelId) in deadSet
                    }
                }
                delay(5000)
            }
        }
    }

    val uiRows = remember(activeUnifiedChannels, visibleLists, navMode, favorites, searchQuery, epgPrograms) {
        val q = searchQuery.trim().lowercase()
        when (navMode) {
            NavMode.ALL_LISTS -> {
                val rows = ArrayList<UiRow>(activeUnifiedChannels.size + 16)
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
                // Iterate in visibleLists order so list reordering immediately reorders sections!
                for (list in visibleLists) {
                    val items = grouped[list.id] ?: continue
                    rows.add(UiRow.Separator(list.id, list.name, items.size))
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
        // LAYER 1: Fullscreen Live Video Player
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    keepScreenOn = true
                    subtitleView?.apply {
                        setApplyEmbeddedStyles(true)
                        setApplyEmbeddedFontSizes(true)
                        setFractionalTextSize(0.055f)
                        visibility = if (subtitlesEnabled) android.view.View.VISIBLE else android.view.View.GONE
                    }
                    this.player = player
                }
            },
            update = { pv ->
                pv.subtitleView?.visibility = if (subtitlesEnabled) android.view.View.VISIBLE else android.view.View.GONE
            },
            modifier = Modifier.fillMaxSize()
        )

        if (isBuffering && hasActiveVideo) {
            CircularProgressIndicator(
                color = AccentCyan,
                strokeWidth = 3.dp,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        if ((isPaused || isTimeshiftPlaying) && hasActiveVideo && !showMenuOverlay) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(28.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(BgObsidianGlass)
                    .border(1.5.dp, AccentCyan, RoundedCornerShape(10.dp))
                    .padding(horizontal = 18.dp, vertical = 10.dp)
            ) {
                val badgeText = when {
                    isPaused -> if (appLanguage == AppLang.IT) "⏸  IN PAUSA (Timeshift)" else "⏸  PAUSED (Timeshift)"
                    else -> "⏪  TIMESHIFT"
                }
                Text(
                    text = badgeText,
                    color = AccentCyan,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // LAYER 1B: Modern Bottom OSD Bar (no heavy animation wrapper)
        val playingItem = activeUnifiedChannels.getOrNull(currentPlayingIndex)
        if (!showMenuOverlay && showOsd && playingItem != null) {
            val ch = playingItem.channel
            val progs = epgPrograms[ch.tvgId].orEmpty()
            val nowMs = System.currentTimeMillis()
            val currentIdx = progs.indexOfFirst { nowMs in it.startMs..it.stopMs }.let { if (it >= 0) it else 0 }
            val targetIdx = (currentIdx + osdProgramOffset).coerceIn(0, (progs.size - 1).coerceAtLeast(0))
            val displayedProg = progs.getOrNull(targetIdx)
            val isFav = favoriteKeySet.contains(FavoritesStore.keyFor(ch))
            val logo = logoFor(ch)

            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 32.dp, vertical = 24.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(BgObsidianGlass)
                    .border(1.dp, DividerSubtle, RoundedCornerShape(14.dp))
                    .padding(18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (logo.isNotBlank()) {
                    AsyncImage(
                        model = LogoCache.lowResRequest(context, logo),
                        imageLoader = imageLoader,
                        contentDescription = ch.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .size(58.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(CardSurface)
                            .padding(4.dp)
                    )
                    Spacer(modifier = Modifier.width(18.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (ch.tvgChNo.isNotBlank()) {
                            Text(
                                text = ch.tvgChNo,
                                color = AccentCyan,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(end = 10.dp)
                            )
                        }
                        Text(
                            text = ch.name,
                            color = TextPrimary,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (displayedProg != null && displayedProg.title.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = displayedProg.title,
                            color = AccentCyan,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        ProgramTimeProgressRow(displayedProg, nowMs)
                        if (displayedProg.desc.isNotBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 180.dp)
                                    .verticalScroll(rememberScrollState())
                            ) {
                                Text(
                                    text = displayedProg.desc,
                                    color = TextPrimary,
                                    fontSize = 14.sp,
                                    lineHeight = 20.sp
                                )
                            }
                        }
                    }
                }
                if (displayedProg != null && displayedProg.icon.isNotBlank()) {
                    Spacer(modifier = Modifier.width(12.dp))
                    AsyncImage(
                        model = LogoCache.lowResRequest(context, displayedProg.icon),
                        imageLoader = imageLoader,
                        contentDescription = displayedProg.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(width = 54.dp, height = 72.dp)
                            .clip(RoundedCornerShape(8.dp))
                    )
                }
                Text(
                    text = if (isFav) "★" else "☆",
                    color = if (isFav) AccentGold else TextSecondary,
                    fontSize = 24.sp,
                    modifier = Modifier.padding(start = 14.dp)
                )
            }
        }

        // LAYER 2: Sleek Glass TV Menu Overlay (instant toggle = zero GPU lag)
        if (showMenuOverlay) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .background(if (hasActiveVideo) BgObsidianGlass else BgObsidianSolid)
                    .padding(horizontal = 20.dp, vertical = 16.dp)
                    .onPreviewKeyEvent { ev ->
                        if (suppressMoveExitKeyUp &&
                            ev.type == KeyEventType.KeyUp &&
                            (ev.key == Key.DirectionCenter || ev.key == Key.Enter || ev.key == Key.Back)
                        ) {
                            suppressMoveExitKeyUp = false
                            return@onPreviewKeyEvent true
                        }

                        val mListId = movingListId
                        if (mListId != null) {
                            if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent true
                            val visIdx = visibleLists.indexOfFirst { it.id == mListId }
                            when (ev.key) {
                                Key.DirectionUp -> {
                                    if (visIdx > 0) {
                                        val neighborId = visibleLists[visIdx - 1].id
                                        val a = allRemoteLists.indexOfFirst { it.id == mListId }
                                        val b = allRemoteLists.indexOfFirst { it.id == neighborId }
                                        if (a >= 0 && b >= 0) {
                                            val mutable = allRemoteLists.toMutableList()
                                            val moved = mutable.removeAt(a)
                                            mutable.add(b, moved)
                                            allRemoteLists = mutable
                                            scope.launch(Dispatchers.IO) { OrderStore.saveListOrder(context, mutable) }
                                        }
                                    }
                                    return@onPreviewKeyEvent true
                                }
                                Key.DirectionDown -> {
                                    if (visIdx in 0 until visibleLists.lastIndex) {
                                        val neighborId = visibleLists[visIdx + 1].id
                                        val a = allRemoteLists.indexOfFirst { it.id == mListId }
                                        val b = allRemoteLists.indexOfFirst { it.id == neighborId }
                                        if (a >= 0 && b >= 0) {
                                            val mutable = allRemoteLists.toMutableList()
                                            val moved = mutable.removeAt(a)
                                            mutable.add(b, moved)
                                            allRemoteLists = mutable
                                            scope.launch(Dispatchers.IO) { OrderStore.saveListOrder(context, mutable) }
                                        }
                                    }
                                    return@onPreviewKeyEvent true
                                }
                                Key.DirectionCenter, Key.Enter -> {
                                    if (ev.nativeKeyEvent.repeatCount > 0) return@onPreviewKeyEvent true
                                    movingListId = null
                                    suppressMoveExitKeyUp = true
                                    return@onPreviewKeyEvent true
                                }
                                Key.Back -> {
                                    movingListId = null
                                    suppressMoveExitKeyUp = true
                                    return@onPreviewKeyEvent true
                                }
                                else -> return@onPreviewKeyEvent true
                            }
                        }

                        val mChKey = movingChannelKey
                        if (mChKey != null) {
                            if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent true
                            val currentItem = activeUnifiedChannels.firstOrNull {
                                FavoritesStore.keyFor(it.channel) == mChKey
                            }
                            val sameListChannels = if (currentItem != null) {
                                activeUnifiedChannels.filter { it.listId == currentItem.listId }
                            } else {
                                emptyList()
                            }
                            val actIdx = sameListChannels.indexOfFirst {
                                FavoritesStore.keyFor(it.channel) == mChKey
                            }
                            when (ev.key) {
                                Key.DirectionUp -> {
                                    if (actIdx > 0) {
                                        val neighborKey = FavoritesStore.keyFor(sameListChannels[actIdx - 1].channel)
                                        val a = unifiedChannels.indexOfFirst { FavoritesStore.keyFor(it.channel) == mChKey }
                                        val b = unifiedChannels.indexOfFirst { FavoritesStore.keyFor(it.channel) == neighborKey }
                                        if (a >= 0 && b >= 0) {
                                            val mutable = unifiedChannels.toMutableList()
                                            val moved = mutable.removeAt(a)
                                            mutable.add(b, moved)
                                            unifiedChannels = mutable
                                            scope.launch(Dispatchers.IO) { OrderStore.saveChannelOrder(context, mutable.map { it.channel }) }
                                        }
                                    }
                                    return@onPreviewKeyEvent true
                                }
                                Key.DirectionDown -> {
                                    if (actIdx in 0 until sameListChannels.lastIndex) {
                                        val neighborKey = FavoritesStore.keyFor(sameListChannels[actIdx + 1].channel)
                                        val a = unifiedChannels.indexOfFirst { FavoritesStore.keyFor(it.channel) == mChKey }
                                        val b = unifiedChannels.indexOfFirst { FavoritesStore.keyFor(it.channel) == neighborKey }
                                        if (a >= 0 && b >= 0) {
                                            val mutable = unifiedChannels.toMutableList()
                                            val moved = mutable.removeAt(a)
                                            mutable.add(b, moved)
                                            unifiedChannels = mutable
                                            scope.launch(Dispatchers.IO) { OrderStore.saveChannelOrder(context, mutable.map { it.channel }) }
                                        }
                                    }
                                    return@onPreviewKeyEvent true
                                }
                                Key.DirectionCenter, Key.Enter -> {
                                    if (ev.nativeKeyEvent.repeatCount > 0) return@onPreviewKeyEvent true
                                    movingChannelKey = null
                                    suppressMoveExitKeyUp = true
                                    return@onPreviewKeyEvent true
                                }
                                Key.Back -> {
                                    movingChannelKey = null
                                    suppressMoveExitKeyUp = true
                                    return@onPreviewKeyEvent true
                                }
                                else -> return@onPreviewKeyEvent true
                            }
                        }
                        false
                    }
            ) {
                // LEFT NAVIGATION RAIL
                Column(
                    modifier = Modifier
                        .width(232.dp)
                        .fillMaxHeight()
                        .padding(end = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(AccentCyan.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.LiveTv,
                                contentDescription = null,
                                tint = AccentCyan,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "WorldLiveTV",
                            color = TextPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    // Distinct Top Pills: Favorites & TV Guide / Channels List
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SpecialFeaturePill(
                            label = s.favorites,
                            sub = "${favorites.size}",
                            icon = Icons.Default.Star,
                            accent = AccentGold,
                            selected = navMode == NavMode.FAVORITES,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                favorites = FavoritesStore.getFavorites(context)
                                navMode = NavMode.FAVORITES
                                statusLabel = s.favoritesCountFmt(favorites.size)
                            }
                        )
                        SpecialFeaturePill(
                            label = if (navMode == NavMode.TV_GUIDE) s.channels else s.tvGuide,
                            sub = if (navMode == NavMode.TV_GUIDE) s.listShort else "EPG",
                            icon = if (navMode == NavMode.TV_GUIDE) Icons.Default.LiveTv else Icons.Default.CalendarMonth,
                            accent = AccentEmerald,
                            selected = navMode == NavMode.TV_GUIDE,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                if (navMode == NavMode.TV_GUIDE) {
                                    navMode = NavMode.ALL_LISTS
                                    statusLabel = s.channelsCountFmt(activeUnifiedChannels.size)
                                } else {
                                    navMode = NavMode.TV_GUIDE
                                    statusLabel = s.tvGuideHeader
                                }
                            }
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(DividerSubtle)
                    )

                    if (movingListId != null || movingChannelKey != null) {
                        Text(
                            text = s.moveHint,
                            color = AccentOrange,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }

                    // Lists Navigation
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        itemsIndexed(
                            items = visibleLists,
                            key = { _, l -> l.id }
                        ) { _, list ->
                            val (icon, color) = listBadgeFor(list.id)
                            val logoUrl = LogoCache.listLogoUrl(list.id, list.name)
                            val isMoving = movingListId == list.id
                            SidebarListItem(
                                label = list.name,
                                logoUrl = logoUrl,
                                fallbackIcon = icon,
                                badgeColor = color,
                                imageLoader = imageLoader,
                                selected = activeListId == list.id && navMode != NavMode.FAVORITES,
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
                                        statusLabel = s.channelsCountFmt(activeUnifiedChannels.size)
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

                    SidebarListItem(
                        label = s.settings,
                        logoUrl = null,
                        fallbackIcon = Icons.Default.Settings,
                        badgeColor = TextSecondary,
                        imageLoader = imageLoader,
                        selected = false,
                        isMoving = false,
                        onClick = { showSettingsModal = true },
                        onLongClick = {}
                    )
                }

                // Vertical Divider
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .fillMaxHeight()
                        .background(DividerSubtle)
                )

                // RIGHT CONTENT AREA
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .padding(start = 16.dp)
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
                            color = TextPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text(s.searchPlaceholder, color = TextSecondary, fontSize = 13.sp) },
                            leadingIcon = {
                                Icon(
                                    Icons.Default.Search,
                                    contentDescription = null,
                                    tint = AccentCyan,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(50),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary,
                                focusedBorderColor = AccentCyan,
                                unfocusedBorderColor = DividerSubtle,
                                focusedContainerColor = CardSurface,
                                unfocusedContainerColor = CardSurface
                            ),
                            modifier = Modifier
                                .width(240.dp)
                                .height(48.dp)
                                .onPreviewKeyEvent { ev ->
                                    if (ev.type == KeyEventType.KeyDown) {
                                        when (ev.key) {
                                            Key.DirectionDown, Key.Back -> {
                                                focusManager.moveFocus(FocusDirection.Down)
                                                return@onPreviewKeyEvent true
                                            }
                                            Key.DirectionLeft -> {
                                                focusManager.moveFocus(FocusDirection.Left)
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
                            CircularProgressIndicator(color = AccentCyan, strokeWidth = 3.dp)
                        }
                    } else if (navMode == NavMode.TV_GUIDE) {
                        TvGuideTimelineGrid(
                            channels = uiRows.filterIsInstance<UiRow.ChannelItem>(),
                            epgPrograms = epgPrograms,
                            listState = tvGuideListState,
                            logoFor = ::logoFor,
                            imageLoader = imageLoader,
                            s = s,
                            onPlay = { globalIdx -> playChannelAt(globalIdx) },
                            onScheduleProgram = { ch, prog -> scheduleAutoSwitch(ch, prog) }
                        )
                    } else {
                        val nowMs = System.currentTimeMillis()
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            itemsIndexed(
                                items = uiRows,
                                key = { _, row -> row.stableKey },
                                contentType = { _, row -> row.contentType }
                            ) { _, row ->
                                when (row) {
                                    is UiRow.Separator -> {
                                        val (icon, color) = listBadgeFor(row.listId)
                                        val logoUrl = LogoCache.listLogoUrl(row.listId, row.title)
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(top = 10.dp, bottom = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            if (logoUrl != null) {
                                                AsyncImage(
                                                    model = LogoCache.lowResRequest(context, logoUrl),
                                                    imageLoader = imageLoader,
                                                    contentDescription = row.title,
                                                    contentScale = ContentScale.Fit,
                                                    modifier = Modifier
                                                        .size(18.dp)
                                                        .clip(CircleShape)
                                                )
                                            } else {
                                                Icon(
                                                    imageVector = icon,
                                                    contentDescription = null,
                                                    tint = color,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = "${row.title} (${row.count})",
                                                color = color,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(1.dp)
                                                    .background(DividerSubtle)
                                            )
                                        }
                                    }
                                    is UiRow.ChannelItem -> {
                                        val ch = row.item.channel
                                        val chKey = FavoritesStore.keyFor(ch)
                                        val isFav = favoriteKeySet.contains(chKey)
                                        val progs = epgPrograms[ch.tvgId].orEmpty()
                                        val isMoving = movingChannelKey == chKey
                                        ChannelRowCard(
                                            channel = ch,
                                            logoUrl = logoFor(ch),
                                            imageLoader = imageLoader,
                                            programs = progs,
                                            nowMs = nowMs,
                                            isFavorite = isFav,
                                            isMoving = isMoving,
                                            s = s,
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

        // LAYER 3A: Detailed EPG Modal (loads full 50 programs on demand)
        detailChannel?.let { ch ->
            val closeFocus = remember { FocusRequester() }
            LaunchedEffect(ch) {
                runCatching { closeFocus.requestFocus() }
            }
            Dialog(
                onDismissRequest = { detailChannel = null },
                properties = DialogProperties(usePlatformDefaultWidth = false)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xCC000000))
                        .padding(40.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth(0.75f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(BgObsidianSolid)
                            .border(1.dp, DividerSubtle, RoundedCornerShape(14.dp))
                            .padding(20.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = s.scheduleTitleFmt(ch.name),
                                color = AccentCyan,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Surface(
                                onClick = { detailChannel = null },
                                shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
                                colors = ClickableSurfaceDefaults.colors(
                                    containerColor = CardSurface,
                                    focusedContainerColor = CardFocused,
                                    contentColor = TextPrimary,
                                    focusedContentColor = TextPrimary
                                ),
                                border = ClickableSurfaceDefaults.border(
                                    focusedBorder = Border(BorderStroke(2.dp, AccentCyan), shape = RoundedCornerShape(8.dp))
                                ),
                                modifier = Modifier.focusRequester(closeFocus)
                            ) {
                                Text(s.close, color = TextPrimary, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        if (detailChannelFullEpg.isEmpty()) {
                            Text(s.noSchedule, color = TextSecondary)
                        } else {
                            val nowMs = System.currentTimeMillis()
                            LazyColumn(
                                modifier = Modifier.height(360.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                itemsIndexed(
                                    items = detailChannelFullEpg,
                                    key = { idx, p -> "${p.startMs}_$idx" }
                                ) { _, p ->
                                    val isFuture = p.startMs > nowMs
                                    Surface(
                                        onClick = {
                                            if (isFuture) scheduleAutoSwitch(ch, p)
                                        },
                                        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
                                        colors = ClickableSurfaceDefaults.colors(
                                            containerColor = CardSurface,
                                            focusedContainerColor = CardFocused,
                                            contentColor = TextPrimary,
                                            focusedContentColor = TextPrimary
                                        ),
                                        border = ClickableSurfaceDefaults.border(
                                            focusedBorder = Border(BorderStroke(2.dp, AccentCyan), shape = RoundedCornerShape(8.dp))
                                        ),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(14.dp)) {
                                            Text(
                                                text = "${formatTimeFast(p.startMs)} - ${formatTimeFast(p.stopMs)}   ${p.title}${if (isFuture) "  •  ${s.okAutoSwitch}" else ""}",
                                                color = TextPrimary,
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            if (p.desc.isNotBlank()) {
                                                Spacer(modifier = Modifier.height(6.dp))
                                                Text(
                                                    text = p.desc,
                                                    color = TextSecondary,
                                                    fontSize = 13.sp,
                                                    lineHeight = 18.sp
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

        // LAYER 3B: Settings Modal
        if (showSettingsModal) {
            val closeFocus = remember { FocusRequester() }
            var hiddenCount by remember { mutableIntStateOf(ChannelBlacklist.count(context)) }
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
                        .background(Color(0xCC000000))
                        .padding(40.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth(0.80f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(BgObsidianSolid)
                            .border(1.dp, DividerSubtle, RoundedCornerShape(14.dp))
                            .padding(20.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = s.settingsTitle,
                                color = AccentCyan,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Surface(
                                    onClick = {
                                        val nextLang = if (appLanguage == AppLang.EN) AppLang.IT else AppLang.EN
                                        appLanguage = nextLang
                                        OrderStore.setAppLanguage(context, nextLang)
                                    },
                                    shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
                                    colors = ClickableSurfaceDefaults.colors(
                                        containerColor = CardSelected,
                                        focusedContainerColor = CardFocused,
                                        contentColor = TextPrimary,
                                        focusedContentColor = TextPrimary
                                    ),
                                    border = ClickableSurfaceDefaults.border(
                                        focusedBorder = Border(BorderStroke(2.dp, AccentCyan), shape = RoundedCornerShape(8.dp))
                                    )
                                ) {
                                    Text(
                                        text = s.languageLabel,
                                        color = AccentCyan,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                    )
                                }
                                Surface(
                                    onClick = { showSettingsModal = false },
                                    shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
                                    colors = ClickableSurfaceDefaults.colors(
                                        containerColor = CardSurface,
                                        focusedContainerColor = CardFocused,
                                        contentColor = TextPrimary,
                                        focusedContentColor = TextPrimary
                                    ),
                                    border = ClickableSurfaceDefaults.border(
                                        focusedBorder = Border(BorderStroke(2.dp, AccentCyan), shape = RoundedCornerShape(8.dp))
                                    ),
                                    modifier = Modifier.focusRequester(closeFocus)
                                ) {
                                    Text(s.done, color = TextPrimary, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                onClick = {
                                    val next = !autoHideBroken
                                    autoHideBroken = next
                                    OrderStore.setAutoHideBrokenEnabled(context, next)
                                },
                                shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
                                colors = ClickableSurfaceDefaults.colors(
                                    containerColor = CardSurface,
                                    focusedContainerColor = CardFocused,
                                    contentColor = TextPrimary,
                                    focusedContentColor = TextPrimary
                                ),
                                border = ClickableSurfaceDefaults.border(
                                    focusedBorder = Border(BorderStroke(2.dp, AccentCyan), shape = RoundedCornerShape(8.dp))
                                ),
                                modifier = Modifier.weight(1f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (autoHideBroken) Icons.Default.CheckBox else Icons.Default.CheckBoxOutlineBlank,
                                        contentDescription = null,
                                        tint = if (autoHideBroken) AccentEmerald else TextSecondary
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(text = s.autoHideUnavailable, color = TextPrimary, fontSize = 14.sp)
                                }
                            }

                            Surface(
                                onClick = {
                                    val next = !subtitlesEnabled
                                    subtitlesEnabled = next
                                    OrderStore.setSubtitlesEnabled(context, next)
                                    ExoPlayerBuilder.applySubtitles(player, next, subtitleLang)
                                },
                                shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
                                colors = ClickableSurfaceDefaults.colors(
                                    containerColor = CardSurface,
                                    focusedContainerColor = CardFocused,
                                    contentColor = TextPrimary,
                                    focusedContentColor = TextPrimary
                                ),
                                border = ClickableSurfaceDefaults.border(
                                    focusedBorder = Border(BorderStroke(2.dp, AccentCyan), shape = RoundedCornerShape(8.dp))
                                )
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (subtitlesEnabled) Icons.Default.CheckBox else Icons.Default.CheckBoxOutlineBlank,
                                        contentDescription = null,
                                        tint = if (subtitlesEnabled) AccentCyan else TextSecondary
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(text = s.subtitlesLabel, color = TextPrimary, fontSize = 14.sp)
                                }
                            }

                            Surface(
                                onClick = {
                                    val langs = listOf("auto", "it", "en", "es", "fr", "de")
                                    val cur = langs.indexOf(subtitleLang)
                                    val nextLang = langs[(cur + 1) % langs.size]
                                    subtitleLang = nextLang
                                    OrderStore.setSubtitleLanguage(context, nextLang)
                                    ExoPlayerBuilder.applySubtitles(player, subtitlesEnabled, nextLang)
                                },
                                shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
                                colors = ClickableSurfaceDefaults.colors(
                                    containerColor = CardSurface,
                                    focusedContainerColor = CardFocused,
                                    contentColor = TextPrimary,
                                    focusedContentColor = TextPrimary
                                ),
                                border = ClickableSurfaceDefaults.border(
                                    focusedBorder = Border(BorderStroke(2.dp, AccentCyan), shape = RoundedCornerShape(8.dp))
                                )
                            ) {
                                Text(
                                    text = "${s.subtitleLangLabel}: ${subtitleLang.uppercase()}",
                                    color = AccentCyan,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }

                            if (hiddenCount > 0) {
                                Surface(
                                    onClick = {
                                        ChannelBlacklist.clearAll(context)
                                        hiddenCount = 0
                                        Toast.makeText(context, s.restoredToast, Toast.LENGTH_SHORT).show()
                                    },
                                    shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
                                    colors = ClickableSurfaceDefaults.colors(
                                        containerColor = CardSurface,
                                        focusedContainerColor = CardFocused,
                                        contentColor = TextPrimary,
                                        focusedContentColor = TextPrimary
                                    ),
                                    border = ClickableSurfaceDefaults.border(
                                        focusedBorder = Border(BorderStroke(2.dp, AccentCyan), shape = RoundedCornerShape(8.dp))
                                    )
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Default.Restore, contentDescription = null, tint = AccentOrange)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(text = s.restoreFmt(hiddenCount), color = TextPrimary, fontSize = 14.sp)
                                    }
                                }
                            }

                            Surface(
                                onClick = {
                                    showSettingsModal = false
                                    forceRefreshTrigger += 1
                                },
                                shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
                                colors = ClickableSurfaceDefaults.colors(
                                    containerColor = CardSurface,
                                    focusedContainerColor = CardFocused,
                                    contentColor = TextPrimary,
                                    focusedContentColor = TextPrimary
                                ),
                                border = ClickableSurfaceDefaults.border(
                                    focusedBorder = Border(BorderStroke(2.dp, AccentCyan), shape = RoundedCornerShape(8.dp))
                                )
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(text = s.refreshNow, color = AccentCyan, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        // Dedicated Home Screen channel for All Favorites
                        Surface(
                            onClick = {
                                val next = !homeFavoritesEnabled
                                homeFavoritesEnabled = next
                                OrderStore.setHomeFavoritesEnabled(context, next)
                                homeConfigVersion += 1
                            },
                            shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
                            colors = ClickableSurfaceDefaults.colors(
                                containerColor = CardSurface,
                                focusedContainerColor = CardFocused,
                                contentColor = TextPrimary,
                                focusedContentColor = TextPrimary
                            ),
                            border = ClickableSurfaceDefaults.border(
                                focusedBorder = Border(BorderStroke(2.dp, AccentGold), shape = RoundedCornerShape(8.dp))
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (homeFavoritesEnabled) Icons.Default.CheckBox else Icons.Default.CheckBoxOutlineBlank,
                                    contentDescription = null,
                                    tint = if (homeFavoritesEnabled) AccentGold else TextSecondary
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = s.homeRowFavoritesFmt(favorites.size),
                                    color = AccentGold,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        LazyColumn(
                            modifier = Modifier.height(270.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            itemsIndexed(
                                items = allRemoteLists,
                                key = { _, l -> "${l.id}_$homeConfigVersion" }
                            ) { _, list ->
                                val enabled = enabledListIds.contains(list.id)
                                val homeCfg = OrderStore.getHomeListConfig(context, list.id)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Surface(
                                        onClick = {
                                            val next = enabledListIds.toMutableSet()
                                            if (enabled) next.remove(list.id) else next.add(list.id)
                                            enabledListIds = next
                                            OrderStore.saveEnabledListIds(context, next)
                                            statusLabel = s.channelsCountFmt(unifiedChannels.count { next.contains(it.listId) })
                                        },
                                        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
                                        colors = ClickableSurfaceDefaults.colors(
                                            containerColor = CardSurface,
                                            focusedContainerColor = CardFocused,
                                            contentColor = TextPrimary,
                                            focusedContentColor = TextPrimary
                                        ),
                                        border = ClickableSurfaceDefaults.border(
                                            focusedBorder = Border(BorderStroke(2.dp, AccentCyan), shape = RoundedCornerShape(8.dp))
                                        ),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(11.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = if (enabled) Icons.Default.CheckBox else Icons.Default.CheckBoxOutlineBlank,
                                                contentDescription = null,
                                                tint = if (enabled) AccentCyan else TextSecondary
                                            )
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Text(text = list.name, color = TextPrimary, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }

                                    // Home Screen Preview toggle per list
                                    Surface(
                                        onClick = {
                                            OrderStore.setHomeListConfig(context, list.id, homeCfg.copy(enabled = !homeCfg.enabled))
                                            homeConfigVersion += 1
                                        },
                                        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
                                        colors = ClickableSurfaceDefaults.colors(
                                            containerColor = if (homeCfg.enabled) CardSelected else CardSurface,
                                            focusedContainerColor = CardFocused,
                                            contentColor = TextPrimary,
                                            focusedContentColor = TextPrimary
                                        ),
                                        border = ClickableSurfaceDefaults.border(
                                            focusedBorder = Border(BorderStroke(2.dp, AccentEmerald), shape = RoundedCornerShape(8.dp))
                                        )
                                    ) {
                                        Text(
                                            text = if (homeCfg.enabled) s.homeOn else s.homeOff,
                                            color = if (homeCfg.enabled) AccentEmerald else TextSecondary,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp)
                                        )
                                    }

                                    if (homeCfg.enabled) {
                                        Surface(
                                            onClick = {
                                                val nextMode = when (homeCfg.mode) {
                                                    HomeChannelMode.TOP_N -> HomeChannelMode.ALL
                                                    HomeChannelMode.ALL -> HomeChannelMode.FAVORITES
                                                    HomeChannelMode.FAVORITES -> HomeChannelMode.TOP_N
                                                }
                                                OrderStore.setHomeListConfig(context, list.id, homeCfg.copy(mode = nextMode))
                                                homeConfigVersion += 1
                                            },
                                            shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
                                            colors = ClickableSurfaceDefaults.colors(
                                                containerColor = CardSurface,
                                                focusedContainerColor = CardFocused,
                                                contentColor = TextPrimary,
                                                focusedContentColor = TextPrimary
                                            ),
                                            border = ClickableSurfaceDefaults.border(
                                                focusedBorder = Border(BorderStroke(2.dp, AccentCyan), shape = RoundedCornerShape(8.dp))
                                            )
                                        ) {
                                            val modeLabel = when (homeCfg.mode) {
                                                HomeChannelMode.TOP_N -> s.homeModeTopN
                                                HomeChannelMode.ALL -> s.homeModeAll
                                                HomeChannelMode.FAVORITES -> s.homeModeFavorites
                                            }
                                            Text(
                                                text = modeLabel,
                                                color = AccentCyan,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp)
                                            )
                                        }

                                        if (homeCfg.mode == HomeChannelMode.TOP_N) {
                                            Surface(
                                                onClick = {
                                                    val steps = listOf(10, 15, 20, 30, 50)
                                                    val curIdx = steps.indexOf(homeCfg.topN)
                                                    val nextN = steps[(curIdx + 1) % steps.size]
                                                    OrderStore.setHomeListConfig(context, list.id, homeCfg.copy(topN = nextN))
                                                    homeConfigVersion += 1
                                                },
                                                shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
                                                colors = ClickableSurfaceDefaults.colors(
                                                    containerColor = CardSurface,
                                                    focusedContainerColor = CardFocused,
                                                    contentColor = TextPrimary,
                                                    focusedContentColor = TextPrimary
                                                ),
                                                border = ClickableSurfaceDefaults.border(
                                                    focusedBorder = Border(BorderStroke(2.dp, AccentCyan), shape = RoundedCornerShape(8.dp))
                                                )
                                            ) {
                                                Text(
                                                    text = "N=${homeCfg.topN}",
                                                    color = TextPrimary,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp)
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
}

@Composable
private fun ProgramTimeProgressRow(prog: EpgProgram, nowMs: Long) {
    val duration = (prog.stopMs - prog.startMs).coerceAtLeast(1L)
    val progress = ((nowMs - prog.startMs).toFloat() / duration.toFloat()).coerceIn(0f, 1f)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = formatTimeFast(prog.startMs),
            color = TextSecondary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium
        )
        LinearProgressIndicator(
            progress = { progress },
            color = AccentCyan,
            trackColor = DividerSubtle,
            modifier = Modifier
                .weight(1f)
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
        )
        Text(
            text = formatTimeFast(prog.stopMs),
            color = TextSecondary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

private fun listBadgeFor(listId: String): Pair<ImageVector, Color> {
    val id = listId.lowercase()
    return when {
        id == "_dtt_kodi" -> Icons.Default.Tv to AccentCyan
        id.contains("regional") -> Icons.Default.Public to AccentEmerald
        id.contains("pluto") -> Icons.Default.Movie to AccentGold
        id.contains("samsung") -> Icons.Default.LiveTv to Color(0xFF60A5FA)
        id.contains("rakuten") -> Icons.Default.Movie to Color(0xFFF87171)
        id.contains("radio") -> Icons.Default.Radio to Color(0xFFC084FC)
        else -> Icons.Default.LiveTv to Color(0xFF93C5FD)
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
            containerColor = if (selected) accent.copy(alpha = 0.22f) else CardSurface,
            focusedContainerColor = accent.copy(alpha = 0.32f),
            contentColor = TextPrimary,
            focusedContentColor = TextPrimary
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border(BorderStroke(1.dp, accent.copy(alpha = 0.35f)), shape = RoundedCornerShape(10.dp)),
            focusedBorder = Border(BorderStroke(2.dp, accent), shape = RoundedCornerShape(10.dp))
        ),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Column {
                Text(text = label, color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                Text(text = sub, fontSize = 10.sp, color = accent)
            }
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
    val context = LocalContext.current
    val borderColor = if (isMoving) AccentOrange else AccentCyan
    Surface(
        onClick = onClick,
        onLongClick = onLongClick,
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = when {
                isMoving -> Color(0xFF3E2712)
                selected -> CardSelected
                else -> CardSurface
            },
            focusedContainerColor = CardFocused,
            contentColor = TextPrimary,
            focusedContentColor = TextPrimary
        ),
        border = ClickableSurfaceDefaults.border(
            border = if (isMoving) Border(BorderStroke(2.dp, AccentOrange), shape = RoundedCornerShape(8.dp)) else Border.None,
            focusedBorder = Border(BorderStroke(1.5.dp, borderColor), shape = RoundedCornerShape(8.dp))
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(badgeColor.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                if (logoUrl != null) {
                    AsyncImage(
                        model = LogoCache.lowResRequest(context, logoUrl),
                        imageLoader = imageLoader,
                        contentDescription = label,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                    )
                } else {
                    Icon(
                        imageVector = fallbackIcon,
                        contentDescription = null,
                        tint = badgeColor,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = label,
                color = TextPrimary,
                fontSize = 14.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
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
    nowMs: Long,
    isFavorite: Boolean,
    isMoving: Boolean,
    s: UiStrings,
    onPlay: () -> Unit,
    onLongClick: () -> Unit,
    onInfo: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    val context = LocalContext.current
    val currentProg = remember(programs, nowMs / 60_000L) {
        programs.firstOrNull { nowMs in it.startMs..it.stopMs } ?: programs.firstOrNull()
    }
    val nextProg = remember(programs, currentProg) {
        programs.firstOrNull { it.startMs > (currentProg?.startMs ?: nowMs) }
    }
    val borderColor = if (isMoving) AccentOrange else AccentCyan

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
                containerColor = if (isMoving) Color(0xFF3E2712) else CardSurface,
                focusedContainerColor = CardFocused,
                contentColor = TextPrimary,
                focusedContentColor = TextPrimary
            ),
            border = ClickableSurfaceDefaults.border(
                border = if (isMoving) Border(BorderStroke(2.dp, AccentOrange), shape = RoundedCornerShape(10.dp)) else Border.None,
                focusedBorder = Border(BorderStroke(1.5.dp, borderColor), shape = RoundedCornerShape(10.dp))
            ),
            modifier = Modifier.weight(1f)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (logoUrl.isNotBlank()) {
                    AsyncImage(
                        model = LogoCache.lowResRequest(context, logoUrl),
                        imageLoader = imageLoader,
                        contentDescription = channel.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(BgObsidianSolid)
                            .padding(3.dp)
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(BgObsidianSolid),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Tv, contentDescription = null, tint = AccentCyan, modifier = Modifier.size(20.dp))
                    }
                }
                Spacer(modifier = Modifier.width(14.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (channel.tvgChNo.isNotBlank()) {
                            Text(
                                text = channel.tvgChNo,
                                color = AccentCyan,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(end = 8.dp)
                            )
                        }
                        Text(
                            text = channel.name,
                            color = TextPrimary,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (channel.group.isNotBlank()) {
                            Text(
                                text = "  •  ${channel.group}",
                                color = TextSecondary,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (currentProg != null && currentProg.title.isNotBlank()) {
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = currentProg.title,
                            color = Color(0xFFE2E8F0),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        ProgramTimeProgressRow(currentProg, nowMs)
                        if (currentProg.desc.isNotBlank()) {
                            Text(
                                text = currentProg.desc,
                                color = TextSecondary,
                                fontSize = 13.sp,
                                lineHeight = 18.sp,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (nextProg != null && nextProg.title.isNotBlank()) {
                        Text(
                            text = s.nextProgFmt(formatTimeFast(nextProg.startMs), nextProg.title),
                            color = TextSecondary,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (currentProg != null && currentProg.icon.isNotBlank()) {
                    Spacer(modifier = Modifier.width(10.dp))
                    AsyncImage(
                        model = LogoCache.lowResRequest(context, currentProg.icon),
                        imageLoader = imageLoader,
                        contentDescription = currentProg.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(width = 52.dp, height = 68.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(BgObsidianSolid)
                    )
                }
            }
        }

        if (programs.isNotEmpty()) {
            Surface(
                onClick = onInfo,
                shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
                colors = ClickableSurfaceDefaults.colors(
                    containerColor = CardSurface,
                    focusedContainerColor = CardFocused,
                    contentColor = TextPrimary,
                    focusedContentColor = TextPrimary
                ),
                border = ClickableSurfaceDefaults.border(
                    focusedBorder = Border(BorderStroke(1.5.dp, AccentCyan), shape = RoundedCornerShape(10.dp))
                )
            ) {
                Box(modifier = Modifier.padding(11.dp), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Info, contentDescription = "Info", modifier = Modifier.size(18.dp))
                }
            }
        }

        Surface(
            onClick = onToggleFavorite,
            shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = CardSurface,
                focusedContainerColor = CardFocused,
                contentColor = TextPrimary,
                focusedContentColor = TextPrimary
            ),
            border = ClickableSurfaceDefaults.border(
                focusedBorder = Border(BorderStroke(1.5.dp, AccentCyan), shape = RoundedCornerShape(10.dp))
            )
        ) {
            Box(modifier = Modifier.padding(11.dp), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (isFavorite) Icons.Default.Star else Icons.Outlined.StarBorder,
                    contentDescription = "Favorite",
                    tint = if (isFavorite) AccentGold else TextSecondary,
                    modifier = Modifier.size(18.dp)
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
    s: UiStrings,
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
        // Top Focus Banner
        focusedProgram?.let { fp ->
            val fCh = focusedChannel
            val posterUrl = fp.icon.ifBlank { fCh?.let { logoFor(it) }.orEmpty() }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 118.dp, max = 156.dp)
                    .padding(bottom = 10.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(CardSurface)
                    .border(1.dp, DividerSubtle, RoundedCornerShape(10.dp))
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
                            .size(82.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(BgObsidianSolid)
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${fCh?.name ?: ""}  •  ${fp.title}",
                        color = AccentCyan,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    ProgramTimeProgressRow(fp, nowMs)
                    if (fp.desc.isNotBlank()) {
                        Text(
                            text = fp.desc,
                            color = TextPrimary,
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Synchronized Time Slot Header (12 hours = 24 half-hour slots)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = s.channelCol,
                color = TextSecondary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.width(184.dp)
            )
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(sharedHScroll),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                for (slotIdx in 0..23) {
                    val slotStart = baseSlotMs + slotIdx * halfHourMs
                    Box(
                        modifier = Modifier
                            .width(180.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(CardSurface)
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = if (slotIdx == 0) s.nowSlotFmt(formatTimeFast(slotStart)) else formatTimeFast(slotStart),
                            color = if (slotIdx == 0) AccentCyan else TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Channel + synchronized horizontal EPG schedule rows (12h / up to 16 programs)
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            itemsIndexed(
                items = channels,
                key = { _, r -> r.stableKey }
            ) { _, row ->
                val ch = row.item.channel
                val progs = epgPrograms[ch.tvgId].orEmpty().take(16)
                val logo = logoFor(ch)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        onClick = { onPlay(row.globalIndex) },
                        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
                        colors = ClickableSurfaceDefaults.colors(
                            containerColor = CardSurface,
                            focusedContainerColor = CardFocused,
                            contentColor = TextPrimary,
                            focusedContentColor = TextPrimary
                        ),
                        border = ClickableSurfaceDefaults.border(
                            focusedBorder = Border(BorderStroke(1.5.dp, AccentCyan), shape = RoundedCornerShape(8.dp))
                        ),
                        modifier = Modifier
                            .width(176.dp)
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
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (logo.isNotBlank()) {
                                AsyncImage(
                                    model = LogoCache.lowResRequest(context, logo),
                                    imageLoader = imageLoader,
                                    contentDescription = ch.name,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.size(32.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                            }
                            Text(
                                text = ch.name,
                                color = TextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(sharedHScroll),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        for (p in progs) {
                            val isCurrent = nowMs in p.startMs..p.stopMs
                            val durMin = ((p.stopMs - p.startMs) / 60_000L).coerceIn(25L, 120L)
                            val cardWidth = (durMin * 4.5f).coerceIn(180f, 390f).dp
                            Surface(
                                onClick = { onScheduleProgram(ch, p) },
                                shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
                                colors = ClickableSurfaceDefaults.colors(
                                    containerColor = if (isCurrent) CardSelected else CardSurface,
                                    focusedContainerColor = CardFocused,
                                    contentColor = TextPrimary,
                                    focusedContentColor = TextPrimary
                                ),
                                border = ClickableSurfaceDefaults.border(
                                    focusedBorder = Border(BorderStroke(1.5.dp, AccentCyan), shape = RoundedCornerShape(8.dp))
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
                                        .padding(10.dp),
                                    verticalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "${formatTimeFast(p.startMs)} - ${formatTimeFast(p.stopMs)}",
                                        color = if (isCurrent) AccentCyan else TextSecondary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = p.title,
                                        color = TextPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (isCurrent) {
                                        val progFrac = ((nowMs - p.startMs).toFloat() / (p.stopMs - p.startMs).coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                                        LinearProgressIndicator(
                                            progress = { progFrac },
                                            color = AccentCyan,
                                            trackColor = DividerSubtle,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(3.dp)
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

private val sharedCalendar: ThreadLocal<Calendar> = ThreadLocal.withInitial { Calendar.getInstance() }

private fun formatTimeFast(ms: Long): String {
    if (ms <= 0L) return "--:--"
    val cal = sharedCalendar.get()!!
    cal.timeInMillis = ms
    val h = cal.get(Calendar.HOUR_OF_DAY)
    val m = cal.get(Calendar.MINUTE)
    return "%02d:%02d".format(h, m)
}
