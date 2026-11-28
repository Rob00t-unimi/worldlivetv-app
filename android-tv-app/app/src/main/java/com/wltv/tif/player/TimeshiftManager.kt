package com.wltv.tif.player

import android.content.Context
import android.util.Log
import com.wltv.tif.bridge.ResolvedStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedInputStream
import java.io.BufferedReader
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URI
import java.net.URL
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Lightweight, disk-backed HLS Timeshift recorder & loopback HTTP server.
 * - Zero RAM/disk overhead during normal live viewing (activates only on Pause).
 * - Streams segments directly to cacheDir/timeshift in 16KB chunks (no RAM accumulation).
 * - Strictly capped at 150 MB FIFO on disk + requires >= 250 MB free storage.
 */
object TimeshiftManager {
    private const val TAG = "WLTV_TIMESHIFT"
    private const val MAX_CACHE_BYTES = 150L * 1024L * 1024L
    private const val MIN_FREE_STORAGE_BYTES = 250L * 1024L * 1024L

    private data class RecordedSegment(
        val index: Int,
        val durationSec: Double,
        val file: File,
        val byteSize: Long,
        val sourceUrl: String
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var recorderJob: Job? = null
    private var serverJob: Job? = null
    private var serverSocket: ServerSocket? = null
    private var serverPort: Int = 0

    private val isRecording = AtomicBoolean(false)
    private val totalBytes = AtomicLong(0L)
    private val segments = CopyOnWriteArrayList<RecordedSegment>()
    private val seenUrls = LinkedHashSet<String>()
    private var targetDurationSec: Int = 6
    private var baseMediaSequence: Int = 1
    private var nextSegIndex: Int = 0
    private var pauseStartedMs: Long = 0L
    private var activeTimeshiftPlayback = false

    fun canTimeshift(context: Context, stream: ResolvedStream?): Boolean {
        if (stream == null || stream.url.isBlank()) return false
        if (stream.licenseKey.isNotBlank()) return false
        val isHls = stream.manifestType == "hls" || stream.url.contains(".m3u8", ignoreCase = true)
        if (!isHls) return false
        return context.cacheDir.usableSpace >= MIN_FREE_STORAGE_BYTES
    }

    fun isTimeshiftActive(): Boolean = activeTimeshiftPlayback

    fun markTimeshiftPlayback(active: Boolean) {
        activeTimeshiftPlayback = active
    }

    fun getPauseStartedMs(): Long = pauseStartedMs

    fun startRecording(context: Context, stream: ResolvedStream) {
        if (!canTimeshift(context, stream)) return
        if (isRecording.get()) return

        stopAndCleanup(context)
        isRecording.set(true)
        pauseStartedMs = System.currentTimeMillis()

        val dir = File(context.cacheDir, "timeshift").apply { mkdirs() }
        startLocalServer(dir)

        val headers = HashMap<String, String>().apply {
            putAll(stream.manifestHeaders)
            putAll(stream.streamHeaders)
        }

        recorderJob = scope.launch {
            try {
                val mediaPlaylistUrl = resolveMediaPlaylistUrl(stream.url, headers)
                while (isActive && isRecording.get()) {
                    val playlistText = fetchText(mediaPlaylistUrl, headers)
                    if (!playlistText.isNullOrBlank()) {
                        parseAndDownloadNewSegments(mediaPlaylistUrl, playlistText, headers, dir)
                    }
                    val pollMs = (targetDurationSec.coerceIn(2, 6) * 1000L) / 2L
                    delay(pollMs)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Timeshift recorder stopped: ${e.message}")
            }
        }
    }

    fun getLocalPlaylistUrl(): String? {
        if (serverPort <= 0 || segments.size < 2) return null
        return "http://127.0.0.1:$serverPort/timeshift.m3u8"
    }

    fun getRecordedDurationMs(): Long {
        var sum = 0.0
        for (s in segments) sum += s.durationSec
        return (sum * 1000.0).toLong()
    }

    @Synchronized
    fun stopAndCleanup(context: Context) {
        isRecording.set(false)
        activeTimeshiftPlayback = false
        pauseStartedMs = 0L
        recorderJob?.cancel()
        recorderJob = null
        serverJob?.cancel()
        serverJob = null
        runCatching { serverSocket?.close() }
        serverSocket = null
        serverPort = 0
        segments.clear()
        seenUrls.clear()
        totalBytes.set(0L)
        nextSegIndex = 0
        baseMediaSequence = 1
        val dir = File(context.cacheDir, "timeshift")
        if (dir.exists()) {
            runCatching { dir.deleteRecursively() }
        }
    }

    private fun startLocalServer(dir: File) {
        runCatching {
            val ss = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
            serverSocket = ss
            serverPort = ss.localPort
            serverJob = scope.launch {
                while (isActive && !ss.isClosed) {
                    val client = runCatching { ss.accept() }.getOrNull() ?: break
                    launch { handleClient(client, dir) }
                }
            }
        }.onFailure {
            Log.e(TAG, "Failed to start local timeshift server: ${it.message}")
        }
    }

    private fun handleClient(socket: Socket, dir: File) {
        socket.use { sock ->
            val reader = BufferedReader(InputStreamReader(sock.getInputStream()))
            val requestLine = reader.readLine() ?: return
            val path = requestLine.split(" ").getOrNull(1)?.substringBefore("?") ?: return
            val out = sock.getOutputStream()

            if (path == "/timeshift.m3u8") {
                val body = buildLocalM3u8().toByteArray(Charsets.UTF_8)
                writeHeaders(out, 200, "application/vnd.apple.mpegurl", body.size.toLong())
                out.write(body)
                out.flush()
            } else if (path.startsWith("/seg/")) {
                val fileName = path.removePrefix("/seg/").replace("/", "")
                val file = File(dir, fileName)
                if (!file.exists()) {
                    writeHeaders(out, 404, "text/plain", 0L)
                    out.flush()
                    return
                }
                val len = file.length()
                writeHeaders(out, 200, "video/mp2t", len)
                FileInputStream(file).use { fis ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val r = fis.read(buf)
                        if (r <= 0) break
                        out.write(buf, 0, r)
                    }
                }
                out.flush()
            } else {
                writeHeaders(out, 404, "text/plain", 0L)
                out.flush()
            }
        }
    }

    private fun writeHeaders(out: OutputStream, code: Int, mime: String, contentLength: Long) {
        val status = if (code == 200) "200 OK" else "404 Not Found"
        val hdr = buildString {
            append("HTTP/1.1 $status\r\n")
            append("Content-Type: $mime\r\n")
            append("Content-Length: $contentLength\r\n")
            append("Connection: close\r\n\r\n")
        }
        out.write(hdr.toByteArray(Charsets.US_ASCII))
    }

    private fun buildLocalM3u8(): String {
        val snapshot = segments.toList()
        return buildString {
            append("#EXTM3U\n")
            append("#EXT-X-VERSION:3\n")
            append("#EXT-X-TARGETDURATION:$targetDurationSec\n")
            append("#EXT-X-MEDIA-SEQUENCE:$baseMediaSequence\n")
            append("#EXT-X-PLAYLIST-TYPE:EVENT\n")
            for (seg in snapshot) {
                append("#EXTINF:${seg.durationSec},\n")
                append("http://127.0.0.1:$serverPort/seg/${seg.file.name}\n")
            }
        }
    }

    private fun resolveMediaPlaylistUrl(url: String, headers: Map<String, String>): String {
        val text = fetchText(url, headers) ?: return url
        if (!text.contains("#EXT-X-STREAM-INF")) return url
        var bestUrl: String? = null
        var bestBw = -1L
        val lines = text.lines()
        for (i in lines.indices) {
            val line = lines[i].trim()
            if (line.startsWith("#EXT-X-STREAM-INF")) {
                val bwMatch = Regex("BANDWIDTH=(\\d+)").find(line)
                val bw = bwMatch?.groupValues?.getOrNull(1)?.toLongOrNull() ?: 0L
                val nextLine = lines.getOrNull(i + 1)?.trim().orEmpty()
                if (nextLine.isNotEmpty() && !nextLine.startsWith("#")) {
                    // Cap selection to <= 6 Mbps to avoid 4K/heavy streams saturating Firestick
                    if (bestUrl == null || (bw in (bestBw + 1)..6_500_000L)) {
                        bestBw = bw
                        bestUrl = resolveRelativeUrl(url, nextLine)
                    }
                }
            }
        }
        return bestUrl ?: url
    }

    private fun parseAndDownloadNewSegments(
        playlistUrl: String,
        text: String,
        headers: Map<String, String>,
        dir: File
    ) {
        val lines = text.lines()
        var pendingDur = 4.0
        for (raw in lines) {
            val line = raw.trim()
            if (line.startsWith("#EXT-X-TARGETDURATION:")) {
                line.substringAfter(":").trim().toIntOrNull()?.let {
                    targetDurationSec = it.coerceAtLeast(2)
                }
            } else if (line.startsWith("#EXTINF:")) {
                val durStr = line.substringAfter(":").substringBefore(",").trim()
                pendingDur = durStr.toDoubleOrNull()?.coerceAtLeast(0.5) ?: 4.0
            } else if (line.isNotEmpty() && !line.startsWith("#")) {
                val segUrl = resolveRelativeUrl(playlistUrl, line)
                if (seenUrls.contains(segUrl)) continue
                if (!isRecording.get()) return

                val idx = nextSegIndex++
                val outFile = File(dir, "seg_%06d.ts".format(idx))
                val written = downloadToFile(segUrl, headers, outFile)
                if (written > 0L) {
                    seenUrls.add(segUrl)
                    if (seenUrls.size > 500) {
                        val it = seenUrls.iterator()
                        if (it.hasNext()) {
                            it.next()
                            it.remove()
                        }
                    }
                    segments.add(RecordedSegment(idx, pendingDur, outFile, written, segUrl))
                    val curTotal = totalBytes.addAndGet(written)
                    evictOldestIfNeeded(curTotal)
                } else {
                    runCatching { outFile.delete() }
                }
            }
        }
    }

    private fun evictOldestIfNeeded(currentBytes: Long) {
        var total = currentBytes
        while (total > MAX_CACHE_BYTES && segments.size > 4) {
            val oldest = segments.removeAt(0)
            baseMediaSequence++
            total = totalBytes.addAndGet(-oldest.byteSize)
            runCatching { oldest.file.delete() }
        }
    }

    private fun resolveRelativeUrl(baseUrl: String, relative: String): String {
        return runCatching {
            URI(baseUrl).resolve(relative).toString()
        }.getOrDefault(relative)
    }

    private fun fetchText(urlStr: String, headers: Map<String, String>): String? {
        return runCatching {
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 5000
                instanceFollowRedirects = true
                for ((k, v) in headers) setRequestProperty(k, v)
                if (!headers.containsKey("User-Agent")) setRequestProperty("User-Agent", "Mozilla/5.0")
            }
            if (conn.responseCode in 200..299) {
                conn.inputStream.bufferedReader().use { it.readText() }
            } else {
                null
            }
        }.getOrNull()
    }

    private fun downloadToFile(urlStr: String, headers: Map<String, String>, dest: File): Long {
        return runCatching {
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 8000
                instanceFollowRedirects = true
                for ((k, v) in headers) setRequestProperty(k, v)
                if (!headers.containsKey("User-Agent")) setRequestProperty("User-Agent", "Mozilla/5.0")
            }
            if (conn.responseCode !in 200..299) return 0L
            var total = 0L
            BufferedInputStream(conn.inputStream, 16 * 1024).use { input ->
                FileOutputStream(dest).use { output ->
                    val buf = ByteArray(16 * 1024)
                    while (isRecording.get()) {
                        val r = input.read(buf)
                        if (r <= 0) break
                        output.write(buf, 0, r)
                        total += r
                    }
                }
            }
            total
        }.getOrDefault(0L)
    }
}
