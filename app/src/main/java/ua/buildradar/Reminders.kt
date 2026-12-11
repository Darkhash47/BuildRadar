package ua.buildradar

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import java.time.LocalTime

/** Reminders for saved hackathons: 3 days and 1 day before the deadline, and on the start day. */
object Reminders {
    const val CHANNEL = "reminders"

    fun enabled(ctx: Context) = Store.prefs(ctx).getBoolean("notif_on", true)
    fun leadOn(ctx: Context, i: Int) = Store.prefs(ctx).getBoolean("notif_lead_$i", true)

    fun ensureChannel(ctx: Context) {
        L.lang = Store.lang(ctx)
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(NotificationChannel(CHANNEL, L.t("notif"), NotificationManager.IMPORTANCE_HIGH))
    }

    fun canNotify(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ctx.checkSelfPermission("android.permission.POST_NOTIFICATIONS") == PackageManager.PERMISSION_GRANTED

    private fun code(key: String, lead: Int) = (key.hashCode() and 0x0FFFFFFF) * 4 + lead

    fun reschedule(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        val prefs = Store.prefs(ctx)
        for (c in prefs.getStringSet("alarm_codes", emptySet()) ?: emptySet()) {
            val code = c.toIntOrNull() ?: continue
            val pi = PendingIntent.getBroadcast(ctx, code, Intent(ctx, ReminderReceiver::class.java),
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)
            if (pi != null) {
                am.cancel(pi)
                pi.cancel()
            }
        }
        val codes = HashSet<String>()
        if (enabled(ctx)) {
            val favs = Store.favs(ctx)
            val now = System.currentTimeMillis()
            val zone = Time.zone()
            for (h in Store.loadHacks(ctx)) {
                if (!favs.contains(h.key)) continue
                val moments = listOf(
                    h.end.minusDays(3).atTime(LocalTime.of(10, 0)).atZone(zone),
                    h.end.minusDays(1).atTime(LocalTime.of(10, 0)).atZone(zone),
                    h.start.atTime(LocalTime.of(9, 0)).atZone(zone),
                )
                moments.forEachIndexed { i, at ->
                    if (!leadOn(ctx, i)) return@forEachIndexed
                    val t = at.toInstant().toEpochMilli()
                    if (t <= now) return@forEachIndexed
                    if (i == 2 && h.start == h.end) return@forEachIndexed
                    val c = code(h.key, i)
                    val intent = Intent(ctx, ReminderReceiver::class.java).putExtra("key", h.key).putExtra("lead", i)
                    val pi = PendingIntent.getBroadcast(ctx, c, intent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, pi)
                    codes.add(c.toString())
                }
            }
        }
        prefs.edit().putStringSet("alarm_codes", codes).apply()
    }

    fun openIntent(ctx: Context, key: String): PendingIntent {
        val i = Intent(ctx, MainActivity::class.java)
            .putExtra("hack_key", key)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return PendingIntent.getActivity(ctx, key.hashCode() and 0x0FFFFFFF, i,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        L.lang = Store.lang(ctx)
        val key = intent.getStringExtra("key") ?: return
        val lead = intent.getIntExtra("lead", 0)
        val h = Store.loadHacks(ctx).firstOrNull { it.key == key } ?: return
        if (!Store.favs(ctx).contains(key)) return
        Widget.updateAll(ctx)
        if (!Reminders.canNotify(ctx)) return
        Reminders.ensureChannel(ctx)
        val place = if (h.online) L.t("online") else h.location.ifBlank { L.t("onsite") }
        val body = listOf(L.t("n_$lead"), place, h.source).filter { it.isNotBlank() }.joinToString(" · ")
        val n = Notification.Builder(ctx, Reminders.CHANNEL)
            .setSmallIcon(R.drawable.ic_flag)
            .setContentTitle(h.title)
            .setContentText(body)
            .setCategory(Notification.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(Reminders.openIntent(ctx, key))
            .build()
        ctx.getSystemService(NotificationManager::class.java)?.notify((key.hashCode() and 0x0FFFFFFF) * 4 + lead, n)
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        Reminders.reschedule(ctx)
        Widget.updateAll(ctx)
    }
}
