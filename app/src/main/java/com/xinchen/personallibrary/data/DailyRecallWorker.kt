package com.xinchen.personallibrary.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.xinchen.personallibrary.MainActivity
import com.xinchen.personallibrary.infrastructure.local.AppDatabase
import java.time.LocalDate
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first

/**
 * 每日“过去的你”召回通知：每天一次，从本地旧记录里挑一条推成通知。
 * 不联网、不调模型；用户拒绝通知权限时静默跳过。
 */
class DailyRecallWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val dao = AppDatabase.get(applicationContext).libraryDao()
        val titles = dao.observeBooks().first().associate { it.id to it.title }
        val pool = dao.observeAllHighlights().first().map {
            RecallPoolEntry(it.id, DailyRecallPolicy.KIND_HIGHLIGHT, it.text, it.createdAt, it.bookId, titles[it.bookId].orEmpty())
        } + dao.observeAllReflections().first().map {
            RecallPoolEntry(it.id, DailyRecallPolicy.KIND_REFLECTION, it.content, it.createdAt, it.bookId, titles[it.bookId].orEmpty())
        }
        val picked = DailyRecallPolicy.pick(pool, LocalDate.now()) ?: return Result.success()
        postNotification(picked)
        return Result.success()
    }

    private fun postNotification(item: DailyRecallPolicy.Candidate) {
        val context = applicationContext
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val manager = NotificationManagerCompat.from(context)
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(NotificationChannel(CHANNEL_ID, "过去的你", NotificationManager.IMPORTANCE_DEFAULT))
        }
        val intent = PendingIntent.getActivity(context, 0, Intent(context, com.xinchen.personallibrary.MainActivity::class.java).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP }, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_recent_history)
            .setContentTitle("过去的你 · ${formatDay(item.recallAtSeconds)}")
            .setContentText(item.recallContent.take(120))
            .setStyle(NotificationCompat.BigTextStyle().bigText(item.recallContent.take(400)))
            .setContentIntent(intent)
            .setAutoCancel(true)
            .build()
        runCatching { manager.notify(NOTIFICATION_ID, notification) }
    }

    private fun formatDay(occurredAtSeconds: Long): String {
        val date = java.time.Instant.ofEpochSecond(occurredAtSeconds).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
        return "${date.year}年${date.monthValue}月${date.dayOfMonth}日"
    }

    companion object {
        const val CHANNEL_ID = "daily-recall"
        const val NOTIFICATION_ID = 1001
        const val WORK_NAME = "daily-recall"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<DailyRecallWorker>(24, TimeUnit.HOURS).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
