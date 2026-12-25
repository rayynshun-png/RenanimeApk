package com.renanime.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.work.*
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

// cek episode anime baru di belakang layar, tanpa Firebase
class AnimeWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        try {
            val conn = URL("$START_URL/api/push/news").openConnection() as HttpURLConnection
            conn.connectTimeout = 15000
            conn.readTimeout = 15000
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val list = JSONObject(body).getJSONArray("data")
            val items = (0 until list.length()).map { list.getJSONObject(it) }
            val prefs = applicationContext.getSharedPreferences("anime", Context.MODE_PRIVATE)
            val last = prefs.getLong("last", -1L)
            val newest = items.maxOfOrNull { it.optLong("at") } ?: 0L
            // pengecekan pertama cuma mencatat, supaya rilis lama tidak ikut muncul
            if (last >= 0) items.filter { it.optLong("at") > last }.take(5).forEach { show(it) }
            prefs.edit().putLong("last", maxOf(last, newest)).apply()
            Result.success()
        } catch (e: Exception) {
            Result.success()
        }
    }

    private fun show(item: JSONObject) {
        val context = applicationContext
        val manager = context.getSystemService(NotificationManager::class.java)
        val builder = if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(
                NotificationChannel("anime", "Anime baru", NotificationManager.IMPORTANCE_HIGH)
            )
            Notification.Builder(context, "anime")
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(context)
        }
        val id = item.optString("id").hashCode()
        val episode = item.optString("ep")
        val intent = Intent(context, MainActivity::class.java)
            .putExtra("path", "/#/anime/" + Uri.encode(item.optString("slug")))
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val open = PendingIntent.getActivity(
            context, id, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        builder.setSmallIcon(android.R.drawable.ic_media_play)
        builder.setContentTitle(item.optString("title"))
        builder.setContentText(if (episode.isEmpty()) "Episode baru sudah rilis" else "Episode $episode sudah rilis")
        builder.setContentIntent(open)
        builder.setAutoCancel(true)
        manager.notify(id, builder.build())
    }

    companion object {
        fun schedule(context: Context) {
            val network = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
            val manager = WorkManager.getInstance(context)
            manager.enqueueUniquePeriodicWork(
                "anime", ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<AnimeWorker>(15, TimeUnit.MINUTES).setConstraints(network).build()
            )
            manager.enqueue(OneTimeWorkRequestBuilder<AnimeWorker>().setConstraints(network).build())
        }
    }
}
