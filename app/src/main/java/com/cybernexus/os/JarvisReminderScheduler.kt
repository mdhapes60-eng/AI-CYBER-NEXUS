package com.cybernexus.os

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject

object JarvisReminderScheduler {
    private const val PREFS = "jarvis_reminders"
    private const val KEY = "items"

    fun schedule(context: Context, id: String, title: String, triggerAtMillis: Long) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val old = read(prefs.getString(KEY, "[]"))
        val updated = JSONArray()
        for (i in 0 until old.length()) {
            val item = old.optJSONObject(i) ?: continue
            if (item.optString("id") != id) updated.put(item)
        }
        updated.put(JSONObject().put("id", id).put("title", title.take(180)).put("when", triggerAtMillis))
        prefs.edit().putString(KEY, updated.toString()).apply()
        scheduleAlarm(context, id, title, triggerAtMillis)
    }

    fun cancel(context: Context, id: String) {
        val intent = Intent(context, JarvisReminderReceiver::class.java).putExtra("id", id)
        val pending = PendingIntent.getBroadcast(context, id.hashCode(), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(pending)
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val old = read(prefs.getString(KEY, "[]"))
        val updated = JSONArray()
        for (i in 0 until old.length()) {
            val item = old.optJSONObject(i) ?: continue
            if (item.optString("id") != id) updated.put(item)
        }
        prefs.edit().putString(KEY, updated.toString()).apply()
    }

    fun all(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getString(KEY, "[]") ?: "[]"
    }

    fun removeFired(context: Context, id: String) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val old = read(prefs.getString(KEY, "[]"))
        val updated = JSONArray()
        for (i in 0 until old.length()) {
            val item = old.optJSONObject(i) ?: continue
            if (item.optString("id") != id) updated.put(item)
        }
        prefs.edit().putString(KEY, updated.toString()).apply()
    }

    fun rescheduleAll(context: Context) {
        val old = read(all(context))
        for (i in 0 until old.length()) {
            val item = old.optJSONObject(i) ?: continue
            val id = item.optString("id")
            val title = item.optString("title")
            val whenAt = item.optLong("when")
            if (id.isNotBlank() && whenAt > System.currentTimeMillis()) scheduleAlarm(context, id, title, whenAt)
        }
    }

    private fun scheduleAlarm(context: Context, id: String, title: String, triggerAtMillis: Long) {
        val intent = Intent(context, JarvisReminderReceiver::class.java)
            .putExtra("id", id).putExtra("title", title)
        val pending = PendingIntent.getBroadcast(context, id.hashCode(), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val alarm = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pending)
        } else {
            alarm.set(AlarmManager.RTC_WAKEUP, triggerAtMillis, pending)
        }
    }

    private fun read(raw: String?): JSONArray = try { JSONArray(raw ?: "[]") } catch (_: Exception) { JSONArray() }
}
