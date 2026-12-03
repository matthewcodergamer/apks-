package com.matthewcodergamer.footagebench

import android.app.PictureInPictureParams
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.delay

/**
 * Focused preview player built on YouTube's official embed page. The page is
 * loaded with an app-ID Referer because YouTube rejects WebView requests that
 * send none (error 153), which is what produced the old black screen. Play,
 * pause, seek and captions are YouTube's own controls; the app adds loading,
 * fullscreen, retry and picture-in-picture around them.
 */
class PlayerActivity : ComponentActivity() {

    private var inPip by mutableStateOf(false)
    private var webView: WebView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.getInsetsController(window, window.decorView)
            .isAppearanceLightStatusBars = false

        val videoId = intent.getStringExtra(EXTRA_VIDEO_ID)?.trim().orEmpty()
        val title = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        if (!videoId.matches(Regex("^[A-Za-z0-9_-]{6,20}$"))) {
            finish()
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                setPictureInPictureParams(pipParams(autoEnter = true))
            }
        }

        setContent {
            FootageBenchTheme {
                PlayerScreen(
                    videoId = videoId,
                    title = title,
                    inPip = inPip,
                    onReady = { webView = it },
                    onClose = { finish() },
                    onPip = ::enterPip,
                )
            }
        }
    }

    private fun pipParams(autoEnter: Boolean): PictureInPictureParams {
        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(Rational(16, 9))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(autoEnter)
            builder.setSeamlessResizeEnabled(true)
        }
        return builder.build()
    }

    private fun enterPip() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        runCatching { enterPictureInPictureMode(pipParams(autoEnter = false)) }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) enterPip()
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration,
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        inPip = isInPictureInPictureMode
    }

    override fun onStart() {
        super.onStart()
        webView?.onResume()
    }

    override fun onStop() {
        super.onStop()
        if (!isInPictureInPictureMode) {
            webView?.onPause()
        }
    }

    override fun onDestroy() {
        webView?.destroy()
        webView = null
        super.onDestroy()
    }

    companion object {
        const val EXTRA_VIDEO_ID = "video_id"
        const val EXTRA_TITLE = "video_title"

        /**
         * YouTube requires the Referer of a WebView embed to be the app ID.
         * Without it the player loads a black frame and reports error 153.
         */
        const val APP_REFERER = "https://com.matthewcodergamer.footagebench"
    }
}

