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
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.wltv.tif.bridge.WltvBridge
import com.wltv.tif.bridge.WltvChannel
import com.wltv.tif.player.ExoPlayerBuilder
import com.wltv.tif.sync.FavoritesStore
import com.wltv.tif.sync.PlayerSession
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class PlayerActivity : ComponentActivity() {

    private var player: ExoPlayer? = null
    private var playerView: PlayerView? = null
    private var tuneJob: Job? = null
    private var overlayJob: Job? = null

    private var currentIdx by mutableIntStateOf(0)
    private var showOverlay by mutableStateOf(true)
    private var isBuffering by mutableStateOf(true)
    private var isFavorite by mutableStateOf(false)

    @OptIn(UnstableApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        if (PlayerSession.channels.isEmpty()) {
            finish()
            return
        }

        currentIdx = PlayerSession.currentIndex.coerceIn(0, PlayerSession.channels.lastIndex)
        player = ExoPlayerBuilder.createFastPlayer(this).apply {
            addListener(object : Player.Listener {
                override fun onPlaybackStateChanged(playbackState: Int) {
                    isBuffering = playbackState == Player.STATE_BUFFERING
                }

                override fun onPlayerError(error: PlaybackException) {
                    isBuffering = false
                    Toast.makeText(
                        this@PlayerActivity,
                        "Playback error: ${error.errorCodeName}",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            })
        }

        setContent {
            val ch = PlayerSession.channels.getOrNull(currentIdx)
            PlayerScreen(
                channel = ch,
                isBuffering = isBuffering,
                showOverlay = showOverlay,
                isFavorite = isFavorite
            )
        }

        tuneTo(currentIdx)
    }

    @Composable
    private fun PlayerScreen(
        channel: WltvChannel?,
        isBuffering: Boolean,
        showOverlay: Boolean,
        isFavorite: Boolean
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        player = this@PlayerActivity.player
                        playerView = this
                    }
                },
                modifier = Modifier.fillMaxSize()
            )

            if (isBuffering) {
                CircularProgressIndicator(
                    color = Color(0xFF4FC3F7),
                    modifier = Modifier.align(Alignment.Center)
                )
            }

            AnimatedVisibility(
                visible = showOverlay && channel != null,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(24.dp)
            ) {
                if (channel != null) {
                    val nowMs = System.currentTimeMillis()
                    val progs = PlayerSession.epgMap[channel.tvgId].orEmpty()
                    val currentProg = progs.firstOrNull { nowMs in it.startMs..it.stopMs } ?: progs.firstOrNull()

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xD912161E))
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            if (channel.tvgLogo.isNotBlank()) {
                                AsyncImage(
                                    model = channel.tvgLogo,
                                    contentDescription = channel.name,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                )
                                Spacer(modifier = Modifier.width(14.dp))
                            }
                            Column {
                                Text(
                                    text = "${if (channel.tvgChNo.isNotBlank()) "${channel.tvgChNo} • " else ""}${channel.name}",
                                    color = Color.White,
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (currentProg != null && currentProg.title.isNotBlank()) {
                                    Text(
                                        text = currentProg.title,
                                        color = Color(0xFF4FC3F7),
                                        fontSize = 15.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = "UP/DOWN: Zap  •  OK: Info  •  RIGHT: Favorite",
                                    color = Color(0xFF8B949E),
                                    fontSize = 12.sp
                                )
                            }
                        }

                        Text(
                            text = if (isFavorite) "★" else "☆",
                            color = if (isFavorite) Color(0xFFFFD54F) else Color.Gray,
                            fontSize = 28.sp,
                            modifier = Modifier.padding(start = 12.dp)
                        )
                    }
                }
            }
        }
    }

    @OptIn(UnstableApi::class)
    private fun tuneTo(index: Int) {
        val list = PlayerSession.channels
        if (list.isEmpty()) return
        currentIdx = ((index % list.size) + list.size) % list.size
        PlayerSession.currentIndex = currentIdx

        val ch = list[currentIdx]
        isFavorite = FavoritesStore.isFavorite(this, ch)
        isBuffering = true
        revealOverlayTemporarily()

        tuneJob?.cancel()
        tuneJob = lifecycleScope.launch {
            val resolved = WltvBridge.resolveChannel(
                this@PlayerActivity,
                ch.broadcaster,
                ch.channel,
                ch.listName,
                ch.groupId,
                ch.channelId
            )
            if (resolved.error.isNotBlank() || resolved.url.isBlank()) {
                isBuffering = false
                Toast.makeText(
                    this@PlayerActivity,
                    "Stream unavailable: ${ch.name}",
                    Toast.LENGTH_SHORT
                ).show()
                return@launch
            }

            val source = ExoPlayerBuilder.buildMediaSource(resolved)
            player?.apply {
                stop()
                setMediaSource(source)
                prepare()
                playWhenReady = true
            }
        }
    }

    private fun revealOverlayTemporarily() {
        showOverlay = true
        overlayJob?.cancel()
        overlayJob = lifecycleScope.launch {
            delay(4000)
            showOverlay = false
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_CHANNEL_UP -> {
                tuneTo(currentIdx - 1)
                return true
            }
            KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_CHANNEL_DOWN -> {
                tuneTo(currentIdx + 1)
                return true
            }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_INFO -> {
                if (showOverlay) {
                    showOverlay = false
                } else {
                    revealOverlayTemporarily()
                }
                return true
            }
            KeyEvent.KEYCODE_DPAD_RIGHT -> {
                PlayerSession.channels.getOrNull(currentIdx)?.let {
                    isFavorite = FavoritesStore.toggleFavorite(this, it)
                    revealOverlayTemporarily()
                }
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onStop() {
        super.onStop()
        tuneJob?.cancel()
        player?.release()
        player = null
    }
}
