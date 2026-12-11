package ua.buildradar

import android.animation.ValueAnimator
import android.app.Activity
import android.app.Dialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.CalendarContract
import android.text.Editable
import android.text.InputType
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextUtils
import android.text.TextWatcher
import android.text.style.ForegroundColorSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.AbsListView
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class Mode(val key: String) {
    ALL("tab_all"), OPEN("tab_open"), UPCOMING("tab_upcoming"), ONLINE("tab_online"),
    ONSITE("tab_onsite"), UA("tab_ua"), FAV("tab_fav")
}

sealed class Row {
    class Header(val title: String, val count: Int) : Row()
    class Item(val h: Hack, val index: Int) : Row()
    class Empty(val icon: Int, val title: String, val sub: String, val retry: Boolean) : Row()
}

/** Thin circle outline, the decorative ring from the hero. */
class Ring(ctx: Context, color: Int) : View(ctx) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        style = Paint.Style.STROKE
        strokeWidth = ctx.resources.displayMetrics.density
    }

    override fun onDraw(canvas: Canvas) {
        val r = minOf(width, height) / 2f - paint.strokeWidth
        canvas.drawCircle(width / 2f, height / 2f, r, paint)
    }
}

class MainActivity : Activity() {

    private lateinit var p: Pal
    private lateinit var tfDisplay: Typeface
    private lateinit var tfHead: Typeface
    private lateinit var tfBody: Typeface
    private lateinit var tfMed: Typeface
    private lateinit var tfSemi: Typeface

    private var all: List<Hack> = emptyList()
    private var rows: List<Row> = emptyList()
    @Volatile private var loading = false
    private var lastError: String? = null
    private var pendingKey: String? = null

    private var mode = Mode.ALL
    private var query = ""
    private var fFormat = 0
    private var fSource = 0
    private var fPrize = 0
    private var fTheme = ""
    private var fSort = 0
    private val prizeSteps = listOf(0L, 1_000L, 10_000L, 50_000L)

    private lateinit var statusView: TextView
    private lateinit var refreshIcon: ImageView
    private lateinit var listView: ListView
    private lateinit var searchInput: EditText
    private lateinit var filterBadge: TextView
    private lateinit var pullBox: FrameLayout
    private lateinit var pullText: TextView
    private lateinit var featBox: LinearLayout
    private lateinit var featLabel: TextView
    private lateinit var featTitle: TextView
    private lateinit var featMeta: TextView
    private lateinit var featImage: ImageView
    private lateinit var featCountdown: Countdown
    private var featHack: Hack? = null
    private val statNums = ArrayList<TextView>()
    private lateinit var listCount: TextView
    private val tabs = LinkedHashMap<Mode, Pair<TextView, View>>()
    private val adapter = HackAdapter()

    private var detailsCountdown: Countdown? = null
    private var detailsHack: Hack? = null
    private var openDialog: Dialog? = null

    private var pullStartY = -1f
    private var pulling = false

    private val handler = Handler(Looper.getMainLooper())
    private var ticks = 0
    private val ticker = object : Runnable {
        override fun run() {
            tick()
            handler.postDelayed(this, 1000)
        }
    }

    private val prefs by lazy { Store.prefs(this) }
    private val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
    private val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

    // ------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density + 0.5f).toInt()
    private fun dpf(v: Float): Float = v * resources.displayMetrics.density

    private val maxContentDp = 640
    private val contentDp: Int get() = minOf(resources.configuration.screenWidthDp, maxContentDp)
    private val k: Float get() = (contentDp / 392f).coerceIn(0.85f, 1.2f)
    private fun big(sp: Float): Float = sp * k

    private fun constrain(page: View): View = FrameLayout(this).apply {
        setBackgroundColor(p.bg)
        fitsSystemWindows = true
        addView(page, FrameLayout.LayoutParams(
            if (resources.configuration.screenWidthDp > maxContentDp) dp(maxContentDp) else MATCH,
            MATCH, Gravity.CENTER_HORIZONTAL
        ))
    }

    private fun box(fill: Int, stroke: Int? = null, radiusDp: Int = 0): GradientDrawable = GradientDrawable().apply {
        setColor(fill)
        if (stroke != null) setStroke(dp(1), stroke)
        if (radiusDp > 0) cornerRadius = dpf(radiusDp.toFloat())
    }

