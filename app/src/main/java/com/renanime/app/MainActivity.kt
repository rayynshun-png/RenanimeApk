package com.renanime.app

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.Row
import kotlinx.coroutines.delay
import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.ActivityInfo
import android.Manifest
import android.content.ContentValues
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import androidx.lifecycle.lifecycleScope
import androidx.webkit.JavaScriptReplyProxy
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

internal const val START_URL = "https://renanime.up.railway.app"

class MainActivity : ComponentActivity() {
    private var webView: WebView? = null
    private var fullView: View? = null
    private var fullCallback: WebChromeClient.CustomViewCallback? = null

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // sama di semua versi Android: inset diatur sendiri lewat safeDrawingPadding
        val bars = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        val checks = securityChecks(this)
        val blocked = checks.any { it.blocking && !it.ok }
        val prefs = getSharedPreferences("guard", MODE_PRIVATE)
        val version = packageManager.getPackageInfo(packageName, 0).lastUpdateTime
        setContent {
            // layar perlindungan muncul sekali tiap habis pasang / update, dan selalu kalau tidak aman
            var passed by remember { mutableStateOf(!blocked && prefs.getLong("passed", 0L) == version) }
            if (!passed) {
                MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFFB8A5FF))) {
                    GuardScreen(checks) {
                        prefs.edit().putLong("passed", version).apply()
                        passed = true
                    }
                }
                return@setContent
            }
            LaunchedEffect(Unit) { setupNotifications() }
            var loading by remember { mutableStateOf(true) }
            var animated by remember { mutableStateOf(false) }
            // jaga-jaga koneksi macet: jangan tertahan di animasi selamanya
            LaunchedEffect(Unit) {
                delay(15000)
                loading = false
            }
            var canGoBack by remember { mutableStateOf(false) }

            BackHandler(enabled = canGoBack) { webView?.goBack() }

            MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFFB8A5FF))) {
                // safeDrawing: konten tidak tertutup status bar, navigasi, poni, atau keyboard
                Box(Modifier.fillMaxSize().background(Color(0xFF09090B)).safeDrawingPadding()) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { context ->
                            WebView(context).apply {
                                // wajib: tanpa ini tinggi vh/dvh di CSS bisa jadi 0 dan tampilan kepotong
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.mediaPlaybackRequiresUserGesture = false
                                settings.useWideViewPort = true
                                settings.loadWithOverviewMode = true
                                // font HP yang diperbesar tidak boleh merusak tata letak (teks kepotong)
                                settings.textZoom = 100
                                settings.allowFileAccess = false
                                settings.allowContentAccess = false
                                settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                webChromeClient = object : WebChromeClient() {
                                    override fun onShowCustomView(view: View, callback: CustomViewCallback) =
                                        enterFull(view, callback)
                                    override fun onHideCustomView() = exitFull()
                                }
                                webViewClient = object : WebViewClient() {
                                    override fun onPageFinished(view: WebView?, url: String?) {
                                        // animasi tetap menutupi selama server masih memverifikasi browser
                                        if (view?.title?.startsWith("Memeriksa") != true) loading = false
                                    }
                                    override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                                        canGoBack = view?.canGoBack() == true
                                    }
                                    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                                        val uri = request?.url ?: return false
                                        if (uri.scheme != "https" && uri.scheme != "http") return true
                                        // halaman utama terkunci ke web resmi, link luar dibuka di browser
                                        if (!request.isForMainFrame || uri.host == Uri.parse(START_URL).host) return false
                                        if (request.hasGesture()) {
                                            try {
                                                startActivity(Intent(Intent.ACTION_VIEW, uri))
                                            } catch (e: ActivityNotFoundException) {
                                            }
                                        }
                                        return true
                                    }
                                }
                                setupLogin(this)
                                setupDownload(this)
                                webView = this
                                loadUrl(START_URL + (animePath(intent) ?: ""))
                            }
                        }
                    )
                    if (loading || !animated) Splash { animated = true }
                }
            }
        }
    }

    // hanya path halaman anime yang diterima dari notifikasi
    private fun animePath(intent: Intent?): String? =
        intent?.getStringExtra("path")?.takeIf { it.startsWith("/#/anime/") }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        animePath(intent)?.let { webView?.loadUrl(START_URL + it) }
    }

    private fun setupNotifications() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 2)
        AnimeWorker.schedule(applicationContext)
    }

    // jembatan login: hanya bisa dipakai halaman dari START_URL, bukan iframe player pihak ketiga
    private fun setupLogin(web: WebView) {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) return
        WebViewCompat.addWebMessageListener(web, "RenaAuth", setOf(START_URL)) {
                _, message, _: Uri, isMainFrame, reply ->
            val clientId = message.data
            if (isMainFrame && !clientId.isNullOrBlank()) googleLogin(clientId, reply)
        }
    }

    // jembatan unduhan: baris pertama = nama file, sisanya = isi file
    private fun setupDownload(web: WebView) {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) return
        WebViewCompat.addWebMessageListener(web, "RenaFile", setOf(START_URL)) {
                _, message, _: Uri, isMainFrame, reply ->
            val data = message.data
            if (isMainFrame && data != null) saveToDownloads(data, reply)
        }
    }

    private fun saveToDownloads(data: String, reply: JavaScriptReplyProxy) {
        val name = data.substringBefore('\n').replace(Regex("[^A-Za-z0-9._-]"), "_")
        // Android 9 ke bawah butuh izin penyimpanan
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
            checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE), 1)
            reply.postMessage("Izinkan penyimpanan, lalu tekan Unduh sekali lagi")
            return
        }
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                try {
                    writeDownload(name, data.substringAfter('\n').toByteArray(Charsets.UTF_8))
                    "Tersimpan di folder Download: $name"
                } catch (e: Exception) {
                    "Gagal menyimpan: ${e.message}"
                }
            }
            reply.postMessage(result)
        }
    }

    private fun writeDownload(name: String, bytes: ByteArray) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(MediaStore.MediaColumns.MIME_TYPE, "application/json")
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            }
            val uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: error("folder Download tidak bisa diakses")
            (contentResolver.openOutputStream(uri) ?: error("file tidak bisa dibuat")).use { it.write(bytes) }
        } else {
            val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            dir.mkdirs()
            File(dir, name).writeBytes(bytes)
        }
    }

    private fun googleLogin(clientId: String, reply: JavaScriptReplyProxy) {
        lifecycleScope.launch {
            val result = JSONObject()
            try {
                val request = GetCredentialRequest.Builder()
                    .addCredentialOption(GetSignInWithGoogleOption.Builder(clientId).build())
                    .build()
                val credential = CredentialManager.create(this@MainActivity)
                    .getCredential(this@MainActivity, request).credential
                if (credential is CustomCredential &&
                    credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
                ) {
                    result.put("credential", GoogleIdTokenCredential.createFrom(credential.data).idToken)
                } else result.put("error", "Jenis akun tidak didukung")
            } catch (e: GetCredentialCancellationException) {
                result.put("error", "Login dibatalkan. Kalau sudah pilih akun tapi tetap gagal, cek SHA-1 di Google Cloud")
            } catch (e: NoCredentialException) {
                result.put("error", "Belum ada akun Google di HP ini")
            } catch (e: Exception) {
                result.put("error", "Login Google gagal: ${e.message}")
            }
            reply.postMessage(result.toString())
        }
    }

    private fun enterFull(view: View, callback: WebChromeClient.CustomViewCallback) {
        if (fullView != null) return callback.onCustomViewHidden()
        fullView = view
        fullCallback = callback
        view.setBackgroundColor(android.graphics.Color.BLACK)
        (window.decorView as FrameLayout).addView(view, FrameLayout.LayoutParams(-1, -1))
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
        onBackPressedDispatcher.addCallback(this, backFromFull.also { it.isEnabled = true })
    }

    private val backFromFull = object : androidx.activity.OnBackPressedCallback(false) {
        override fun handleOnBackPressed() = exitFull()
    }

    private fun exitFull() {
        val view = fullView ?: return
        fullView = null
        backFromFull.remove()
        (window.decorView as FrameLayout).removeView(view)
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        WindowCompat.getInsetsController(window, window.decorView).show(WindowInsetsCompat.Type.systemBars())
        fullCallback?.onCustomViewHidden()
        fullCallback = null
    }

    override fun onDestroy() {
        webView?.apply { stopLoading(); destroy() }
        webView = null
        super.onDestroy()
    }
}

// animasi pembuka: nama membesar sambil muncul
@Composable
private fun Splash(onDone: () -> Unit) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        progress.animateTo(1f, tween(900))
        delay(700)
        onDone()
    }
    Box(Modifier.fillMaxSize().background(Color(0xFF09090B)), contentAlignment = Alignment.Center) {
        Row(Modifier.graphicsLayer {
            alpha = progress.value
            scaleX = 0.7f + 0.3f * progress.value
            scaleY = 0.7f + 0.3f * progress.value
        }) {
            Text("RE", color = Color.White, fontSize = 38.sp, fontWeight = FontWeight.Black)
            Text("NANIME", color = Color(0xFFB8A5FF), fontSize = 38.sp, fontWeight = FontWeight.Black)
        }
    }
}
