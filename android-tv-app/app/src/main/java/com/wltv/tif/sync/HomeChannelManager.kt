package com.wltv.tif.sync

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import androidx.tvprovider.media.tv.Channel
import androidx.tvprovider.media.tv.ChannelLogoUtils
import androidx.tvprovider.media.tv.PreviewProgram
import androidx.tvprovider.media.tv.TvContractCompat
import com.wltv.tif.R
import com.wltv.tif.bridge.EpgProgram
import com.wltv.tif.bridge.WltvChannel
import com.wltv.tif.bridge.WltvList
import com.wltv.tif.ui.UnifiedChannel

/**
 * Publishes Android TV Home Screen Preview Channels and Preview Programs
 * based on per-list settings and the global Favorites Home row toggle.
 */
object HomeChannelManager {
    private const val TAG = "WLTV_HOME_CH"
    private const val FAV_PROVIDER_ID = "wltv_home_favorites"
    private const val LIST_PROVIDER_PREFIX = "wltv_home_list_"

    @Synchronized
    fun syncHomeChannels(
        context: Context,
        lists: List<WltvList>,
        channels: List<UnifiedChannel>,
        favorites: List<WltvChannel>,
        epgPrograms: Map<String, List<EpgProgram>>,
        epgIcons: Map<String, String>
    ) {
        val resolver = context.contentResolver
        val existingByProviderId = loadExistingHomeChannels(context)
        val favoriteKeys = favorites.map { FavoritesStore.keyFor(it) }.toHashSet()
        val nowMs = System.currentTimeMillis()

        // 1. Dedicated "All Favorites" Home Screen channel
        val favEnabled = OrderStore.isHomeFavoritesEnabled(context)
        val visibleFavorites = favorites.filter { ch ->
            !ChannelBlacklist.isHidden(context, ChannelBlacklist.keyFor(ch.broadcaster, ch.channel, ch.channelId))
        }
        if (favEnabled && visibleFavorites.isNotEmpty()) {
            val chId = ensureHomeChannel(context, existingByProviderId[FAV_PROVIDER_ID], FAV_PROVIDER_ID, "WorldLiveTV - Favorites")
            if (chId > 0L) {
                replacePrograms(context, chId, visibleFavorites.map { it to "Favorites" }, epgPrograms, epgIcons, nowMs)
            }
        } else {
            existingByProviderId[FAV_PROVIDER_ID]?.let { chId ->
                runCatching { resolver.delete(TvContractCompat.buildChannelUri(chId), null, null) }
            }
        }

        // 2. Per-list Home Screen channels
        val activeListProviderIds = HashSet<String>()
        for (list in lists) {
            val providerId = "$LIST_PROVIDER_PREFIX${list.id}"
            activeListProviderIds.add(providerId)
            val cfg = OrderStore.getHomeListConfig(context, list.id)
            if (!cfg.enabled) {
                existingByProviderId[providerId]?.let { chId ->
                    runCatching { resolver.delete(TvContractCompat.buildChannelUri(chId), null, null) }
                }
                continue
            }

            val listChannels = channels.filter { it.listId == list.id }
            val selected = when (cfg.mode) {
                HomeChannelMode.FAVORITES -> listChannels.filter { favoriteKeys.contains(FavoritesStore.keyFor(it.channel)) }
                HomeChannelMode.TOP_N -> listChannels.take(cfg.topN)
                HomeChannelMode.ALL -> listChannels
            }

            if (selected.isEmpty()) {
                existingByProviderId[providerId]?.let { chId ->
                    runCatching { resolver.delete(TvContractCompat.buildChannelUri(chId), null, null) }
                }
                continue
            }

            val chId = ensureHomeChannel(
                context = context,
                existingId = existingByProviderId[providerId],
                providerId = providerId,
                displayName = "WorldLiveTV - ${list.name}"
            )
            if (chId > 0L) {
                replacePrograms(
                    context = context,
                    channelId = chId,
                    items = selected.map { it.channel to list.name },
                    epgPrograms = epgPrograms,
                    epgIcons = epgIcons,
                    nowMs = nowMs
                )
            }
        }

        // Clean up any stale list Home channels that are no longer present
        for ((providerId, chId) in existingByProviderId) {
            if (providerId.startsWith(LIST_PROVIDER_PREFIX) && providerId !in activeListProviderIds) {
                runCatching { resolver.delete(TvContractCompat.buildChannelUri(chId), null, null) }
            }
        }
    }

