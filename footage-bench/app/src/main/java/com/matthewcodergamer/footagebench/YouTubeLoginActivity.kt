package com.matthewcodergamer.footagebench

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import java.util.Locale

/**
 * Google sign-in inside the app, used only to obtain the YouTube session
 * cookies that yt-dlp needs for full-quality downloads. The password never
 * touches Footage Bench: Google's own page handles it, and only the resulting
 * cookies are stored, in the app's private directory.
 *
 * Google sometimes refuses embedded browsers. The screen therefore offers a
 * manual cookies.txt import as a fallback instead of pretending sign-in always
 * works.
 */
class YouTubeLoginActivity : ComponentActivity() {

    private var webView: WebView? = null
    private var currentUrl by mutableStateOf("")
    private var pageLoading by mutableStateOf(true)
    private var finishing by mutableStateOf(false)
    private var captureFailed by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.getInsetsController(window, window.decorView)
            .isAppearanceLightStatusBars = false

        setContent {
            FootageBenchTheme {
                LoginScreen(
                    currentUrl = currentUrl,
                    pageLoading = pageLoading,
                    finishing = finishing,
                    captureFailed = captureFailed,
                    onReady = { webView = it },
                    onClose = { finish() },
                    onDone = ::tryCapture,
                    onImport = {
                        setResult(
                            Activity.RESULT_OK,
                            Intent().putExtra(EXTRA_IMPORT_COOKIES, true),
                        )
                        finish()
                    },
                )
            }
        }
    }

    override fun onBackPressed() {
        val view = webView
        if (view != null && view.canGoBack()) view.goBack() else super.onBackPressed()
    }

    override fun onDestroy() {
        webView?.let { view ->
            (view.parent as? android.view.ViewGroup)?.removeView(view)
            view.destroy()
        }
        webView = null
        super.onDestroy()
    }

    private fun tryCapture() {
        if (finishing) return
        finishing = true
        val manager = CookieManager.getInstance()
        manager.flush()
        val youtube = listOf(
            manager.getCookie("https://www.youtube.com"),
            manager.getCookie("https://m.youtube.com"),
        ).filterNotNull().joinToString("; ")
        // Only YouTube cookies are stored. Google-account cookies are not needed
        // by yt-dlp and keeping them would widen what a stolen app file exposes.
        val count = Engine.saveCookieHeader(
            this,
            mapOf(".youtube.com" to youtube),
        )
        finishing = false
        if (count <= 0 || !hasSessionCookie(youtube)) {
            captureFailed = true
            Toast.makeText(
                this,
                "No YouTube session yet. Finish signing in, then tap Done.",
                Toast.LENGTH_LONG,
            ).show()
            return
        }
        setResult(Activity.RESULT_OK, Intent().putExtra(EXTRA_COOKIE_COUNT, count))
        Toast.makeText(this, "YouTube session saved on this phone", Toast.LENGTH_SHORT).show()
        finish()
    }

    private fun hasSessionCookie(header: String): Boolean {
        val lower = header.lowercase(Locale.US)
        return SESSION_COOKIES.any { name ->
            lower.split(';').any { it.trim().startsWith("$name=") }
        }
    }

    private fun shouldCapture(url: String, cookies: String): Boolean {
        val host = runCatching { android.net.Uri.parse(url).host.orEmpty() }.getOrDefault("")
        if (!host.endsWith("youtube.com")) return false
        if (url.contains("/signin", ignoreCase = true)) return false
        if (url.contains("accounts.google", ignoreCase = true)) return false
        return hasSessionCookie(cookies)
    }

    @Composable
    private fun LoginScreen(
        currentUrl: String,
        pageLoading: Boolean,
        finishing: Boolean,
        captureFailed: Boolean,
        onReady: (WebView) -> Unit,
        onClose: () -> Unit,
        onDone: () -> Unit,
        onImport: () -> Unit,
    ) {
        val c = BenchTheme.colors
        Column(Modifier.fillMaxSize().background(Color.Black)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF121214))
                    .statusBarsPadding()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LoginCircleButton(Glyph.Close, onClose)
                Spacer(Modifier.width(11.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        "YouTube sign-in",
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        if (pageLoading) "Loading Google…" else "Sign in, then tap Done",
                        color = Color(0xFF9A9AA0),
                        fontSize = 11.sp,
                    )
                }
                Box(
                    modifier = Modifier
                        .height(34.dp)
                        .clip(RoundedCornerShape(17.dp))
                        .background(if (finishing) Color(0xFF2C2C2E) else Color.White)
                        .iosClickable(enabled = !finishing, onClick = onDone)
                        .padding(horizontal = 15.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (finishing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(15.dp),
                            color = Color.White,
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Text("Done", color = Color.Black, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            Box(Modifier.weight(1f)) {
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            setBackgroundColor(android.graphics.Color.WHITE)
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.databaseEnabled = true
                            settings.loadsImagesAutomatically = true
                            settings.mediaPlaybackRequiresUserGesture = false
                            settings.setSupportMultipleWindows(false)
                            settings.userAgentString = CHROME_USER_AGENT
                            CookieManager.getInstance().setAcceptCookie(true)
                            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                            webChromeClient = WebChromeClient()
                            webViewClient = object : WebViewClient() {
                                override fun onPageStarted(
                                    view: WebView?,
                                    url: String?,
                                    favicon: android.graphics.Bitmap?,
                                ) {
                                    this@YouTubeLoginActivity.currentUrl = url.orEmpty()
                                    this@YouTubeLoginActivity.pageLoading = true
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    this@YouTubeLoginActivity.currentUrl = url.orEmpty()
                                    this@YouTubeLoginActivity.pageLoading = false
                                    val cookies = CookieManager.getInstance()
                                        .getCookie(url.orEmpty()) ?: ""
                                    if (shouldCapture(url.orEmpty(), cookies)) {
                                        view?.postDelayed({ tryCapture() }, 700L)
                                    }
                                }

                                override fun onReceivedError(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                    error: android.webkit.WebResourceError?,
                                ) {
                                    if (request?.isForMainFrame == true) {
                                        this@YouTubeLoginActivity.pageLoading = false
                                    }
                                }

                                override fun onRenderProcessGone(
                                    view: WebView?,
                                    detail: RenderProcessGoneDetail?,
                                ): Boolean {
                                    this@YouTubeLoginActivity.pageLoading = false
                                    this@YouTubeLoginActivity.captureFailed = true
                                    return true
                                }
                            }
                            loadUrl(SIGN_IN_URL)
                        }.also(onReady)
                    },
                    modifier = Modifier.fillMaxSize(),
                )
                if (pageLoading) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(Color.White.copy(alpha = 0.82f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(color = Color(0xFF0A84FF), strokeWidth = 3.dp)
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF121214))
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Text(
                    if (captureFailed) {
                        "Google did not return a session. If it blocks this browser, import a cookies.txt file instead."
                    } else {
                        "Only YouTube cookies are saved, in this app's private storage. Your password is never stored. Sign in once; future downloads reuse the session."
                    },
                    color = if (captureFailed) Color(0xFFFFB020) else Color(0xFF9A9AA0),
                    fontSize = 10.sp,
                    lineHeight = 14.sp,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.White.copy(alpha = 0.08f))
                        .iosClickable(onClick = onImport)
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BenchIcon(Glyph.Folder, tint = Color(0xFF0A84FF), size = 15.dp, stroke = 1.8.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Trouble signing in? Import cookies.txt",
                        color = Color(0xFF0A84FF),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
    }

    @Composable
    private fun LoginCircleButton(glyph: Glyph, onClick: () -> Unit) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.45f))
                .iosClickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            BenchIcon(glyph, tint = Color.White, size = 17.dp, stroke = 2.dp)
        }
    }

    companion object {
        const val EXTRA_IMPORT_COOKIES = "import_cookies"
        const val EXTRA_COOKIE_COUNT = "cookie_count"

        private val SESSION_COOKIES = listOf(
            "sid", "hsid", "ssid", "apisid", "sapisid", "login_info",
            "__secure-1psid", "__secure-3psid", "__secure-1psidts", "__secure-3psidts",
        )

        private const val SIGN_IN_URL =
            "https://accounts.google.com/ServiceLogin?service=youtube" +
                "&continue=https%3A%2F%2Fwww.youtube.com%2F&hl=en"

        private const val CHROME_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
    }
}
