package com.hikaruocean.glucose.reminder

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.hikaruocean.glucose.MainActivity
import com.hikaruocean.glucose.R
import com.hikaruocean.glucose.data.Record
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 餐後血糖提醒：用餐後 1 小時、2 小時各排一個系統通知。
 * 只排未來的時間；起床空腹不排提醒。
 */
object ReminderScheduler {

    const val CHANNEL_ID = "glucose_reminder"
    private val OFFSETS_MINUTES = listOf(60, 120)
    private val timeFmt = SimpleDateFormat("HH:mm", Locale.US)
    private val fullFmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "餐後血糖提醒",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "用餐後 1、2 小時提醒量血糖"
            }
            context.getSystemService(NotificationManager::class.java)
                ?.createNotificationChannel(channel)
        }
    }

    /** 针对一笔记录排提醒（已过的时间自动跳过）。 */
    fun scheduleForRecord(context: Context, record: Record) {
        if (record.meal == "fasting") return
        val mealTime = try {
            fullFmt.parse(record.mealTime)?.time ?: return
        } catch (e: Exception) {
            return
        }
        val now = System.currentTimeMillis()
        for ((index, offset) in OFFSETS_MINUTES.withIndex()) {
            val triggerAt = mealTime + offset * 60_000L
            if (triggerAt <= now) continue
            val requestCode = recordIdRequestCode(record.id) + index
            val manager = context.getSystemService(AlarmManager::class.java) ?: continue
            val pending = pendingIntent(context, requestCode, record, offset)
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    !manager.canScheduleExactAlarms()
                ) {
                    manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
                } else {
                    manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
                }
            } catch (e: SecurityException) {
                manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
            }
        }
    }

    /** 取消一笔记录的所有提醒（编辑、删除时用）。 */
    fun cancelForRecord(context: Context, recordId: String) {
        val manager = context.getSystemService(AlarmManager::class.java) ?: return
        for (index in OFFSETS_MINUTES.indices) {
            val requestCode = recordIdRequestCode(recordId) + index
            val pending = PendingIntent.getBroadcast(
                context, requestCode,
                Intent(context, ReminderReceiver::class.java),
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
            )
            if (pending != null) {
                manager.cancel(pending)
                pending.cancel()
            }
        }
    }

    /** App 启动时重排：把今天之后还会到的提醒重新排好。 */
    fun rescheduleAll(context: Context, records: List<Record>) {
        ensureChannel(context)
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        records
            .filter { it.mealTime.startsWith(today) }
            .forEach { scheduleForRecord(context, it) }
    }

    private fun recordIdRequestCode(recordId: String): Int {
        // 用 id hash 当基础 requestCode，同一笔的两支提醒 +0/+1
        return (recordId.hashCode() and 0x7FFF_FFF0)
    }

    private fun pendingIntent(
        context: Context,
        requestCode: Int,
        record: Record,
        offsetMinutes: Int,
    ): PendingIntent {
        val label = when (record.meal) {
            "breakfast" -> "早餐"
            "lunch" -> "中餐"
            "dinner" -> "晚餐"
            else -> "用餐"
        }
        val hours = offsetMinutes / 60
        val mealClock = try {
            fullFmt.parse(record.mealTime)?.let { timeFmt.format(it) } ?: ""
        } catch (e: Exception) {
            ""
        }
        val openApp = PendingIntent.getActivity(
            context, requestCode,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val text = buildString {
            append("${label}後 $hours 小時了")
            if (mealClock.isNotEmpty()) append("（$mealClock 用餐）")
            append("，量一下血糖吧 ♡")
        }
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            putExtra(ReminderReceiver.EXTRA_TITLE, "量血糖囉 🩸")
            putExtra(ReminderReceiver.EXTRA_TEXT, text)
            putExtra(ReminderReceiver.EXTRA_REQUEST, openApp)
        }
        return PendingIntent.getBroadcast(
            context, requestCode, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}

/** 收到闹钟：发系统通知。 */
class ReminderReceiver : BroadcastReceiver() {
    companion object {
        const val EXTRA_TITLE = "title"
        const val EXTRA_TEXT = "text"
        const val EXTRA_REQUEST = "request"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val title = intent.getStringExtra(EXTRA_TITLE) ?: "量血糖囉"
        val text = intent.getStringExtra(EXTRA_TEXT) ?: ""
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val contentIntent = intent.getParcelableExtra<PendingIntent>(EXTRA_REQUEST)?.let { it }
            ?: PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), flags)
        val notification = NotificationCompat.Builder(context, ReminderScheduler.CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        manager.notify(System.currentTimeMillis().toInt(), notification)
    }
}
