package com.renanime.app

import android.annotation.SuppressLint
import android.content.pm.ActivityInfo
import android.Manifest
import android.content.ContentValues
import android.content.Intent
import android.webkit.MimeTypeMap
import android.webkit.ValueCallback
import androidx.activity.result.contract.ActivityResultContracts
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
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

private const val START_URL = "https://renanimestream.up.railway.app"

class MainActivity : ComponentActivity() {
    private var webView: WebView? = null
    private var fullView: View? = null
    private var fullCallback: WebChromeClient.CustomViewCallback? = null

    // upload: <input type="file"> di web baru bisa jalan kalau aplikasi yang membukakan pemilih file
    private var fileCallback: ValueCallback<Array<Uri>>? = null
    private val filePicker = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        // wajib selalu dijawab (null kalau batal), kalau tidak tombol upload macet
        fileCallback?.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(it.resultCode, it.data))
        fileCallback = null
    }

    private fun openPicker(
        callback: ValueCallback<Array<Uri>>,
        params: WebChromeClient.FileChooserParams
    ): Boolean {
        fileCallback?.onReceiveValue(null)
        fileCallback = callback
        // accept bisa berupa MIME ("image/*") atau ekstensi (".json")
        val types = params.acceptTypes
            .flatMap { it.split(",") }
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .mapNotNull {
                if (it.startsWith(".")) MimeTypeMap.getSingleton().getMimeTypeFromExtension(it.drop(1).lowercase())
                else it
            }
            .distinct()
        val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = types.singleOrNull() ?: "*/*"
            if (types.size > 1) putExtra(Intent.EXTRA_MIME_TYPES, types.toTypedArray())
            if (params.mode == WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE) {
                putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
            }
        }
        try {
            filePicker.launch(Intent.createChooser(intent, "Pilih file"))
        } catch (e: Exception) {
            fileCallback = null
            return false
        }
        return true
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // sama di semua versi Android: inset diatur sendiri lewat safeDrawingPadding
        val bars = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        setContent {
            var loading by remember { mutableStateOf(true) }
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
                                // file yang dipilih user berbentuk content://
                                settings.allowContentAccess = true
                                webChromeClient = object : WebChromeClient() {
                                    override fun onShowCustomView(view: View, callback: CustomViewCallback) =
                                        enterFull(view, callback)
                                    override fun onHideCustomView() = exitFull()
                                    override fun onShowFileChooser(
                                        webView: WebView,
                                        filePathCallback: ValueCallback<Array<Uri>>,
                                        fileChooserParams: FileChooserParams
                                    ) = openPicker(filePathCallback, fileChooserParams)
                                }
                                webViewClient = object : WebViewClient() {
                                    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                        loading = true
                                    }
                                    override fun onPageFinished(view: WebView?, url: String?) {
                                        loading = false
                                    }
                                    override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                                        canGoBack = view?.canGoBack() == true
                                    }
                                    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                                        val uri = request?.url ?: return false
                                        return uri.scheme != "https" && uri.scheme != "http"
                                    }
                                }
                                setupLogin(this)
                                setupDownload(this)
                                webView = this
                                loadUrl(START_URL)
                            }
                        }
                    )
                    if (loading) {
                        CircularProgressIndicator(Modifier.align(Alignment.Center), color = Color(0xFFB8A5FF))
                    }
                }
            }
        }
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
