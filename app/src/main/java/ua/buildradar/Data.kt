package ua.buildradar

import android.text.Html
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate

/** One hackathon from any source. Dates are calendar days: the sources give no exact times. */
data class Hack(
    val key: String,
    val source: String,
    val title: String,
    val start: LocalDate,
    val end: LocalDate,
    val dateText: String,
    val online: Boolean,
    val location: String,
    val url: String,
    val image: String,
    val themes: List<String>,
    val prizeText: String,
    val prizeUsd: Long,
    val participants: Int,
    val organizer: String,
    val inviteOnly: Boolean,
    val galleryUrl: String,
    val cost: String = "",
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("key", key); put("source", source); put("title", title)
        put("start", start.toString()); put("end", end.toString()); put("dateText", dateText)
        put("online", online); put("location", location); put("url", url); put("image", image)
        put("themes", JSONArray(themes)); put("prizeText", prizeText); put("prizeUsd", prizeUsd)
        put("participants", participants); put("organizer", organizer)
        put("inviteOnly", inviteOnly); put("galleryUrl", galleryUrl); put("cost", cost)
    }

    companion object {
        fun fromJson(o: JSONObject): Hack {
            val th = o.optJSONArray("themes")
            val themes = ArrayList<String>()
            if (th != null) for (i in 0 until th.length()) themes.add(th.optString(i))
            return Hack(
                key = o.getString("key"),
                source = o.optString("source"),
                title = o.optString("title"),
                start = LocalDate.parse(o.getString("start")),
                end = LocalDate.parse(o.getString("end")),
                dateText = o.optString("dateText"),
                online = o.optBoolean("online"),
                location = o.optString("location"),
                url = o.optString("url"),
                image = o.optString("image"),
                themes = themes,
                prizeText = o.optString("prizeText"),
                prizeUsd = o.optLong("prizeUsd"),
                participants = o.optInt("participants"),
                organizer = o.optString("organizer"),
                inviteOnly = o.optBoolean("inviteOnly"),
                galleryUrl = o.optString("galleryUrl"),
                cost = o.optString("cost"),
            )
        }

        fun listToJson(list: List<Hack>): String = JSONArray().apply { list.forEach { put(it.toJson()) } }.toString()

        fun listFromJson(s: String): List<Hack> {
            val arr = JSONArray(s)
            val out = ArrayList<Hack>()
            for (i in 0 until arr.length()) {
                try {
                    out.add(fromJson(arr.getJSONObject(i)))
                } catch (ignored: Exception) {
                }
            }
            return out
        }
    }
}

object Net {
    private const val UA = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36 HackathonRadar/1.0"

    fun get(url: String, accept: String = "*/*"): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.setRequestProperty("User-Agent", UA)
        conn.setRequestProperty("Accept", accept)
        conn.setRequestProperty("Accept-Language", "uk,en;q=0.8")
        conn.connectTimeout = 15000
        conn.readTimeout = 25000
        try {
            val code = conn.responseCode
            if (code != 200) throw RuntimeException("HTTP $code")
            return conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }
}

/** Devpost: public JSON used by devpost.com/hackathons. 9 items per page. */
object Devpost {
    private val MONTHS = mapOf(
        "jan" to 1, "feb" to 2, "mar" to 3, "apr" to 4, "may" to 5, "jun" to 6,
        "jul" to 7, "aug" to 8, "sep" to 9, "oct" to 10, "nov" to 11, "dec" to 12,
    )

    private fun month(s: String): Int = MONTHS[s.take(3).lowercase()] ?: throw IllegalArgumentException(s)

    /** Parses "Dec 19, 2026 - Jan 18, 2027", "Dec 01 - 31, 2026", "Nov 15 - Dec 20, 2026", "Dec 19, 2026". */
    fun parseRange(s: String): Pair<LocalDate, LocalDate>? = try {
        val parts = s.split(" - ").map { it.trim() }
        val full = Regex("""^([A-Za-z]{3,9})\s+(\d{1,2}),\s*(\d{4})$""")
        if (parts.size == 1) {
            val m = full.find(parts[0])!!
            val d = LocalDate.of(m.groupValues[3].toInt(), month(m.groupValues[1]), m.groupValues[2].toInt())
            Pair(d, d)
        } else {
            val rm = Regex("""^(?:([A-Za-z]{3,9})\s+)?(\d{1,2}),\s*(\d{4})$""").find(parts[1])!!
            val lm = Regex("""^([A-Za-z]{3,9})\s+(\d{1,2})(?:,\s*(\d{4}))?$""").find(parts[0])!!
            val lMon = month(lm.groupValues[1])
            val rYear = rm.groupValues[3].toInt()
            val rMon = if (rm.groupValues[1].isNotEmpty()) month(rm.groupValues[1]) else lMon
            val lYear = lm.groupValues[3].toIntOrNull() ?: (if (lMon > rMon) rYear - 1 else rYear)
            Pair(
                LocalDate.of(lYear, lMon, lm.groupValues[2].toInt()),
                LocalDate.of(rYear, rMon, rm.groupValues[2].toInt())
            )
        }
    } catch (e: Exception) {
        null
    }

