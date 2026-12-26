package com.cybernexus.os

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject

object JarvisReminderScheduler {
    private const val PREFS = "jarvis_reminders"
    private const val KEY = "items"
    private const val CHANNEL_ID = "jarvis_reminders"

    @Synchronized
    fun schedule(context: Context, id: String, title: String, triggerAtMillis: Long) {
        val app = context.applicationContext
        val rows = read(app)
        val item = JSONObject()
            .put("id", id)
            .put("title", title.take(180))
            .put("triggerAtMillis", triggerAtMillis)
        var replaced = false
        val updated = JSONArray()
        for (i in 0 until rows.length()) {
            val old = rows.optJSONObject(i) ?: continue
            if (old.optString("id") == id) {
                updated.put(item)
                replaced = true
            } else updated.put(old)
        }
        if (!replaced) updated.put(item)
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY, updated.toString()).apply()
        setAlarm(app, id, title, triggerAtMillis)
    }

    @Synchronized
    fun all(context: Context): String {
        val now = System.currentTimeMillis()
        val rows = read(context.applicationContext)
        val result = JSONArray()
        for (i in 0 until rows.length()) {
            val item = rows.optJSONObject(i) ?: continue
            if (item.optLong("triggerAtMillis") > now) result.put(item)
        }
        return result.toString()
    }

    @Synchronized
    fun cancel(context: Context, id: String) {
        val app = context.applicationContext
        val alarm = app.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pending = pendingIntent(app, id, PendingIntent.FLAG_NO_CREATE)
        if (pending != null) {
            alarm.cancel(pending)
            pending.cancel()
        }
        val rows = read(app)
        val updated = JSONArray()
        for (i in 0 until rows.length()) {
            val item = rows.optJSONObject(i) ?: continue
            if (item.optString("id") != id) updated.put(item)
        }
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY, updated.toString()).apply()
    }

    @Synchronized
    fun rescheduleAll(context: Context) {
        val app = context.applicationContext
        val now = System.currentTimeMillis()
        val rows = read(app)
        for (i in 0 until rows.length()) {
            val item = rows.optJSONObject(i) ?: continue
            val time = item.optLong("triggerAtMillis")
            if (time > now) setAlarm(app, item.optString("id"), item.optString("title"), time)
        }
    }

    @Synchronized
    fun consume(context: Context, id: String): JSONObject? {
        val app = context.applicationContext
        val rows = read(app)
        val updated = JSONArray()
        var found: JSONObject? = null
        for (i in 0 until rows.length()) {
            val item = rows.optJSONObject(i) ?: continue
            if (item.optString("id") == id) found = item else updated.put(item)
        }
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY, updated.toString()).apply()
        return found
    }

    private fun read(context: Context): JSONArray {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY, "[]") ?: "[]"
        return try { JSONArray(raw) } catch (_: Exception) { JSONArray() }
    }

    private fun pendingIntent(context: Context, id: String, flag: Int): PendingIntent? {
        val intent = Intent(context, JarvisReminderReceiver::class.java)
            .setAction("com.cybernexus.os.REMINDER.$id")
            .putExtra("reminder_id", id)
        val flags = flag or if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0
        return PendingIntent.getBroadcast(context, id.hashCode(), intent, flags)
    }

    private fun setAlarm(context: Context, id: String, title: String, triggerAtMillis: Long) {
        val alarm = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pending = pendingIntent(context, id, PendingIntent.FLAG_UPDATE_CURRENT) ?: return
        val intent = pendingIntent(context, id, PendingIntent.FLAG_UPDATE_CURRENT)
        if (intent != null) {
            intent.intentSender.let { }
        }
        if (Build.VERSION.SDK_INT >= 23) {
            alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pending)
        } else {
            alarm.set(AlarmManager.RTC_WAKEUP, triggerAtMillis, pending)
        }
    }

    fun showNotification(context: Context, title: String) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "JARVIS Reminders", NotificationManager.IMPORTANCE_DEFAULT)
            )
        }
        val open = PendingIntent.getActivity(
            context, 9001, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0
        )
        val notification = if (Build.VERSION.SDK_INT >= 26) {
            android.app.Notification.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("JARVIS Reminder")
                .setContentText(title)
                .setAutoCancel(true)
                .setContentIntent(open)
                .build()
        } else {
            @Suppress("DEPRECATION")
            android.app.Notification.Builder(context)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("JARVIS Reminder")
                .setContentText(title)
                .setAutoCancel(true)
                .setContentIntent(open)
                .build()
        }
        manager.notify(title.hashCode(), notification)
    }
}

class JarvisReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra("reminder_id") ?: return
        val item = JarvisReminderScheduler.consume(context, id) ?: return
        val title = item.optString("title", "তোমার নির্ধারিত কাজ")
        JarvisReminderScheduler.showNotification(context, title)
    }
}

class JarvisBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            JarvisReminderScheduler.rescheduleAll(context)
        }
    }
}
