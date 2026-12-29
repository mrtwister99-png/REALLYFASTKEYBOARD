package cz.reallyfast

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.TextView
import kotlin.math.abs
import kotlin.math.max

/** Mrizka emoji kreslena na Canvas; rolovani zajistuje rodicovsky ScrollView. */
@SuppressLint("ViewConstructor")
class EmojiGrid(context: Context) : View(context) {
    var onPick: ((String) -> Unit)? = null
    var items: List<String> = emptyList()
        set(value) {
            field = value
            requestLayout()
            invalidate()
        }
    var textColor: Int = 0xFFFFFFFF.toInt()

    /** Stred policka `index` (pro bod ukazky). */
    internal fun cellCenter(index: Int): Pair<Float, Float> = ((index % cols + 0.5f) * cell) to ((index / cols + 0.5f) * cell)

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private var cols = 8
    private var cell = 1f
    private var downX = 0f
    private var downY = 0f
    private val slop = ViewConfiguration.get(context).scaledTouchSlop

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        cols = max(6, w / dp(46f))
        cell = w / cols.toFloat()
        val rows = (items.size + cols - 1) / cols
        setMeasuredDimension(w, max(dp(48f), (rows * cell).toInt()))
    }

    override fun onDraw(canvas: Canvas) {
        paint.textSize = cell * 0.58f
        paint.color = textColor
        val dy = -(paint.ascent() + paint.descent()) / 2f
        for (i in items.indices) {
            val e = items[i]
            val cx = (i % cols + 0.5f) * cell
            val cy = (i / cols + 0.5f) * cell
            canvas.drawText(e, cx, cy + dy, paint)
        }
    }

    @SuppressLint("ClickableViewAccessibility") // jen vyber bunky, zadna samostatna akce kliknuti
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = e.x
                downY = e.y
            }
            MotionEvent.ACTION_UP -> if (abs(e.x - downX) < slop && abs(e.y - downY) < slop) {
                val index = (e.y / cell).toInt() * cols + (e.x / cell).toInt().coerceIn(0, cols - 1)
                items.getOrNull(index)?.let { onPick?.invoke(it) }
            }
        }
        return true
    }
}

/** Ktere emoji pismo telefonu umi: starsi Android novejsi znaky nema a ukazal by misto nich prazdny ctverecek. */
internal object EmojiFont {
    private const val VARIATION = "\uFE0F"
    private val paint = Paint()
    private val known = HashMap<String, Boolean>()

    fun only(items: List<String>): List<String> = items.filter { e ->
        known.getOrPut(e) { paint.hasGlyph(e) || paint.hasGlyph(e.replace(VARIATION, "")) }
    }
}

/** Panel emoji: kategorie (nedavne, smajlici, zvirata, jidlo, aktivity, cestovani a veci, symboly, vlajky) + hledani. */
@SuppressLint("ViewConstructor", "SetTextI18n") // ABC je popisek tlacitka, ne prekladany text
class EmojiPanel(context: Context, theme: Theme, private val callbacks: Callbacks) : KeyboardPanel(context, theme, { callbacks.onPanelBack() }) {
    interface Callbacks {
        fun onEmojiPicked(emoji: String)
        fun onEmojiSearch()
        fun onPanelBack()
        fun onPanelBackspace()
    }

    private val tabs = ArrayList<TextView>(8)
    internal val grid = EmojiGrid(context)
    /** Tlacitko hledani (cil bodu v ukazce). */
    internal val searchView: View
    private val empty: TextView
    private var category = 1

    init {
        val icons = listOf("🕘", "😀", "🐶", "🍎", "⚽", "🚗", "❤️", "🏁")
        val names = context.resources.getStringArray(R.array.emoji_categories)
        for (i in icons.indices) {
            val tv = TextView(context).apply {
                text = icons[i]
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
                contentDescription = names.getOrNull(i)
                setOnClickListener { select(i) }
            }
            tabs.add(tv)
            header.addView(tv, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        }
        val search = IconView(context, IconView.SEARCH).apply {
            color = theme.text
            contentDescription = context.getString(R.string.emoji_search)
            setOnClickListener { callbacks.onEmojiSearch() }
        }
        header.addView(search, LayoutParams(dp(44f), LayoutParams.MATCH_PARENT))
        searchView = search
        val del = IconView(context, IconView.BACKSPACE).apply {
            color = theme.text
            contentDescription = context.getString(R.string.delete)
            setOnClickListener { callbacks.onPanelBackspace() }
        }
        header.addView(del, LayoutParams(dp(48f), LayoutParams.MATCH_PARENT))

        grid.textColor = theme.text
        grid.onPick = { callbacks.onEmojiPicked(it) }
        empty = addBody(grid, context.getString(R.string.emoji_recent_empty))!!
    }

    /** Otevre panel: nedavne emoji, pokud nejake jsou, jinak smajliky. */
    fun open() {
        select(if (RustBridge.emojiCategory(0).isEmpty()) 1 else 0)
    }

    /** Zalozka pro bod ukazky a jeji otevreni. */
    internal fun tabView(i: Int): View = tabs[i]

    internal fun openTab(i: Int) = select(i)

    private fun select(cat: Int) {
        category = cat
        for ((i, t) in tabs.withIndex()) {
            t.background = if (i == cat) rounded(theme.key, dp(12f).toFloat()) else null
            t.alpha = if (i == cat) 1f else 0.6f
        }
        val list = EmojiFont.only(RustBridge.emojiCategory(cat))
        grid.items = list
        empty.visibility = if (list.isEmpty()) VISIBLE else GONE
        scroll.scrollTo(0, 0)
    }
}