    private fun JSONObject.str(k: String): String = if (!has(k) || isNull(k)) "" else optString(k, "").trim()

    fun fetch(maxPages: Int = 14): List<Hack> {
        val out = ArrayList<Hack>()
        for (page in 1..maxPages) {
            val json = Net.get(
                "https://devpost.com/api/hackathons?status[]=upcoming&status[]=open&order_by=deadline&page=$page",
                "application/json"
            )
            val arr = JSONObject(json).optJSONArray("hackathons") ?: break
            if (arr.length() == 0) break
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                try {
                    val range = parseRange(o.str("submission_period_dates")) ?: continue
                    val loc = o.optJSONObject("displayed_location")
                    val locText = loc?.optString("location", "")?.trim() ?: ""
                    val online = (loc?.optString("icon") == "globe") || locText.equals("Online", true)
                    val prizeRaw = Html.fromHtml(o.str("prize_amount"), Html.FROM_HTML_MODE_LEGACY).toString().trim()
                    val digits = prizeRaw.filter { it.isDigit() }
                    val prizeUsd = if (prizeRaw.startsWith("$") && digits.isNotEmpty()) digits.toLongOrNull() ?: 0L else 0L
                    val themes = ArrayList<String>()
                    o.optJSONArray("themes")?.let { t ->
                        for (j in 0 until t.length()) t.optJSONObject(j)?.str("name")?.let { if (it.isNotBlank()) themes.add(it) }
                    }
                    var img = o.str("thumbnail_url")
                    if (img.startsWith("//")) img = "https:$img"
                    out.add(
                        Hack(
                            key = "dp:" + o.optInt("id"),
                            source = "Devpost",
                            title = o.str("title"),
                            start = range.first,
                            end = range.second,
                            dateText = o.str("submission_period_dates"),
                            online = online,
                            location = if (online) "" else locText,
                            url = o.str("url"),
                            image = img,
                            themes = themes,
                            prizeText = if (digits.isEmpty() || digits.all { it == '0' }) "" else prizeRaw,
                            prizeUsd = prizeUsd,
                            participants = o.optInt("registrations_count", 0),
                            organizer = o.str("organization_name"),
                            inviteOnly = o.optBoolean("invite_only", false),
                            galleryUrl = o.str("submission_gallery_url"),
                        )
                    )
                } catch (ignored: Exception) {
                }
            }
            val total = JSONObject(json).optJSONObject("meta")?.optInt("total_count", 0) ?: 0
            if (total > 0 && out.size >= total) break
        }
        return out
    }
}

/** DOU calendar (dou.ua/calendar): Ukrainian IT events. Hackathons are picked by their titles. */
object Dou {
    private val MONTHS = mapOf(
        "січня" to 1, "лютого" to 2, "березня" to 3, "квітня" to 4, "травня" to 5, "червня" to 6,
        "липня" to 7, "серпня" to 8, "вересня" to 9, "жовтня" to 10, "листопада" to 11, "грудня" to 12,
    )

    private val KEYWORDS = Regex(
        """(?i)(хакатон|hackathon|hack\s?day|hackfest|\bhack\b|ctf|game\s?jam|codefest|datathon|ідеатон|ideathon|buildathon)"""
    )

    private val PRICE = Regex("""(?i)(безкоштовно|безоплатно|free|донат|від\s|\d[\d\s]*\s?(грн|uah|\$|€|usd|eur)|\$\s?\d)""")

    private fun clean(html: String): String =
        Html.fromHtml(html, Html.FROM_HTML_MODE_LEGACY).toString().replace(' ', ' ')
            .replace(Regex("""\s+"""), " ").trim()

