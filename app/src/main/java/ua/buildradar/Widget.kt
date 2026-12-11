package ua.buildradar

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import java.time.Duration
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

class SmallHackWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        for (id in ids) mgr.updateAppWidget(id, Widget.build(ctx, Widget.Kind.SMALL, mgr.getAppWidgetOptions(id)))
        Widget.scheduleNext(ctx)
    }
}

class NextHackWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        for (id in ids) mgr.updateAppWidget(id, Widget.build(ctx, Widget.Kind.MEDIUM, mgr.getAppWidgetOptions(id)))
        Widget.scheduleNext(ctx)
    }

    override fun onAppWidgetOptionsChanged(ctx: Context, mgr: AppWidgetManager, id: Int, options: Bundle) {
        mgr.updateAppWidget(id, Widget.build(ctx, Widget.Kind.MEDIUM, options))
    }
}

class ListHackWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        for (id in ids) mgr.updateAppWidget(id, Widget.build(ctx, Widget.Kind.LARGE, mgr.getAppWidgetOptions(id)))
        Widget.scheduleNext(ctx)
    }

    override fun onAppWidgetOptionsChanged(ctx: Context, mgr: AppWidgetManager, id: Int, options: Bundle) {
        mgr.updateAppWidget(id, Widget.build(ctx, Widget.Kind.LARGE, options))
    }
}

class WidgetTickReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        Widget.updateAll(ctx)
    }
}

object Widget {
    enum class Kind { SMALL, MEDIUM, LARGE }

    private const val MAX_ROWS = 4

    private val providers = listOf(
        SmallHackWidget::class.java to Kind.SMALL,
        NextHackWidget::class.java to Kind.MEDIUM,
        ListHackWidget::class.java to Kind.LARGE,
    )

    fun updateAll(ctx: Context) {
        try {
            val mgr = AppWidgetManager.getInstance(ctx)
            for ((cls, kind) in providers) {
                for (id in mgr.getAppWidgetIds(ComponentName(ctx, cls))) {
                    mgr.updateAppWidget(id, build(ctx, kind, mgr.getAppWidgetOptions(id)))
                }
            }
            scheduleNext(ctx)
        } catch (ignored: Exception) {
        }
    }

    /** Saved hackathons in order of their next moment (start, or deadline once started). Falls back to all. */
    fun queue(ctx: Context, now: ZonedDateTime): Pair<Boolean, List<Hack>> {
        val hidden = Store.hidden(ctx)
        val favs = Store.favs(ctx)
        val alive = Store.loadHacks(ctx)
            .filter { !Time.isOver(it, now) && !hidden.contains(it.key) }
            .sortedBy { Time.nextMoment(it, now) }
        val saved = alive.filter { favs.contains(it.key) }
        return if (saved.isNotEmpty()) Pair(true, saved) else Pair(false, alive)
    }

    fun scheduleNext(ctx: Context) {
        try {
            val now = ZonedDateTime.now()
            val next = queue(ctx, now).second.take(MAX_ROWS + 1).map { Time.nextMoment(it, now) }.minOrNull() ?: return
            val am = ctx.getSystemService(AlarmManager::class.java) ?: return
            val pi = PendingIntent.getBroadcast(ctx, 9001, Intent(ctx, WidgetTickReceiver::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            am.setAndAllowWhileIdle(AlarmManager.RTC, next.toInstant().toEpochMilli() + 60_000L, pi)
        } catch (ignored: Exception) {
        }
    }

    fun short(d: Duration): String {
        val totalMin = d.toMinutes().coerceAtLeast(0)
        val days = totalMin / 1440
        val hours = (totalMin % 1440) / 60
        val mins = totalMin % 60
        return when {
            days > 0 -> "$days${L.t("u_d")} $hours${L.t("u_h")}"
            hours > 0 -> "$hours${L.t("u_h")} $mins${L.t("u_m")}"
            else -> "$mins${L.t("u_m")}"
        }.uppercase(L.locale)
    }

    private fun textBitmap(ctx: Context, text: String, color: Int, sizePx: Float): Bitmap {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = ctx.resources.getFont(R.font.unbounded_bold)
            textSize = sizePx
            this.color = color
        }
        val fm = paint.fontMetrics
        val w = paint.measureText(text).toInt().coerceAtLeast(1) + 4
        val h = (fm.descent - fm.ascent).toInt().coerceAtLeast(1) + 2
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        Canvas(bmp).drawText(text, 1f, -fm.ascent, paint)
        return bmp
    }

    private fun layoutFor(kind: Kind) = when (kind) {
        Kind.SMALL -> R.layout.widget_small
        Kind.MEDIUM -> R.layout.widget_next
        Kind.LARGE -> R.layout.widget_list
    }

    private fun rowsFor(kind: Kind, options: Bundle?): Int {
        val h = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0) ?: 0
        return when (kind) {
            Kind.SMALL -> 0
            Kind.MEDIUM -> if (h <= 0) 1 else ((h - 150) / 26).coerceIn(0, MAX_ROWS)
            Kind.LARGE -> if (h <= 0) MAX_ROWS else ((h - 160) / 26).coerceIn(1, MAX_ROWS)
        }
    }