    private fun loadExistingHomeChannels(context: Context): Map<String, Long> {
        val map = HashMap<String, Long>()
        val projection = arrayOf(
            TvContractCompat.Channels._ID,
            TvContractCompat.Channels.COLUMN_INTERNAL_PROVIDER_ID,
            TvContractCompat.Channels.COLUMN_TYPE
        )
        runCatching {
            context.contentResolver.query(
                TvContractCompat.Channels.CONTENT_URI,
                projection,
                null,
                null,
                null
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(TvContractCompat.Channels._ID)
                val provIdx = cursor.getColumnIndex(TvContractCompat.Channels.COLUMN_INTERNAL_PROVIDER_ID)
                val typeIdx = cursor.getColumnIndex(TvContractCompat.Channels.COLUMN_TYPE)
                while (cursor.moveToNext()) {
                    val chId = if (idIdx >= 0) cursor.getLong(idIdx) else -1L
                    val provId = if (provIdx >= 0) cursor.getString(provIdx).orEmpty() else ""
                    val type = if (typeIdx >= 0) cursor.getString(typeIdx).orEmpty() else ""
                    if (chId > 0L && type == TvContractCompat.Channels.TYPE_PREVIEW &&
                        (provId == FAV_PROVIDER_ID || provId.startsWith(LIST_PROVIDER_PREFIX))
                    ) {
                        map[provId] = chId
                    }
                }
            }
        }.onFailure {
            Log.w(TAG, "Failed to query existing home channels: ${it.message}")
        }
        return map
    }

    private fun ensureHomeChannel(
        context: Context,
        existingId: Long?,
        providerId: String,
        displayName: String
    ): Long {
        if (existingId != null && existingId > 0L) {
            runCatching {
                val values = ContentValues().apply {
                    put(TvContractCompat.Channels.COLUMN_DISPLAY_NAME, displayName)
                }
                context.contentResolver.update(TvContractCompat.buildChannelUri(existingId), values, null, null)
            }
            return existingId
        }

        val channel = Channel.Builder()
            .setType(TvContractCompat.Channels.TYPE_PREVIEW)
            .setDisplayName(displayName)
            .setAppLinkIntentUri(Uri.parse("wltv://play"))
            .setInternalProviderId(providerId)
            .build()

        val uri = runCatching {
            context.contentResolver.insert(TvContractCompat.Channels.CONTENT_URI, channel.toContentValues())
        }.getOrNull() ?: return -1L

        val channelId = runCatching { ContentUris.parseId(uri) }.getOrDefault(-1L)
        if (channelId > 0L) {
            runCatching {
                val bmp = BitmapFactory.decodeResource(context.resources, R.drawable.wltv_logo)
                if (bmp != null) {
                    ChannelLogoUtils.storeChannelLogo(context, channelId, bmp)
                }
            }
            runCatching {
                TvContractCompat.requestChannelBrowsable(context, channelId)
            }
        }
        return channelId
    }