    /** "10 грудня", "10 — 11 грудня", "28 лютого — 1 березня", optional year. */
    private fun parseDates(text: String, today: LocalDate): Triple<LocalDate, LocalDate, Int>? {
        val m = Regex("""^(\d{1,2})(?:\s+(\p{L}+))?(?:\s+(\d{4}))?(?:\s*[—–-]\s*(\d{1,2})\s+(\p{L}+)(?:\s+(\d{4}))?)?""")
            .find(text) ?: return null
        val d1 = m.groupValues[1].toInt()
        val mon2 = MONTHS[m.groupValues[5].lowercase()]
        val mon1 = MONTHS[m.groupValues[2].lowercase()] ?: mon2 ?: return null
        val y1Explicit = m.groupValues[3].toIntOrNull()
        val y2Explicit = m.groupValues[6].toIntOrNull()
        fun guessYear(mon: Int, day: Int): Int {
            val candidate = LocalDate.of(today.year, mon, day.coerceAtMost(28))
            return if (candidate.isBefore(today.minusDays(60))) today.year + 1 else today.year
        }
        val y1 = y1Explicit ?: y2Explicit ?: guessYear(mon1, d1)
        val start = LocalDate.of(y1, mon1, d1)
        val end = if (m.groupValues[4].isNotEmpty()) {
            val d2 = m.groupValues[4].toInt()
            val m2 = mon2 ?: mon1
            var e = LocalDate.of(y2Explicit ?: y1, m2, d2)
            if (e.isBefore(start)) e = e.plusYears(1)
            e
        } else start
        return Triple(start, end, m.range.last + 1)
    }

    fun fetch(pages: Int = 6): List<Hack> {
        val today = LocalDate.now()
        val out = LinkedHashMap<String, Hack>()
        val head = Regex("""<h2[^>]*>\s*<a[^>]+href="(https://dou\.ua/calendar/(\d+)/?)"[^>]*>(.*?)</a>""",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        for (page in 1..pages) {
            val url = if (page == 1) "https://dou.ua/calendar/" else "https://dou.ua/calendar/page-$page/"
            val html = try {
                Net.get(url, "text/html")
            } catch (e: Exception) {
                if (page == 1) throw e else break
            }
            val matches = head.findAll(html).toList()
            if (matches.isEmpty()) break
            matches.forEachIndexed { i, m ->
                val title = clean(m.groupValues[3])
                if (!KEYWORDS.containsMatchIn(title)) return@forEachIndexed
                val segEnd = if (i + 1 < matches.size) matches[i + 1].range.first else minOf(html.length, m.range.last + 3000)
                val seg = html.substring(m.range.last + 1, segEnd)
                // Image near the title, if any
                val img = Regex("""<img[^>]+src="(https://[^"]+)"""").find(seg)?.groupValues?.get(1) ?: ""
                val text = clean(seg)
                val dateInfo = (try {
                    parseDates(text, today)
                } catch (e: Exception) {
                    null
                }) ?: return@forEachIndexed
                val rest = text.substring(dateInfo.third).trim()
                val priceMatch = PRICE.find(rest)
                val location = (if (priceMatch != null) rest.substring(0, priceMatch.range.first) else rest.take(40))
                    .trim().trimEnd(',', '·').take(48)
                val price = priceMatch?.let { rest.substring(it.range.first).take(28).trim() } ?: ""
                val online = location.contains("online", true) || location.contains("онлайн", true)
                val key = "dou:" + m.groupValues[2]
                out[key] = Hack(
                    key = key,
                    source = "DOU",
                    title = title,
                    start = dateInfo.first,
                    end = dateInfo.second,
                    dateText = text.substring(0, dateInfo.third).trim(),
                    online = online,
                    location = location.replace(Regex("""(?i),?\s*online"""), "").trim().trimEnd(','),
                    url = m.groupValues[1],
                    image = img,
                    themes = emptyList(),
                    prizeText = "",
                    prizeUsd = 0L,
                    participants = 0,
                    organizer = "",
                    inviteOnly = false,
                    galleryUrl = "",
                    cost = price,
                )
            }
        }
        return out.values.toList()
    }
}

data class Platform(val name: String, val url: String)

val PLATFORMS = listOf(
    Platform("Devpost", "https://devpost.com/hackathons"),
    Platform("DOU", "https://dou.ua/calendar/"),
    Platform("Major League Hacking", "https://mlh.io/seasons"),
    Platform("ETHGlobal", "https://ethglobal.com/events"),
    Platform("DoraHacks", "https://dorahacks.io/hackathon"),
    Platform("TAIKAI", "https://taikai.network/hackathons"),
    Platform("CASSINI Hackathons", "https://www.cassini.eu/hackathons"),
)

object Author {
    const val NAME = "Sen_txl"
    const val GITHUB = "Darkhash47"
    const val URL = "https://github.com/Darkhash47"
}