@Composable
private fun PlayerScreen(
    videoId: String,
    title: String,
    inPip: Boolean,
    onReady: (WebView) -> Unit,
    onClose: () -> Unit,
    onPip: () -> Unit,
) {
    val context = LocalContext.current
    val activity = context as? ComponentActivity
    var webView by remember { mutableStateOf<WebView?>(null) }
    var failed by remember { mutableStateOf(false) }
    var pageLoaded by remember { mutableStateOf(false) }
    var timedOut by remember { mutableStateOf(false) }
    var fullscreen by remember { mutableStateOf(false) }
    val headers = remember { mapOf("Referer" to PlayerActivity.APP_REFERER) }
    val embedUrl = remember(videoId) {
        "https://www.youtube.com/embed/$videoId" +
            "?autoplay=0&playsinline=1&controls=1&rel=0&modestbranding=1&fs=0"
    }

    fun retry() {
        pageLoaded = false
        failed = false
        timedOut = false
        webView?.loadUrl(embedUrl, headers)
    }

    LaunchedEffect(pageLoaded, failed, timedOut) {
        if (!pageLoaded && !failed && !timedOut) {
            delay(20_000)
            if (!pageLoaded && !failed) timedOut = true
        }
    }

    LaunchedEffect(fullscreen) {
        if (activity == null) return@LaunchedEffect
        val window = activity.window
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        if (fullscreen) {
            controller.hide(WindowInsetsCompat.Type.systemBars())
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            if (activity != null) {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                WindowCompat.getInsetsController(activity.window, activity.window.decorView)
                    .show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            factory = { ctx ->
                WebView(ctx).apply {
                    setBackgroundColor(android.graphics.Color.BLACK)
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.mediaPlaybackRequiresUserGesture = true
                    settings.loadsImagesAutomatically = true
                    settings.javaScriptCanOpenWindowsAutomatically = false
                    settings.setSupportMultipleWindows(false)
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                    webChromeClient = object : WebChromeClient() {
                        override fun onProgressChanged(view: WebView?, newProgress: Int) {
                            if (newProgress >= 90) pageLoaded = true
                        }
                    }
                    webViewClient = object : WebViewClient() {
                        override fun onPageStarted(
                            view: WebView?,
                            url: String?,
                            favicon: android.graphics.Bitmap?,
                        ) {
                            pageLoaded = false
                            failed = false
                            timedOut = false
                        }

                        override fun onPageFinished(view: WebView?, url: String?) {
                            pageLoaded = true
                        }

                        override fun onReceivedError(
                            view: WebView?,
                            request: WebResourceRequest?,
                            error: WebResourceError?,
                        ) {
                            if (request?.isForMainFrame == true) failed = true
                        }

                        override fun onReceivedHttpError(
                            view: WebView?,
                            request: WebResourceRequest?,
                            errorResponse: WebResourceResponse?,
                        ) {
                            if (request?.isForMainFrame == true &&
                                (errorResponse?.statusCode ?: 0) >= 400
                            ) {
                                failed = true
                            }
                        }
                    }
                    loadUrl(embedUrl, headers)
                }.also {
                    webView = it
                    onReady(it)
                }
            },
            modifier = Modifier.fillMaxSize(),
        )

        if (!pageLoaded && !failed && !timedOut && !inPip) {
            Column(
                modifier = Modifier.align(Alignment.Center).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CircularProgressIndicator(color = Color.White, strokeWidth = 3.dp)
                Text("Loading YouTube player…", color = Color.White, fontSize = 13.sp)
            }
        }

        if (!inPip && !failed && !timedOut) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Black.copy(alpha = 0.82f), Color.Transparent),
                        ),
                    )
                    .statusBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PlayerCircleButton(Glyph.Close, onClose)
                Spacer(Modifier.width(10.dp))
                Text(
                    title.ifBlank { "Preview" },
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                PlayerCircleButton(
                    Glyph.Fullscreen,
                    onClick = { fullscreen = !fullscreen },
                )
                Spacer(Modifier.width(6.dp))
                PlayerCircleButton(Glyph.Pip, onPip)
            }
        }

        if ((failed || timedOut) && !inPip) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.92f)),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        "Preview unavailable",
                        color = Color.White,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        if (timedOut) {
                            "The player took too long to load. Check your connection and try again."
                        } else {
                            "YouTube would not load this video in the app. Check your connection, " +
                                "or open it in YouTube to watch it there."
                        },
                        color = Color(0xFFD1D1D6),
                        fontSize = 14.sp,
                        lineHeight = 19.sp,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.size(4.dp))
                    BenchButton("Try again", onClick = ::retry, glyph = Glyph.Update)
                    BenchButton(
                        "Open in YouTube",
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(
                                        Intent.ACTION_VIEW,
                                        Uri.parse("https://www.youtube.com/watch?v=$videoId"),
                                    ),
                                )
                            }
                        },
                        glyph = Glyph.Play,
                        kind = BenchButtonKind.Secondary,
                    )
                    BenchButton(
                        "Back",
                        onClick = onClose,
                        glyph = Glyph.Close,
                        kind = BenchButtonKind.Secondary,
                    )
                }
            }
        }
    }
}

@Composable
private fun PlayerCircleButton(glyph: Glyph, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.45f))
            .iosClickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        BenchIcon(glyph, tint = Color.White, size = 18.dp, stroke = 2.dp)
    }
}
