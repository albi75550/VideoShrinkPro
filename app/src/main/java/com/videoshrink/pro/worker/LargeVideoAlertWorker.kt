package com.videoshrink.pro.worker

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.videoshrink.pro.MainActivity
import com.videoshrink.pro.data.DeviceVideoScanner
import com.videoshrink.pro.model.CompressionEstimator
import java.util.concurrent.TimeUnit

class LargeVideoAlertWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    companion object {
        private const val WORK_NAME = "large_video_storage_watch"
        private const val PREFS_NAME = "videoshrink_prefs"
        private const val KEY_ALERT_ENABLED = "large_alert_enabled"
        private const val KEY_THRESHOLD_MB = "large_alert_threshold_mb"
        private const val CHANNEL_ID = "large_video_alerts"
        private const val NOTIFICATION_ID = 4290

        fun isAlertEnabled(context: Context): Boolean =
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_ALERT_ENABLED, false)

        fun getThresholdMb(context: Context): Int =
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getInt(KEY_THRESHOLD_MB, 200)

        fun configureSchedule(context: Context, enabled: Boolean, thresholdMb: Int) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
                .putBoolean(KEY_ALERT_ENABLED, enabled)
                .putInt(KEY_THRESHOLD_MB, thresholdMb)
                .apply()

            val wm = WorkManager.getInstance(context)
            if (!enabled) {
                wm.cancelUniqueWork(WORK_NAME)
                return
            }

            val request = PeriodicWorkRequestBuilder<LargeVideoAlertWorker>(24, TimeUnit.HOURS)
                .build()
            wm.enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }
    }

    override suspend fun doWork(): Result {
        if (!isAlertEnabled(applicationContext)) return Result.success()

        val mediaPerm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_VIDEO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        if (ContextCompat.checkSelfPermission(applicationContext, mediaPerm) != PackageManager.PERMISSION_GRANTED) {
            return Result.success()
        }

        val thresholdBytes = getThresholdMb(applicationContext).toLong() * 1024L * 1024L
        val scan = DeviceVideoScanner.scanLargeVideos(applicationContext, limit = 50)
        val largeOnes = scan.videos.filter { it.sizeBytes >= thresholdBytes }

        if (largeOnes.isNotEmpty()) {
            val totalLargeBytes = largeOnes.sumOf { it.sizeBytes }
            sendAlertNotification(
                count = largeOnes.size,
                totalSizeText = CompressionEstimator.formatBytes(totalLargeBytes),
                thresholdMb = getThresholdMb(applicationContext)
            )
        }
        return Result.success()
    }

    private fun sendAlertNotification(count: Int, totalSizeText: String, thresholdMb: Int) {
        val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Large Video Storage Alerts",
                NotificationManager.IMPORTANCE_DEFAULT
            )
            nm.createNotificationChannel(channel)
        }

        val openIntent = PendingIntent.getActivity(
            applicationContext,
            10,
            Intent(applicationContext, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_more)
            .setContentTitle("$count large videos (≥ $thresholdMb MB) found")
            .setContentText("Using $totalSizeText of storage. Tap to compress & free space.")
            .setAutoCancel(true)
            .setContentIntent(openIntent)
            .build()

        nm.notify(NOTIFICATION_ID, notification)
    }
}
