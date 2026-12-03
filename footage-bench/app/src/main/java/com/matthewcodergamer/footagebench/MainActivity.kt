@file:OptIn(ExperimentalMaterial3Api::class)

package com.matthewcodergamer.footagebench

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.ceil
import java.io.File
import java.net.URL
import java.util.Locale

class MainActivity : ComponentActivity() {

    private val appScope = CoroutineScope(
        SupervisorJob() + Dispatchers.Main.immediate +
            CoroutineExceptionHandler { _, throwable ->
                busy = false
                progress = 0f
                lastDone = "FAILED: ${throwable.message ?: "Something went wrong"}"
                DownloadService.stop(this)
            },
    )

    private var engineReady by mutableStateOf(false)
    private var engineStarting by mutableStateOf(false)
    private var engineStatus by mutableStateOf("Preparing engine…")
    private var ytdlpVersion by mutableStateOf("")
    private var busy by mutableStateOf(false)
    private var progress by mutableStateOf(0f)
    private var logText by mutableStateOf("")
    private var lastDone by mutableStateOf("")
    private var cookiesPresent by mutableStateOf(false)
    private var authRequired by mutableStateOf(false)
    private var showAccountSheet by mutableStateOf(false)
    private var lastCrash by mutableStateOf<String?>(null)
    private var lastServiceUpdate = 0L

    private var allFiles by mutableStateOf(false)
    private var rootPath by mutableStateOf("")

    private var clips by mutableStateOf<List<File>>(emptyList())
    private var folders by mutableStateOf<List<FolderView>>(emptyList())
    private var selectedClip by mutableStateOf<File?>(null)
    private var mediaInfo by mutableStateOf<MediaInfo?>(null)

    private var url by mutableStateOf("")
    private var quality by mutableStateOf(Quality.SMOOTH)
    private var downloadMode by mutableStateOf(DownloadMode.VIDEO_AUDIO)
    private var outputName by mutableStateOf("")
    private var outputNameManuallyEdited by mutableStateOf(false)
    private var sectionMode by mutableStateOf(false)
    private var sectionStart by mutableStateOf("")
    private var sectionEnd by mutableStateOf("")

    private var preview by mutableStateOf<SourcePreview?>(null)
    private var previewLoading by mutableStateOf(false)
    private var previewError by mutableStateOf("")
    private var previewRequestUrl by mutableStateOf("")

    private var startField by mutableStateOf("0:00")
    private var endField by mutableStateOf("")
    private var cropPreset by mutableStateOf(CropPreset.OFF)
    private var customW by mutableStateOf("")
    private var customH by mutableStateOf("")
    private var customX by mutableStateOf("")
    private var customY by mutableStateOf("")
    private var precise by mutableStateOf(false)
    private var audioMode by mutableStateOf(AudioMode.AAC)
    private var makeSheet by mutableStateOf(true)
    private var sceneField by mutableStateOf("prison_prologue")
    private var characterField by mutableStateOf("lucia")
    private var actionField by mutableStateOf("")

