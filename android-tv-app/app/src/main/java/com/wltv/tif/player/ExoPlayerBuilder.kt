package com.wltv.tif.player

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.dash.DashMediaSource
import androidx.media3.exoplayer.drm.DefaultDrmSessionManager
import androidx.media3.exoplayer.drm.FrameworkMediaDrm
import androidx.media3.exoplayer.drm.HttpMediaDrmCallback
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import com.wltv.tif.bridge.ResolvedStream
import java.net.URLDecoder

object ExoPlayerBuilder {

    @OptIn(UnstableApi::class)
    fun buildMediaSource(stream: ResolvedStream): MediaSource {
        val headers = HashMap<String, String>().apply {
            putAll(stream.manifestHeaders)
            putAll(stream.streamHeaders)
        }
        val userAgent = headers["User-Agent"] ?: "Mozilla/5.0"

        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent(userAgent)
            .setAllowCrossProtocolRedirects(true)
            .setDefaultRequestProperties(headers)

        val mediaSourceFactory: MediaSource.Factory = when {
            stream.manifestType == "mpd" || stream.url.contains(".mpd") ->
                DashMediaSource.Factory(httpFactory)
            stream.manifestType == "hls" || stream.url.contains(".m3u8") ->
                HlsMediaSource.Factory(httpFactory)
            else ->
                DefaultMediaSourceFactory(httpFactory)
        }

        if (stream.licenseKey.isNotBlank()) {
            val (licenseUrl, licenseHeaders) = parseKodiLicenseKey(stream.licenseKey)
            if (licenseUrl.isNotBlank()) {
                val drmHttpFactory = DefaultHttpDataSource.Factory()
                    .setUserAgent(licenseHeaders["User-Agent"] ?: userAgent)
                    .setAllowCrossProtocolRedirects(true)
                    .setDefaultRequestProperties(licenseHeaders)

                val drmCallback = HttpMediaDrmCallback(licenseUrl, drmHttpFactory)
                val drmSessionManager = DefaultDrmSessionManager.Builder()
                    .setUuidAndExoMediaDrmProvider(C.WIDEVINE_UUID) { uuid ->
                        FrameworkMediaDrm.newInstance(uuid).apply {
                            // Force L3 on unlocked-bootloader devices (e.g. Firestick LineageOS)
                            // where L1 *.secure hardware decoders fail.
                            runCatching { setPropertyString("securityLevel", "L3") }
                        }
                    }
                    .build(drmCallback)

                mediaSourceFactory.setDrmSessionManagerProvider { drmSessionManager }
            }
        }

        val mimeType = when {
            stream.manifestType == "mpd" || stream.url.contains(".mpd") -> MimeTypes.APPLICATION_MPD
            stream.manifestType == "hls" || stream.url.contains(".m3u8") -> MimeTypes.APPLICATION_M3U8
            else -> null
        }

        val mediaItem = MediaItem.Builder()
            .setUri(Uri.parse(stream.url))
            .apply { if (mimeType != null) setMimeType(mimeType) }
            .build()

        return mediaSourceFactory.createMediaSource(mediaItem)
    }

    @OptIn(UnstableApi::class)
    fun createFastPlayer(context: Context): ExoPlayer {
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                15_000, // minBufferMs
                30_000, // maxBufferMs
                500,    // bufferForPlaybackMs (fast zapping)
                1_500   // bufferForPlaybackAfterRebufferMs
            )
            .build()

        val trackSelector = DefaultTrackSelector(context).apply {
            setParameters(
                buildUponParameters()
                    .setMaxVideoSize(1920, 1080)
            )
        }

        return ExoPlayer.Builder(context)
            .setLoadControl(loadControl)
            .setTrackSelector(trackSelector)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
    }

    @OptIn(UnstableApi::class)
    fun applySubtitles(player: ExoPlayer, enabled: Boolean, preferredLang: String) {
        val langs = when (preferredLang) {
            "it" -> arrayOf("it", "ita")
            "en" -> arrayOf("en", "eng")
            "es" -> arrayOf("es", "spa")
            "fr" -> arrayOf("fr", "fre", "fra")
            "de" -> arrayOf("de", "ger", "deu")
            else -> arrayOf("it", "ita", "en", "eng")
        }
        val builder = player.trackSelectionParameters
            .buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !enabled)
            .setSelectUndeterminedTextLanguage(enabled)
            .setIgnoredTextSelectionFlags(0)
        if (enabled) {
            builder.setPreferredTextLanguages(*langs)
        } else {
            builder.setPreferredTextLanguage(null)
            builder.clearOverridesOfType(C.TRACK_TYPE_TEXT)
        }
        player.trackSelectionParameters = builder.build()
        if (enabled) {
            ensureSubtitleTrackSelected(player, true, preferredLang)
        }
    }

    /**
     * Fallback for IPTV/DVB/CEA-608 streams whose subtitle tracks lack language tags
     * or default selection flags: forces selection of the best available text track.
     */
    @OptIn(UnstableApi::class)
    fun ensureSubtitleTrackSelected(player: ExoPlayer, enabled: Boolean, preferredLang: String) {
        if (!enabled) return
        val textGroups = player.currentTracks.groups.filter { it.type == C.TRACK_TYPE_TEXT && it.isSupported }
        if (textGroups.isEmpty()) return
        if (textGroups.any { it.isSelected }) return

        val wantedPrefixes = when (preferredLang) {
            "it" -> listOf("it")
            "en" -> listOf("en")
            "es" -> listOf("es")
            "fr" -> listOf("fr")
            "de" -> listOf("de")
            else -> listOf("it", "en")
        }
        var chosenGroup = textGroups.first()
        var chosenTrack = 0
        outer@ for (prefix in wantedPrefixes) {
            for (g in textGroups) {
                for (i in 0 until g.length) {
                    val lang = g.getTrackFormat(i).language?.lowercase().orEmpty()
                    if (g.isTrackSupported(i) && lang.startsWith(prefix)) {
                        chosenGroup = g
                        chosenTrack = i
                        break@outer
                    }
                }
            }
        }
        player.trackSelectionParameters = player.trackSelectionParameters
            .buildUpon()
            .setOverrideForType(TrackSelectionOverride(chosenGroup.mediaTrackGroup, chosenTrack))
            .build()
    }

    @OptIn(UnstableApi::class)
    fun buildAndPrepare(context: Context, stream: ResolvedStream): ExoPlayer {
        val source = buildMediaSource(stream)
        return createFastPlayer(context).apply {
            setMediaSource(source)
            prepare()
        }
    }

    /**
     * Parses Kodi InputStream Adaptive license_key format:
     * "<license_url>|<header_query_string>|R{SSM}|R"
     */
    private fun parseKodiLicenseKey(licenseKey: String): Pair<String, Map<String, String>> {
        val parts = licenseKey.split("|")
        val licenseUrl = parts.getOrNull(0).orEmpty()
        val headerStr = parts.getOrNull(1).orEmpty()
        val headers = buildMap {
            if (headerStr.isNotBlank()) {
                for (pair in headerStr.split("&")) {
                    val idx = pair.indexOf("=")
                    if (idx > 0) {
                        val k = URLDecoder.decode(pair.substring(0, idx), "UTF-8")
                        val v = URLDecoder.decode(pair.substring(idx + 1), "UTF-8")
                        put(k, v)
                    }
                }
            }
        }
        return licenseUrl to headers
    }
}