    private fun oval(stroke: Int): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(Color.TRANSPARENT)
        setStroke(dp(1), stroke)
    }

    private fun pressable(content: Drawable?): RippleDrawable =
        RippleDrawable(ColorStateList.valueOf(p.ripple), content, ColorDrawable(Color.WHITE))

    private fun text(sizeSp: Float, color: Int, tf: Typeface): TextView = TextView(this).apply {
        textSize = sizeSp
        setTextColor(color)
        typeface = tf
        includeFontPadding = false
    }

    /** Small uppercase label with wide spacing, like "BRANDING / WEB DESIGN". */
    private fun label(sizeSp: Float, color: Int): TextView = text(sizeSp, color, tfMed).apply {
        isAllCaps = true
        letterSpacing = 0.09f
    }

    /** "/ LABEL" with the slash in the accent color. */
    private fun slashLabel(textValue: String, color: Int, slashColor: Int, sizeSp: Float = 10.5f): TextView =
        label(sizeSp, color).apply {
            isAllCaps = false
            val sb = SpannableStringBuilder("/  " + textValue.uppercase(L.locale))
            sb.setSpan(ForegroundColorSpan(slashColor), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            text = sb
        }

    private fun icon(res: Int, color: Int): ImageView = ImageView(this).apply {
        setImageResource(res)
        imageTintList = ColorStateList.valueOf(color)
        scaleType = ImageView.ScaleType.FIT_CENTER
    }

    private fun hair(color: Int = p.line): View = View(this).apply { setBackgroundColor(color) }
    private fun llp(w: Int, h: Int, weight: Float = 0f) = LinearLayout.LayoutParams(w, h, weight)

    private fun haptic(v: View, long: Boolean = false) {
        v.performHapticFeedback(if (long) HapticFeedbackConstants.LONG_PRESS else HapticFeedbackConstants.VIRTUAL_KEY)
    }

    private fun toast(key: String) = Toast.makeText(this, L.t(key), Toast.LENGTH_SHORT).show()

    private fun hideKeyboard() {
        if (!::searchInput.isInitialized) return
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(searchInput.windowToken, 0)
        searchInput.clearFocus()
    }

    private fun iconButton(res: Int, color: Int = p.fg, sizeDp: Int = 22, onClick: (View) -> Unit): FrameLayout =
        FrameLayout(this).apply {
            background = pressable(null)
            isClickable = true
            setOnClickListener { onClick(it) }
            addView(icon(res, color), FrameLayout.LayoutParams(dp(sizeDp), dp(sizeDp), Gravity.CENTER))
        }

    /** Rectangular button with a label and an arrow, like "EXPLORE OUR WORK →". */
    private fun button(textValue: String, fill: Int?, fg: Int, stroke: Int? = null, iconRes: Int = R.drawable.ic_arrow,
                       onClick: () -> Unit): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18), 0, dp(16), 0)
            background = RippleDrawable(ColorStateList.valueOf(p.ripple),
                if (fill != null) box(fill, stroke) else box(Color.TRANSPARENT, stroke ?: fg),
                ColorDrawable(Color.WHITE))
            isClickable = true
            setOnClickListener { onClick() }
            addView(label(11.5f, fg).apply {
                text = textValue
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }, llp(0, WRAP, 1f))
            addView(icon(iconRes, fg), llp(dp(16), dp(16)).apply { leftMargin = dp(14) })
        }

    /** Image tile: panel color, sparkle placeholder, picture on top once it loads. */
    private fun imageTile(): Pair<FrameLayout, ImageView> {
        val f = FrameLayout(this).apply { setBackgroundColor(p.panel) }
        f.addView(icon(R.drawable.ic_sparkle, p.accentOnPanel), FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER))
        val iv = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
        f.addView(iv, FrameLayout.LayoutParams(MATCH, MATCH))
        return Pair(f, iv)
    }

    /** Big countdown: days, hours, minutes (and seconds) with labels under each number. */
    inner class Countdown(sizeSp: Float, private val numColor: Int, labelColor: Int, sepColor: Int, withSeconds: Boolean) {
        val view = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.HORIZONTAL }
        private val nums = ArrayList<TextView>()
        private val count = if (withSeconds) 4 else 3

        init {
            listOf("c_days", "c_hours", "c_min", "c_sec").take(count).forEachIndexed { i, key ->
                if (i > 0) view.addView(text(sizeSp * 0.8f, sepColor, tfDisplay).apply { text = ":" },
                    llp(WRAP, WRAP).apply { leftMargin = dp(4); rightMargin = dp(4); topMargin = dp(1) })
                val cell = LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER_HORIZONTAL
                }
                val n = text(sizeSp, numColor, tfDisplay).apply {
                    text = "00"
                    gravity = Gravity.CENTER
                }
                nums.add(n)
                cell.addView(n, llp(WRAP, WRAP))
                cell.addView(label(9f, labelColor).apply {
                    text = L.t(key)
                    gravity = Gravity.CENTER
                    setPadding(0, dp(8), 0, 0)
                }, llp(WRAP, WRAP))
                view.addView(cell)
            }
        }

        fun set(d: Duration) {
            var s = d.seconds.coerceAtLeast(0)
            val days = s / 86400; s %= 86400
            val h = s / 3600; s %= 3600
            val m = s / 60; s %= 60
            val values = listOf(days, h, m, s)
            for (i in 0 until count) nums[i].text = String.format(Locale.US, "%02d", values[i])
        }
    }

    /** Sizes a one-line TextView so the word fills the given width exactly. */
    private fun fitWidth(tv: TextView, word: String, widthPx: Int) {
        val paint = Paint().apply {
            typeface = tv.typeface
            textSize = 100f
            letterSpacing = tv.letterSpacing
        }
        val w = paint.measureText(word)
        if (w > 0) tv.setTextSize(TypedValue.COMPLEX_UNIT_PX, 100f * widthPx / w * 0.98f)
    }

    // ------------------------------------------------------------
    // Lifecycle
    // ------------------------------------------------------------

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        L.lang = Store.lang(this)
        p = Store.palette(this)
        tfDisplay = resources.getFont(R.font.unbounded_bold)
        tfHead = resources.getFont(R.font.oswald_semibold)
        tfBody = resources.getFont(R.font.inter_regular)
        tfMed = resources.getFont(R.font.inter_medium)
        tfSemi = resources.getFont(R.font.inter_semibold)
        fFormat = prefs.getInt("f_format", 0)
        fSource = prefs.getInt("f_source", 0)
        fPrize = prefs.getInt("f_prize", 0)
        fTheme = prefs.getString("f_theme", "") ?: ""
        fSort = prefs.getInt("f_sort", 0)

        Reminders.ensureChannel(this)
        applyWindowColors(window)
        setContentView(buildUi())
        pendingKey = intent?.getStringExtra("hack_key")

        loadCache()
        val f = Store.cacheFile(this)
        val age = System.currentTimeMillis() - (if (f.exists()) f.lastModified() else 0L)
        if (all.isEmpty() || age > 60 * 60 * 1000L) refresh()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val key = intent.getStringExtra("hack_key")
        if (key != null) {
            pendingKey = key
            openPending()
        }
    }

    override fun onResume() {
        super.onResume()
        render()
        handler.removeCallbacks(ticker)
        handler.post(ticker)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(ticker)
    }

    override fun onDestroy() {
        openDialog?.dismiss()
        super.onDestroy()
    }

    @Suppress("DEPRECATION")
    private fun applyWindowColors(w: Window) {
        w.statusBarColor = p.bg
        w.navigationBarColor = p.bg
        w.setBackgroundDrawable(ColorDrawable(p.bg))
        var flags = w.decorView.systemUiVisibility
        flags = if (!p.dark) flags or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        else flags and View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR.inv() and View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR.inv()
        w.decorView.systemUiVisibility = flags
    }

    private fun tick() {
        val now = ZonedDateTime.now()
        featHack?.let { featCountdown.set(Duration.between(now, Time.nextMoment(it, now))) }
        detailsHack?.let { h -> detailsCountdown?.set(Duration.between(now, Time.nextMoment(h, now))) }
        ticks++
        if (ticks % 60 == 0) render()
    }

    private fun openPending() {
        val key = pendingKey ?: return
        val h = all.firstOrNull { it.key == key } ?: return
        pendingKey = null
        openDialog?.dismiss()
        showDetails(h)
    }

    // ------------------------------------------------------------
    // Main layout
    // ------------------------------------------------------------

    private fun buildUi(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(p.bg)
        }

        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20), dp(14), dp(10), dp(12))
        }
        val brand = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        brand.addView(text(big(14f), p.fg, tfDisplay).apply { text = "HACKATHON RADAR"; maxLines = 1 })
        statusView = label(9f, p.fg3).apply { setPadding(0, dp(6), 0, 0) }
        brand.addView(statusView)
        bar.addView(brand, llp(0, WRAP, 1f))
        val refreshBtn = iconButton(R.drawable.ic_refresh, p.fg, 20) { refresh() }
        refreshIcon = refreshBtn.getChildAt(0) as ImageView
        bar.addView(refreshBtn, llp(dp(42), dp(42)))
        val menu = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), 0, dp(10), 0)
            background = pressable(null)
            isClickable = true
            setOnClickListener { showSettings() }
        }
        menu.addView(label(10.5f, p.fg).apply { text = L.t("menu") })
        menu.addView(icon(R.drawable.ic_menu, p.fg), llp(dp(22), dp(22)).apply { leftMargin = dp(10) })
        bar.addView(menu, llp(WRAP, dp(42)))
        root.addView(bar)
        root.addView(hair(), llp(MATCH, 1))

        listView = ListView(this).apply {
            divider = null
            dividerHeight = 0
            selector = ColorDrawable(Color.TRANSPARENT)
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            clipToPadding = false
            addHeaderView(buildHeader(), null, false)
            addFooterView(buildFooter(), null, false)
            adapter = this@MainActivity.adapter
            setOnScrollListener(object : AbsListView.OnScrollListener {
                override fun onScrollStateChanged(view: AbsListView?, state: Int) {
                    if (state == AbsListView.OnScrollListener.SCROLL_STATE_TOUCH_SCROLL) hideKeyboard()
                }
                override fun onScroll(view: AbsListView?, first: Int, visible: Int, total: Int) {}
            })
            setOnTouchListener { _, ev -> onListTouch(ev); false }
        }
        root.addView(listView, llp(MATCH, 0, 1f))
        return constrain(root)
    }

    private fun buildHeader(): View {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = AbsListView.LayoutParams(MATCH, WRAP)
        }
        pullBox = FrameLayout(this)
        pullText = label(9.5f, p.fg3).apply { gravity = Gravity.CENTER }
        pullBox.addView(pullText, FrameLayout.LayoutParams(MATCH, WRAP, Gravity.CENTER))
        col.addView(pullBox, llp(MATCH, 0))

        // Hero: tagline, the giant word, ring and sparkle
        val hero = FrameLayout(this).apply { setPadding(dp(20), dp(22), dp(20), dp(24)) }
        val heroCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        heroCol.addView(slashLabel(L.t("tagline"), p.fg, p.accent, 10.5f), llp(WRAP, WRAP).apply { rightMargin = dp(120) })
        val word = text(40f, p.fg, tfDisplay).apply {
            text = L.t("hero_word")
            maxLines = 1
        }
        fitWidth(word, L.t("hero_word"), dp(contentDp - 40))
        heroCol.addView(word, llp(WRAP, WRAP).apply { topMargin = dp(56) })
        hero.addView(heroCol, FrameLayout.LayoutParams(MATCH, WRAP))
        val ringSize = dp(128)
        hero.addView(Ring(this, p.fg3), FrameLayout.LayoutParams(ringSize, ringSize, Gravity.TOP or Gravity.END).apply {
            topMargin = -dp(6); rightMargin = -dp(26)
        })
        hero.addView(label(8.5f, p.fg2).apply {
            text = L.t("hero_side")
            setLineSpacing(dpf(3f), 1f)
        }, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.TOP or Gravity.END).apply {
            topMargin = dp(26); rightMargin = dp(10)
        })
        hero.addView(icon(R.drawable.ic_sparkle, p.accent), FrameLayout.LayoutParams(dp(26), dp(26), Gravity.TOP or Gravity.END).apply {
            topMargin = dp(92); rightMargin = dp(88)
        })
        col.addView(hero)

        // Featured band
        featBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(p.panel)
            setPadding(dp(20), dp(22), dp(20), dp(24))
        }
        val topRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val featCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        featLabel = label(9.5f, p.onPanel2)
        featCol.addView(featLabel)
        featTitle = text(big(26f), p.onPanel, tfHead).apply {
            maxLines = 3
            ellipsize = TextUtils.TruncateAt.END
            setLineSpacing(dpf(2f), 1f)
            isAllCaps = true
        }
        featCol.addView(featTitle, llp(MATCH, WRAP).apply { topMargin = dp(12) })
        featCol.addView(hair(p.accentOnPanel), llp(dp(28), dp(2)).apply { topMargin = dp(12) })
        featMeta = label(9.5f, p.onPanel2).apply { setLineSpacing(dpf(4f), 1f) }
        featCol.addView(featMeta, llp(MATCH, WRAP).apply { topMargin = dp(12) })
        topRow.addView(featCol, llp(0, WRAP, 1f))
        val (tile, img) = imageTile()
        featImage = img
        topRow.addView(tile, llp((dp(96) * k).toInt(), (dp(96) * k).toInt()).apply { leftMargin = dp(14) })
        featBox.addView(topRow)
        featCountdown = Countdown(big(30f), p.onPanel, p.onPanel2, p.panelLine, true)
        featBox.addView(featCountdown.view, llp(WRAP, WRAP).apply { topMargin = dp(22) })
        val featActions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        featActions.addView(button(L.t("view"), p.bg, p.fg) { featHack?.let { showDetails(it) } },
            llp(0, dp(46), 1f).apply { rightMargin = dp(10) })
        featActions.addView(iconButton(R.drawable.ic_share, p.onPanel, 18) { featHack?.let { shareHack(it) } }.apply {
            background = RippleDrawable(ColorStateList.valueOf(p.ripple), box(Color.TRANSPARENT, p.panelLine), ColorDrawable(Color.WHITE))
        }, llp(dp(46), dp(46)))
        featBox.addView(featActions, llp(MATCH, WRAP).apply { topMargin = dp(22) })
        col.addView(featBox)

        // Numbers band
        val numbers = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(p.accent)
            setPadding(dp(20), dp(24), dp(20), dp(24))
        }
        numbers.addView(text(big(26f), p.onAccent, tfHead).apply {
            text = L.t("numbers")
            isAllCaps = true
            setLineSpacing(dpf(1f), 0.95f)
        })
        val stats = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val sepColor = Pal.mix(p.onAccent, p.accent, 0.6f)
        listOf("st_open", "st_soon", "st_prize").forEachIndexed { i, key ->
            if (i > 0) stats.addView(hair(sepColor), llp(1, MATCH).apply { leftMargin = dp(12); rightMargin = dp(12) })
            val cell = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            val n = text(big(22f), p.onAccent, tfDisplay).apply {
                text = "0"
                maxLines = 1
            }
            statNums.add(n)
            cell.addView(n)
            cell.addView(label(8.5f, Pal.mix(p.onAccent, p.accent, 0.2f)).apply {
                text = L.t(key)
                setPadding(0, dp(8), 0, 0)
            })
            stats.addView(cell, llp(0, WRAP, 1f))
        }
        numbers.addView(stats, llp(MATCH, WRAP).apply { topMargin = dp(20) })
        col.addView(numbers)

        // Section title, search, tabs
        val sec = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20), dp(26), dp(20), 0)
        }
        sec.addView(slashLabel(L.t("selected"), p.fg, p.accent), llp(0, WRAP, 1f))
        listCount = label(10.5f, p.fg3)
        sec.addView(listCount)
        col.addView(sec)

        val searchRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val search = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = box(p.bg, p.line)
            setPadding(dp(14), 0, dp(8), 0)
        }
        search.addView(icon(R.drawable.ic_search, p.fg3), llp(dp(18), dp(18)))
        searchInput = EditText(this).apply {
            hint = L.t("search_hint")
            setHintTextColor(p.fg3)
            setTextColor(p.fg)
            typeface = tfBody
            textSize = 14.5f
            isSingleLine = true
            inputType = InputType.TYPE_CLASS_TEXT
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            background = null
            setPadding(dp(12), 0, dp(4), 0)
            setOnEditorActionListener { _, _, _ -> hideKeyboard(); true }
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: Editable?) {
                    query = s?.toString()?.trim() ?: ""
                    render()
                }
            })
        }
        search.addView(searchInput, llp(0, MATCH, 1f))
        searchRow.addView(search, llp(0, dp(48), 1f))
        val filterBtn = FrameLayout(this).apply {
            background = pressable(box(p.bg, p.line))
            isClickable = true
            setOnClickListener { showFilters() }
        }
        filterBtn.addView(icon(R.drawable.ic_filter, p.fg), FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER))
        filterBadge = text(9.5f, p.onAccent, tfSemi).apply {
            gravity = Gravity.CENTER
            background = box(p.accent)
        }
        filterBtn.addView(filterBadge, FrameLayout.LayoutParams(dp(16), dp(16), Gravity.TOP or Gravity.END).apply {
            topMargin = dp(4); rightMargin = dp(4)
        })
        searchRow.addView(filterBtn, llp(dp(48), dp(48)).apply { leftMargin = dp(8) })
        col.addView(searchRow, llp(MATCH, WRAP).apply { leftMargin = dp(20); rightMargin = dp(20); topMargin = dp(16) })

        val tabRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(20), 0, dp(12), 0)
        }
        for (m in Mode.values()) {
            val t = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                isClickable = true
                setOnClickListener {
                    if (mode != m) {
                        mode = m
                        render()
                    }
                }
            }
            val lab = text(11f, p.fg3, tfMed).apply {
                letterSpacing = 0.08f
                setPadding(0, dp(14), 0, dp(10))
            }
            val underline = View(this).apply { setBackgroundColor(p.accent) }
            t.addView(lab)
            t.addView(underline, llp(MATCH, dp(2)))
            tabs[m] = Pair(lab, underline)
            tabRow.addView(t, llp(WRAP, WRAP).apply { rightMargin = dp(22) })
        }
        col.addView(HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(tabRow)
        }, llp(MATCH, WRAP).apply { topMargin = dp(8) })
        col.addView(hair(), llp(MATCH, 1))
        return col
    }

    private fun buildFooter(): View {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = AbsListView.LayoutParams(MATCH, WRAP)
            setPadding(dp(20), dp(40), dp(20), dp(40))
        }
        col.addView(hair(), llp(MATCH, 1))
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(30), 0, 0)
        }
        val left = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        left.addView(slashLabel(L.t("made_by"), p.fg2, p.accent, 9.5f))
        left.addView(text(big(34f), p.fg, tfHead).apply {
            text = L.t("footer")
            isAllCaps = true
            setLineSpacing(0f, 0.92f)
            setPadding(0, dp(12), 0, 0)
        })
        left.addView(hair(p.accent), llp(dp(28), dp(2)).apply { topMargin = dp(14) })
        val authorBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(16), dp(16), dp(8))
            background = pressable(null)
            isClickable = true
            setOnClickListener { openUrl(Author.URL) }
        }
        authorBox.addView(text(big(18f), p.fg, tfDisplay).apply { text = Author.NAME.uppercase(Locale.US) })
        authorBox.addView(text(12f, p.fg2, tfBody).apply {
            text = "github.com/${Author.GITHUB}"
            paintFlags = paintFlags or Paint.UNDERLINE_TEXT_FLAG
            setPadding(0, dp(6), 0, 0)
        })
        left.addView(authorBox)
        row.addView(left, llp(0, WRAP, 1f))
        val right = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.END
        }
        right.addView(icon(R.drawable.ic_sparkle, p.fg), llp(dp(30), dp(30)))
        right.addView(label(8.5f, p.fg2).apply {
            text = L.t("hero_side")
            gravity = Gravity.END
            setLineSpacing(dpf(3f), 1f)
            setPadding(0, dp(14), 0, 0)
        })
        row.addView(right)
        col.addView(row)
        val ver = try {
            packageManager.getPackageInfo(packageName, 0).versionName ?: ""
        } catch (ignored: Exception) {
            ""
        }
        col.addView(label(8.5f, p.fg3).apply {
            text = "HACKATHON RADAR v$ver · DEVPOST · DOU"
            setPadding(0, dp(24), 0, 0)
        })
        return col
    }

    // ------------------------------------------------------------
    // Pull to refresh
    // ------------------------------------------------------------

    private fun atTop(): Boolean = listView.firstVisiblePosition == 0 && (listView.getChildAt(0)?.top ?: 0) >= 0

    private fun setPull(h: Int) {
        val lp = pullBox.layoutParams
        lp.height = h.coerceIn(0, dp(110))
        pullBox.layoutParams = lp
        val ready = lp.height >= dp(64)
        pullText.text = if (ready) L.t("release") else L.t("pull")
        pullText.setTextColor(if (ready) p.accent else p.fg3)
    }

    private fun onListTouch(ev: MotionEvent) {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                pullStartY = if (atTop()) ev.rawY else -1f
                pulling = false
            }
            MotionEvent.ACTION_MOVE -> {
                if (pullStartY < 0 && atTop()) pullStartY = ev.rawY
                if (pullStartY >= 0) {
                    val dy = ev.rawY - pullStartY
                    if (dy > 0 && atTop()) {
                        if (!pulling) hideKeyboard()
                        pulling = true
                        setPull((dy * 0.45f).toInt())
                    } else if (pulling) {
                        setPull(0)
                        pulling = false
                    }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (pulling) {
                    val h = pullBox.layoutParams.height
                    if (h >= dp(64)) {
                        haptic(listView)
                        refresh()
                    }
                    val anim = ValueAnimator.ofInt(h, 0)
                    anim.setDuration(220)
                    anim.addUpdateListener { setPull(it.animatedValue as Int) }
                    anim.start()
                }
                pulling = false
                pullStartY = -1f
            }
        }
    }

    // ------------------------------------------------------------
    // Data
    // ------------------------------------------------------------

    private fun stamp(ms: Long): String =
        Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("d MMM HH:mm", L.locale)).replace(".", "")

    private fun loadCache() {
        val f = Store.cacheFile(this)
        if (f.exists()) {
            all = Store.loadHacks(this)
            statusView.text = L.f("updated", stamp(f.lastModified()))
        } else {
            statusView.text = L.t("updating")
        }
        render()
        openPending()
    }

    private fun refresh() {
        if (loading) return
        loading = true
        lastError = null
        refreshIcon.animate().rotationBy(360f).setDuration(700).start()
        statusView.text = L.t("updating")
        render()
        val useDevpost = Store.sourceOn(this, "devpost")
        val useDou = Store.sourceOn(this, "dou")
        Thread {
            val result = ArrayList<Hack>()
            val failed = ArrayList<String>()
            var err: String? = null
            if (useDevpost) {
                try {
                    result.addAll(Devpost.fetch())
                } catch (e: Exception) {
                    failed.add("Devpost"); err = e.message
                }
            }
            if (useDou) {
                try {
                    result.addAll(Dou.fetch())
                } catch (e: Exception) {
                    failed.add("DOU"); err = err ?: e.message
                }
            }
            val gotSomething = result.isNotEmpty() || (failed.isEmpty() && (useDevpost || useDou))
            if (gotSomething) {
                // Keep previous items from a source that failed this time
                val kept = all.filter { h -> failed.contains(h.source) }
                val merged = LinkedHashMap<String, Hack>()
                (result + kept).forEach { merged[it.key] = it }
                val list = merged.values.toList()
                try {
                    Store.saveHacks(this, list)
                } catch (ignored: Exception) {
                }
                Reminders.reschedule(this)
                Widget.updateAll(this)
                runOnUiThread {
                    all = list
                    loading = false
                    statusView.text = L.f("updated", stamp(System.currentTimeMillis()))
                    failed.forEach { Toast.makeText(this, L.f("source_failed", it), Toast.LENGTH_SHORT).show() }
                    render()
                    openPending()
                }
            } else {
                runOnUiThread {
                    loading = false
                    lastError = err
                    val f = Store.cacheFile(this)
                    statusView.text = if (all.isNotEmpty()) L.f("offline", stamp(f.lastModified())) else L.t("no_conn")
                    if (all.isNotEmpty()) toast("refresh_failed")
                    render()
                }
            }
        }.start()
    }

    private fun isFav(h: Hack) = Store.favs(this).contains(h.key)

    private fun toggleFav(h: Hack, anchor: View?) {
        val on = Store.toggle(this, "fav", h.key)
        anchor?.let { haptic(it) }
        toast(if (on) "fav_added" else "fav_removed")
        if (on && Reminders.enabled(this) && !Reminders.canNotify(this) && Build.VERSION.SDK_INT >= 33) {
            requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 7)
        }
        Thread {
            Reminders.reschedule(this)
            Widget.updateAll(this)
        }.start()
        render()
    }

    private fun hideHack(h: Hack) {
        Store.toggle(this, "hidden", h.key)
        toast("hidden_toast")
        Widget.updateAll(this)
        render()
    }

    // ------------------------------------------------------------
    // Filtering
    // ------------------------------------------------------------

    private val uaWords = listOf("ukraine", "україн", "украин", "kyiv", "київ", "киев", "kharkiv", "харків", "харьков",
        "lviv", "львів", "львов", "odesa", "одеса", "одесса", "dnipro", "дніпро", "днепр")

    private fun isUa(h: Hack): Boolean {
        if (h.source == "DOU") return true
        val l = h.location.lowercase()
        return uaWords.any { l.contains(it) }
    }

    private fun matches(h: Hack, m: Mode, now: ZonedDateTime, fav: Set<String>) = when (m) {
        Mode.ALL -> true
        Mode.OPEN -> Time.isOpen(h, now)
        Mode.UPCOMING -> Time.isUpcoming(h, now)
        Mode.ONLINE -> h.online
        Mode.ONSITE -> !h.online
        Mode.UA -> isUa(h)
        Mode.FAV -> fav.contains(h.key)
    }

    private fun activeFilters() = listOf(fFormat != 0, fSource != 0, fPrize != 0, fTheme.isNotEmpty(), fSort != 0).count { it }

    private fun passes(h: Hack, format: Int = fFormat, source: Int = fSource, prize: Int = fPrize, theme: String = fTheme): Boolean {
        val okFormat = when (format) { 1 -> h.online; 2 -> !h.online; else -> true }
        val okSource = when (source) { 1 -> h.source == "Devpost"; 2 -> h.source == "DOU"; else -> true }
        val okPrize = prize == 0 || h.prizeUsd >= prizeSteps[prize.coerceIn(0, 3)]
        val okTheme = theme.isEmpty() || h.themes.any { it.equals(theme, true) }
        return okFormat && okSource && okPrize && okTheme
    }

    private fun sorted(list: List<Hack>, now: ZonedDateTime): List<Hack> = when (fSort) {
        1 -> list.sortedByDescending { it.prizeUsd }
        2 -> list.sortedByDescending { it.participants }
        else -> list.sortedBy { Time.nextMoment(it, now) }
    }

    private fun searchFilter(list: List<Hack>): List<Hack> {
        val q = query.lowercase(L.locale)
        if (q.isEmpty()) return list
        return list.filter { h ->
            h.title.lowercase(L.locale).contains(q) || h.location.lowercase(L.locale).contains(q) ||
                h.organizer.lowercase(L.locale).contains(q) || h.themes.any { it.lowercase(L.locale).contains(q) }
        }
    }

    private fun topThemes(): List<String> {
        val counts = HashMap<String, Int>()
        all.forEach { h -> h.themes.forEach { counts[it] = (counts[it] ?: 0) + 1 } }
        return counts.entries.sortedByDescending { it.value }.take(8).map { it.key }
    }

    // ------------------------------------------------------------
    // Formatting
    // ------------------------------------------------------------

    private fun human(d: Duration): String {
        val totalMin = d.toMinutes().coerceAtLeast(0)
        val days = totalMin / 1440
        val hours = (totalMin % 1440) / 60
        val mins = totalMin % 60
        return when {
            days > 0 -> "$days${L.t("u_d")} $hours${L.t("u_h")}"
            hours > 0 -> "$hours${L.t("u_h")} $mins${L.t("u_m")}"
            else -> "$mins${L.t("u_m")}"
        }
    }

    private fun day(d: java.time.LocalDate) = d.format(DateTimeFormatter.ofPattern("d MMM", L.locale)).replace(".", "")

    private fun rangeText(h: Hack): String =
        if (h.start == h.end) day(h.start) + " " + h.start.year
        else day(h.start) + " – " + day(h.end) + " " + h.end.year

    private fun placeText(h: Hack): String = if (h.online) L.t("online") else h.location.ifBlank { L.t("onsite") }

    private fun statusText(h: Hack, now: ZonedDateTime): String = when {
        Time.isOver(h, now) -> L.t("ended")
        Time.isUpcoming(h, now) -> L.f("left_start", human(Duration.between(now, Time.startOf(h))))
        else -> L.f("left_deadline", human(Duration.between(now, Time.deadlineOf(h))))
    }

    private fun prizeShort(usd: Long): String = when {
        usd >= 1_000_000 -> String.format(Locale.US, "$%.1fM", usd / 1_000_000.0)
        usd >= 10_000 -> "$" + (usd / 1000) + "K"
        usd >= 1_000 -> String.format(Locale.US, "$%.1fK", usd / 1000.0)
        else -> "$$usd"
    }

    private fun shareText(h: Hack): String {
        val lines = ArrayList<String>()
        lines.add(h.title)
        lines.add(rangeText(h) + " · " + placeText(h))
        if (h.prizeText.isNotBlank()) lines.add(L.t("f_prize") + ": " + h.prizeText)
        lines.add("")
        lines.add(h.url)
        lines.add("")
        lines.add(L.t("shared_from"))
        return lines.joinToString("\n")
    }

    // ------------------------------------------------------------
    // Render
    // ------------------------------------------------------------

    private fun render() {
        if (!::listView.isInitialized) return
        val now = ZonedDateTime.now()
        val fav = Store.favs(this)
        val hidden = Store.hidden(this)
        val alive = all.filter { !Time.isOver(it, now) && !hidden.contains(it.key) }

        // Featured: first saved in the queue, otherwise the nearest deadline among open ones
        val savedQueue = alive.filter { fav.contains(it.key) }.sortedBy { Time.nextMoment(it, now) }
        val openSoonest = alive.filter { Time.isOpen(it, now) }.minByOrNull { Time.deadlineOf(it) }
        featHack = savedQueue.firstOrNull() ?: openSoonest ?: alive.minByOrNull { Time.nextMoment(it, now) }
        val f = featHack
        if (f == null) {
            featBox.visibility = View.GONE
        } else {
            featBox.visibility = View.VISIBLE
            val upcoming = Time.isUpcoming(f, now)
            val head = when {
                savedQueue.isNotEmpty() -> L.t("featured_saved") + (if (savedQueue.size > 1) " 1/${savedQueue.size}" else "")
                upcoming -> L.t("featured_start")
                else -> L.t("featured_next")
            }
            featLabel.text = "/  " + (head + " · " + L.t(if (upcoming) "to_start" else "to_deadline")).uppercase(L.locale)
            featTitle.text = f.title
            featMeta.text = (rangeText(f) + "\n" + placeText(f) + " · " + f.source +
                (if (f.prizeText.isNotBlank()) " · " + f.prizeText else "")).uppercase(L.locale)
            Images.load(this, f.image, featImage)
            featCountdown.set(Duration.between(now, Time.nextMoment(f, now)))
        }

        // Numbers
        statNums[0].text = alive.count { Time.isOpen(it, now) }.toString()
        statNums[1].text = alive.count { Time.isUpcoming(it, now) && Time.startOf(it).isBefore(now.plusDays(7)) }.toString()
        statNums[2].text = prizeShort(alive.sumOf { it.prizeUsd })

        val af = activeFilters()
        filterBadge.visibility = if (af > 0) View.VISIBLE else View.GONE
        filterBadge.text = af.toString()

        val searched = searchFilter(alive)
        for ((m, pair) in tabs) {
            val (lab, underline) = pair
            val sel = m == mode
            val count = searched.count { matches(it, m, now, fav) }
            val sb = SpannableStringBuilder(L.t(m.key).uppercase(L.locale))
            val i = sb.length
            sb.append(" ").append(count.toString())
            sb.setSpan(ForegroundColorSpan(p.fg3), i, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            lab.text = sb
            lab.setTextColor(if (sel) p.fg else p.fg3)
            underline.visibility = if (sel) View.VISIBLE else View.INVISIBLE
        }

        val byMode = searched.filter { matches(it, mode, now, fav) }
        val list = sorted(byMode.filter { passes(it) }, now)
        listCount.text = String.format(Locale.US, "%02d", list.size)
        rows = when {
            list.isNotEmpty() -> if (fSort != 0) {
                val label = L.f("sorted", L.t(listOf("s_deadline", "s_prize", "s_people")[fSort]).lowercase(L.locale))
                listOf<Row>(Row.Header(label, list.size)) + list.mapIndexed { idx, h -> Row.Item(h, idx + 1) }
            } else group(list, now)
            byMode.isNotEmpty() -> listOf(Row.Empty(R.drawable.ic_filter, L.t("e_filter_t"), L.t("e_filter_s"), false))
            else -> listOf(emptyRow())
        }
        adapter.notifyDataSetChanged()
    }

    private fun emptyRow(): Row = when {
        loading && all.isEmpty() -> Row.Empty(R.drawable.ic_clock, L.t("e_loading_t"), L.t("e_loading_s"), false)
        all.isEmpty() -> Row.Empty(R.drawable.ic_cloud_off, L.t("e_noconn_t"), L.t("e_noconn_s") + (lastError?.let { "\n\n$it" } ?: ""), true)
        query.isNotEmpty() -> Row.Empty(R.drawable.ic_search, L.t("e_search_t"), L.t("e_search_s"), false)
        mode == Mode.FAV -> Row.Empty(R.drawable.ic_star, L.t("e_fav_t"), L.t("e_fav_s"), false)
        else -> Row.Empty(R.drawable.ic_flag, L.t("e_cat_t"), L.t("e_cat_s"), false)
    }

    private fun group(list: List<Hack>, now: ZonedDateTime): List<Row> {
        val sections = LinkedHashMap<String, MutableList<Hack>>()
        val monthFmt = DateTimeFormatter.ofPattern("LLLL yyyy", L.locale)
        val open = list.filter { Time.isOpen(it, now) }.sortedBy { Time.deadlineOf(it) }
        val upcoming = list.filter { Time.isUpcoming(it, now) }.sortedBy { Time.startOf(it) }
        if (open.isNotEmpty()) sections[L.t("sec_open")] = open.toMutableList()
        for (h in upcoming) {
            val key = if (Time.startOf(h).isBefore(now.plusDays(7))) L.t("sec_week") else h.start.format(monthFmt)
            sections.getOrPut(key) { ArrayList() }.add(h)
        }
        val out = ArrayList<Row>()
        var idx = 1
        for ((key, items) in sections) {
            out.add(Row.Header(key, items.size))
            items.forEach { out.add(Row.Item(it, idx++)) }
        }
        return out
    }

    // ------------------------------------------------------------
    // List
    // ------------------------------------------------------------

    private inner class Holder(
        val row: LinearLayout,
        val image: ImageView,
        val index: TextView,
        val meta: TextView,
        val star: ImageView,
        val title: TextView,
        val dates: TextView,
        val status: TextView,
        val prize: TextView,
        val invite: TextView,
    )

    private inner class HackAdapter : BaseAdapter() {
        override fun getCount() = rows.size
        override fun getItem(position: Int): Any = rows[position]
        override fun getItemId(position: Int): Long = position.toLong()
        override fun getViewTypeCount() = 3
        override fun getItemViewType(position: Int) = when (rows[position]) {
            is Row.Header -> 0
            is Row.Item -> 1
            is Row.Empty -> 2
        }
        override fun areAllItemsEnabled() = false
        override fun isEnabled(position: Int) = false

        override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View =
            when (val r = rows[position]) {
                is Row.Header -> headerView(r)
                is Row.Item -> {
                    val v = convertView ?: createItem()
                    bindItem(v.tag as Holder, r.h, r.index)
                    v
                }
                is Row.Empty -> emptyView(r)
            }
    }

    private fun headerView(r: Row.Header): View {
        val v = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = AbsListView.LayoutParams(MATCH, WRAP)
            setPadding(dp(20), dp(30), dp(20), dp(6))
        }
        v.addView(slashLabel(r.title, p.fg, p.accent), llp(0, WRAP, 1f))
        v.addView(label(10.5f, p.fg3).apply { text = String.format(Locale.US, "%02d", r.count) })
        return v
    }

    private fun emptyView(r: Row.Empty): View {
        val v = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = AbsListView.LayoutParams(MATCH, WRAP)
            setPadding(dp(20), dp(40), dp(20), dp(24))
        }
        v.addView(FrameLayout(this).apply {
            setBackgroundColor(p.panel)
            addView(icon(r.icon, p.onPanel), FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER))
        }, llp(dp(56), dp(56)))
        v.addView(text(big(26f), p.fg, tfHead).apply {
            text = r.title
            isAllCaps = true
        }, llp(MATCH, WRAP).apply { topMargin = dp(20) })
        v.addView(text(14.5f, p.fg2, tfBody).apply {
            text = r.sub
            setLineSpacing(dpf(4f), 1f)
        }, llp(MATCH, WRAP).apply { topMargin = dp(10) })
        if (r.retry) v.addView(button(L.t("retry"), p.accent, p.onAccent) { refresh() }, llp(dp(180), dp(46)).apply { topMargin = dp(22) })
        return v
    }

    private fun createItem(): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = AbsListView.LayoutParams(MATCH, WRAP)
            background = pressable(null)
            isClickable = true
            isLongClickable = true
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(20), dp(18), dp(20), dp(18))
        }
        val size = (dp(92) * k).toInt()
        val (tile, img) = imageTile()
        val index = label(9f, p.onPanel).apply {
            setBackgroundColor(Pal.mix(p.panel, Color.BLACK, 0.25f))
            setPadding(dp(6), dp(3), dp(6), dp(3))
        }
        tile.addView(index, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.TOP or Gravity.START))
        content.addView(tile, llp(size, size))

        val info = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val meta = label(9f, p.fg3).apply {
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        top.addView(meta, llp(0, WRAP, 1f))
        val star = icon(R.drawable.ic_star_filled, p.accent)
        top.addView(star, llp(dp(14), dp(14)).apply { leftMargin = dp(8) })
        info.addView(top)
        val title = text(big(19f), p.fg, tfHead).apply {
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            isAllCaps = true
            setLineSpacing(dpf(1f), 1f)
        }
        info.addView(title, llp(MATCH, WRAP).apply { topMargin = dp(8) })
        val dates = text(12.5f, p.fg2, tfBody).apply { maxLines = 1 }
        info.addView(dates, llp(MATCH, WRAP).apply { topMargin = dp(6) })
        val foot = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val status = label(9.5f, p.accent).apply {
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            typeface = tfSemi
        }
        foot.addView(status, llp(0, WRAP, 1f))
        val invite = label(8.5f, p.fg3).apply {
            text = L.t("invite")
            background = box(Color.TRANSPARENT, p.line)
            setPadding(dp(5), dp(2), dp(5), dp(2))
        }
        foot.addView(invite, llp(WRAP, WRAP).apply { rightMargin = dp(8) })
        val prize = text(12.5f, p.fg, tfDisplay).apply { maxLines = 1 }
        foot.addView(prize)
        info.addView(foot, llp(MATCH, WRAP).apply { topMargin = dp(12) })
        content.addView(info, llp(0, WRAP, 1f).apply { leftMargin = dp(16) })
        row.addView(content)
        row.addView(hair(), llp(MATCH, 1).apply { leftMargin = dp(20); rightMargin = dp(20) })
        row.tag = Holder(row, img, index, meta, star, title, dates, status, prize, invite)
        return row
    }

    private fun bindItem(h: Holder, x: Hack, index: Int) {
        val now = ZonedDateTime.now()
        Images.load(this, x.image, h.image)
        h.index.text = String.format(Locale.US, "%02d", index)
        h.meta.text = (x.source + " · " + placeText(x) + (if (x.themes.isNotEmpty()) " · " + x.themes.first() else "")).uppercase(L.locale)
        h.star.visibility = if (isFav(x)) View.VISIBLE else View.GONE
        h.title.text = x.title
        h.dates.text = rangeText(x) + (if (x.participants > 0) "  ·  " + L.f("teams", x.participants) else "")
        h.status.text = statusText(x, now).uppercase(L.locale)
        h.invite.visibility = if (x.inviteOnly) View.VISIBLE else View.GONE
        h.prize.text = if (x.prizeUsd > 0) prizeShort(x.prizeUsd) else if (x.prizeText.isNotBlank()) x.prizeText else ""
        h.prize.visibility = if (h.prize.text.isNullOrEmpty()) View.GONE else View.VISIBLE
        h.row.setOnClickListener { showDetails(x) }
        h.row.setOnLongClickListener {
            haptic(it, true)
            showActions(x)
            true
        }
    }

    // ------------------------------------------------------------
    // Pages
    // ------------------------------------------------------------

    private fun page(title: String, rights: List<View>, buildContent: (LinearLayout, Dialog) -> Unit): Dialog {
        val dialog = Dialog(this, android.R.style.Theme_Material_NoActionBar)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(p.bg)
        }
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(8), dp(8), dp(8))
        }
        val back = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), 0, dp(14), 0)
            background = pressable(null)
            isClickable = true
            setOnClickListener { dialog.dismiss() }
            addView(icon(R.drawable.ic_back, p.fg), llp(dp(20), dp(20)))
            addView(label(10.5f, p.fg).apply {
                text = L.t("back")
                setPadding(dp(10), 0, 0, 0)
            })
        }
        bar.addView(back, llp(WRAP, dp(44)))
        bar.addView(label(10f, p.fg3).apply {
            text = title
            gravity = Gravity.END
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(dp(8), 0, dp(12), 0)
        }, llp(0, WRAP, 1f))
        for (r in rights) bar.addView(r, llp(dp(44), dp(44)))
        root.addView(bar)
        root.addView(hair(), llp(MATCH, 1))
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, dp(40))
        }
        buildContent(content, dialog)
        root.addView(ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(content)
        }, llp(MATCH, 0, 1f))
        dialog.setContentView(constrain(root))
        dialog.window?.let { w ->
            applyWindowColors(w)
            w.setLayout(MATCH, MATCH)
            w.setWindowAnimations(android.R.style.Animation_Activity)
        }
        dialog.setOnDismissListener { if (openDialog === dialog) openDialog = null }
        openDialog = dialog
        return dialog
    }

    private fun sectionTitle(c: LinearLayout, title: String) {
        c.addView(slashLabel(title, p.fg, p.accent).apply { setPadding(dp(20), dp(30), dp(20), dp(12)) })
        c.addView(hair(), llp(MATCH, 1).apply { leftMargin = dp(20); rightMargin = dp(20) })
    }

    private fun optionRow(c: LinearLayout, textValue: String, selected: Boolean, onClick: (View) -> Unit) {
        val r = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20), 0, dp(20), 0)
            background = pressable(null)
            isClickable = true
            setOnClickListener { onClick(it) }
        }
        r.addView(text(15.5f, p.fg, tfBody).apply { text = textValue }, llp(0, WRAP, 1f))
        val mark = FrameLayout(this).apply { background = box(p.bg, if (selected) p.accent else p.line) }
        if (selected) mark.addView(View(this).apply { setBackgroundColor(p.accent) }, FrameLayout.LayoutParams(dp(8), dp(8), Gravity.CENTER))
        r.addView(mark, llp(dp(18), dp(18)))
        c.addView(r, llp(MATCH, dp(52)))
    }

    private fun segmented(c: LinearLayout, options: List<String>, selected: Int, onPick: (Int) -> Unit) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(20), dp(14), dp(12), dp(4))
        }
        val views = ArrayList<TextView>()
        fun paint(sel: Int) {
            views.forEachIndexed { i, v ->
                v.background = pressable(if (i == sel) box(p.accent) else box(p.bg, p.line))
                v.setTextColor(if (i == sel) p.onAccent else p.fg)
            }
        }
        options.forEachIndexed { i, o ->
            val v = label(10.5f, p.fg).apply {
                text = o
                gravity = Gravity.CENTER
                setPadding(dp(14), 0, dp(14), 0)
                isClickable = true
                setOnClickListener {
                    haptic(it)
                    paint(i)
                    onPick(i)
                }
            }
            views.add(v)
            row.addView(v, llp(WRAP, dp(40)).apply { rightMargin = dp(8) })
        }
        paint(selected)
        c.addView(HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(row)
        })
    }

    private fun showDetails(h: Hack) {
        hideKeyboard()
        val starBtn = iconButton(if (isFav(h)) R.drawable.ic_star_filled else R.drawable.ic_star, p.fg) { v ->
            toggleFav(h, v)
            ((v as FrameLayout).getChildAt(0) as ImageView)
                .setImageResource(if (isFav(h)) R.drawable.ic_star_filled else R.drawable.ic_star)
        }
        val shareBtn = iconButton(R.drawable.ic_share, p.fg, 20) { shareHack(h) }

        val dialog = page(h.source.uppercase(Locale.US), listOf(shareBtn, starBtn)) { c, _ ->
            val now = ZonedDateTime.now()
            val upcoming = Time.isUpcoming(h, now)

            val (tile, img) = imageTile()
            c.addView(tile, llp(MATCH, (dp(210) * k).toInt()))
            Images.load(this, h.image, img)

            val head = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(20), dp(24), dp(20), dp(24))
            }
            head.addView(slashLabel(h.source + " · " + placeText(h), p.fg2, p.accent))
            head.addView(text(big(30f), p.fg, tfHead).apply {
                text = h.title
                isAllCaps = true
                setLineSpacing(dpf(2f), 1f)
            }, llp(MATCH, WRAP).apply { topMargin = dp(14) })
            head.addView(hair(p.accent), llp(dp(28), dp(2)).apply { topMargin = dp(14) })
            if (h.themes.isNotEmpty()) {
                val chips = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                h.themes.forEach { t ->
                    chips.addView(label(9f, p.fg2).apply {
                        text = t
                        background = box(Color.TRANSPARENT, p.line)
                        setPadding(dp(8), dp(5), dp(8), dp(5))
                    }, llp(WRAP, WRAP).apply { rightMargin = dp(6) })
                }
                head.addView(HorizontalScrollView(this).apply {
                    isHorizontalScrollBarEnabled = false
                    addView(chips)
                }, llp(MATCH, WRAP).apply { topMargin = dp(16) })
            }
            c.addView(head)

            // Countdown band
            val band = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundColor(p.panel)
                setPadding(dp(20), dp(20), dp(20), dp(22))
            }
            band.addView(label(9.5f, p.onPanel2).apply { text = "/  " + L.t(if (upcoming) "to_start" else "to_deadline").uppercase(L.locale) })
            val cd = Countdown(big(30f), p.onPanel, p.onPanel2, p.panelLine, true)
            detailsCountdown = cd
            detailsHack = h
            cd.set(Duration.between(now, Time.nextMoment(h, now)))
            band.addView(cd.view, llp(WRAP, WRAP).apply { topMargin = dp(14) })
            c.addView(band)

            val facts = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(20), dp(18), dp(20), dp(8))
            }
            fun fact(iconRes: Int, title: String, value: String) {
                if (value.isBlank()) return
                val r = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    setPadding(0, dp(9), 0, dp(9))
                }
                r.addView(icon(iconRes, p.fg2), llp(dp(18), dp(18)).apply { topMargin = dp(1) })
                val sb = SpannableStringBuilder("$title: ")
                sb.setSpan(ForegroundColorSpan(p.fg3), 0, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                sb.append(value)
                r.addView(text(14.5f, p.fg, tfBody).apply {
                    text = sb
                    setLineSpacing(dpf(3f), 1f)
                }, llp(0, WRAP, 1f).apply { leftMargin = dp(14) })
                facts.addView(r)
            }
            val full = DateTimeFormatter.ofPattern("d MMMM yyyy, EEEE", L.locale)
            fact(R.drawable.ic_calendar, L.t("f_dates"), rangeText(h))
            fact(R.drawable.ic_flag, L.t("f_deadline"), h.end.format(full))
            fact(if (h.online) R.drawable.ic_globe else R.drawable.ic_pin, L.t("f_where"), placeText(h))
            fact(R.drawable.ic_trophy, L.t("f_prize"), h.prizeText)
            if (h.participants > 0) fact(R.drawable.ic_users, L.t("f_people"), h.participants.toString())
            fact(R.drawable.ic_org, L.t("f_org"), h.organizer)
            fact(R.drawable.ic_info, L.t("f_cost"), h.cost)
            if (h.inviteOnly) fact(R.drawable.ic_lock, L.t("invite"), "✓")
            fact(R.drawable.ic_book, L.t("f_source"), h.source)
            c.addView(facts)
            c.addView(text(12.5f, p.fg3, tfBody).apply {
                text = L.t("time_note")
                setLineSpacing(dpf(3f), 1f)
                setPadding(dp(20), 0, dp(20), 0)
            })

            val actions = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(20), dp(24), dp(20), 0)
            }
            actions.addView(button(L.t(if (h.source == "Devpost") "btn_register" else "btn_open"), p.accent, p.onAccent) { openUrl(h.url) },
                llp(MATCH, dp(50)))
            actions.addView(button(L.t("btn_calendar"), null, p.fg, p.fg, R.drawable.ic_calendar) { addToCalendar(h) },
                llp(MATCH, dp(50)).apply { topMargin = dp(10) })
            if (h.galleryUrl.isNotBlank()) {
                actions.addView(text(12f, p.fg2, tfMed).apply {
                    text = L.t("btn_gallery").uppercase(L.locale)
                    letterSpacing = 0.08f
                    paintFlags = paintFlags or Paint.UNDERLINE_TEXT_FLAG
                    setPadding(0, dp(18), 0, dp(8))
                    isClickable = true
                    setOnClickListener { openUrl(h.galleryUrl) }
                })
            }
            c.addView(actions)
        }
        dialog.setOnDismissListener {
            detailsHack = null
            detailsCountdown = null
            if (openDialog === dialog) openDialog = null
        }
        dialog.show()
    }

    private fun showFilters() {
        hideKeyboard()
        var nf = fFormat
        var ns = fSource
        var np = fPrize
        var nt = fTheme
        var nsort = fSort
        lateinit var applyBtn: TextView
        val themes = topThemes()

        fun preview(): Int {
            val now = ZonedDateTime.now()
            val hidden = Store.hidden(this)
            return all.count { !Time.isOver(it, now) && !hidden.contains(it.key) && passes(it, nf, ns, np, nt) }
        }

        val dialog = page(L.t("filters"), emptyList()) { c, d ->
            fun refreshCount() { applyBtn.text = L.f("f_apply", preview()).uppercase(L.locale) }
            sectionTitle(c, L.t("fl_format"))
            segmented(c, listOf(L.t("any"), L.t("online"), L.t("onsite")), nf) { nf = it; refreshCount() }
            sectionTitle(c, L.t("fl_source"))
            segmented(c, listOf(L.t("any"), "Devpost", "DOU"), ns) { ns = it; refreshCount() }
            sectionTitle(c, L.t("fl_prize"))
            segmented(c, listOf(L.t("any"), "$1K", "$10K", "$50K"), np) { np = it; refreshCount() }
            if (themes.isNotEmpty()) {
                sectionTitle(c, L.t("fl_theme"))
                val opts = listOf(L.t("any")) + themes
                segmented(c, opts, (themes.indexOf(nt) + 1).coerceAtLeast(0)) { i ->
                    nt = if (i == 0) "" else themes[i - 1]
                    refreshCount()
                }
            }
            sectionTitle(c, L.t("fl_sort"))
            segmented(c, listOf(L.t("s_deadline"), L.t("s_prize"), L.t("s_people")), nsort) { nsort = it }

            val actions = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(dp(20), dp(32), dp(20), 0)
            }
            actions.addView(label(11f, p.fg).apply {
                text = L.t("f_reset")
                gravity = Gravity.CENTER
                background = pressable(box(p.bg, p.fg))
                isClickable = true
                setOnClickListener {
                    fFormat = 0; fSource = 0; fPrize = 0; fTheme = ""; fSort = 0
                    saveFilters()
                    d.dismiss()
                    render()
                }
            }, llp(0, dp(50), 1f).apply { rightMargin = dp(10) })
            applyBtn = label(11f, p.onAccent).apply {
                gravity = Gravity.CENTER
                isAllCaps = false
                background = pressable(box(p.accent))
                isClickable = true
                setOnClickListener {
                    fFormat = nf; fSource = ns; fPrize = np; fTheme = nt; fSort = nsort
                    saveFilters()
                    d.dismiss()
                    render()
                }
            }
            actions.addView(applyBtn, llp(0, dp(50), 1.4f))
            c.addView(actions)
            refreshCount()
        }
        dialog.show()
    }

    private fun saveFilters() {
        prefs.edit().putInt("f_format", fFormat).putInt("f_source", fSource).putInt("f_prize", fPrize)
            .putString("f_theme", fTheme).putInt("f_sort", fSort).apply()
    }

    private fun showActions(h: Hack) {
        val d = Dialog(this)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val sheet = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(p.bg)
            setPadding(0, 0, 0, dp(16))
        }
        sheet.addView(hair(p.accent), llp(MATCH, dp(2)))
        val head = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(18), dp(20), dp(14))
        }
        head.addView(text(20f, p.fg, tfHead).apply {
            text = h.title
            isAllCaps = true
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
        })
        head.addView(label(9.5f, p.fg3).apply {
            text = rangeText(h) + " · " + placeText(h)
            setPadding(0, dp(8), 0, 0)
        })
        sheet.addView(head)
        sheet.addView(hair(), llp(MATCH, 1))
        fun action(iconRes: Int, textValue: String, run: () -> Unit) {
            val r = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(20), 0, dp(20), 0)
                background = pressable(null)
                isClickable = true
                setOnClickListener {
                    d.dismiss()
                    run()
                }
            }
            r.addView(icon(iconRes, p.fg), llp(dp(20), dp(20)))
            r.addView(text(15.5f, p.fg, tfBody).apply {
                text = textValue
                setPadding(dp(16), 0, 0, 0)
            }, llp(0, WRAP, 1f))
            sheet.addView(r, llp(MATCH, dp(52)))
        }
        val fav = isFav(h)
        action(if (fav) R.drawable.ic_star_filled else R.drawable.ic_star, L.t(if (fav) "a_fav_remove" else "a_fav_add")) { toggleFav(h, listView) }
        action(R.drawable.ic_share, L.t("a_share")) { shareHack(h) }
        action(R.drawable.ic_calendar, L.t("btn_calendar")) { addToCalendar(h) }
        action(R.drawable.ic_copy, L.t("a_copy")) {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("Hackathon", h.url))
            toast("copied")
        }
        action(R.drawable.ic_eye_off, L.t("a_hide")) { hideHack(h) }
        val holder = FrameLayout(this).apply {
            addView(sheet, FrameLayout.LayoutParams(
                if (resources.configuration.screenWidthDp > maxContentDp) dp(maxContentDp) else MATCH,
                WRAP, Gravity.CENTER_HORIZONTAL))
        }
        d.setContentView(holder)
        d.window?.let { w ->
            w.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            w.setLayout(MATCH, WRAP)
            w.setGravity(Gravity.BOTTOM)
            w.setWindowAnimations(android.R.style.Animation_InputMethod)
        }
        d.show()
    }

    // ------------------------------------------------------------
    // Settings and themes
    // ------------------------------------------------------------

    private fun themeCard(pal: Pal, name: String, selected: Boolean, onClick: () -> Unit): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = RippleDrawable(ColorStateList.valueOf(pal.ripple),
                GradientDrawable().apply {
                    setColor(pal.bg)
                    setStroke(dp(if (selected) 2 else 1), if (selected) p.accent else p.line)
                }, ColorDrawable(Color.WHITE))
            isClickable = true
            setOnClickListener { onClick() }
        }
        card.addView(text(11f, pal.fg, tfDisplay).apply {
            text = "RADAR"
            setPadding(dp(10), dp(10), dp(10), 0)
        })
        card.addView(View(this).apply { setBackgroundColor(pal.panel) }, llp(MATCH, dp(22)).apply { topMargin = dp(8) })
        card.addView(View(this).apply { setBackgroundColor(pal.accent) }, llp(MATCH, dp(10)))
        card.addView(View(this), llp(1, 0, 1f))
        card.addView(text(9f, pal.fg, tfSemi).apply {
            text = name.uppercase(L.locale)
            letterSpacing = 0.06f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(dp(10), 0, dp(10), dp(9))
        })
        return card
    }

    private fun themePreview(pal: Pal): View {
        val v = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(pal.bg)
                setStroke(dp(1), pal.line)
            }
        }
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
        }
        top.addView(text(11f, pal.fg, tfDisplay).apply { text = "HACKATHON RADAR"; maxLines = 1 })
        top.addView(text(9.5f, pal.fg2, tfMed).apply {
            text = "/  " + L.t("tagline").uppercase(L.locale)
            letterSpacing = 0.08f
            setPadding(0, dp(10), 0, 0)
        })
        v.addView(top)
        val band = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(pal.panel)
            setPadding(dp(16), dp(14), dp(16), dp(16))
        }
        band.addView(text(17f, pal.onPanel, tfHead).apply { text = "COSMO HACKS 2026" })
        band.addView(View(this).apply { setBackgroundColor(pal.accentOnPanel) }, llp(dp(24), dp(2)).apply { topMargin = dp(8) })
        band.addView(text(22f, pal.onPanel, tfDisplay).apply {
            text = "12 : 04 : 37"
            setPadding(0, dp(12), 0, 0)
        })
        band.addView(text(10f, pal.fg, tfMed).apply {
            text = L.t("view").uppercase(L.locale) + "  →"
            letterSpacing = 0.08f
            setBackgroundColor(pal.bg)
            setPadding(dp(14), dp(9), dp(14), dp(9))
        }, llp(WRAP, WRAP).apply { topMargin = dp(14) })
        v.addView(band)
        val nums = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(pal.accent)
            setPadding(dp(16), dp(12), dp(16), dp(12))
        }
        listOf("24", "7", "$1.2M").forEach { n ->
            nums.addView(text(15f, pal.onAccent, tfDisplay).apply { text = n }, llp(0, WRAP, 1f))
        }
        v.addView(nums)
        return v
    }

    private fun showThemeEditor(settings: Dialog) {
        val saved = Store.custom(this)
        var bg = saved.bg
        var fg: Int? = saved.fg
        var accent = saved.accent
        var panel = saved.panel

        val dialog = page(L.t("th_custom"), emptyList()) { c, d ->
            val previewBox = FrameLayout(this)
            c.addView(previewBox, llp(MATCH, WRAP).apply { leftMargin = dp(20); rightMargin = dp(20); topMargin = dp(20) })
            val warn = text(13f, p.accent, tfMed).apply {
                text = L.t("th_low")
                setPadding(dp(20), dp(10), dp(20), 0)
                visibility = View.GONE
            }
            c.addView(warn)

            fun refresh() {
                val pal = Pal(bg, fg ?: Pal.autoText(bg), accent, panel)
                previewBox.removeAllViews()
                previewBox.addView(themePreview(pal))
                warn.visibility = if (Pal.contrast(pal.fg, pal.bg) < 3.0) View.VISIBLE else View.GONE
            }

            fun colorRow(title: String, colors: List<Int?>, current: () -> Int?, pick: (Int?) -> Unit) {
                sectionTitle(c, title)
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    setPadding(dp(20), dp(14), dp(12), dp(4))
                }
                val views = ArrayList<Pair<FrameLayout, Int?>>()
                lateinit var hexField: EditText
                fun paint() {
                    val cur = current()
                    for ((v, col) in views) {
                        val sel = col == cur
                        v.background = GradientDrawable().apply {
                            setColor(col ?: p.bg)
                            setStroke(dp(if (sel) 3 else 1), if (sel) p.accent else p.line)
                        }
                    }
                }
                for (col in colors) {
                    val sw = FrameLayout(this).apply {
                        isClickable = true
                        setOnClickListener {
                            haptic(it)
                            pick(col)
                            hexField.setText("")
                            paint()
                            refresh()
                        }
                    }
                    if (col == null) sw.addView(label(9.5f, p.fg).apply {
                        text = L.t("th_auto")
                        gravity = Gravity.CENTER
                    }, FrameLayout.LayoutParams(MATCH, MATCH))
                    views.add(Pair(sw, col))
                    row.addView(sw, llp(if (col == null) dp(56) else dp(40), dp(40)).apply { rightMargin = dp(8) })
                }
                c.addView(HorizontalScrollView(this).apply {
                    isHorizontalScrollBarEnabled = false
                    overScrollMode = View.OVER_SCROLL_NEVER
                    addView(row)
                })
                val hexRow = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(20), dp(10), dp(20), 0)
                }
                hexRow.addView(label(9.5f, p.fg3).apply { text = L.t("th_hex") }, llp(0, WRAP, 1f))
                hexField = EditText(this).apply {
                    hint = current()?.let { Themes.hex(it) } ?: "#RRGGBB"
                    setHintTextColor(p.fg3)
                    setTextColor(p.fg)
                    typeface = tfMed
                    textSize = 14f
                    isSingleLine = true
                    inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                    background = box(p.bg, p.line)
                    setPadding(dp(12), 0, dp(12), 0)
                    addTextChangedListener(object : TextWatcher {
                        override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, cnt: Int) {}
                        override fun onTextChanged(s: CharSequence?, a: Int, b: Int, cnt: Int) {}
                        override fun afterTextChanged(s: Editable?) {
                            val parsed = Themes.parseHex(s?.toString() ?: "") ?: return
                            pick(parsed)
                            paint()
                            refresh()
                        }
                    })
                }
                hexRow.addView(hexField, llp(dp(130), dp(42)))
                c.addView(hexRow)
                paint()
            }

            colorRow(L.t("th_bg"), Themes.bgSwatches, { bg }) { col -> if (col != null) bg = col }
            colorRow(L.t("th_fg"), listOf<Int?>(null) + Themes.fgSwatches, { fg }) { col -> fg = col }
            colorRow(L.t("th_accent"), Themes.accentSwatches, { accent }) { col -> if (col != null) accent = col }
            colorRow(L.t("th_panel"), Themes.panelSwatches, { panel }) { col -> if (col != null) panel = col }

            val actions = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(dp(20), dp(32), dp(20), 0)
            }
            actions.addView(label(11f, p.fg).apply {
                text = L.t("th_reset")
                gravity = Gravity.CENTER
                background = pressable(box(p.bg, p.fg))
                isClickable = true
                setOnClickListener {
                    prefs.edit().putInt("theme", Themes.SYSTEM).apply()
                    Widget.updateAll(this@MainActivity)
                    d.dismiss()
                    settings.dismiss()
                    recreate()
                }
            }, llp(0, dp(50), 1f).apply { rightMargin = dp(10) })
            actions.addView(label(11f, p.onAccent).apply {
                text = L.t("th_save")
                gravity = Gravity.CENTER
                background = pressable(box(p.accent))
                isClickable = true
                setOnClickListener {
                    Store.saveCustom(this@MainActivity, Store.Custom(bg, fg, accent, panel))
                    Widget.updateAll(this@MainActivity)
                    d.dismiss()
                    settings.dismiss()
                    recreate()
                }
            }, llp(0, dp(50), 1.6f))
            c.addView(actions)
            refresh()
        }
        dialog.show()
    }

    private fun showSettings() {
        hideKeyboard()
        val dialog = page(L.t("settings"), emptyList()) { c, d ->
            sectionTitle(c, L.t("theme"))
            val theme = Store.theme(this)
            fun applyTheme(value: Int) {
                if (theme == value) return
                prefs.edit().putInt("theme", value).apply()
                Widget.updateAll(this)
                d.dismiss()
                recreate()
            }
            listOf(Themes.SYSTEM to "theme_system", Themes.LIGHT to "theme_light", Themes.DARK to "theme_dark")
                .forEach { (value, key) -> optionRow(c, L.t(key), theme == value) { applyTheme(value) } }
            c.addView(label(9.5f, p.fg3).apply {
                text = L.t("th_presets")
                setPadding(dp(20), dp(18), dp(20), dp(10))
            })
            val presetRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(dp(20), 0, dp(12), 0)
            }
            Themes.presets.forEachIndexed { i, preset ->
                val value = Themes.PRESET_BASE + i
                presetRow.addView(themeCard(preset.pal(), L.t(preset.key), theme == value) { applyTheme(value) },
                    llp(dp(108), dp(96)).apply { rightMargin = dp(10) })
            }
            val cu = Store.custom(this)
            presetRow.addView(themeCard(Pal(cu.bg, cu.fg ?: Pal.autoText(cu.bg), cu.accent, cu.panel), L.t("th_custom"),
                theme == Themes.CUSTOM) { showThemeEditor(d) }, llp(dp(108), dp(96)).apply { rightMargin = dp(10) })
            c.addView(HorizontalScrollView(this).apply {
                isHorizontalScrollBarEnabled = false
                overScrollMode = View.OVER_SCROLL_NEVER
                addView(presetRow)
            })
            val editRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(20), dp(14), dp(20), dp(14))
                background = pressable(null)
                isClickable = true
                setOnClickListener { showThemeEditor(d) }
            }
            editRow.addView(text(15.5f, p.fg, tfBody).apply { text = L.t("th_edit") }, llp(0, WRAP, 1f))
            editRow.addView(icon(R.drawable.ic_arrow, p.fg2), llp(dp(18), dp(18)))
            c.addView(editRow, llp(MATCH, WRAP).apply { topMargin = dp(6) })

            sectionTitle(c, L.t("language"))
            L.names.forEachIndexed { i, name ->
                optionRow(c, name, L.lang == i) {
                    if (L.lang != i) {
                        prefs.edit().putInt("lang", i).apply()
                        L.lang = i
                        Reminders.ensureChannel(this)
                        Widget.updateAll(this)
                        d.dismiss()
                        recreate()
                    }
                }
            }

            sectionTitle(c, L.t("sources"))
            listOf("devpost" to "src_devpost", "dou" to "src_dou").forEach { (src, key) ->
                val on = Store.sourceOn(this, src)
                optionRow(c, L.t(key), on) {
                    prefs.edit().putBoolean("src_$src", !on).apply()
                    d.dismiss()
                    refresh()
                    showSettings()
                }
            }

            sectionTitle(c, L.t("notif"))
            var on = Reminders.enabled(this)
            val leadsBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            fun buildLeads() {
                leadsBox.removeAllViews()
                if (!on) return
                for (i in 0 until 3) {
                    val sel = Reminders.leadOn(this, i)
                    optionRow(leadsBox, L.t("lead_$i"), sel) {
                        prefs.edit().putBoolean("notif_lead_$i", !sel).apply()
                        Thread { Reminders.reschedule(this) }.start()
                        buildLeads()
                    }
                }
            }
            optionRow(c, L.t("notif_on"), on) { v ->
                on = !on
                prefs.edit().putBoolean("notif_on", on).apply()
                if (on && !Reminders.canNotify(this) && Build.VERSION.SDK_INT >= 33) {
                    requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 7)
                }
                Thread { Reminders.reschedule(this) }.start()
                val mark = (v as LinearLayout).getChildAt(1) as FrameLayout
                mark.removeAllViews()
                mark.background = box(p.bg, if (on) p.accent else p.line)
                if (on) mark.addView(View(this).apply { setBackgroundColor(p.accent) }, FrameLayout.LayoutParams(dp(8), dp(8), Gravity.CENTER))
                buildLeads()
            }
            c.addView(leadsBox)
            buildLeads()
            val denied = on && !Reminders.canNotify(this@MainActivity)
            c.addView(text(13f, if (denied) p.accent else p.fg3, tfBody).apply {
                text = if (denied) L.t("notif_denied") else L.t("notif_hint")
                setLineSpacing(dpf(3f), 1f)
                setPadding(dp(20), dp(8), dp(20), 0)
            })

            sectionTitle(c, L.t("widget"))
            val wr = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(dp(20), dp(14), dp(20), 0)
            }
            wr.addView(icon(R.drawable.ic_widget, p.fg2), llp(dp(20), dp(20)).apply { topMargin = dp(2) })
            wr.addView(text(14f, p.fg2, tfBody).apply {
                text = L.t("widget_hint")
                setLineSpacing(dpf(4f), 1f)
            }, llp(0, WRAP, 1f).apply { leftMargin = dp(14) })
            c.addView(wr)

            val hiddenCount = Store.hidden(this).size
            if (hiddenCount > 0) {
                sectionTitle(c, L.t("hidden_sec"))
                val hr = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(20), dp(12), dp(20), 0)
                }
                hr.addView(text(15.5f, p.fg, tfBody).apply { text = L.f("hidden_count", hiddenCount) }, llp(0, WRAP, 1f))
                hr.addView(button(L.t("restore_all"), null, p.fg, p.fg, R.drawable.ic_x) {
                    prefs.edit().putStringSet("hidden", emptySet()).apply()
                    Widget.updateAll(this)
                    d.dismiss()
                    render()
                }, llp(dp(180), dp(44)))
                c.addView(hr)
            }

            sectionTitle(c, L.t("platforms"))
            for (pl in PLATFORMS) {
                val r = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(20), dp(12), dp(20), dp(12))
                    background = pressable(null)
                    isClickable = true
                    setOnClickListener { openUrl(pl.url) }
                }
                val t = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                t.addView(text(15.5f, p.fg, tfBody).apply { text = pl.name })
                t.addView(text(11.5f, p.fg3, tfBody).apply {
                    text = pl.url.removePrefix("https://").removePrefix("www.").trimEnd('/')
                    setPadding(0, dp(4), 0, 0)
                })
                r.addView(t, llp(0, WRAP, 1f))
                r.addView(icon(R.drawable.ic_arrow, p.fg2), llp(dp(18), dp(18)))
                c.addView(r)
            }
            c.addView(text(13f, p.fg3, tfBody).apply {
                text = L.t("platforms_note")
                setLineSpacing(dpf(3f), 1f)
                setPadding(dp(20), dp(6), dp(20), 0)
            })

            sectionTitle(c, L.t("about"))
            c.addView(text(big(19f), p.fg, tfDisplay).apply {
                text = "HACKATHON RADAR"
                setPadding(dp(20), dp(18), dp(20), 0)
            })
            c.addView(text(14f, p.fg2, tfBody).apply {
                text = L.t("about_text") + "\n\n" + L.t("tip")
                setLineSpacing(dpf(4f), 1f)
                setPadding(dp(20), dp(12), dp(20), 0)
            })

            sectionTitle(c, L.t("author"))
            val ar = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(20), dp(16), dp(20), dp(16))
                background = pressable(null)
                isClickable = true
                setOnClickListener { openUrl(Author.URL) }
            }
            ar.addView(FrameLayout(this).apply {
                setBackgroundColor(p.panel)
                addView(icon(R.drawable.ic_sparkle, p.onPanel), FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER))
            }, llp(dp(44), dp(44)))
            val at = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(14), 0, 0, 0)
            }
            at.addView(text(big(16f), p.fg, tfDisplay).apply { text = Author.NAME.uppercase(Locale.US) })
            at.addView(text(12f, p.fg3, tfBody).apply {
                text = "${L.t("github_profile")} · ${Author.GITHUB}"
                setPadding(0, dp(6), 0, 0)
            })
            ar.addView(at, llp(0, WRAP, 1f))
            ar.addView(icon(R.drawable.ic_arrow, p.fg2), llp(dp(18), dp(18)))
            c.addView(ar)
        }
        dialog.show()
    }

    // ------------------------------------------------------------
    // Actions
    // ------------------------------------------------------------

    private fun shareHack(h: Hack) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, h.title)
            putExtra(Intent.EXTRA_TEXT, shareText(h))
        }
        try {
            startActivity(Intent.createChooser(send, L.t("a_share")))
        } catch (ignored: Exception) {
            toast("no_link")
        }
    }

    private fun addToCalendar(h: Hack) {
        val zone = Time.zone()
        val intent = Intent(Intent.ACTION_INSERT)
            .setData(CalendarContract.Events.CONTENT_URI)
            .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, h.start.atStartOfDay(zone).toInstant().toEpochMilli())
            .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, h.end.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli())
            .putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, true)
            .putExtra(CalendarContract.Events.TITLE, h.title)
            .putExtra(CalendarContract.Events.EVENT_LOCATION, placeText(h))
            .putExtra(CalendarContract.Events.DESCRIPTION, h.url)
        try {
            startActivity(intent)
        } catch (ignored: Exception) {
            toast("no_calendar")
        }
    }

    private fun openUrl(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (ignored: Exception) {
            toast("no_link")
        }
    }
}