    private fun replacePrograms(
        context: Context,
        channelId: Long,
        items: List<Pair<WltvChannel, String>>,
        epgPrograms: Map<String, List<EpgProgram>>,
        epgIcons: Map<String, String>,
        nowMs: Long
    ) {
        val resolver = context.contentResolver
        // TvProvider rejects WHERE selection on PreviewPrograms.CONTENT_URI; use buildPreviewProgramsUriForChannel
        runCatching {
            val chProgramsUri = TvContractCompat.buildPreviewProgramsUriForChannel(channelId)
            val deleted = resolver.delete(chProgramsUri, null, null)
            Log.d(TAG, "Deleted $deleted existing programs for channelId=$channelId via channel URI")
        }.onFailure {
            Log.w(TAG, "Channel-URI delete failed for channelId=$channelId: ${it.message}")
        }

        // Fallback cleanup: query any remaining programs for this channel and delete by item URI
        runCatching {
            val chProgramsUri = TvContractCompat.buildPreviewProgramsUriForChannel(channelId)
            resolver.query(
                chProgramsUri,
                arrayOf(TvContractCompat.PreviewPrograms._ID),
                null,
                null,
                null
            )?.use { c ->
                val idIdx = c.getColumnIndex(TvContractCompat.PreviewPrograms._ID)
                var extraDeleted = 0
                while (c.moveToNext()) {
                    if (idIdx >= 0) {
                        val pid = c.getLong(idIdx)
                        extraDeleted += resolver.delete(TvContractCompat.buildPreviewProgramUri(pid), null, null)
                    }
                }
                if (extraDeleted > 0) Log.d(TAG, "Fallback deleted $extraDeleted extra programs for channelId=$channelId")
            }
        }.onFailure {
            Log.w(TAG, "Fallback cleanup query failed for channelId=$channelId: ${it.message}")
        }

        val total = items.size
        val fallbackAppLogo = "android.resource://${context.packageName}/${R.drawable.wltv_logo}"
        val valuesList = items.mapIndexed { idx, (ch, listName) ->
            val progs = epgPrograms[ch.tvgId].orEmpty()
            val currentProg = progs.firstOrNull { nowMs in it.startMs..it.stopMs } ?: progs.firstOrNull()
            val chLogo = ch.tvgLogo.ifBlank { epgIcons[ch.tvgId].orEmpty() }.ifBlank { fallbackAppLogo }
            val poster = currentProg?.icon?.ifBlank { chLogo } ?: chLogo
            val titleText = if (currentProg != null && currentProg.title.isNotBlank()) {
                "${ch.name} • ${currentProg.title}"
            } else {
                ch.name
            }
            val desc = currentProg?.desc?.ifBlank { ch.group.ifBlank { listName } }
                ?: ch.group.ifBlank { listName }
            val key = FavoritesStore.keyFor(ch)
            val intentUri = Uri.parse("wltv://play?key=${Uri.encode(key)}")

            val hasTiming = currentProg != null && currentProg.stopMs > currentProg.startMs
            val builder = PreviewProgram.Builder()
                .setChannelId(channelId)
                // TYPE_TV_EPISODE with duration + lastPlaybackPosition (and live=false) renders the progress bar in Android TV Launcher
                .setType(if (hasTiming) TvContractCompat.PreviewPrograms.TYPE_TV_EPISODE else TvContractCompat.PreviewPrograms.TYPE_CHANNEL)
                .setTitle(titleText)
                .setAuthor(ch.name)
                .setDescription(desc)
                .setPosterArtUri(Uri.parse(poster))
                .setThumbnailUri(Uri.parse(chLogo))
                .setLogoUri(Uri.parse(chLogo))
                .setLogoContentDescription(ch.name)
                .setPosterArtAspectRatio(TvContractCompat.PreviewPrograms.ASPECT_RATIO_16_9)
                .setIntentUri(intentUri)
                .setInternalProviderId(key)
                .setWeight(total - idx)

            if (hasTiming && currentProg != null) {
                val durMs = (currentProg.stopMs - currentProg.startMs).coerceAtLeast(1L)
                val posMs = (nowMs - currentProg.startMs).coerceIn(1L, durMs)
                builder
                    .setLive(false)
                    .setStartTimeUtcMillis(currentProg.startMs)
                    .setEndTimeUtcMillis(currentProg.stopMs)
                    .setDurationMillis(durMs.toInt())
                    .setLastPlaybackPositionMillis(posMs.toInt())
            }

            builder.build().toContentValues()
        }

        if (valuesList.isNotEmpty()) {
            for (chunk in valuesList.chunked(100)) {
                runCatching {
                    val inserted = resolver.bulkInsert(TvContractCompat.PreviewPrograms.CONTENT_URI, chunk.toTypedArray())
                    Log.d(TAG, "bulkInsert inserted=$inserted programs to channelId=$channelId")
                }.onFailure {
                    Log.e(TAG, "bulkInsert preview programs failed: ${it.message}")
                }
            }
        }
    }
}
