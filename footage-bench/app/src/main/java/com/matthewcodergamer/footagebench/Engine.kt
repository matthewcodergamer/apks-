package com.matthewcodergamer.footagebench

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.OpenableColumns
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.concurrent.atomic.AtomicReference

enum class Quality(
    val label: String,
    val selector: String,
    val videoSelector: String,
    val capHeight: Int?,
) {
    // H.264 + AAC is the only pair every Android phone decodes in hardware.
    // YouTube's AV1 4K stream looks good but stutters badly on a Galaxy A05,
    // so the default keeps 1080p60 H.264 instead of the technically "best" AV1.
    SMOOTH(
        "Smooth 60",
        "bv*[height<=1080][vcodec^=avc1]+ba[acodec^=mp4a]/" +
            "bv*[height<=1080][vcodec^=vp9]+ba[acodec^=mp4a]/" +
            "bv*[height<=1080]+ba/b[height<=1080]",
        "bv*[height<=1080][vcodec^=avc1]/" +
            "bv*[height<=1080][vcodec^=vp9]/" +
            "bv*[height<=1080]/b[height<=1080]",
        1080,
    ),
    UHD(
        "4K",
        "bv*[height<=2160][vcodec^=vp9]+ba[acodec^=mp4a]/" +
            "bv*[height<=2160]+ba/b[height<=2160]",
        "bv*[height<=2160][vcodec^=vp9]/bv*[height<=2160]/b[height<=2160]",
        2160,
    ),
    HD(
        "720p",
        "bv*[height<=720][vcodec^=avc1]+ba[acodec^=mp4a]/" +
            "bv*[height<=720]+ba/b[height<=720]",
        "bv*[height<=720][vcodec^=avc1]/bv*[height<=720]/b[height<=720]",
        720,
    ),
}

enum class DownloadMode(val label: String, val description: String) {
    VIDEO_AUDIO("Video + audio", "A normal playable video"),
    VIDEO_ONLY("Video only", "No audio track"),
    AUDIO_ONLY("Audio only", "MP3 audio, no video"),
}

data class Paths(
    val root: File,
    val sources: File,
    val references: File,
    val prologue: File,
    val actions: File,
    val interactions: File,
    val angles: File,
    val audio: File,
    val processed: File,
    val sheets: File,
    val reports: File,
)

data class MediaInfo(
    val durationSec: Double,
    val width: Int,
    val height: Int,
    val fps: Double,
    val videoCodec: String,
    val audioCodec: String,
)

data class SourceTrack(
    val height: Int,
    val tbrKbps: Double,
    val bytes: Long,
)

/**
 * Everything the link preview needs: title, artwork, duration and enough format
 * information to estimate a download before it starts. Sizes are approximate
 * because yt-dlp can only report what the source publishes.
 */
data class SourcePreview(
    val url: String,
    val pageUrl: String,
    val videoId: String,
    val isYouTube: Boolean,
    val title: String,
    val channel: String,
    val durationSec: Double,
    val thumbnail: String,
    val maxHeight: Int,
    val videoTracks: List<SourceTrack>,
    val combinedTracks: List<SourceTrack>,
    val audioBytes: Long,
) {
    val playable: Boolean get() = isYouTube && videoId.isNotBlank()

    /** Estimated bytes for a quality cap and download mode, optionally scaled to a section. */
    fun estimateBytes(
        quality: Quality,
        startSec: Double? = null,
        endSec: Double? = null,
        mode: DownloadMode = DownloadMode.VIDEO_AUDIO,
    ): Long? {
        val cap = quality.capHeight ?: Int.MAX_VALUE
        val video = videoTracks
            .filter { it.height <= cap && it.bytes > 0 }
            .maxWithOrNull(compareBy({ it.height }, { it.tbrKbps }))
        val combined = combinedTracks
            .filter { it.height <= cap && it.bytes > 0 }
            .maxWithOrNull(compareBy({ it.height }, { it.tbrKbps }))

        val total = when (mode) {
            DownloadMode.AUDIO_ONLY -> audioBytes.takeIf { it > 0 } ?: return null
            DownloadMode.VIDEO_ONLY -> video?.bytes ?: combined?.bytes ?: return null
            DownloadMode.VIDEO_AUDIO -> when {
                video != null -> video.bytes + audioBytes.coerceAtLeast(0)
                combined != null -> combined.bytes
                else -> return null
            }
        }
        if (total <= 0) return null

        val ratio = if (
            startSec != null && endSec != null &&
            durationSec > 0 && endSec > startSec
        ) {
            ((endSec - startSec) / durationSec).coerceIn(0.0, 1.0)
        } else 1.0
        return (total * ratio).toLong().coerceAtLeast(1L)
    }
}

data class DownloadOutcome(val file: File?, val stdout: String)

/**
 * YouTube wants a signed-in session before it will hand out the full format
 * list. The UI catches this and offers the account sheet instead of silently
 * dropping to a low-quality client.
 */
class YouTubeAuthRequiredException(message: String) : IllegalStateException(message)

data class EditRequest(
    val input: File,
    val startSec: Double,
    val endSec: Double,
    val sourceWidth: Int,
    val sourceHeight: Int,
    val crop: CropRect?,
    val precise: Boolean,
    val audioMode: AudioMode,
    val hasAudio: Boolean,
    val makeSheet: Boolean,
    val scene: String,
    val character: String,
    val action: String,
)

data class EditOutcome(
    val video: File?,
    val audio: File?,
    val sheet: File?,
    val manifest: File?,
)

data class FolderView(val name: String, val files: List<File>, val bytes: Long)

data class LibrarySnapshot(val videos: List<File>, val folders: List<FolderView>)

object Engine {
    private const val APP_FOLDER = "GTAFootageWorkstation"
    private const val DOWNLOAD_ID = "footagebench-download"
    private const val COOKIE_FILE = "youtube-cookies.txt"

    val VIDEO_EXTS = setOf("mp4", "mkv", "webm", "mov", "avi", "m4v", "3gp")

    private val AUDIO_EXTS = setOf("mp3", "m4a", "aac", "wav", "opus", "ogg", "flac")

    @Volatile
    private var initialized = false

    @Volatile
    private var downloadCancelled = false

    @Volatile
    private var keepPartialOnCancel = false