    private val rowIds = listOf(
        intArrayOf(R.id.w_row1, R.id.w_row1_date, R.id.w_row1_title, R.id.w_row1_left),
        intArrayOf(R.id.w_row2, R.id.w_row2_date, R.id.w_row2_title, R.id.w_row2_left),
        intArrayOf(R.id.w_row3, R.id.w_row3_date, R.id.w_row3_title, R.id.w_row3_left),
        intArrayOf(R.id.w_row4, R.id.w_row4_date, R.id.w_row4_title, R.id.w_row4_left),
    )

    private fun leftText(h: Hack, now: ZonedDateTime): String =
        if (Time.isUpcoming(h, now)) L.f("left_start", short(Duration.between(now, Time.startOf(h))))
        else L.f("left_deadline", short(Duration.between(now, Time.deadlineOf(h))))

    fun build(ctx: Context, kind: Kind, options: Bundle? = null): RemoteViews {
        L.lang = Store.lang(ctx)
        val pal = Store.palette(ctx)
        val rv = RemoteViews(ctx.packageName, layoutFor(kind))
        // Widgets use the panel color, like the featured band in the app
        rv.setInt(R.id.w_root, "setBackgroundColor", pal.panel)
        rv.setTextColor(R.id.w_label, pal.onPanel2)
        rv.setTextColor(R.id.w_title, pal.onPanel)
        if (kind != Kind.SMALL) {
            rv.setTextColor(R.id.w_meta, pal.onPanel2)
            rv.setTextColor(R.id.w_more, pal.onPanel2)
            rv.setInt(R.id.w_div, "setBackgroundColor", pal.panelLine)
            rv.setInt(R.id.w_bar, "setBackgroundColor", pal.accentOnPanel)
        }
        val sp = ctx.resources.displayMetrics.scaledDensity
        val size = (if (kind == Kind.SMALL) 20f else 26f) * sp

        val now = ZonedDateTime.now()
        val (isSaved, list) = queue(ctx, now)
        val h = list.firstOrNull()

        if (h == null) {
            rv.setTextViewText(R.id.w_label, "HACKATHON RADAR")
            rv.setImageViewBitmap(R.id.w_count, textBitmap(ctx, "--", pal.onPanel, size))
            rv.setTextViewText(R.id.w_title, L.t("w_empty"))
            if (kind != Kind.SMALL) {
                rv.setTextViewText(R.id.w_meta, "Devpost · DOU")
                showRows(ctx, rv, emptyList(), 0, now, pal)
            }
            val open = Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            rv.setOnClickPendingIntent(R.id.w_root,
                PendingIntent.getActivity(ctx, 0, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            return rv
        }

        val upcoming = Time.isUpcoming(h, now)
        val head = if (isSaved) L.t("featured_saved") else L.t("featured_next")
        val tail = if (upcoming) L.t("to_start") else L.t("to_deadline")
        val pos = if (list.size > 1) " · 1/${list.size}" else ""
        rv.setTextViewText(R.id.w_label, ("/ " + (if (kind == Kind.SMALL) tail else "$head$pos · $tail")).uppercase(L.locale))
        rv.setImageViewBitmap(R.id.w_count,
            textBitmap(ctx, short(Duration.between(now, Time.nextMoment(h, now))), pal.onPanel, size))
        rv.setTextViewText(R.id.w_title, h.title)

        if (kind != Kind.SMALL) {
            val df = DateTimeFormatter.ofPattern("d MMM", L.locale)
            val place = if (h.online) L.t("online") else h.location.ifBlank { L.t("onsite") }
            val meta = listOf(
                h.start.format(df).replace(".", "") + " – " + h.end.format(df).replace(".", ""),
                place,
                if (h.prizeText.isNotBlank()) h.prizeText else h.source,
            ).joinToString(" · ")
            rv.setTextViewText(R.id.w_meta, meta.uppercase(L.locale))
            showRows(ctx, rv, list.drop(1), rowsFor(kind, options), now, pal)
        }

        rv.setOnClickPendingIntent(R.id.w_root, Reminders.openIntent(ctx, h.key))
        return rv
    }

    private fun showRows(ctx: Context, rv: RemoteViews, rest: List<Hack>, maxRows: Int, now: ZonedDateTime, pal: Pal) {
        val df = DateTimeFormatter.ofPattern("d MMM", L.locale)
        val shown = rest.take(maxRows)
        rowIds.forEachIndexed { i, ids ->
            val h = shown.getOrNull(i)
            if (h == null) {
                rv.setViewVisibility(ids[0], View.GONE)
            } else {
                rv.setViewVisibility(ids[0], View.VISIBLE)
                rv.setTextViewText(ids[1], h.end.format(df).replace(".", "").uppercase(L.locale))
                rv.setTextColor(ids[1], pal.onPanel2)
                rv.setTextViewText(ids[2], h.title)
                rv.setTextColor(ids[2], pal.onPanel)
                rv.setTextViewText(ids[3], short(Duration.between(now, Time.nextMoment(h, now))))
                rv.setTextColor(ids[3], pal.accentOnPanel)
                rv.setOnClickPendingIntent(ids[0], Reminders.openIntent(ctx, h.key))
            }
        }
        val more = rest.size - shown.size
        rv.setViewVisibility(R.id.w_div, if (shown.isEmpty() && more <= 0) View.GONE else View.VISIBLE)
        if (more > 0) {
            rv.setViewVisibility(R.id.w_more, View.VISIBLE)
            rv.setTextViewText(R.id.w_more, L.f("w_more", more).uppercase(L.locale))
        } else {
            rv.setViewVisibility(R.id.w_more, View.GONE)
        }
    }
}