    private val importPicker =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            uri?.let { importSource(it) }
        }

    private val cookiePicker =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            uri?.let { importCookies(it) }
        }

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    private val youtubeLoginLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode != android.app.Activity.RESULT_OK) return@registerForActivityResult
            if (result.data?.getBooleanExtra(YouTubeLoginActivity.EXTRA_IMPORT_COOKIES, false) == true) {
                cookiePicker.launch(arrayOf("*/*"))
                return@registerForActivityResult
            }
            cookiesPresent = Engine.hasCookies(this)
            authRequired = false
            previewError = ""
            val count = Engine.cookieCount(this)
            toast("YouTube session saved — full quality unlocked")
            log("YouTube session saved ($count cookies)")
            if (url.isNotBlank()) loadPreview()
        }

    private val playerLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode != android.app.Activity.RESULT_OK) return@registerForActivityResult
            val data = result.data ?: return@registerForActivityResult
            val start = data.getDoubleExtra(PlayerActivity.EXTRA_MARK_START, -1.0)
                .takeIf { it >= 0.0 }
            val end = data.getDoubleExtra(PlayerActivity.EXTRA_MARK_END, -1.0)
                .takeIf { it >= 0.0 }
            applyPlayerMarks(start, end)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            FootageBenchTheme {
                AppRoot()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshStorage()
        refreshLibrary()
    }

    override fun onDestroy() {
        // Keep a long download's partial data so the next tap can resume it.
        Engine.cancelDownload(keepPartial = true)
        appScope.cancel()
        DownloadService.stop(this)
        super.onDestroy()
    }

    // ------------------------------------------------------------- plumbing

    private fun initEngine() {
        if (Engine.isReady()) {
            engineReady = true
            engineStatus = "Engine ready"
            ytdlpVersion = Engine.downloaderVersion(this).orEmpty()
            return
        }
        if (engineStarting) return
        engineStarting = true
        appScope.launch {
            engineStatus = "Unpacking yt-dlp and FFmpeg (first launch only — can take a minute)…"
            try {
                engineStatus = Engine.init(this@MainActivity)
                engineReady = true
                ytdlpVersion = Engine.downloaderVersion(this@MainActivity).orEmpty()
                log("Engine ready")
                refreshLibrary()
                // Probe again in case a clip was selected while the engine was unpacking.
                if (mediaInfo == null) selectedClip?.let { selectClip(it) }
            } catch (t: Throwable) {
                engineStatus = "Engine failed: ${t.message ?: t.javaClass.simpleName}"
            } finally {
                engineStarting = false
            }
        }
    }

    private fun refreshStorage() {
        allFiles = Engine.allFiles(this)
        rootPath = Engine.root(this).absolutePath
        cookiesPresent = Engine.hasCookies(this)
        lastCrash = FootageBenchApp.lastCrash(this)
    }

    private fun refreshLibrary() {
        appScope.launch {
            runCatching { Engine.library(this@MainActivity) }.onSuccess { snapshot ->
                clips = snapshot.videos
                folders = snapshot.folders
                val current = selectedClip
                if (current == null || !current.isFile) {
                    snapshot.videos.firstOrNull()?.let { selectClip(it) }
                }
            }
        }
    }

    private fun selectClip(file: File) {
        selectedClip = file
        mediaInfo = null
        startField = "0:00"
        endField = ""
        appScope.launch {
            val info = Engine.probe(this@MainActivity, file)
            if (selectedClip == file) {
                mediaInfo = info
                endField = info?.let { Util.timeLabel(it.durationSec) } ?: ""
            }
        }
    }

    private fun updateProgress(value: Float) {
        runOnUiThread { progress = value.coerceIn(0f, 1f) }
    }

    private fun log(line: String) {
        val text = line.trim()
        if (text.isEmpty()) return
        runOnUiThread {
            val next = if (logText.isEmpty()) text else logText + "\n" + text
            logText = if (next.length > 6000) next.takeLast(6000) else next
        }
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    private fun launchJob(block: suspend () -> String) {
        if (busy) {
            toast("A job is already running")
            return
        }
        busy = true
        progress = 0f
        logText = ""
        lastDone = ""
        lastServiceUpdate = 0L
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
        DownloadService.start(this, "Working…")
        appScope.launch {
            try {
                lastDone = try {
                    block()
                } catch (t: YouTubeAuthRequiredException) {
                    authRequired = true
                    "FAILED: ${t.message ?: "Sign in to YouTube to continue"}"
                } catch (t: Throwable) {
                    "FAILED: ${t.message ?: t.javaClass.simpleName}"
                }
                if (!lastDone.startsWith("FAILED")) authRequired = false
            } finally {
                busy = false
                progress = 0f
                DownloadService.stop(this@MainActivity)
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                refreshLibrary()
            }
        }
    }

    private fun cancelJob() {
        Engine.cancelDownload()
        Engine.cancelFfmpeg()
        log("Cancel requested…")
    }

    // ---------------------------------------------------------------- actions

    private fun startDownload() {
        val link = url.trim()
        if (link.isEmpty()) {
            toast("Paste a video URL first")
            return
        }
        if (!link.startsWith("http://") && !link.startsWith("https://")) {
            toast("URL must start with http:// or https://")
            return
        }

        val section: Pair<Double, Double>?
        if (sectionMode) {
            val start = Util.parseTime(sectionStart)
            val end = Util.parseTime(sectionEnd)
            val duration = previewForCurrentUrl()?.durationSec ?: 0.0
            if (start == null || end == null || end <= start ||
                (duration > 0.0 && (start >= duration || end > duration))
            ) {
                toast("Choose a valid section within the video's duration")
                return
            }
            section = start to end
        } else {
            section = null
        }

        val previewTitle = previewForCurrentUrl()?.title.orEmpty()
        val chosenName = outputName.trim().ifBlank { previewTitle }
            .ifBlank { "footage_${System.currentTimeMillis()}" }
        val safeName = Util.slug(chosenName)
        val expected = previewForCurrentUrl()?.estimateBytes(
            quality,
            section?.first,
            section?.second,
            downloadMode,
        )
        launchJob {
            log("Preparing ${downloadMode.label.lowercase(Locale.US)} download…")
            val outcome = Engine.download(
                context = this@MainActivity,
                url = link,
                quality = quality,
                mode = downloadMode,
                requestedName = safeName,
                startSec = section?.first,
                endSec = section?.second,
                expectedBytes = expected,
                onProgress = ::updateProgress,
                onLine = ::downloadLine,
            )
            val file = outcome.file
                ?: throw IllegalStateException("Download finished but no output file was found")
            Engine.recordDownload(this@MainActivity, file, link, quality, section?.first, section?.second, downloadMode)
            if (downloadMode != DownloadMode.AUDIO_ONLY) selectClip(file)
            "Saved to ${if (downloadMode == DownloadMode.AUDIO_ONLY) "Clean Audio" else "Original Sources"}: ${file.name} (${Util.bytes(file.length())})"
        }
    }

    private fun downloadLine(line: String) {
        val text = line.trim()
        if (text.isEmpty()) return
        if (text.startsWith("[download]") &&
            !text.contains("Destination") &&
            !text.contains("100%") &&
            !text.contains("ERROR")
        ) return
        if (text.startsWith("frame=") || text.startsWith("size=")) return
        log(text)
    }

    private fun startDownloaderUpdate() {
        launchJob {
            log("Checking for the latest yt-dlp nightly…")
            val message = Engine.updateDownloader(this@MainActivity)
            ytdlpVersion = Engine.downloaderVersion(this@MainActivity).orEmpty()
            message
        }
    }

    private fun startYouTubeSignIn() {
        youtubeLoginLauncher.launch(Intent(this, YouTubeLoginActivity::class.java))
    }

    private fun importCookies(uri: Uri) {
        appScope.launch {
            try {
                val message = Engine.importCookies(this@MainActivity, uri)
                cookiesPresent = Engine.hasCookies(this@MainActivity)
                authRequired = false
                previewError = ""
                log(message)
                toast(message)
                if (url.isNotBlank()) loadPreview()
            } catch (t: Throwable) {
                lastDone = "FAILED: ${t.message ?: "Could not import cookies"}"
            }
        }
    }

    private fun removeCookies() {
        Engine.clearCookies(this)
        cookiesPresent = false
        authRequired = false
        previewError = ""
        toast("YouTube cookies removed")
        log("YouTube cookies removed")
    }

    private fun loadPreview(linkArg: String? = null) {
        val link = (linkArg ?: url).trim()
        if (link.isEmpty()) {
            toast("Paste a video link first")
            return
        }
        if (!link.startsWith("http://") && !link.startsWith("https://")) {
            toast("That does not look like a video link")
            return
        }
        if (!engineReady) {
            toast(if (engineStarting) "The engine is still starting — one moment" else "Engine is not ready yet")
            return
        }
        if (busy) {
            toast("Wait for the current job to finish")
            return
        }
        if (previewLoading) return

        previewLoading = true
        previewError = ""
        authRequired = false
        previewRequestUrl = link
        appScope.launch {
            try {
                val fetched = Engine.probeSource(this@MainActivity, link)
                if (url.trim() == link) {
                    authRequired = false
                    preview = fetched
                    if (!outputNameManuallyEdited) outputName = Util.slug(fetched.title)
                    if (fetched.durationSec > 0.0 &&
                        (sectionEnd.isBlank() || sectionEnd == "00:00:30" ||
                            sectionEnd == "0:30")
                    ) {
                        sectionEnd = Util.timeLabel(fetched.durationSec.coerceAtMost(30.0))
                    }
                }
            } catch (t: YouTubeAuthRequiredException) {
                if (url.trim() == link) {
                    authRequired = true
                    previewError = t.message ?: "Sign in to YouTube to continue"
                }
            } catch (t: Throwable) {
                if (url.trim() == link) {
                    authRequired = false
                    previewError = t.message
                        ?.lineSequence()
                        ?.firstOrNull { it.isNotBlank() }
                        ?.take(180)
                        ?: "Could not read this link"
                }
            } finally {
                previewLoading = false
            }
        }
    }

    private fun previewForCurrentUrl(): SourcePreview? =
        preview?.takeIf { it.url == url.trim() }

    private fun pasteLink() {
        val clipboard = getSystemService(ClipboardManager::class.java)
        val clip = clipboard.primaryClip
        val text = if (clip != null && clip.itemCount > 0) {
            clip.getItemAt(0).coerceToText(this).toString().trim()
        } else {
            ""
        }
        if (text.startsWith("http://") || text.startsWith("https://")) {
            url = text
            previewError = ""
            loadPreview(text)
        } else {
            toast("Copy a video link first")
        }
    }

    private fun openPreviewPlayer() {
        val source = previewForCurrentUrl() ?: return
        if (source.playable) {
            playerLauncher.launch(
                Intent(this, PlayerActivity::class.java)
                    .putExtra(PlayerActivity.EXTRA_VIDEO_ID, source.videoId)
                    .putExtra(PlayerActivity.EXTRA_TITLE, source.title),
            )
        } else {
            openExternal(source.pageUrl.ifBlank { source.url })
        }
    }

    /**
     * Applies the start/end marks captured while watching. One mark is enough:
     * a lone start gets a 30 s section, a lone end gets the 15 s before it.
     */
    private fun applyPlayerMarks(startMark: Double?, endMark: Double?) {
        val duration = previewForCurrentUrl()?.durationSec ?: 0.0
        val section = Util.sectionFromMarks(startMark, endMark, duration)
        if (section == null) {
            if (startMark != null && endMark != null) {
                toast("The end mark must come after the start mark")
            } else if (startMark != null || endMark != null) {
                toast("That mark is too close to the end of the video")
            }
            return
        }
        sectionMode = true
        sectionStart = Util.timeLabel(section.first)
        val endSeconds = ceil(section.second)
        sectionEnd = Util.timeLabel(
            if (duration > 0.0) minOf(endSeconds, duration) else endSeconds,
        )
        toast("Section ${sectionStart} – ${sectionEnd}")
        log("Section set from the player: ${sectionStart}–${sectionEnd}")
    }

    private fun openExternal(link: String) {
        if (link.isBlank()) return
        runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link))) }
            .onFailure { toast("No app can open this link") }
    }

    private fun requestedSection(): Pair<Double, Double>? {
        if (!sectionMode) return null
        val start = Util.parseTime(sectionStart) ?: return null
        val end = Util.parseTime(sectionEnd) ?: return null
        return if (end > start) start to end else null
    }

    private fun sectionPreset(seconds: Double) {
        sectionMode = true
        sectionStart = "0:00"
        val duration = previewForCurrentUrl()?.durationSec ?: seconds
        sectionEnd = Util.timeLabel(seconds.coerceAtMost(duration))
    }

    private fun useFullClip() {
        val info = mediaInfo ?: return
        startField = "0:00"
        endField = Util.timeLabel(info.durationSec)
    }

    private fun applyRange(seconds: Int) {
        val info = mediaInfo ?: return
        val start = (Util.parseTime(startField) ?: 0.0).coerceAtLeast(0.0)
        val end = (start + seconds).coerceAtMost(info.durationSec)
        if (end <= start) {
            toast("The start is already at the end of the clip")
            return
        }
        startField = Util.timeLabel(start)
        endField = Util.timeLabel(end)
    }

    private fun startEdit() {
        val clip = selectedClip ?: run {
            toast("Choose a clip first")
            return
        }
        val info = mediaInfo ?: run {
            toast("Still reading clip info — try again in a second")
            return
        }
        val start = Util.parseTime(startField) ?: run {
            toast("Start time is not valid")
            return
        }
        val end = if (endField.isBlank()) info.durationSec else Util.parseTime(endField) ?: run {
            toast("End time is not valid")
            return
        }
        if (start < 0 || end <= start) {
            toast("End must be after start")
            return
        }
        if (start >= info.durationSec) {
            toast("Start is past the end of the clip")
            return
        }

        fun dim(value: String): Int? = if (value.isBlank()) null else value.trim().toIntOrNull()
        if (cropPreset == CropPreset.CUSTOM) {
            if ((customW.isNotBlank() && dim(customW) == null) ||
                (customH.isNotBlank() && dim(customH) == null) ||
                (customX.isNotBlank() && dim(customX) == null) ||
                (customY.isNotBlank() && dim(customY) == null)
            ) {
                toast("Crop fields must be whole numbers")
                return
            }
        }
        val crop = Util.cropRect(
            cropPreset,
            info.width,
            info.height,
            dim(customW),
            dim(customH),
            dim(customX),
            dim(customY),
        )
        if (cropPreset == CropPreset.CUSTOM && crop == null) {
            toast("Custom crop is outside the frame")
            return
        }

        val request = EditRequest(
            input = clip,
            startSec = start,
            endSec = end,
            sourceWidth = info.width,
            sourceHeight = info.height,
            crop = crop,
            precise = precise,
            audioMode = audioMode,
            hasAudio = info.audioCodec.isNotBlank(),
            makeSheet = makeSheet,
            scene = sceneField.trim(),
            character = characterField.trim(),
            action = actionField.trim(),
        )
        launchJob {
            val result = Engine.edit(this@MainActivity, request, ::log, ::updateProgress)
            val video = result.video
                ?: throw IllegalStateException("FFmpeg did not produce a clip — see the log")
            buildString {
                append("Clip saved: ${video.name}")
                result.audio?.let { append("\nAudio: ${it.name}") }
                result.sheet?.let { append("\nContact sheet: ${it.name}") }
                result.manifest?.let { append("\nManifest: ${it.name}") }
            }
        }
    }

    private fun importSource(uri: Uri) {
        if (busy) {
            toast("Wait for the current job to finish")
            return
        }
        launchJob {
            val name = Engine.displayName(this@MainActivity, uri)
                ?: "import_${System.currentTimeMillis()}.mp4"
            val dest = Engine.importFile(this@MainActivity, uri, name)
            selectClip(dest)
            "Imported ${dest.name} (${Util.bytes(dest.length())})"
        }
    }

    private fun exportBrief() {
        appScope.launch {
            runCatching { Engine.writeBrief(this@MainActivity) }
                .onSuccess {
                    lastDone = "Claude brief written: ${it.name}"
                    refreshLibrary()
                }
                .onFailure { lastDone = "FAILED: ${it.message}" }
        }
    }

    private fun copyPath() {
        if (rootPath.isBlank()) {
            toast("The library path is not ready yet")
            return
        }
        val clipboard = getSystemService(ClipboardManager::class.java)
        clipboard.setPrimaryClip(ClipData.newPlainText("Footage Bench path", rootPath))
        toast("Library path copied")
    }

    private fun copyFilePath(file: File) {
        val clipboard = getSystemService(ClipboardManager::class.java)
        clipboard.setPrimaryClip(ClipData.newPlainText("Footage Bench path", file.absolutePath))
        toast("File path copied")
    }

    private fun copyText(label: String, text: String) {
        val clipboard = getSystemService(ClipboardManager::class.java)
        clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
        toast("Copied")
    }

    private fun openAllFilesSettings() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        try {
            startActivity(
                Intent(
                    Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    Uri.parse("package:$packageName"),
                ),
            )
        } catch (_: Exception) {
            try {
                startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
            } catch (_: Exception) {
                toast("Open Settings › Apps › Footage Bench › Permissions")
            }
        }
    }

    private fun mimeFor(file: File): String = when (file.extension.lowercase(Locale.US)) {
        "mp4", "mkv", "webm", "mov", "avi", "m4v", "3gp" -> "video/*"
        "m4a", "mp3", "wav", "aac", "opus", "flac" -> "audio/*"
        "jpg", "jpeg", "png", "webp" -> "image/*"
        "json" -> "application/json"
        "md", "txt" -> "text/plain"
        else -> "*/*"
    }

    private fun openFile(file: File) {
        val uri = FileProvider.getUriForFile(this, "$packageName.files", file)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, mimeFor(file))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try {
            startActivity(intent)
        } catch (_: Exception) {
            shareFile(file)
        }
    }

    private fun shareFile(file: File) {
        val uri = FileProvider.getUriForFile(this, "$packageName.files", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeFor(file)
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newUri(contentResolver, file.name, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching { startActivity(Intent.createChooser(intent, "Share ${file.name}")) }
            .onFailure { toast("No app can share this file") }
    }

    private fun qualityHint(option: Quality): String = when (option) {
        Quality.SMOOTH -> "1080p60 H.264. Hardware-decoded, so playback stays smooth."
        Quality.UHD -> "Up to 4K VP9. Bigger files; may stutter on phones without a 4K decoder."
        Quality.HD -> "720p H.264. Smallest files and the easiest playback."
    }

    private fun heightLabel(height: Int): String = when {
        height >= 2000 -> "4K"
        height >= 1000 -> "1080p"
        height >= 700 -> "720p"
        height > 0 -> "${height}p"
        else -> "Video"
    }

    // ------------------------------------------------------------------- UI

    @Composable
    private fun AppRoot() {
        var tab by rememberSaveable { mutableStateOf(0) }
        var showGuide by rememberSaveable { mutableStateOf(false) }
        val c = BenchTheme.colors

        LaunchedEffect(Unit) {
            refreshStorage()
            initEngine()
            refreshLibrary()
        }

        LaunchedEffect(lastDone) {
            val message = lastDone
            // Success can fade away; a failure stays until the user dismisses it
            // or fixes it, so a bot-check sign-in prompt is never missed.
            if (message.isNotBlank() && !message.startsWith("FAILED")) {
                delay(8000)
                if (lastDone == message) lastDone = ""
            }
        }

        Box(Modifier.fillMaxSize().background(c.background)) {
            when (tab) {
                0 -> GetScreen(onShowGuide = { showGuide = true })
                1 -> StudioScreen(onOpenGet = { tab = 0 })
                else -> LibraryScreen()
            }

            BenchTabBar(
                selected = tab,
                onSelect = { tab = it },
                modifier = Modifier.align(Alignment.BottomCenter),
            )

            AnimatedVisibility(
                visible = busy,
                enter = fadeIn() + slideInVertically { it },
                exit = fadeOut() + slideOutVertically { it },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(start = 12.dp, end = 12.dp, bottom = 62.dp),
            ) {
                JobDock(
                    progress = progress,
                    log = logText,
                    onCancel = ::cancelJob,
                )
            }

            AnimatedVisibility(
                visible = lastDone.isNotBlank(),
                enter = fadeIn() + slideInVertically { -it },
                exit = fadeOut() + slideOutVertically { -it },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                ResultBanner(
                    lastDone,
                    onDismiss = { lastDone = "" },
                    actionLabel = if (authRequired) "Sign in" else null,
                    onAction = { showAccountSheet = true },
                )
            }

            if (showGuide) {
                GuideSheet(onDismiss = { showGuide = false })
            }

            if (showAccountSheet) {
                YouTubeAccountSheet(onDismiss = { showAccountSheet = false })
            }
        }
    }

    // ---------------------------------------------------------------- Get tab

    @Composable
    private fun GetScreen(onShowGuide: () -> Unit) {
        val c = BenchTheme.colors
        val focusManager = LocalFocusManager.current
        val activePreview = previewForCurrentUrl()
        val checking = previewLoading && previewRequestUrl == url.trim()
        val range = if (sectionMode) requestedSection() else null

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .imePadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                ScreenHeader(
                    kicker = "Step 1 of 3",
                    title = "Get footage",
                    subtitle = "Preview a link, mark the moment, and save it in the best native quality.",
                )
            }

            item {
                QuickBar {
                    QuickAction(
                        "Paste",
                        Glyph.Paste,
                        onClick = ::pasteLink,
                        modifier = Modifier.weight(1f),
                    )
                    QuickAction(
                        "Import",
                        Glyph.Folder,
                        onClick = { importPicker.launch(arrayOf("video/*")) },
                        modifier = Modifier.weight(1f),
                        enabled = !busy,
                    )
                    QuickAction(
                        "Update",
                        Glyph.Update,
                        onClick = ::startDownloaderUpdate,
                        modifier = Modifier.weight(1f),
                        enabled = engineReady && !busy,
                    )
                    QuickAction(
                        "Guide",
                        Glyph.Info,
                        onClick = onShowGuide,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            if (!cookiesPresent || authRequired) {
                item {
                    YouTubeAccountCard(
                        highlight = authRequired,
                        signedIn = cookiesPresent,
                        onClick = { showAccountSheet = true },
                    )
                }
            }

            if (!allFiles) {
                item { StorageAccessCard(onOpenSettings = ::openAllFilesSettings) }
            }

            if (!engineReady) {
                item { EngineCard() }
            }

            item {
                BenchCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SectionLabel("Video link", Modifier.weight(1f))
                        Box(
                            modifier = Modifier
                                .heightIn(min = 30.dp)
                                .clip(RoundedCornerShape(15.dp))
                                .iosClickable(
                                    enabled = engineReady && !busy && !checking && url.isNotBlank(),
                                ) { loadPreview() }
                                .padding(horizontal = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                if (checking) {
                                    BenchSpinner(size = 12.dp)
                                } else {
                                    BenchIcon(Glyph.Info, tint = c.accent, size = 12.dp)
                                }
                                Text(
                                    if (checking) "Checking…" else "Preview",
                                    color = if (engineReady && !busy) c.accent else c.tertiaryLabel,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    BenchField(
                        value = url,
                        onValueChange = {
                            url = it
                            previewError = ""
                            authRequired = false
                        },
                        placeholder = "Paste a YouTube or video link",
                        keyboardType = KeyboardType.Uri,
                        imeAction = ImeAction.Go,
                        onImeAction = {
                            loadPreview()
                            focusManager.clearFocus()
                        },
                    )

                    AnimatedVisibility(
                        visible = checking,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically(),
                    ) {
                        Row(
                            modifier = Modifier.padding(top = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            BenchSpinner(size = 15.dp)
                            Text(
                                "Reading title, formats and size…",
                                color = c.secondaryLabel,
                                fontSize = 12.sp,
                            )
                        }
                    }

                    if (!checking && previewError.isNotBlank()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 12.dp)
                                .clip(RoundedCornerShape(13.dp))
                                .background(if (authRequired) c.warningSoft else c.dangerSoft)
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            IconTile(
                                if (authRequired) Glyph.Person else Glyph.Warning,
                                tint = if (authRequired) c.warning else c.danger,
                                size = 26.dp,
                            )
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Text(
                                    if (authRequired) "YouTube needs a sign-in" else "Preview unavailable",
                                    color = c.label,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    previewError,
                                    color = c.secondaryLabel,
                                    fontSize = 11.sp,
                                    lineHeight = 15.sp,
                                    maxLines = 4,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                    if (authRequired) {
                                        BenchChip(
                                            "Sign in",
                                            onClick = { showAccountSheet = true },
                                        )
                                    }
                                    BenchChip(
                                        if (authRequired) "Try again" else "Try preview again",
                                        onClick = { loadPreview() },
                                        enabled = !busy,
                                    )
                                }
                            }
                        }
                    }

                    if (!checking && previewError.isBlank() && activePreview != null) {
                        PreviewBlock(
                            preview = activePreview,
                            quality = quality,
                            sectionMode = sectionMode,
                            range = range,
                            onPlay = ::openPreviewPlayer,
                        )
                    }
                }
            }

            item {
                BenchCard {
                    SectionLabel("Download as")
                    Spacer(Modifier.height(8.dp))
                    BenchSegmented(
                        options = DownloadMode.entries,
                        selected = downloadMode,
                        onSelect = { downloadMode = it },
                        label = { it.label },
                        enabled = !busy,
                    )
                    Spacer(Modifier.height(5.dp))
                    Text(downloadMode.description, color = c.tertiaryLabel, fontSize = 11.sp)
                    if (downloadMode != DownloadMode.AUDIO_ONLY) {
                        Spacer(Modifier.height(12.dp))
                        SectionLabel("Video quality")
                        Spacer(Modifier.height(8.dp))
                        BenchSegmented(
                            options = Quality.entries,
                            selected = quality,
                            onSelect = { quality = it },
                            label = { it.label },
                            enabled = !busy,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(qualityHint(quality), color = c.tertiaryLabel, fontSize = 11.sp, lineHeight = 15.sp)
                    }
                    Spacer(Modifier.height(10.dp))
                    BenchDivider()

                    SettingToggleRow(
                        title = "Section only",
                        subtitle = "Download just one moment instead of the whole video",
                        checked = sectionMode,
                        onChange = { enabled ->
                            sectionMode = enabled
                            if (enabled) {
                                sectionStart = "0:00"
                                val duration = activePreview?.durationSec ?: 30.0
                                sectionEnd = Util.timeLabel(duration.coerceAtMost(30.0))
                            }
                        },
                    )

                    AnimatedVisibility(
                        visible = sectionMode,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically(),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            val selectedSeconds = (
                                (Util.parseTime(sectionEnd) ?: 0.0) -
                                    (Util.parseTime(sectionStart) ?: 0.0)
                                ).coerceAtLeast(0.0)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                SectionLabel("Section", Modifier.weight(1f))
                                Text(
                                    "${Util.timeLabel(selectedSeconds)} selected",
                                    color = c.accent,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            val sourceDuration = activePreview?.durationSec?.takeIf { it > 0.5 } ?: 0.0
                            if (sourceDuration > 0.0) {
                                val tlStart = (Util.parseTime(sectionStart) ?: 0.0)
                                    .coerceIn(0.0, sourceDuration)
                                val tlEnd = (Util.parseTime(sectionEnd) ?: minOf(30.0, sourceDuration))
                                    .coerceIn(tlStart, sourceDuration)
                                RangeTimeline(
                                    durationSec = sourceDuration,
                                    startSec = tlStart,
                                    endSec = tlEnd,
                                    onChange = { s, e ->
                                        sectionStart = Util.timeLabel(s)
                                        sectionEnd = Util.timeLabel(e)
                                    },
                                    enabled = !busy,
                                )
                            } else {
                                Text(
                                    "Preview the video to enable the draggable timeline.",
                                    color = c.tertiaryLabel,
                                    fontSize = 11.sp,
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                BenchTimeField(
                                    value = sectionStart,
                                    onValueChange = { sectionStart = it },
                                    placeholder = "0:00",
                                    label = "Start",
                                    modifier = Modifier.weight(1f),
                                    enabled = !busy,
                                )
                                BenchTimeField(
                                    value = sectionEnd,
                                    onValueChange = { sectionEnd = it },
                                    placeholder = "0:30",
                                    label = "End",
                                    modifier = Modifier.weight(1f),
                                    enabled = !busy,
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                BenchChip("15s", onClick = { sectionPreset(15.0) })
                                BenchChip("30s", onClick = { sectionPreset(30.0) })
                                BenchChip("1 min", onClick = { sectionPreset(60.0) })
                            }
                            Text(
                                "Drag the handles, type digits only, or open the player and mark Start and End while it plays.",
                                color = c.tertiaryLabel,
                                fontSize = 11.sp,
                                lineHeight = 15.sp,
                            )
                        }
                    }
                }
            }

            item {
                BenchCard {
                    SectionLabel("Save as")
                    Spacer(Modifier.height(7.dp))
                    BenchField(
                        value = outputName,
                        onValueChange = {
                            outputName = it
                            outputNameManuallyEdited = true
                        },
                        placeholder = "Enter a file name",
                        enabled = !busy,
                    )
                    Spacer(Modifier.height(5.dp))
                    Text(
                        "Saved automatically in Footage Bench / " +
                            (if (downloadMode == DownloadMode.AUDIO_ONLY) "07_Clean_Audio" else "01_Original_Sources") +
                            ". Existing files are never overwritten.",
                        color = c.tertiaryLabel, fontSize = 11.sp, lineHeight = 15.sp,
                    )
                }
            }

            item {
                BenchButton(
                    text = when {
                        busy -> "Working…"
                        downloadMode == DownloadMode.AUDIO_ONLY -> if (sectionMode) "Download audio section" else "Download audio"
                        downloadMode == DownloadMode.VIDEO_ONLY -> if (sectionMode) "Download video section" else "Download video"
                        else -> if (sectionMode) "Download video + audio section" else "Download video + audio"
                    },
                    onClick = ::startDownload,
                    enabled = engineReady && !busy && url.isNotBlank(),
                    glyph = Glyph.Download,
                )
            }

            if (activePreview != null) {
                val fullBytes = activePreview.estimateBytes(quality, mode = downloadMode)
                val sectionBytes = range?.let {
                    activePreview.estimateBytes(quality, it.first, it.second, downloadMode)
                }
                val estimate = buildString {
                    if (sectionBytes != null) {
                        append("≈ ${Util.bytes(sectionBytes)} for the section")
                    }
                    if (fullBytes != null) {
                        if (isNotEmpty()) append("  ·  ")
                        append("≈ ${Util.bytes(fullBytes)} full video")
                    }
                    if (isEmpty()) {
                        append("The source does not publish a size estimate")
                    }
                }
                item {
                    Text(
                        estimate,
                        color = c.tertiaryLabel,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                    )
                }
            }

            item {
                BenchCard(contentPadding = PaddingValues(0.dp)) {
                    BenchRow(
                        title = "How it works",
                        subtitle = "Preview, cut and organise in three steps",
                        icon = Glyph.Info,
                        showChevron = true,
                        onClick = onShowGuide,
                    )
                }
            }

            item {
                BenchNote(
                    "Use only footage you own or have permission to use. Footage Bench does not bypass DRM or remove watermarks.",
                )
            }
        }
    }

    @Composable
    private fun YouTubeAccountCard(
        highlight: Boolean,
        signedIn: Boolean,
        onClick: () -> Unit,
    ) {
        val c = BenchTheme.colors
        BenchCard(contentPadding = PaddingValues(0.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .iosClickable(onClick = onClick)
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                YouTubeMark(30.dp)
                Spacer(Modifier.width(11.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        "YouTube",
                        color = c.label,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        when {
                            highlight -> "Sign in to clear the bot check"
                            signedIn -> "Signed in · full-quality downloads"
                            else -> "Optional sign-in for full-quality downloads"
                        },
                        color = if (highlight) c.warning else c.secondaryLabel,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                    )
                }
                Text(
                    when {
                        highlight -> "Fix"
                        signedIn -> "Manage"
                        else -> "Sign in"
                    },
                    color = c.accent,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }

    @Composable
    private fun YouTubeAccountSheet(onDismiss: () -> Unit) {
        val c = BenchTheme.colors
        BenchSheet(onDismiss = onDismiss) {
            SheetHeader(
                title = "YouTube account",
                subtitle = "Full quality without repeated sign-ins",
                onDone = onDismiss,
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 22.dp),
                verticalArrangement = Arrangement.spacedBy(13.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (cookiesPresent) c.successSoft else c.fill)
                        .padding(13.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconTile(
                        if (cookiesPresent) Glyph.Check else Glyph.Person,
                        tint = if (cookiesPresent) c.success else c.accent,
                        size = 30.dp,
                    )
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            if (cookiesPresent) "Signed in on this phone" else "Not signed in",
                            color = c.label,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            if (cookiesPresent) {
                                "${remember { Engine.cookieCount(this@MainActivity) }} YouTube cookies saved"
                            } else {
                                "YouTube bot checks block full-quality formats"
                            },
                            color = c.secondaryLabel,
                            fontSize = 11.sp,
                        )
                    }
                }

                Text(
                    "Sign in with the Google account you use for YouTube. Footage Bench never sees or " +
                        "stores your password — Google's page handles the sign-in, and only the YouTube " +
                        "cookies are saved in this app's private storage.",
                    color = c.secondaryLabel,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                )

                BenchButton(
                    if (cookiesPresent) "Sign in again" else "Sign in to YouTube",
                    onClick = {
                        onDismiss()
                        startYouTubeSignIn()
                    },
                    glyph = Glyph.Person,
                )
                BenchButton(
                    "Import cookies.txt",
                    onClick = {
                        onDismiss()
                        cookiePicker.launch(arrayOf("*/*"))
                    },
                    glyph = Glyph.Folder,
                    kind = BenchButtonKind.Secondary,
                )

                if (cookiesPresent) {
                    BenchButton(
                        "Remove cookies",
                        onClick = {
                            removeCookies()
                            onDismiss()
                        },
                        kind = BenchButtonKind.Danger,
                    )
                }

                Text(
                    "If Google blocks the built-in browser, export youtube.com cookies from a desktop " +
                        "browser as a Netscape cookies.txt file and import it here. The file stays on " +
                        "this phone and every download reuses it, so you sign in once.",
                    color = c.tertiaryLabel,
                    fontSize = 10.sp,
                    lineHeight = 14.sp,
                )
            }
        }
    }

    @Composable
    private fun EngineCard() {
        val c = BenchTheme.colors
        val failed = engineStatus.startsWith("Engine failed")
        BenchCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconTile(
                    if (failed) Glyph.Warning else Glyph.Download,
                    tint = if (failed) c.warning else c.accent,
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        if (failed) "Engine needs attention" else "Preparing the engine",
                        color = c.label,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        if (failed) engineStatus else "yt-dlp and FFmpeg unpack once, on first launch.",
                        color = c.secondaryLabel,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (!failed) {
                    Spacer(Modifier.width(10.dp))
                    BenchSpinner(size = 18.dp)
                }
            }
            if (failed) {
                Spacer(Modifier.height(12.dp))
                BenchButton(
                    "Retry engine",
                    onClick = ::initEngine,
                    glyph = Glyph.Update,
                    kind = BenchButtonKind.Secondary,
                )
            } else {
                Spacer(Modifier.height(12.dp))
                Text(
                    "First launch can take about a minute. The download button unlocks when this finishes.",
                    color = c.tertiaryLabel,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                )
            }
        }
    }

    @Composable
    private fun PreviewBlock(
        preview: SourcePreview,
        quality: Quality,
        sectionMode: Boolean,
        range: Pair<Double, Double>?,
        onPlay: () -> Unit,
    ) {
        val c = BenchTheme.colors
        val shape = RoundedCornerShape(13.dp)
        val fullBytes = preview.estimateBytes(quality, mode = downloadMode)
        val sectionBytes = range?.let {
            preview.estimateBytes(quality, it.first, it.second, downloadMode)
        }
        val meta = buildList {
            if (preview.channel.isNotBlank()) add(preview.channel)
            if (preview.maxHeight > 0) add(heightLabel(preview.maxHeight))
            if (preview.durationSec > 0) add(Util.shortClock(preview.durationSec))
        }.joinToString("  ·  ")

        Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(shape)
                    .background(c.fill)
                    .iosClickable(onClick = onPlay),
            ) {
                RemoteThumbnail(preview.thumbnail, Modifier.fillMaxSize())
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(54.dp)
                        .clip(CircleShape)
                        .background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.48f)),
                    contentAlignment = Alignment.Center,
                ) {
                    BenchIcon(Glyph.Play, tint = androidx.compose.ui.graphics.Color.White, size = 24.dp)
                }
                if (preview.durationSec > 0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(8.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.72f))
                            .padding(horizontal = 6.dp, vertical = 3.dp),
                    ) {
                        Text(
                            Util.shortClock(preview.durationSec),
                            color = androidx.compose.ui.graphics.Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            Text(
                preview.title,
                color = c.label,
                fontSize = 16.sp,
                lineHeight = 21.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (meta.isNotBlank()) {
                Spacer(Modifier.height(3.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (preview.isYouTube) {
                        YouTubeMark(13.dp)
                        Spacer(Modifier.width(5.dp))
                    }
                    Text(meta, color = c.secondaryLabel, fontSize = 11.sp)
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PreviewSizeStat(
                    label = when (downloadMode) {
                        DownloadMode.AUDIO_ONLY -> "Full audio"
                        DownloadMode.VIDEO_ONLY -> "Full video (silent)"
                        DownloadMode.VIDEO_AUDIO -> "Full video"
                    },
                    bytes = fullBytes,
                    highlight = false,
                    modifier = Modifier.weight(1f),
                )
                if (range != null) {
                    PreviewSizeStat(
                        label = "Selected ${Util.shortClock(range.second - range.first)}",
                        bytes = sectionBytes,
                        highlight = true,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            if (sectionMode && range == null) {
                Spacer(Modifier.height(6.dp))
                Text(
                    "Add a start and end above to estimate that section.",
                    color = c.tertiaryLabel,
                    fontSize = 11.sp,
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                if (downloadMode == DownloadMode.AUDIO_ONLY) {
                    "Estimated MP3 size. Actual size can vary."
                } else {
                    "Estimated at ${quality.label}. Actual size can vary."
                },
                color = c.tertiaryLabel,
                fontSize = 10.sp,
            )
        }
    }

    @Composable
    private fun PreviewSizeStat(
        label: String,
        bytes: Long?,
        highlight: Boolean,
        modifier: Modifier = Modifier,
    ) {
        val c = BenchTheme.colors
        Column(
            modifier = modifier
                .clip(RoundedCornerShape(11.dp))
                .background(if (highlight) c.accentSoft else c.fill)
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                label,
                color = c.secondaryLabel,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                if (bytes != null) "≈ ${Util.bytes(bytes)}" else "Unknown",
                color = if (highlight) c.accent else c.label,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }

    @Composable
    private fun RemoteThumbnail(link: String, modifier: Modifier = Modifier) {
        val c = BenchTheme.colors
        val image by produceState<ImageBitmap?>(null, link) {
            value = withContext(Dispatchers.IO) {
                if (link.isBlank()) return@withContext null
                runCatching {
                    val connection = URL(link).openConnection()
                    connection.connectTimeout = 8_000
                    connection.readTimeout = 8_000
                    connection.setRequestProperty("User-Agent", "Mozilla/5.0 (Footage Bench)")
                    val options = BitmapFactory.Options().apply { inSampleSize = 2 }
                    connection.getInputStream().use { stream ->
                        BitmapFactory.decodeStream(stream, null, options)?.asImageBitmap()
                    }
                }.getOrNull()
            }
        }
        if (image != null) {
            Image(
                bitmap = image!!,
                contentDescription = null,
                modifier = modifier,
                contentScale = ContentScale.Crop,
            )
        } else {
            Box(modifier.background(c.fill), contentAlignment = Alignment.Center) {
                BenchIcon(Glyph.Play, tint = c.tertiaryLabel, size = 28.dp)
            }
        }
    }

    // ------------------------------------------------------------- Studio tab

    @Composable
    private fun StudioScreen(onOpenGet: () -> Unit) {
        val c = BenchTheme.colors
        var showClipSheet by rememberSaveable { mutableStateOf(false) }
        val clip = selectedClip
        val info = mediaInfo

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .imePadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                ScreenHeader(
                    kicker = "Step 2 of 3",
                    title = "Studio",
                    subtitle = "Cut, crop and export audio. Every edit becomes a new file; originals stay untouched.",
                )
            }

            item {
                QuickBar {
                    QuickAction(
                        "Full",
                        Glyph.Play,
                        onClick = ::useFullClip,
                        modifier = Modifier.weight(1f),
                        enabled = info != null,
                    )
                    QuickAction(
                        "15s",
                        Glyph.Clock,
                        onClick = { applyRange(15) },
                        modifier = Modifier.weight(1f),
                        enabled = info != null,
                    )
                    QuickAction(
                        "30s",
                        Glyph.Clock,
                        onClick = { applyRange(30) },
                        modifier = Modifier.weight(1f),
                        enabled = info != null,
                    )
                    QuickAction(
                        "9:16",
                        Glyph.Crop,
                        onClick = { cropPreset = CropPreset.PORTRAIT },
                        modifier = Modifier.weight(1f),
                        enabled = clip != null,
                    )
                    QuickAction(
                        "Audio",
                        Glyph.Audio,
                        onClick = { audioMode = AudioMode.AAC },
                        modifier = Modifier.weight(1f),
                        enabled = clip != null,
                    )
                }
            }

            if (clip == null) {
                item {
                    BenchCard {
                        InlineEmpty(
                            glyph = Glyph.Folder,
                            title = "No footage selected",
                            body = "Download a source on Get, or import a video from your phone.",
                        )
                        BenchButton("Get footage", onClick = onOpenGet, glyph = Glyph.Download)
                        Spacer(Modifier.height(8.dp))
                        BenchButton(
                            "Import video",
                            onClick = { importPicker.launch(arrayOf("video/*")) },
                            glyph = Glyph.Folder,
                            kind = BenchButtonKind.Secondary,
                            enabled = !busy,
                        )
                    }
                }
            } else {
                item {
                    BenchCard(contentPadding = PaddingValues(0.dp)) {
                        BenchRow(
                            title = clip.name,
                            subtitle = clipSubtitle(clip, info),
                            icon = Glyph.Play,
                            showChevron = true,
                            onClick = { showClipSheet = true },
                        )
                    }
                }

                item { RangeCard(info) }
                item { CropCard() }
                item { AudioCard() }
                item { OutputCard() }
                item { LabelsCard() }

                item {
                    BenchButton(
                        text = if (busy) "Working…" else "Process clip",
                        onClick = ::startEdit,
                        enabled = engineReady && !busy && info != null,
                        glyph = Glyph.Crop,
                    )
                }
                item {
                    BenchNote(
                        "The cut is written to 08_Processed_Clips. Audio, contact sheets and the JSON manifest go to their own folders.",
                    )
                }
            }
        }

        if (showClipSheet) {
            ClipSheet(onDismiss = { showClipSheet = false })
        }
    }

    @Composable
    private fun RangeCard(info: MediaInfo?) {
        val c = BenchTheme.colors
        val duration = info?.durationSec ?: 0.0
        BenchCard {
            SectionLabel("Range")
            Spacer(Modifier.height(10.dp))
            if (info != null && duration > 0.5) {
                val tlStart = (Util.parseTime(startField) ?: 0.0).coerceIn(0.0, duration)
                val tlEnd = (Util.parseTime(endField) ?: duration).coerceIn(tlStart, duration)
                RangeTimeline(
                    durationSec = duration,
                    startSec = tlStart,
                    endSec = tlEnd,
                    onChange = { s, e ->
                        startField = Util.timeLabel(s)
                        endField = Util.timeLabel(e)
                    },
                    enabled = !busy,
                )
                Spacer(Modifier.height(12.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BenchTimeField(
                    value = startField,
                    onValueChange = { startField = it },
                    placeholder = "0:00",
                    label = "Start",
                    modifier = Modifier.weight(1f),
                    enabled = !busy,
                )
                BenchTimeField(
                    value = endField,
                    onValueChange = { endField = it },
                    placeholder = info?.let { Util.timeLabel(it.durationSec) } ?: "End",
                    label = "End",
                    modifier = Modifier.weight(1f),
                    enabled = !busy,
                )
            }
            Spacer(Modifier.height(9.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (info == null) "Reading clip info…" else "Clip length ${Util.timeLabel(info.durationSec)}",
                    color = c.secondaryLabel,
                    fontSize = 11.sp,
                    modifier = Modifier.weight(1f),
                )
                BenchChip(
                    "Use full clip",
                    onClick = ::useFullClip,
                    enabled = info != null && !busy,
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "Drag the handles or type digits only — 7 becomes 0:07 and 1234 becomes 12:34.",
                color = c.tertiaryLabel,
                fontSize = 11.sp,
                lineHeight = 15.sp,
            )
        }
    }

    @Composable
    private fun CropCard() {
        val c = BenchTheme.colors
        val hint = when (cropPreset) {
            CropPreset.OFF -> "Keeps the original frame."
            CropPreset.PORTRAIT -> "Centred 9:16 crop — ready for Shorts, Reels and TikTok."
            CropPreset.SQUARE -> "Centred 1:1 crop."
            CropPreset.LANDSCAPE -> "Centred 16:9 crop."
            CropPreset.CUSTOM -> "Exact pixel crop, centred by default."
        }
        BenchCard {
            SectionLabel("Crop")
            Spacer(Modifier.height(8.dp))
            BenchSegmented(
                options = CropPreset.entries,
                selected = cropPreset,
                onSelect = { cropPreset = it },
                label = { it.label },
            )
            Spacer(Modifier.height(7.dp))
            Text(hint, color = c.tertiaryLabel, fontSize = 11.sp, lineHeight = 15.sp)

            AnimatedVisibility(
                visible = cropPreset == CropPreset.CUSTOM,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        BenchField(
                            value = customW,
                            onValueChange = { customW = it.filter(Char::isDigit) },
                            placeholder = "Full width",
                            label = "Width",
                            keyboardType = KeyboardType.Number,
                            modifier = Modifier.weight(1f),
                        )
                        BenchField(
                            value = customH,
                            onValueChange = { customH = it.filter(Char::isDigit) },
                            placeholder = "Full height",
                            label = "Height",
                            keyboardType = KeyboardType.Number,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        BenchField(
                            value = customX,
                            onValueChange = { customX = it.filter(Char::isDigit) },
                            placeholder = "Centred",
                            label = "X",
                            keyboardType = KeyboardType.Number,
                            modifier = Modifier.weight(1f),
                        )
                        BenchField(
                            value = customY,
                            onValueChange = { customY = it.filter(Char::isDigit) },
                            placeholder = "Centred",
                            label = "Y",
                            keyboardType = KeyboardType.Number,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Text(
                        "Empty width/height uses the full frame. Empty X/Y centres the crop. Values snap to even numbers.",
                        color = c.tertiaryLabel,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                    )
                }
            }
        }
    }

    @Composable
    private fun AudioCard() {
        val c = BenchTheme.colors
        BenchCard {
            SectionLabel("Audio")
            Spacer(Modifier.height(8.dp))
            BenchSegmented(
                options = AudioMode.entries,
                selected = audioMode,
                onSelect = { audioMode = it },
                label = { it.label },
            )
            Spacer(Modifier.height(7.dp))
            Text(
                "Saves a separate track from the same cut. AAC is small and edit-friendly; WAV is uncompressed. The video keeps its own audio.",
                color = c.tertiaryLabel,
                fontSize = 11.sp,
                lineHeight = 15.sp,
            )
        }
    }

    @Composable
    private fun OutputCard() {
        BenchCard {
            SectionLabel("Output")
            Spacer(Modifier.height(4.dp))
            SettingToggleRow(
                title = "Precise cut",
                subtitle = "Re-encodes for exact frames. Slower than a lossless cut.",
                checked = precise,
                onChange = { precise = it },
            )
            BenchDivider()
            SettingToggleRow(
                title = "Contact sheet",
                subtitle = "A 3×3 JPG preview saved with every clip.",
                checked = makeSheet,
                onChange = { makeSheet = it },
            )
        }
    }

    @Composable
    private fun LabelsCard() {
        val c = BenchTheme.colors
        BenchCard {
            SectionLabel("Labels for Claude")
            Spacer(Modifier.height(4.dp))
            Text(
                "Written into the JSON manifest beside the clip.",
                color = c.tertiaryLabel,
                fontSize = 11.sp,
            )
            Spacer(Modifier.height(10.dp))
            BenchField(
                value = sceneField,
                onValueChange = { sceneField = it },
                placeholder = "prison_prologue",
                label = "Scene",
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BenchField(
                    value = characterField,
                    onValueChange = { characterField = it },
                    placeholder = "lucia",
                    label = "Character",
                    modifier = Modifier.weight(1f),
                )
                BenchField(
                    value = actionField,
                    onValueChange = { actionField = it },
                    placeholder = "walks into the yard",
                    label = "Action",
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(10.dp))
            BenchNote(
                "JSON includes scene, character, action, quality, audio, start_time, end_time and review_status.",
            )
        }
    }

    private fun clipSubtitle(file: File, info: MediaInfo?): String {
        if (info == null) return "${Util.bytes(file.length())} · reading clip info…"
        return buildString {
            append("${info.width}×${info.height}")
            append(" · ${Util.shortClock(info.durationSec)}")
            append(" · ${Util.bytes(file.length())}")
            if (info.audioCodec.isBlank()) append(" · no audio")
        }
    }

    @Composable
    private fun ClipSheet(onDismiss: () -> Unit) {
        val c = BenchTheme.colors
        BenchSheet(onDismiss = onDismiss) {
            SheetHeader(
                title = "Choose footage",
                subtitle = when {
                    clips.isEmpty() -> "No videos in the library yet"
                    else -> "${clips.size} videos · newest first"
                },
                onDone = onDismiss,
            )
            if (clips.isEmpty()) {
                InlineEmpty(
                    glyph = Glyph.Folder,
                    title = "Nothing here yet",
                    body = "Download a source on Get, or import a video from your phone.",
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 430.dp),
                ) {
                    items(clips, key = { it.absolutePath }) { file ->
                        val active = file == selectedClip
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(if (active) Modifier.background(c.accentSoft) else Modifier)
                                .iosClickable {
                                    selectClip(file)
                                    onDismiss()
                                }
                                .padding(horizontal = 20.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconTile(Glyph.Play, size = 34.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    file.name,
                                    color = c.label,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    Util.bytes(file.length()),
                                    color = c.secondaryLabel,
                                    fontSize = 11.sp,
                                )
                            }
                            if (active) {
                                BenchIcon(Glyph.Check, tint = c.accent, size = 17.dp, stroke = 2.dp)
                            }
                        }
                    }
                }
            }
            BenchDivider()
            Box(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
                BenchButton(
                    "Import a video",
                    onClick = {
                        onDismiss()
                        importPicker.launch(arrayOf("video/*"))
                    },
                    glyph = Glyph.Folder,
                    kind = BenchButtonKind.Secondary,
                    enabled = !busy,
                )
            }
        }
    }

    // ------------------------------------------------------------ Library tab

    @Composable
    private fun LibraryScreen() {
        val c = BenchTheme.colors
        var expanded by rememberSaveable { mutableStateOf<String?>(null) }
        var fileSheet by remember { mutableStateOf<File?>(null) }
        val totalFiles = folders.sumOf { it.files.size }
        val totalBytes = folders.sumOf { it.bytes }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                ScreenHeader(
                    kicker = "Step 3 of 3",
                    title = "Library",
                    subtitle = "Ten folders in one place. Tap any file to open, share or copy its path.",
                )
            }

            item {
                QuickBar {
                    QuickAction(
                        "Refresh",
                        Glyph.Update,
                        onClick = ::refreshLibrary,
                        modifier = Modifier.weight(1f),
                    )
                    QuickAction(
                        "Copy path",
                        Glyph.Copy,
                        onClick = ::copyPath,
                        modifier = Modifier.weight(1f),
                        enabled = rootPath.isNotBlank(),
                    )
                    QuickAction(
                        "Claude brief",
                        Glyph.Doc,
                        onClick = ::exportBrief,
                        modifier = Modifier.weight(1f),
                        enabled = !busy,
                    )
                    if (!allFiles) {
                        QuickAction(
                            "Access",
                            Glyph.Folder,
                            onClick = ::openAllFilesSettings,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            if (!cookiesPresent || authRequired) {
                item {
                    YouTubeAccountCard(
                        highlight = authRequired,
                        signedIn = cookiesPresent,
                        onClick = { showAccountSheet = true },
                    )
                }
            }

            if (!allFiles) {
                item { StorageAccessCard(onOpenSettings = ::openAllFilesSettings) }
            }

            item {
                BenchCard {
                    Row(verticalAlignment = Alignment.Top) {
                        IconTile(
                            Glyph.Folder,
                            tint = if (allFiles) c.accent else c.warning,
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                "On this phone",
                                color = c.label,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                rootPath.ifBlank { "Preparing the library…" },
                                color = c.secondaryLabel,
                                fontSize = 11.sp,
                                lineHeight = 15.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    BenchDivider()
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        StatColumn("${folders.size}", "Folders", Modifier.weight(1f))
                        StatColumn("$totalFiles", "Files", Modifier.weight(1f))
                        StatColumn(Util.bytes(totalBytes), "Size", Modifier.weight(1f))
                    }
                }
            }

            item {
                SectionLabel("Folders", Modifier.padding(start = 4.dp, top = 2.dp))
            }

            if (folders.isEmpty()) {
                item {
                    BenchCard {
                        InlineEmpty(
                            glyph = Glyph.Folder,
                            title = "No folders yet",
                            body = "The ten library folders appear once the engine has started. Tap Refresh in a moment.",
                        )
                    }
                }
            } else {
                item {
                    BenchCard(contentPadding = PaddingValues(0.dp)) {
                        folders.forEachIndexed { index, folder ->
                            FolderRow(
                                folder = folder,
                                expanded = expanded == folder.name,
                                onToggle = {
                                    expanded = if (expanded == folder.name) null else folder.name
                                },
                                onFile = { fileSheet = it },
                            )
                            if (index != folders.lastIndex) {
                                BenchDivider(startIndent = 62.dp)
                            }
                        }
                    }
                }
            }

            item {
                BenchNote(
                    "Files stay on this phone. Claude brief writes the analysis prompt and a folder index into 10_Claude_Reports_and_Manifests.",
                )
            }
        }

        fileSheet?.let { file ->
            FileSheet(file = file, onDismiss = { fileSheet = null })
        }
    }

    @Composable
    private fun FolderRow(
        folder: FolderView,
        expanded: Boolean,
        onToggle: () -> Unit,
        onFile: (File) -> Unit,
    ) {
        val c = BenchTheme.colors
        val rotation by animateFloatAsState(
            targetValue = if (expanded) 90f else 0f,
            label = "folderChevron",
        )
        Column(Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .iosClickable(onClick = onToggle)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconTile(Glyph.Folder, size = 34.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        prettyFolderName(folder.name),
                        color = c.label,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "${folder.files.size} files · ${Util.bytes(folder.bytes)}",
                        color = c.secondaryLabel,
                        fontSize = 11.sp,
                    )
                }
                BenchIcon(
                    Glyph.ChevronRight,
                    modifier = Modifier.rotate(rotation),
                    tint = c.tertiaryLabel,
                    size = 14.dp,
                    stroke = 2.dp,
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                Column(Modifier.fillMaxWidth()) {
                    if (folder.files.isEmpty()) {
                        Text(
                            "No files yet",
                            color = c.tertiaryLabel,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(start = 62.dp, end = 16.dp, bottom = 12.dp),
                        )
                    } else {
                        folder.files.forEachIndexed { index, file ->
                            FileRow(file = file, onClick = { onFile(file) })
                            if (index != folder.files.lastIndex) {
                                BenchDivider(startIndent = 62.dp)
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                    }
                }
            }
        }
    }

    @Composable
    private fun FileRow(file: File, onClick: () -> Unit) {
        val c = BenchTheme.colors
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .iosClickable(onClick = onClick)
                .padding(start = 62.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BenchIcon(Glyph.Doc, tint = c.secondaryLabel, size = 16.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    file.name,
                    color = c.label,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(Util.bytes(file.length()), color = c.tertiaryLabel, fontSize = 10.sp)
            }
            BenchIcon(Glyph.ChevronRight, tint = c.tertiaryLabel, size = 12.dp, stroke = 2.dp)
        }
    }

    @Composable
    private fun FileSheet(file: File, onDismiss: () -> Unit) {
        val folder = file.parentFile?.name.orEmpty()
        BenchSheet(onDismiss = onDismiss) {
            SheetHeader(
                title = file.name,
                subtitle = listOf(prettyFolderName(folder), Util.bytes(file.length()))
                    .filter { it.isNotBlank() }
                    .joinToString(" · "),
                onDone = onDismiss,
            )
            Spacer(Modifier.height(4.dp))
            BenchDivider(startIndent = 20.dp)
            SheetActionRow(
                glyph = Glyph.Play,
                title = "Open",
                subtitle = "Play or view in another app",
                onClick = {
                    onDismiss()
                    openFile(file)
                },
            )
            BenchDivider(startIndent = 20.dp)
            SheetActionRow(
                glyph = Glyph.Share,
                title = "Share",
                subtitle = "Send to another app",
                onClick = {
                    onDismiss()
                    shareFile(file)
                },
            )
            BenchDivider(startIndent = 20.dp)
            SheetActionRow(
                glyph = Glyph.Copy,
                title = "Copy path",
                subtitle = "Paste into Claude Code or a file manager",
                onClick = {
                    onDismiss()
                    copyFilePath(file)
                },
            )
            Spacer(Modifier.height(12.dp))
        }
    }

    // -------------------------------------------------------------- guide sheet

    @Composable
    private fun GuideSheet(onDismiss: () -> Unit) {
        val c = BenchTheme.colors
        BenchSheet(onDismiss = onDismiss) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 18.dp),
            ) {
                SheetHeader(
                    title = "How it works",
                    subtitle = "One small studio for GTA footage.",
                    onDone = onDismiss,
                )
                Column(
                    modifier = Modifier.padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    NumberedStep(
                        1,
                        "Get",
                        "Paste a link. Press Go or Preview to see the thumbnail, title, duration and estimated size. Pick a quality or just one section, then download.",
                    )
                    NumberedStep(
                        2,
                        "Studio",
                        "Pick a clip, set the range, choose a crop and an audio export. Precise cut and contact sheets are one switch away. Originals are never modified.",
                    )
                    NumberedStep(
                        3,
                        "Library",
                        "Everything lives in ten folders. Tap a file to open, share or copy its path. Claude brief writes the analysis prompt and folder index.",
                    )

                    BenchDivider()

                    SectionLabel("Size estimates")
                    Text(
                        "Estimates come from the formats YouTube publishes. A section is scaled by its length, so the number is close but not exact — the saved file's real size appears when the download finishes.",
                        color = c.secondaryLabel,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                    )

                    SectionLabel("Preview and marks")
                    Text(
                        "Tap the thumbnail to watch. While it plays, tap Mark start and Mark end at the exact moments, then Use section to fill in the timeline. The PiP button — or swiping home — keeps it playing in a floating window.",
                        color = c.secondaryLabel,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                    )

                    SectionLabel("YouTube account")
                    Text(
                        "YouTube sometimes stops anonymous downloads with a bot check. Sign in once with " +
                            "your Google account — the app keeps only the YouTube cookies, in private " +
                            "storage, and reuses them for every download at full quality. Your password " +
                            "is never seen or stored.",
                        color = c.secondaryLabel,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BenchChip(
                            if (cookiesPresent) "Manage account" else "Sign in to YouTube",
                            onClick = {
                                onDismiss()
                                showAccountSheet = true
                            },
                        )
                        BenchChip(
                            "Import cookies",
                            onClick = {
                                onDismiss()
                                cookiePicker.launch(arrayOf("*/*"))
                            },
                        )
                    }
                    if (cookiesPresent) {
                        Text(
                            "${Engine.cookieCount(this@MainActivity)} YouTube cookies saved on this phone.",
                            color = c.tertiaryLabel,
                            fontSize = 10.sp,
                        )
                    }

                    SectionLabel("Good quality")
                    Text(
                        "Best keeps the highest resolution the source offers. The 2160p, 1080p and 720p options only cap it; nothing is ever upscaled.",
                        color = c.secondaryLabel,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(13.dp))
                            .background(c.warningSoft)
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(9.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        BenchIcon(Glyph.Warning, tint = c.warning, size = 16.dp, stroke = 1.8.dp)
                        Text(
                            "Only download footage you own or have permission to use. Footage Bench does not bypass DRM or remove watermarks.",
                            color = c.label,
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                        )
                    }

                    Text(
                        "Engine: " + if (engineReady) {
                            "ready" + if (ytdlpVersion.isNotBlank()) " · yt-dlp $ytdlpVersion" else ""
                        } else {
                            engineStatus
                        },
                        color = c.tertiaryLabel,
                        fontSize = 10.sp,
                    )

                    lastCrash?.let { crash ->
                        BenchDivider()
                        SectionLabel("Last crash")
                        Text(
                            crash.lineSequence().take(6).joinToString("\n"),
                            color = c.secondaryLabel,
                            fontSize = 10.sp,
                            lineHeight = 14.sp,
                            maxLines = 8,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            BenchChip(
                                "Copy details",
                                onClick = { copyText("Footage Bench crash", crash) },
                            )
                            BenchChip(
                                "Clear",
                                onClick = {
                                    FootageBenchApp.clearCrash(application)
                                    lastCrash = null
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun prettyFolderName(raw: String): String {
    val text = raw.substringAfter('_', raw).replace('_', ' ').trim()
    if (text.isEmpty()) return raw
    return text.replaceFirstChar { it.uppercase(Locale.US) }
}