    private val activeProcess = AtomicReference<Process?>(null)

    fun allFiles(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.R || Environment.isExternalStorageManager()

    fun root(context: Context): File {
        val dir = if (allFiles(context)) {
            File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS), APP_FOLDER)
        } else {
            File(context.getExternalFilesDir(null) ?: context.filesDir, APP_FOLDER)
        }
        dir.mkdirs()
        return dir
    }

    fun paths(context: Context): Paths {
        val root = root(context)
        fun dir(name: String) = File(root, name).apply { mkdirs() }
        return Paths(
            root = root,
            sources = dir("01_Original_Sources"),
            references = dir("02_4K_and_1080p_References"),
            prologue = dir("03_Prison_Prologue"),
            actions = dir("04_Character_Actions"),
            interactions = dir("05_Interactions"),
            angles = dir("06_Camera_Angles"),
            audio = dir("07_Clean_Audio"),
            processed = dir("08_Processed_Clips"),
            sheets = dir("09_Contact_Sheets"),
            reports = dir("10_Claude_Reports_and_Manifests"),
        )
    }

    suspend fun init(context: Context): String = withContext(Dispatchers.IO) {
        if (initialized) return@withContext "Engine ready"
        val app = context.applicationContext
        FFmpeg.getInstance().init(app)
        YoutubeDL.getInstance().init(app)
        paths(app)
        runCatching { cleanStaleStaging(app) }

        // YouTube changes frequently break older extractors. Check the recommended
        // yt-dlp nightly channel at startup; never block app startup if offline.
        val updateStatus = runCatching {
            val before = YoutubeDL.getInstance().version(app)
            YoutubeDL.getInstance().updateYoutubeDL(app, YoutubeDL.UpdateChannel.NIGHTLY)
            val after = YoutubeDL.getInstance().version(app)
            when {
                after.isNullOrBlank() -> "yt-dlp update checked"
                before == after -> "yt-dlp $after (up to date)"
                else -> "yt-dlp updated: ${before ?: "bundled"} → $after"
            }
        }.getOrElse { error ->
            val bundled = runCatching { YoutubeDL.getInstance().version(app) }.getOrNull()
            "yt-dlp update unavailable; using ${bundled ?: "bundled version"} (${error.message ?: "offline"})"
        }

        initialized = true
        "Engine ready · $updateStatus"
    }

    fun isReady(): Boolean = initialized

    fun downloaderVersion(context: Context): String? =
        runCatching { YoutubeDL.getInstance().version(context) }.getOrNull()

    // ------------------------------------------------------------- YouTube access

    fun cookiesFile(context: Context): File = File(context.filesDir, COOKIE_FILE)

    fun hasCookies(context: Context): Boolean =
        cookiesFile(context).let { it.isFile && it.length() > 0L }

    fun clearCookies(context: Context) {
        cookiesFile(context).delete()
    }

    /** Number of usable Netscape lines in the saved cookie jar. */
    fun cookieCount(context: Context): Int {
        val file = cookiesFile(context)
        if (!file.isFile) return 0
        return runCatching {
            file.useLines { lines ->
                lines.count { line ->
                    (line.startsWith("#HttpOnly_") || !line.startsWith("#")) &&
                        line.contains("youtube.com") && line.count { it == '\t' } >= 6
                }
            }
        }.getOrDefault(0)
    }

    /**
     * Imports a browser-exported Netscape cookies.txt. Only YouTube cookie
     * lines are kept, and the file stays in the app's private storage.
     */
    suspend fun importCookies(context: Context, uri: Uri): String = withContext(Dispatchers.IO) {
        val raw = context.contentResolver.openInputStream(uri)?.use { input ->
            input.bufferedReader().use { it.readText() }
        } ?: error("Could not read that cookie file")
        require(raw.length <= 2_000_000) { "That cookie file is too large" }
        val lines = raw.lineSequence()
            .map { it.trim() }
            .filter { line ->
                (line.startsWith("#HttpOnly_") || !line.startsWith("#")) &&
                    line.contains("youtube.com") && line.count { it == '\t' } >= 6
            }
            .distinct()
            .toList()
        require(lines.isNotEmpty()) {
            "No YouTube cookies were found. Export youtube.com cookies as a Netscape cookies.txt file."
        }
        cookiesFile(context).writeText(lines.joinToString("\n", postfix = "\n"))
        "Imported ${lines.size} YouTube cookie${if (lines.size == 1) "" else "s"}"
    }

    /**
     * Saves cookies captured by the in-app sign-in WebView. The WebView gives
     * a Cookie header per site; this turns it into the Netscape file yt-dlp
     * expects and keeps every entry valid for a year.
     */
    fun saveCookieHeader(context: Context, headers: Map<String, String>): Int {
        val expiry = System.currentTimeMillis() / 1000L + 365L * 24 * 60 * 60
        val lines = headers.flatMap { (domain, header) ->
            Util.netscapeCookies(header, domain, expiry).lineSequence().filter { it.isNotBlank() }.toList()
        }.distinct()
        if (lines.isEmpty()) return 0
        cookiesFile(context).writeText(lines.joinToString("\n", postfix = "\n"))
        return lines.size
    }

    /** Adds the saved session only for YouTube links, never for other sites. */
    private fun YoutubeDLRequest.useCookies(context: Context, url: String) {
        if (!isYouTube(url)) return
        val file = cookiesFile(context)
        if (file.isFile && file.length() > 0L) {
            addOption("--cookies", file.absolutePath)
        }
    }

    // ------------------------------------------------------------ link preview

    /**
     * Reads the video page without downloading the media. yt-dlp returns the
     * same format list the downloader will choose from, which lets the UI show
     * a thumbnail, duration and a size estimate for the selected section.
     */
    suspend fun probeSource(context: Context, url: String): SourcePreview = withContext(Dispatchers.IO) {
        check(initialized) { "Engine is still preparing" }
        val clean = url.trim()
        val request = YoutubeDLRequest(clean).apply {
            addOption("--dump-single-json")
            addOption("--skip-download")
            addOption("--no-playlist")
            addOption("--no-warnings")
            addOption("--socket-timeout", "20")
            addOption("--retries", "3")
            addOption("--retry-sleep", "2")
            useCookies(context, clean)
        }

        var lastFailure = ""
        val finished = try {
            val response = YoutubeDL.getInstance().execute(request)
            if (response.exitCode != 0) lastFailure = response.out + "\n" + response.err
            response
        } catch (t: Throwable) {
            lastFailure = t.message.orEmpty()
            null
        }
        if (finished == null || finished.exitCode != 0) {
            if (isYouTube(clean) && needsYouTubeAuth(lastFailure)) {
                throw YouTubeAuthRequiredException(authMessage(context))
            }
            throw IllegalStateException(friendlyError(lastFailure, "", finished?.exitCode ?: -1))
        }

        val raw = finished.out
        val open = raw.indexOf('{')
        val close = raw.lastIndexOf('}')
        if (open < 0 || close <= open) {
            throw IllegalStateException("No video details came back for this link")
        }
        parseSource(clean, JSONObject(raw.substring(open, close + 1)))
    }

    private fun parseSource(url: String, json: JSONObject): SourcePreview {
        val id = json.optString("id").trim()
        val extractor = json.optString("extractor").lowercase(Locale.US)
        val isYouTube = id.isNotBlank() &&
            (extractor.contains("youtube") || url.contains("youtu", ignoreCase = true))

        var duration = json.optDouble("duration", 0.0)
        if (!duration.isFinite() || duration <= 0) {
            duration = Util.parseTime(json.optString("duration_string")) ?: 0.0
        }

        val videoTracks = mutableListOf<SourceTrack>()
        val combinedTracks = mutableListOf<SourceTrack>()
        var bestAudioBytes = 0L
        var bestAudioRate = -1.0

        val formats = json.optJSONArray("formats")
        if (formats != null) {
            for (index in 0 until formats.length()) {
                val format = formats.optJSONObject(index) ?: continue
                val vcodec = format.optString("vcodec", "none")
                val acodec = format.optString("acodec", "none")
                val bytes = formatBytes(format, duration)

                if (vcodec == "none" && acodec != "none") {
                    val rate = format.optDouble("abr", 0.0)
                        .takeIf { it.isFinite() && it > 0 }
                        ?: format.optDouble("tbr", 0.0)
                    if (bytes > 0 && rate > bestAudioRate) {
                        bestAudioRate = rate
                        bestAudioBytes = bytes
                    }
                    continue
                }
                if (vcodec == "none") continue

                val height = format.optInt("height", 0)
                if (height <= 0 || bytes <= 0) continue
                val track = SourceTrack(
                    height = height,
                    tbrKbps = format.optDouble("tbr", 0.0).takeIf { it.isFinite() } ?: 0.0,
                    bytes = bytes,
                )
                if (acodec == "none") videoTracks += track else combinedTracks += track
            }
        }

        if (videoTracks.isEmpty() && combinedTracks.isEmpty()) {
            val height = json.optInt("height", 0)
            val bytes = formatBytes(json, duration)
            if (height > 0 && bytes > 0) {
                combinedTracks += SourceTrack(height, 0.0, bytes)
            }
        }

        if (bestAudioBytes <= 0 && duration > 0) {
            // yt-dlp normally reports audio size; this is a conservative fallback.
            bestAudioBytes = (160_000.0 / 8.0 * duration).toLong()
        }

        val maxHeight = (videoTracks + combinedTracks).maxOfOrNull { it.height }
            ?: json.optInt("height", 0)

        var thumbnail = json.optString("thumbnail").trim()
        if (thumbnail.isBlank() && isYouTube && id.isNotBlank()) {
            thumbnail = "https://i.ytimg.com/vi/$id/hqdefault.jpg"
        }

        return SourcePreview(
            url = url,
            pageUrl = json.optString("webpage_url").ifBlank { url },
            videoId = id,
            isYouTube = isYouTube,
            title = json.optString("title").trim().ifBlank { "Untitled video" },
            channel = json.optString("uploader")
                .ifBlank { json.optString("channel") }
                .ifBlank { json.optString("uploader_id") }
                .trim(),
            durationSec = if (duration.isFinite()) duration.coerceAtLeast(0.0) else 0.0,
            thumbnail = thumbnail,
            maxHeight = maxHeight,
            videoTracks = videoTracks,
            combinedTracks = combinedTracks,
            audioBytes = bestAudioBytes,
        )
    }

    private fun formatBytes(format: JSONObject, duration: Double): Long {
        val exact = format.optLong("filesize", 0L)
        if (exact > 0) return exact
        val approx = format.optLong("filesize_approx", 0L)
        if (approx > 0) return approx
        val tbr = format.optDouble("tbr", 0.0)
        return if (tbr.isFinite() && tbr > 0 && duration > 0) {
            (tbr * 1000.0 / 8.0 * duration).toLong()
        } else 0L
    }

    // ---------------------------------------------------------------- download

    suspend fun download(
        context: Context,
        url: String,
        quality: Quality,
        mode: DownloadMode,
        requestedName: String,
        startSec: Double?,
        endSec: Double?,
        expectedBytes: Long? = null,
        onProgress: (Float) -> Unit,
        onLine: (String) -> Unit,
    ): DownloadOutcome = withContext(Dispatchers.IO) {
        check(initialized) { "Engine is still preparing" }
        require((startSec == null) == (endSec == null)) { "Both section boundaries are required" }
        if (startSec != null && endSec != null) {
            require(startSec >= 0.0 && endSec > startSec) { "Invalid section range" }
        }

        val p = paths(context)
        downloadCancelled = false
        val destinationDir = if (mode == DownloadMode.AUDIO_ONLY) p.audio else p.sources
        // Strip only a real media extension, so a name like "take 2.5" keeps its dot.
        val requested = requestedName.trim().ifBlank { "footage" }
        val requestedExt = requested.substringAfterLast('.', "").lowercase(Locale.US)
        val requestedBase =
            if (requestedExt in VIDEO_EXTS || requestedExt in AUDIO_EXTS) {
                requested.substringBeforeLast('.')
            } else {
                requested
            }
        val safeName = Util.slug(requestedBase).ifBlank { "footage" }.take(80)
        // A stable staging folder per selection lets a failed long download resume
        // where it stopped instead of starting again from zero.
        val signature = Integer.toHexString(
            "$url|${quality.name}|${mode.name}|${startSec ?: 0.0}|${endSec ?: 0.0}".hashCode(),
        )
        val staging = File(destinationDir, ".partial-$signature")
        val partialBytes = if (staging.isDirectory) {
            staging.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        } else {
            0L
        }
        ensureFreeSpace(destinationDir, expectedBytes, partialBytes)
        check(staging.isDirectory || staging.mkdirs()) {
            "Could not create a temporary download folder"
        }
        var keepPartial = false
        try {
            val request = YoutubeDLRequest(url.trim()).apply {
                val selector = when (mode) {
                    DownloadMode.VIDEO_AUDIO -> quality.selector
                    DownloadMode.VIDEO_ONLY -> quality.videoSelector
                    // AAC first: it is hardware-decoded everywhere, while Opus
                    // has to be re-encoded before most editors accept it.
                    DownloadMode.AUDIO_ONLY -> "ba[acodec^=mp4a]/ba"
                }
                addOption("-f", selector)
                if (mode == DownloadMode.VIDEO_AUDIO) {
                    addOption("--merge-output-format", "mp4/mkv")
                } else if (mode == DownloadMode.AUDIO_ONLY) {
                    addOption("-x")
                    addOption("--audio-format", "mp3")
                    addOption("--audio-quality", "0")
                }
                addOption("-o", File(staging, "$safeName.%(ext)s").absolutePath)
                addOption("--no-playlist")
                addOption("--no-mtime")
                addOption("--write-info-json")
                addOption("--no-simulate")
                addOption("--no-overwrites")
                addOption("--retries", "10")
                addOption("--fragment-retries", "10")
                addOption("--retry-sleep", "2")
                addOption("--socket-timeout", "30")
                // A few parallel fragments make section and long downloads much
                // faster without the memory spike of dozens of connections.
                addOption("--concurrent-fragments", fragmentCount(context).toString())
                addOption("--print", "after_move:filepath")
                useCookies(context, url)
                if (startSec != null && endSec != null) {
                    addOption("--download-sections", "*${Util.clock(startSec)}-${Util.clock(endSec)}")
                }
            }

            var lastFailure = ""
            val finished = try {
                val result = YoutubeDL.getInstance().execute(request, DOWNLOAD_ID) { percent, _, line ->
                    onProgress((percent / 100f).coerceIn(0f, 1f))
                    if (!line.isNullOrBlank()) onLine(line)
                }
                if (result.exitCode != 0) lastFailure = result.out + "\n" + result.err
                result
            } catch (t: Throwable) {
                val detail = t.message.orEmpty()
                if (downloadCancelled || detail.contains("cancel", ignoreCase = true) ||
                    t is InterruptedException
                ) {
                    throw IllegalStateException("Download cancelled")
                }
                lastFailure = detail
                null
            }

            if (downloadCancelled) throw IllegalStateException("Download cancelled")
            if (finished == null || finished.exitCode != 0) {
                if (isYouTube(url) && needsYouTubeAuth(lastFailure)) {
                    throw YouTubeAuthRequiredException(authMessage(context))
                }
                throw IllegalStateException(
                    friendlyError(lastFailure, "", finished?.exitCode ?: -1),
                )
            }

            val allowedExtensions = when (mode) {
                DownloadMode.AUDIO_ONLY -> setOf("mp3", "m4a", "aac", "wav", "opus", "ogg", "flac")
                else -> VIDEO_EXTS
            }
            val printed = finished.out.lineSequence()
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .lastOrNull { candidate ->
                    val file = File(candidate)
                    file.isFile && file.length() > 0L &&
                        file.extension.lowercase(Locale.US) in allowedExtensions
                }
            val downloaded = printed?.let(::File) ?: staging.walkTopDown()
                .filter { it.isFile && it.length() > 0L &&
                    it.extension.lowercase(Locale.US) in allowedExtensions }
                .maxByOrNull { it.lastModified() }
                ?: throw IllegalStateException(
                    "yt-dlp finished without producing the requested ${mode.label.lowercase(Locale.US)} file"
                )
            val destination = Util.uniqueFile(destinationDir, "$safeName.${downloaded.extension}")
            if (!downloaded.renameTo(destination)) {
                downloaded.copyTo(destination, overwrite = false)
                downloaded.delete()
            }
            if (!destination.isFile || destination.length() <= 0L) {
                destination.delete()
                throw IllegalStateException("Downloaded file could not be saved")
            }
            // Keep yt-dlp's metadata sidecar beside the finished source when present.
            // yt-dlp names it after the output base, not after the media extension.
            val metadata = staging.listFiles()
                ?.filter { it.isFile && it.name.lowercase(Locale.US).endsWith(".info.json") }
                ?.maxByOrNull { it.lastModified() }
            if (metadata != null) {
                val metadataDestination = File(
                    destination.parentFile,
                    destination.nameWithoutExtension + ".info.json",
                )
                runCatching {
                    if (!metadata.renameTo(metadataDestination)) {
                        metadata.copyTo(metadataDestination, overwrite = false)
                        metadata.delete()
                    }
                }.onFailure { onLine("Metadata sidecar could not be moved: ${it.message}") }
            }
            onProgress(1f)
            DownloadOutcome(destination, finished.out)
        } catch (t: Throwable) {
            // A cancelled or brand-new failed job has nothing worth keeping.
            // A failed long download keeps its fragments so the next try resumes.
            val hasData = staging.listFiles()?.any { it.isFile && it.length() > 0L } == true
            keepPartial = hasData && (!downloadCancelled || keepPartialOnCancel)
            throw t
        } finally {
            if (!keepPartial) staging.deleteRecursively()
        }
    }

    /** Removes abandoned resume folders so they cannot fill the phone forever. */
    private fun cleanStaleStaging(context: Context) {
        val cutoff = System.currentTimeMillis() - 21L * 24L * 60L * 60L * 1000L
        val p = paths(context)
        listOf(p.sources, p.audio).forEach { dir ->
            dir.listFiles()?.forEach { folder ->
                if (folder.isDirectory && folder.name.startsWith(".partial-")) {
                    val newest = folder.walkTopDown()
                        .filter { it.isFile }
                        .maxOfOrNull { it.lastModified() }
                        ?: folder.lastModified()
                    if (newest < cutoff) runCatching { folder.deleteRecursively() }
                }
            }
        }
    }

    fun cancelDownload(keepPartial: Boolean = false) {
        keepPartialOnCancel = keepPartial
        downloadCancelled = true
        runCatching { YoutubeDL.getInstance().destroyProcessById(DOWNLOAD_ID) }
    }

    private fun isYouTube(url: String): Boolean {
        val lower = url.lowercase(Locale.US)
        return "youtube.com" in lower || "youtu.be" in lower
    }

    private fun authMessage(context: Context): String =
        if (hasCookies(context)) {
            "Your YouTube sign-in has expired. Sign in again to keep full-quality downloads working."
        } else {
            "YouTube wants a signed-in account for this video. Sign in to YouTube once and Footage Bench will reuse that session for full-quality downloads."
        }

    /**
     * More fragments on a capable phone, fewer on a low-RAM one. The old fixed
     * value of one made long and section downloads needlessly slow.
     */
    private fun fragmentCount(context: Context): Int {
        val manager = context.getSystemService(android.app.ActivityManager::class.java)
        val info = android.app.ActivityManager.MemoryInfo()
        manager?.getMemoryInfo(info)
        val totalGb = info.totalMem.toDouble() / (1024.0 * 1024.0 * 1024.0)
        return when {
            manager?.isLowRamDevice == true || totalGb < 2.5 -> 1
            totalGb < 5.0 -> 3
            else -> 4
        }
    }

    /**
     * Recognises every yt-dlp message that a signed-in YouTube session fixes:
     * the bot check, expired cookies and age/account gates. Only ever applied
     * to YouTube links, so a generic "sign in" from another site is ignored.
     */
    private fun needsYouTubeAuth(text: String): Boolean {
        val lower = text.lowercase(Locale.US)
        return "not a bot" in lower ||
            "sign in to confirm" in lower ||
            "sign in to continue" in lower ||
            "cookies are no longer valid" in lower ||
            "login required" in lower ||
            "confirm your age" in lower ||
            "age-restricted" in lower
    }

    private fun ensureFreeSpace(dir: File, expectedBytes: Long?, alreadyOnDisk: Long = 0L) {
        val free = dir.usableSpace
        if (free <= 0) return
        val base = if (expectedBytes != null && expectedBytes > 0) {
            (expectedBytes * 1.4).toLong() + 64L * 1024 * 1024
        } else {
            150L * 1024 * 1024
        }
        val needed = (base - alreadyOnDisk).coerceAtLeast(32L * 1024 * 1024)
        if (free < needed) {
            throw IllegalStateException(
                "Not enough free storage: ${Util.bytes(free)} available, about " +
                    "${Util.bytes(needed)} more needed. Free some space and try again.",
            )
        }
    }

    /** Turns yt-dlp's noisy failure output into one clear, actionable sentence. */
    private fun friendlyError(out: String, err: String, exitCode: Int): String {
        val text = "$err\n$out"
        val lower = text.lowercase(Locale.US)
        val hint = when {
            "no space left" in lower || "disk full" in lower ->
                "Storage is full. Free some space and try again."
            "sign in to confirm" in lower || "not a bot" in lower ->
                "YouTube asked for a signed-in session. Open the YouTube account card, sign in once, then retry."
            "requested format is not available" in lower ->
                "That quality is not offered for this video. Pick Best and try again."
            "http error 403" in lower || "403: forbidden" in lower ->
                "The source refused the download. Use the yt-dlp action on Get and retry."
            "video unavailable" in lower || "private video" in lower ||
                "removed by the uploader" in lower ->
                "This video is not available. Check the link or its permissions."
            "unsupported url" in lower ->
                "That link is not supported. Paste a direct video or YouTube link."
            "timed out" in lower || "connection" in lower ->
                "The connection dropped. Check your internet and try again."
            else -> null
        }
        val errorLine = text.lineSequence()
            .map { it.trim() }
            .lastOrNull { it.startsWith("ERROR", ignoreCase = true) }
        val detail = errorLine
            ?.substringAfter(':', errorLine)
            ?.trim()
            ?.take(240)
            ?.takeIf { it.isNotBlank() }
            ?: text.lineSequence()
                .map { it.trim() }
                .lastOrNull { it.isNotBlank() }
                ?.take(240)
                .orEmpty()
                .ifBlank { "yt-dlp exited with code $exitCode" }
        return if (hint != null) "$hint\n$detail" else "Download failed: $detail"
    }

    suspend fun updateDownloader(context: Context): String = withContext(Dispatchers.IO) {
        val before = runCatching { YoutubeDL.getInstance().version(context) }.getOrNull()
        // Nightly is yt-dlp's recommended channel for regular users because
        // stable releases can lag behind extractor fixes when sites change.
        YoutubeDL.getInstance().updateYoutubeDL(context, YoutubeDL.UpdateChannel.NIGHTLY)
        val after = runCatching { YoutubeDL.getInstance().version(context) }.getOrNull()
        "yt-dlp updated: ${before ?: "bundled"} → ${after ?: "latest"}"
    }

    suspend fun recordDownload(
        context: Context,
        file: File,
        url: String,
        quality: Quality,
        startSec: Double?,
        endSec: Double?,
        mode: DownloadMode,
    ) = withContext(Dispatchers.IO) {
        val p = paths(context)
        val isAudio = mode == DownloadMode.AUDIO_ONLY
        val info = if (isAudio) null else probe(context, file)
        val json = JSONObject()
            .put("type", if (isAudio) "audio_download" else "download")
            .put("source_url", url)
            .put("requested_quality", quality.label)
            .put("download_mode", mode.name)
            .put("clip_file", Util.relative(p.root, file))
            .put("width", info?.width ?: 0)
            .put("height", info?.height ?: 0)
            .put("duration_seconds", info?.durationSec ?: 0.0)
            .put("start_time", startSec?.let { Util.longClock(it) } ?: "full")
            .put("end_time", endSec?.let { Util.longClock(it) } ?: "full")
            .put("downloaded_at", Util.isoNow())
            .put("review_status", "needs_approval")
        val manifest = Util.uniqueFile(
            p.reports,
            Util.slug(file.nameWithoutExtension).take(70) + ".download.json",
        )
        manifest.writeText(json.toString(2))
        manifest
    }

    // ------------------------------------------------------------------ probe

    private fun ffmpegBin(context: Context) =
        File(context.applicationInfo.nativeLibraryDir, "libffmpeg.so")

    private fun ffprobeBin(context: Context) =
        File(context.applicationInfo.nativeLibraryDir, "libffprobe.so")

    private fun ffmpegLibs(context: Context) =
        File(context.noBackupFilesDir, "youtubedl-android/packages/ffmpeg/usr/lib")

    suspend fun probe(context: Context, file: File): MediaInfo? = withContext(Dispatchers.IO) {
        runCatching {
            val pb = ProcessBuilder(
                ffprobeBin(context).absolutePath,
                "-v", "quiet",
                "-print_format", "json",
                "-show_format",
                "-show_streams",
                "-i", file.absolutePath,
            )
            pb.environment()["LD_LIBRARY_PATH"] =
                ffmpegLibs(context).absolutePath + ":" + context.applicationInfo.nativeLibraryDir
            pb.redirectErrorStream(true)
            val process = pb.start()
            val text = process.inputStream.bufferedReader().use { it.readText() }
            process.waitFor()
            val start = text.indexOf('{')
            val end = text.lastIndexOf('}')
            if (start < 0 || end <= start) return@runCatching null
            val json = JSONObject(text.substring(start, end + 1))
            val streams = json.optJSONArray("streams") ?: return@runCatching null
            var video: JSONObject? = null
            var audio: JSONObject? = null
            for (i in 0 until streams.length()) {
                val stream = streams.getJSONObject(i)
                when (stream.optString("codec_type")) {
                    "video" -> if (video == null) video = stream
                    "audio" -> if (audio == null) audio = stream
                }
            }
            val duration = json.optJSONObject("format")?.optString("duration")?.toDoubleOrNull()
                ?: video?.optString("duration")?.toDoubleOrNull()
                ?: 0.0
            MediaInfo(
                durationSec = duration,
                width = video?.optInt("width") ?: 0,
                height = video?.optInt("height") ?: 0,
                fps = parseFps(video?.optString("avg_frame_rate") ?: video?.optString("r_frame_rate")),
                videoCodec = video?.optString("codec_name").orEmpty(),
                audioCodec = audio?.optString("codec_name").orEmpty(),
            )
        }.getOrNull()
    }

    private fun parseFps(rate: String?): Double {
        if (rate.isNullOrBlank()) return 0.0
        val parts = rate.split("/")
        return if (parts.size == 2) {
            val num = parts[0].toDoubleOrNull() ?: return 0.0
            val den = parts[1].toDoubleOrNull() ?: return 0.0
            if (den == 0.0) 0.0 else num / den
        } else {
            rate.toDoubleOrNull() ?: 0.0
        }
    }

    // ----------------------------------------------------------------- ffmpeg

    suspend fun ffmpeg(
        context: Context,
        args: List<String>,
        durationSec: Double,
        onProgress: (Float) -> Unit,
        onLine: (String) -> Unit,
    ): Int = withContext(Dispatchers.IO) {
        val command = mutableListOf(
            ffmpegBin(context).absolutePath,
            "-hide_banner", "-nostdin", "-y",
            // Keep FFmpeg from spawning a large worker pool on 4 GB phones.
            "-filter_threads", "1",
            "-filter_complex_threads", "1",
        )
        command.addAll(args)
        onLine("$ ffmpeg ${args.joinToString(" ")}")

        val pb = ProcessBuilder(command).redirectErrorStream(true)
        pb.environment()["LD_LIBRARY_PATH"] =
            ffmpegLibs(context).absolutePath + ":" + context.applicationInfo.nativeLibraryDir
        pb.environment()["HOME"] = context.filesDir.absolutePath
        pb.environment()["TMPDIR"] = context.cacheDir.absolutePath

        val process = pb.start()
        activeProcess.set(process)
        try {
            val reader = process.inputStream.bufferedReader()
            val line = StringBuilder()
            while (true) {
                val c = reader.read()
                if (c == -1) break
                if (c == '\n'.code || c == '\r'.code) {
                    if (line.isNotEmpty()) {
                        val text = line.toString()
                        line.setLength(0)
                        onLine(text)
                        if (durationSec > 0.0) {
                            Util.parseFfmpegTime(text)?.let { t ->
                                onProgress((t / durationSec).toFloat().coerceIn(0f, 1f))
                            }
                        }
                    }
                } else if (line.length < 4000) {
                    line.append(c.toChar())
                }
            }
            if (line.isNotEmpty()) onLine(line.toString())
            process.waitFor()
        } finally {
            activeProcess.compareAndSet(process, null)
        }
        process.exitValue()
    }

    fun cancelFfmpeg() {
        activeProcess.getAndSet(null)?.let { process ->
            runCatching { process.destroy() }
            if (process.isAlive) runCatching { process.destroyForcibly() }
        }
    }

    // ------------------------------------------------------------------- edit

    suspend fun edit(
        context: Context,
        req: EditRequest,
        onLine: (String) -> Unit,
        onProgress: (Float) -> Unit,
    ): EditOutcome = withContext(Dispatchers.IO) {
        val p = paths(context)
        val clipDur = (req.endSec - req.startSec).coerceAtLeast(0.1)
        val base = Util.slug(req.input.nameWithoutExtension).take(60)
        val stamp = Util.stamp(req.startSec) + "-" + Util.stamp(req.endSec)
        val cropFilter = req.crop?.let { "crop=${it.w}:${it.h}:${it.x}:${it.y}" }
        val reencode = req.precise || cropFilter != null
        val suffix = if (cropFilter != null) "_crop" else ""
        // Matroska carries codecs that MP4 cannot; keep the source's container for lossless cuts.
        val container = if (reencode) {
            "mp4"
        } else {
            when (req.input.extension.lowercase(Locale.US)) {
                "webm", "mkv" -> "mkv"
                else -> "mp4"
            }
        }
        val outVideo = Util.uniqueFile(p.processed, "${base}_${stamp}${suffix}.$container")

        onLine("Source: ${req.input.name} (${req.sourceWidth}x${req.sourceHeight})")
        onLine("Range: ${Util.shortClock(req.startSec)} → ${Util.shortClock(req.endSec)}")

        val videoArgs = mutableListOf<String>()
        videoArgs += listOf("-ss", String.format(Locale.US, "%.3f", req.startSec))
        if (reencode) {
            videoArgs += listOf("-i", req.input.absolutePath)
            videoArgs += listOf("-t", String.format(Locale.US, "%.3f", clipDur))
            cropFilter?.let {
                videoArgs += listOf("-vf", it)
            }
            videoArgs += listOf("-map", "0:v:0", "-map", "0:a?")
            videoArgs += listOf(
                "-c:v", "libx264", "-preset", "veryfast", "-crf", "20",
                "-pix_fmt", "yuv420p", "-c:a", "aac", "-b:a", "192k",
                "-movflags", "+faststart",
            )
        } else {
            videoArgs += listOf("-to", String.format(Locale.US, "%.3f", req.endSec))
            videoArgs += listOf("-i", req.input.absolutePath)
            videoArgs += listOf("-map", "0:v:0", "-map", "0:a?")
            videoArgs += listOf("-c", "copy", "-avoid_negative_ts", "make_zero")
            if (container == "mp4") videoArgs += listOf("-movflags", "+faststart")
        }
        videoArgs += outVideo.absolutePath

        val videoCode = ffmpeg(context, videoArgs, clipDur, onProgress, onLine)
        val video = outVideo.takeIf { videoCode == 0 && it.isFile && it.length() > 0 }
        if (video == null) onLine("Video step failed (exit $videoCode)")
        else onLine("Video saved: ${video.name} (${Util.bytes(video.length())})")

        var audio: File? = null
        if (video != null && req.audioMode != AudioMode.NONE) {
            if (!req.hasAudio) {
                onLine("No audio track found — skipping audio extraction")
            } else {
                val ext = if (req.audioMode == AudioMode.WAV) "wav" else "m4a"
                val outAudio = Util.uniqueFile(p.audio, "${base}_${stamp}.$ext")
                val audioArgs = mutableListOf(
                    "-ss", String.format(Locale.US, "%.3f", req.startSec),
                    "-i", req.input.absolutePath,
                    "-t", String.format(Locale.US, "%.3f", clipDur),
                    "-vn", "-map", "0:a:0",
                )
                if (req.audioMode == AudioMode.WAV) {
                    audioArgs += listOf("-c:a", "pcm_s16le", "-ar", "48000")
                } else {
                    audioArgs += listOf("-c:a", "aac", "-b:a", "192k")
                }
                audioArgs += outAudio.absolutePath
                val audioCode = ffmpeg(context, audioArgs, clipDur, onProgress, onLine)
                audio = outAudio.takeIf { audioCode == 0 && it.isFile && it.length() > 0 }
                if (audio == null) onLine("Audio step failed (exit $audioCode)")
                else onLine("Audio saved: ${audio.name}")
            }
        }

        var sheet: File? = null
        if (video != null && req.makeSheet) {
            val sheetSource = video
            val sheetStart = 0.0
            val sheetEnd = clipDur
            val outSheet = Util.uniqueFile(p.sheets, "${base}_${stamp}_sheet.jpg")
            sheet = makeContactSheet(context, sheetSource, sheetStart, sheetEnd, outSheet, onLine)
            if (sheet != null) onLine("Contact sheet saved: ${sheet.name}")
        }

        val manifest = if (video != null) {
            val json = JSONObject()
                .put("type", "edited_clip")
                .put("scene", req.scene)
                .put("character", req.character)
                .put("action", req.action)
                .put("resolution", "${req.sourceWidth}x${req.sourceHeight}")
                .put("quality", qualityLabel(req.sourceWidth, req.sourceHeight))
                .put("source_video", Util.relative(p.root, req.input))
                .put("clip_file", Util.relative(p.root, video))
                .put("audio_file", audio?.let { Util.relative(p.root, it) } ?: "")
                .put("contact_sheet", sheet?.let { Util.relative(p.root, it) } ?: "")
                .put("start_time", Util.longClock(req.startSec))
                .put("end_time", Util.longClock(req.endSec))
                .put("duration_seconds", clipDur)
                .put("crop", cropFilter ?: "none")
                .put("audio", req.audioMode.label)
                .put("review_status", "needs_approval")
                .put("created_at", Util.isoNow())
                .put("notes", "")
            val outManifest = Util.uniqueFile(p.reports, "${base}_${stamp}.json")
            outManifest.writeText(json.toString(2))
            outManifest
        } else null

        EditOutcome(video, audio, sheet, manifest)
    }

    private suspend fun makeContactSheet(
        context: Context,
        source: File,
        startSec: Double,
        endSec: Double,
        out: File,
        onLine: (String) -> Unit,
    ): File? {
        val duration = (endSec - startSec).coerceAtLeast(1.0)
        val interval = (duration / 9.0).coerceAtLeast(0.4)
        val filter = "fps=1/$interval,scale=480:-2,tile=3x3:padding=4:margin=4"
        val args = listOf(
            "-ss", String.format(Locale.US, "%.3f", startSec),
            "-i", source.absolutePath,
            "-vf", filter,
            "-frames:v", "1",
            "-q:v", "3",
            out.absolutePath,
        )
        val code = ffmpeg(context, args, 0.0, {}, onLine)
        if (code == 0 && out.isFile && out.length() > 0) return out

        onLine("Tile sheet failed (exit $code) — saving individual frames instead")
        val framesDir = File(out.parentFile, out.nameWithoutExtension + "_frames").apply { mkdirs() }
        val frameArgs = listOf(
            "-ss", String.format(Locale.US, "%.3f", startSec),
            "-i", source.absolutePath,
            "-t", String.format(Locale.US, "%.3f", duration),
            "-vf", "fps=1/$interval,scale=480:-2",
            "-frames:v", "9",
            File(framesDir, "frame_%02d.jpg").absolutePath,
        )
        val frameCode = ffmpeg(context, frameArgs, 0.0, {}, onLine)
        return if (frameCode == 0) framesDir else null
    }

    private fun qualityLabel(w: Int, h: Int): String = when {
        h >= 2000 -> "4K"
        h >= 1000 -> "1080p"
        h >= 700 -> "720p"
        else -> "${w}x${h}"
    }

    // ---------------------------------------------------------------- library

    suspend fun library(context: Context): LibrarySnapshot = withContext(Dispatchers.IO) {
        val p = paths(context)
        val folders = p.root.listFiles()
            ?.filter { it.isDirectory }
            ?.sortedBy { it.name }
            ?.map { dir ->
                val files = dir.walkTopDown()
                    .filter { it.isFile }
                    .sortedByDescending { it.lastModified() }
                    .toList()
                FolderView(dir.name, files, files.sumOf { it.length() })
            } ?: emptyList()
        val videos = folders.asSequence()
            .flatMap { it.files.asSequence() }
            .filter { it.extension.lowercase(Locale.US) in VIDEO_EXTS }
            .sortedByDescending { it.lastModified() }
            .toList()
        LibrarySnapshot(videos, folders)
    }

    suspend fun importFile(context: Context, uri: Uri, displayName: String): File =
        withContext(Dispatchers.IO) {
            val dest = Util.uniqueFile(paths(context).sources, Util.slug(displayName))
            context.contentResolver.openInputStream(uri)?.use { input ->
                dest.outputStream().use { output -> input.copyTo(output) }
            } ?: throw IllegalStateException("Cannot read the selected file")
            dest
        }

    fun displayName(context: Context, uri: Uri): String? {
        var name: String? = null
        context.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) name = cursor.getString(idx)
            }
        }
        return name
    }

    suspend fun writeBrief(context: Context): File = withContext(Dispatchers.IO) {
        val p = paths(context)
        val all = p.root.walkTopDown().filter { it.isFile }.toList()
        val videos = all.filter { it.extension.lowercase(Locale.US) in VIDEO_EXTS }
            .sortedBy { it.absolutePath }
        val sheets = all.filter {
            it.parentFile?.name == "09_Contact_Sheets" &&
                it.extension.lowercase(Locale.US) in setOf("jpg", "jpeg", "png")
        }.sortedBy { it.absolutePath }
        val manifests = all.filter { it.extension.lowercase(Locale.US) == "json" }.sortedBy { it.absolutePath }

        val sb = StringBuilder()
        sb.appendLine("# GTA Footage Bench — Claude Code brief")
        sb.appendLine()
        sb.appendLine("Generated: ${Util.isoNow()}")
        sb.appendLine("Library root: `${p.root.absolutePath}`")
        sb.appendLine()
        sb.appendLine("## Ground rules")
        sb.appendLine("- Work on copies in `08_Processed_Clips`; never modify `01_Original_Sources`.")
        sb.appendLine("- Never upscale. Keep native resolution, frame rate and audio quality.")
        sb.appendLine("- Do not remove or disguise watermarks. Crop only what the user is allowed to crop.")
        sb.appendLine("- Use the contact sheets in `09_Contact_Sheets` for quick visual inspection.")
        sb.appendLine("- Put finished analysis in `10_Claude_Reports_and_Manifests/CLAUDE_REVIEW.md`.")
        sb.appendLine("- Keep every `review_status` as `needs_approval` until the user approves it.")
        sb.appendLine()
        sb.appendLine("## Folders")
        sb.appendLine()
        sb.appendLine("| Folder | What goes there |")
        sb.appendLine("| --- | --- |")
        sb.appendLine("| 01_Original_Sources | Untouched downloads and imports |")
        sb.appendLine("| 02_4K_and_1080p_References | Best-quality reference recordings |")
        sb.appendLine("| 03_Prison_Prologue | Prison prologue footage |")
        sb.appendLine("| 04_Character_Actions | Walking, stopping, turning, idle |")
        sb.appendLine("| 05_Interactions | Talking, prompts, actions |")
        sb.appendLine("| 06_Camera_Angles | Left, right, front, rear views |")
        sb.appendLine("| 07_Clean_Audio | Ambience, dialogue, footsteps, effects |")
        sb.appendLine("| 08_Processed_Clips | Trimmed and cropped clips |")
        sb.appendLine("| 09_Contact_Sheets | Frame previews |")
        sb.appendLine("| 10_Claude_Reports_and_Manifests | Timestamps, labels, clip metadata |")
        sb.appendLine()
        sb.appendLine("## Clips (${videos.size})")
        sb.appendLine()
        if (videos.isEmpty()) {
            sb.appendLine("_No clips yet._")
        } else {
            videos.forEach { file ->
                sb.appendLine("- `${Util.relative(p.root, file)}` · ${Util.bytes(file.length())}")
            }
        }
        sb.appendLine()
        sb.appendLine("## Contact sheets (${sheets.size})")
        sb.appendLine()
        if (sheets.isEmpty()) sb.appendLine("_No contact sheets yet._")
        else sheets.forEach { sb.appendLine("- `${Util.relative(p.root, it)}`") }
        sb.appendLine()
        sb.appendLine("## Manifests (${manifests.size})")
        sb.appendLine()
        if (manifests.isEmpty()) sb.appendLine("_No manifests yet._")
        else manifests.forEach { sb.appendLine("- `${Util.relative(p.root, it)}`") }
        sb.appendLine()
        sb.appendLine("## Manifest schema")
        sb.appendLine()
        sb.appendLine("```json")
        sb.appendLine("{")
        sb.appendLine("  \"scene\": \"prison_prologue\",")
        sb.appendLine("  \"character\": \"lucia\",")
        sb.appendLine("  \"action\": \"walking_forward\",")
        sb.appendLine("  \"quality\": \"4K\",")
        sb.appendLine("  \"audio\": \"prison_ambience\",")
        sb.appendLine("  \"start_time\": \"00:12:34.200\",")
        sb.appendLine("  \"end_time\": \"00:12:41.800\",")
        sb.appendLine("  \"review_status\": \"needs_approval\"")
        sb.appendLine("}")
        sb.appendLine("```")
        sb.appendLine()
        sb.appendLine("## Tasks")
        sb.appendLine()
        sb.appendLine("1. Review every contact sheet and classify the clip: scene, character, action.")
        sb.appendLine("2. Check for duplicates, speed changes and bad cuts; record confidence (0–1).")
        sb.appendLine("3. Fill or correct the matching JSON manifest. Do not invent timestamps.")
        sb.appendLine("4. Write `CLAUDE_REVIEW.md` with a table of clips, issues and suggested fixes.")
        sb.appendLine("5. Wait for approval before marking anything `approved`.")

        val out = File(p.reports, "CLAUDE_BRIEF.md")
        out.writeText(sb.toString())
        out
    }
}
