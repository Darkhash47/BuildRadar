package ua.buildradar

import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

/** Shared access to preferences and cached data for the activity, widgets and receivers. */
object Store {
    fun prefs(ctx: Context): SharedPreferences = ctx.getSharedPreferences("buildradar", Context.MODE_PRIVATE)

    fun cacheFile(ctx: Context) = File(ctx.filesDir, "hacks.json")

    fun loadHacks(ctx: Context): List<Hack> = try {
        val f = cacheFile(ctx)
        if (f.exists()) Hack.listFromJson(f.readText()) else emptyList()
    } catch (ignored: Exception) {
        emptyList()
    }

    fun saveHacks(ctx: Context, list: List<Hack>) {
        cacheFile(ctx).writeText(Hack.listToJson(list))
    }

    fun favs(ctx: Context): Set<String> = prefs(ctx).getStringSet("fav", emptySet()) ?: emptySet()
    fun hidden(ctx: Context): Set<String> = prefs(ctx).getStringSet("hidden", emptySet()) ?: emptySet()

    fun toggle(ctx: Context, set: String, key: String): Boolean {
        val s = HashSet(prefs(ctx).getStringSet(set, emptySet()) ?: emptySet())
        val on = if (s.remove(key)) false else { s.add(key); true }
        prefs(ctx).edit().putStringSet(set, s).apply()
        return on
    }

    fun sourceOn(ctx: Context, source: String) = prefs(ctx).getBoolean("src_$source", true)

    fun lang(ctx: Context): Int = prefs(ctx).getInt("lang", L.defaultFor(Locale.getDefault().language))

    fun systemDark(ctx: Context): Boolean =
        (ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

    fun theme(ctx: Context): Int = prefs(ctx).getInt("theme", Themes.SYSTEM)

    data class Custom(val bg: Int, val fg: Int?, val accent: Int, val panel: Int)

    fun custom(ctx: Context): Custom {
        val pr = prefs(ctx)
        return Custom(
            bg = pr.getInt("c_bg", Themes.light.bg),
            fg = if (pr.getBoolean("c_fg_auto", true)) null else pr.getInt("c_fg", Themes.light.fg),
            accent = pr.getInt("c_accent", Themes.light.accent),
            panel = pr.getInt("c_panel", Themes.light.panel),
        )
    }

    fun saveCustom(ctx: Context, c: Custom) {
        prefs(ctx).edit()
            .putInt("c_bg", c.bg)
            .putBoolean("c_fg_auto", c.fg == null)
            .putInt("c_fg", c.fg ?: Pal.autoText(c.bg))
            .putInt("c_accent", c.accent)
            .putInt("c_panel", c.panel)
            .putInt("theme", Themes.CUSTOM)
            .apply()
    }

    fun palette(ctx: Context): Pal = when (val t = theme(ctx)) {
        Themes.LIGHT -> Themes.light.pal()
        Themes.DARK -> Themes.dark.pal()
        Themes.CUSTOM -> custom(ctx).let { Pal(it.bg, it.fg ?: Pal.autoText(it.bg), it.accent, it.panel) }
        Themes.SYSTEM -> if (systemDark(ctx)) Themes.dark.pal() else Themes.light.pal()
        else -> Themes.presets.getOrNull(t - Themes.PRESET_BASE)?.pal() ?: Themes.light.pal()
    }
}

/** Timeline helpers. Sources give days only, so a day starts at 00:00 and a deadline is the end of its day. */
object Time {
    fun zone(): ZoneId = ZoneId.systemDefault()
    fun startOf(h: Hack): ZonedDateTime = h.start.atStartOfDay(zone())
    fun deadlineOf(h: Hack): ZonedDateTime = h.end.atTime(LocalTime.of(23, 59)).atZone(zone())

    fun isOpen(h: Hack, now: ZonedDateTime) = !startOf(h).isAfter(now) && deadlineOf(h).isAfter(now)
    fun isUpcoming(h: Hack, now: ZonedDateTime) = startOf(h).isAfter(now)
    fun isOver(h: Hack, now: ZonedDateTime) = !deadlineOf(h).isAfter(now)

    /** The next moment that matters: start if not started, otherwise the deadline. */
    fun nextMoment(h: Hack, now: ZonedDateTime): ZonedDateTime = if (isUpcoming(h, now)) startOf(h) else deadlineOf(h)

    fun today(): LocalDate = LocalDate.now()
}
