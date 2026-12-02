@file:OptIn(ExperimentalMaterial3Api::class)

package com.matthewcodergamer.footagebench

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

class MainActivity : ComponentActivity() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var engineReady by mutableStateOf(false)
    private var engineStarting by mutableStateOf(false)
    private var engineStatus by mutableStateOf("Preparing engine…")
    private var busy by mutableStateOf(false)
    private var progress by mutableStateOf(0f)
    private var logText by mutableStateOf("")
    private var lastDone by mutableStateOf("")

    private var allFiles by mutableStateOf(false)
    private var rootPath by mutableStateOf("")

    private var clips by mutableStateOf<List<File>>(emptyList())
    private var folders by mutableStateOf<List<FolderView>>(emptyList())
    private var selectedClip by mutableStateOf<File?>(null)
    private var mediaInfo by mutableStateOf<MediaInfo?>(null)

    private var url by mutableStateOf("")
    private var quality by mutableStateOf(Quality.BEST)
    private var sectionStart by mutableStateOf("")
    private var sectionEnd by mutableStateOf("")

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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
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
        appScope.cancel()
        super.onDestroy()
    }

    // ------------------------------------------------------------- plumbing

    private fun initEngine() {
        if (Engine.isReady()) {
            engineReady = true
            engineStatus = "Engine ready"
            return
        }
        if (engineStarting) return
        engineStarting = true
        appScope.launch {
            engineStatus = "Unpacking yt-dlp and FFmpeg (first launch only — can take a minute)…"
            try {
                engineStatus = Engine.init(this@MainActivity)
                engineReady = true
                log("Engine ready")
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
                endField = info?.let { Util.shortClock(it.durationSec) } ?: ""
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
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        appScope.launch {
            val message = try {
                block()
            } catch (t: Throwable) {
                "FAILED: ${t.message ?: t.javaClass.simpleName}"
            }
            busy = false
            progress = 0f
            lastDone = message
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            refreshLibrary()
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
        if (sectionStart.isBlank() && sectionEnd.isBlank()) {
            section = null
        } else {
            val start = Util.parseTime(sectionStart)
            val end = Util.parseTime(sectionEnd)
            if (start == null || end == null || end <= start) {
                toast("Section needs a valid start and end (for example 12:34 and 12:41)")
                return
            }
            section = start to end
        }
        launchJob {
            log("Downloading ${quality.label}…")
            val outcome = Engine.download(
                this@MainActivity,
                link,
                quality,
                section?.first,
                section?.second,
                ::updateProgress,
                ::downloadLine,
            )
            val file = outcome.file
                ?: throw IllegalStateException("Download finished but no video file was found")
            Engine.recordDownload(this@MainActivity, file, link, quality, section?.first, section?.second)
            "Saved ${file.name} (${Util.bytes(file.length())})"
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
            log("Updating yt-dlp from GitHub…")
            Engine.updateDownloader(this@MainActivity)
        }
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
        val clipboard = getSystemService(ClipboardManager::class.java)
        clipboard.setPrimaryClip(ClipData.newPlainText("Footage Bench path", rootPath))
        toast("Library path copied")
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

    // ------------------------------------------------------------------- UI

    @Composable
    private fun AppRoot() {
        var tab by rememberSaveable { mutableStateOf(0) }
        LaunchedEffect(Unit) {
            refreshStorage()
            initEngine()
            refreshLibrary()
        }

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                "Footage Bench",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                if (allFiles) "Documents/GTAFootageWorkstation"
                                else "App storage · grant access in Library",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                    ),
                )
            },
            bottomBar = {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                    listOf("Get", "Studio", "Library").forEachIndexed { index, label ->
                        NavigationBarItem(
                            selected = tab == index,
                            onClick = { tab = index },
                            icon = {
                                Text(
                                    if (tab == index) "●" else "○",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            },
                            label = { Text(label) },
                        )
                    }
                }
            },
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) {
                when (tab) {
                    0 -> GetScreen()
                    1 -> StudioScreen()
                    else -> LibraryScreen()
                }
            }
        }
    }

    @Composable
    private fun GetScreen() {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Collect a source", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            if (!allFiles) PermissionCard()
            Text(
                "Paste a video link. The downloader keeps the best native quality the source offers — it never upscales.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = url,
                onValueChange = { url = it },
                label = { Text("Video URL") },
                placeholder = { Text("https://…") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Text("Quality", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Quality.entries.forEach { option ->
                    FilterChip(
                        selected = quality == option,
                        onClick = { quality = option },
                        label = { Text(option.label) },
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TimeField(sectionStart, { sectionStart = it }, "Start (optional)", Modifier.weight(1f))
                TimeField(sectionEnd, { sectionEnd = it }, "End (optional)", Modifier.weight(1f))
            }
            Text(
                "Leave both empty for the full video. Accepts 12:34, 1:02:03.5, 90 or 1h2m3s.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Button(
                onClick = ::startDownload,
                enabled = engineReady && !busy && url.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(if (busy) "Working…" else "Download source")
            }
            if (!engineReady) {
                Text(
                    engineStatus,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (engineStatus.startsWith("Engine failed")) {
                    TextButton(onClick = ::initEngine) { Text("Retry engine") }
                }
            }

            if (busy) JobPanel()
            ResultPanel()

            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Workflow", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        "1. Download or import a source.  2. Cut, crop and extract audio in Studio.  3. Export the Claude brief from Library.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        "Only download footage you own or have permission to use. No DRM bypass, no watermark removal.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            TextButton(onClick = ::startDownloaderUpdate, enabled = engineReady && !busy) {
                Text("Update yt-dlp engine")
            }
            Spacer(Modifier.height(8.dp))
        }
    }

    @Composable
    private fun StudioScreen() {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Cut, crop, clean audio", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Text(
                "Every edit becomes a new file in 08_Processed_Clips. Originals are never changed.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            ClipPicker()

            val clip = selectedClip
            if (clip == null) {
                Text(
                    "No clips yet. Download one on the Get tab, or import a video below.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Text(clip.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                val info = mediaInfo
                Text(
                    if (info == null) "Reading clip info…"
                    else buildString {
                        append("${info.width}×${info.height}")
                        append(" · ${Util.shortClock(info.durationSec)}")
                        if (info.fps > 0) append(" · ${String.format(Locale.US, "%.2f", info.fps)} fps")
                        append(" · ${info.videoCodec.ifBlank { "?" }}")
                        append(" / ${info.audioCodec.ifBlank { "no audio" }}")
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TimeField(startField, { startField = it }, "Start", Modifier.weight(1f))
                    TimeField(endField, { endField = it }, "End", Modifier.weight(1f))
                }

                FieldLabel("Crop")
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CropPreset.entries.forEach { preset ->
                        FilterChip(
                            selected = cropPreset == preset,
                            onClick = { cropPreset = preset },
                            label = { Text(preset.label) },
                        )
                    }
                }
                if (cropPreset == CropPreset.CUSTOM) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DimensionField(customW, { customW = it }, "Width", Modifier.weight(1f))
                        DimensionField(customH, { customH = it }, "Height", Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DimensionField(customX, { customX = it }, "X", Modifier.weight(1f))
                        DimensionField(customY, { customY = it }, "Y", Modifier.weight(1f))
                    }
                    Text(
                        "Empty width/height = full frame. Empty X/Y = centred. Values snap to even numbers.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                FieldLabel("Clean audio")
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AudioMode.entries.forEach { mode ->
                        FilterChip(
                            selected = audioMode == mode,
                            onClick = { audioMode = mode },
                            label = { Text(mode.label) },
                        )
                    }
                }

                ToggleRow(
                    "Precise cut",
                    "Re-encodes for exact frames. Slower than a lossless cut.",
                    precise,
                ) { precise = it }
                ToggleRow(
                    "Contact sheet",
                    "Nine-frame preview saved to 09_Contact_Sheets.",
                    makeSheet,
                ) { makeSheet = it }

                FieldLabel("Labels for Claude")
                OutlinedTextField(
                    value = sceneField,
                    onValueChange = { sceneField = it },
                    label = { Text("Scene") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = characterField,
                        onValueChange = { characterField = it },
                        label = { Text("Character") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = actionField,
                        onValueChange = { actionField = it },
                        label = { Text("Action") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }

                Button(
                    onClick = ::startEdit,
                    enabled = engineReady && !busy && info != null,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(if (busy) "Working…" else "Process clip")
                }
            }

            OutlinedButton(
                onClick = { importPicker.launch(arrayOf("video/*")) },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Import video from phone")
            }

            if (busy) JobPanel()
            ResultPanel()
            Spacer(Modifier.height(8.dp))
        }
    }

    @Composable
    private fun ClipPicker() {
        var open by remember { mutableStateOf(false) }
        Box(Modifier.fillMaxWidth()) {
            OutlinedButton(
                onClick = { open = true },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    selectedClip?.name ?: "Choose a clip",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            DropdownMenu(
                expanded = open,
                onDismissRequest = { open = false },
                modifier = Modifier.fillMaxWidth(0.92f),
            ) {
                if (clips.isEmpty()) {
                    DropdownMenuItem(
                        text = { Text("No clips yet") },
                        onClick = { open = false },
                    )
                } else {
                    clips.take(60).forEach { file ->
                        DropdownMenuItem(
                            text = { Text(file.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            onClick = {
                                open = false
                                selectClip(file)
                            },
                        )
                    }
                }
            }
        }
    }

    @Composable
    private fun LibraryScreen() {
        var expanded by rememberSaveable { mutableStateOf<String?>(null) }
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Text("Library", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            }
            if (!allFiles) {
                item { PermissionCard() }
            }
            item { PathCard() }
            items(folders, key = { it.name }) { folder ->
                FolderCard(
                    folder = folder,
                    expanded = expanded == folder.name,
                    onToggle = {
                        expanded = if (expanded == folder.name) null else folder.name
                    },
                )
            }
            item {
                Text(
                    "Files stay on this phone. “Claude brief” writes the analysis prompt and index into 10_Claude_Reports_and_Manifests.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    @Composable
    private fun PermissionCard() {
        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF2C2314))) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Grant full storage access", fontWeight = FontWeight.SemiBold)
                Text(
                    "Without it the library stays in app storage, where Claude Code and your PC cannot read it. With it, everything lives in Documents/GTAFootageWorkstation.",
                    style = MaterialTheme.typography.bodySmall,
                )
                Button(onClick = ::openAllFilesSettings) { Text("Open permission settings") }
            }
        }
    }

    @Composable
    private fun PathCard() {
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Library folder",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(rootPath, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = ::copyPath) { Text("Copy path", fontSize = 12.sp) }
                    TextButton(onClick = ::exportBrief) { Text("Claude brief", fontSize = 12.sp) }
                    TextButton(onClick = ::refreshLibrary) { Text("Refresh", fontSize = 12.sp) }
                }
            }
        }
    }

    @Composable
    private fun FolderCard(folder: FolderView, expanded: Boolean, onToggle: () -> Unit) {
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.fillMaxWidth()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onToggle)
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(folder.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Text(
                            "${folder.files.size} files · ${Util.bytes(folder.bytes)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        if (expanded) "−" else "+",
                        fontSize = 20.sp,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                if (expanded) {
                    Column(
                        Modifier.padding(start = 12.dp, end = 4.dp, bottom = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        if (folder.files.isEmpty()) {
                            Text(
                                "Empty",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            folder.files.forEach { file ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        file.name,
                                        modifier = Modifier.weight(1f),
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    TextButton(
                                        onClick = { openFile(file) },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    ) { Text("Open", fontSize = 11.sp) }
                                    TextButton(
                                        onClick = { shareFile(file) },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    ) { Text("Share", fontSize = 11.sp) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun JobPanel() {
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Working",
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    Text("${(progress * 100).toInt()}%", style = MaterialTheme.typography.labelMedium)
                }
                LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                LogTail()
                TextButton(onClick = ::cancelJob) { Text("Cancel job") }
            }
        }
    }

    @Composable
    private fun LogTail() {
        val tail = remember(logText) { logText.lines().takeLast(12).joinToString("\n") }
        if (tail.isNotBlank()) {
            Text(
                tail,
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                lineHeight = 13.sp,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    @Composable
    private fun ResultPanel() {
        if (lastDone.isBlank()) return
        val failed = lastDone.startsWith("FAILED")
        Card(
            colors = CardDefaults.cardColors(
                containerColor = if (failed) Color(0xFF3A1B1B) else Color(0xFF16291D),
            ),
        ) {
            Text(
                lastDone,
                modifier = Modifier.padding(12.dp),
                style = MaterialTheme.typography.bodySmall,
                color = if (failed) Color(0xFFFFB4AB) else Color(0xFFB7F0C0),
            )
        }
    }

    @Composable
    private fun ToggleRow(
        title: String,
        subtitle: String,
        checked: Boolean,
        onChange: (Boolean) -> Unit,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyMedium)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = checked, onCheckedChange = onChange)
        }
    }

    @Composable
    private fun FieldLabel(text: String) {
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    @Composable
    private fun TimeField(
        value: String,
        onChange: (String) -> Unit,
        label: String,
        modifier: Modifier = Modifier,
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = onChange,
            label = { Text(label) },
            singleLine = true,
            modifier = modifier,
        )
    }

    @Composable
    private fun DimensionField(
        value: String,
        onChange: (String) -> Unit,
        label: String,
        modifier: Modifier = Modifier,
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = { input -> onChange(input.filter { it.isDigit() }) },
            label = { Text(label) },
            singleLine = true,
            modifier = modifier,
        )
    }
}

private val BenchDark = darkColorScheme(
    primary = Color(0xFFE8B44A),
    onPrimary = Color(0xFF221A08),
    primaryContainer = Color(0xFF4A3A12),
    onPrimaryContainer = Color(0xFFFFE3A3),
    secondary = Color(0xFF9BD5AC),
    onSecondary = Color(0xFF0C2415),
    background = Color(0xFF0E0F11),
    onBackground = Color(0xFFECECEC),
    surface = Color(0xFF17191D),
    onSurface = Color(0xFFECECEC),
    surfaceVariant = Color(0xFF23262C),
    onSurfaceVariant = Color(0xFFB7BCC6),
    outline = Color(0xFF4A4F58),
    error = Color(0xFFFFB4AB),
)

@Composable
private fun FootageBenchTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = BenchDark,
        typography = Typography(),
        content = content,
    )
}
