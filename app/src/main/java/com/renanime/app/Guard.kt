package com.renanime.app

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.security.MessageDigest
import kotlinx.coroutines.delay

// SHA-1 dari app/renanime.keystore. Ganti kalau keystore diganti.
private const val SIGN_SHA1 = "A3:37:1D:1A:FC:F3:D5:57:9D:02:FB:C6:25:EA:EF:D0:9D:AC:BB:9A"

data class Check(val name: String, val ok: Boolean, val blocking: Boolean)

@Suppress("DEPRECATION")
private fun signatureOk(context: Context): Boolean = try {
    val pm = context.packageManager
    val certs = if (Build.VERSION.SDK_INT >= 28) {
        pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo?.apkContentsSigners
    } else {
        pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES).signatures
    }
    certs?.any { cert ->
        MessageDigest.getInstance("SHA-1").digest(cert.toByteArray())
            .joinToString(":") { "%02X".format(it) } == SIGN_SHA1
    } == true
} catch (e: Exception) {
    false
}

fun securityChecks(context: Context): List<Check> {
    val debuggable = context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
    val rooted = listOf("/system/bin/su", "/system/xbin/su", "/sbin/su").any { java.io.File(it).exists() }
    return listOf(
        Check("Aplikasi asli (tanda tangan)", signatureOk(context), true),
        Check("Tidak dalam mode debug", !debuggable, true),
        Check("Koneksi wajib HTTPS", START_URL.startsWith("https://"), true),
        Check("Perangkat tidak di-root", !rooted, false)
    )
}

@Composable
fun GuardScreen(checks: List<Check>, onDone: () -> Unit) {
    var shown by remember { mutableIntStateOf(0) }
    val blocked = checks.any { it.blocking && !it.ok }
    LaunchedEffect(Unit) {
        while (shown < checks.size) {
            delay(600)
            shown++
        }
    }
    Column(
        Modifier.fillMaxSize().background(Color(0xFF09090B)).safeDrawingPadding().padding(28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("🛡️", fontSize = 64.sp)
        Spacer(Modifier.height(12.dp))
        Text("Renanime Protect", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text("Memeriksa keamanan aplikasi", color = Color.Gray, fontSize = 14.sp)
        Spacer(Modifier.height(24.dp))
        LinearProgressIndicator(progress = { shown.toFloat() / checks.size }, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(20.dp))
        checks.forEachIndexed { i, check ->
            Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(check.name, color = Color.White, fontSize = 14.sp)
                Text(
                    if (i >= shown) "…" else if (check.ok) "✅" else if (check.blocking) "❌" else "⚠️",
                    color = Color.White
                )
            }
        }
        Spacer(Modifier.height(24.dp))
        if (shown == checks.size) {
            if (blocked) {
                Text("Aplikasi ini tidak aman atau sudah dimodifikasi. Unduh ulang dari sumber resmi.", color = Color(0xFFFF6B81))
            } else {
                Button(onClick = onDone, modifier = Modifier.fillMaxWidth()) { Text("Masuk aplikasi") }
            }
        }
    }
}
