package cz.reallyfast

import android.annotation.SuppressLint
import android.app.Activity
import android.app.Dialog
import android.content.res.ColorStateList
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.RippleDrawable
import android.view.Window
import android.os.Bundle
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView

/** Zluta pro obrysy kulatych otazniku a okna s ukazkami. */
internal const val HELP_YELLOW = 0xFFFFD60A.toInt()

/** Spolecny helper: int barva -> "#RRGGBB". Pouzivaji SettingsScreen i Appearance. */
internal fun hex(c: Int): String = String.format("#%06X", c and 0xFFFFFF)

/** Spolecny helper: dp -> px z hustoty. Pouzivaji BaseScreen i Bubble. */
internal fun dpOf(density: Float, v: Float): Int = (v * density + 0.5f).toInt()

/** Spolecny zaklad obrazovek nastaveni: barvy a male stavebni prvky (bez AndroidX, bez XML layoutu). */
abstract class BaseScreen : Activity() {
    internal val bg = 0xFF101012.toInt()
    protected val card = 0xFF1B1B1F.toInt()
    internal val field = 0xFF26262B.toInt()
    internal val text = 0xFFF4F4F5.toInt()
    internal val dim = 0xFF9A9AA3.toInt()
    internal val danger = 0xFFEF4444.toInt()
    internal val accent: Int get() = Theme.parse(RustBridge.settings.accentColor, 0xFF0080FF.toInt())

    /** Sipky obrazovky (zpet, dalsi obrazovka): po navratu na obrazovku se vrati do zakladu. */
    private val chevrons = ArrayList<ChevronView>()

    /** Duta sipka s vyplni. */
    internal fun chevron(pointsRight: Boolean, sizeDp: Float, outline: Int = dim, back: Boolean = false): ChevronView {
        val c = ChevronView(this, pointsRight, outline, back)
        c.layoutParams = ViewGroup.LayoutParams(dp(sizeDp), dp(sizeDp))
        chevrons.add(c)
        return c
    }

    /** Hlavni obrazovka nastaveni ma prechod od sede k tmave rude, vsechny ostatni obracene. */
    protected open val mainScreen = false

    /** Pozadi cele obrazovky (i pod systemovymi listami). */
    private fun paintScreen() {
        val red = 0xFF451515.toInt()
        val grey = 0xFF666666.toInt()
        val top = if (mainScreen) grey else red
        val bottom = if (mainScreen) red else grey
        // Nejdriv dekorace okna (nacte pozadi z motivu), az pak vlastni pozadi.
        window.decorView
        window.setBackgroundDrawable(GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(top, bottom)))
        // Starsi Android barvi listy zvlast.
        @Suppress("DEPRECATION") // na Androidu pred 15 jina cesta k barve list neni
        window.statusBarColor = top
        @Suppress("DEPRECATION")
        window.navigationBarColor = bottom
    }

    /** Jazyk rozhrani, se kterym se obrazovka vytvorila; po zmene jinde (prepinac u aktivace) se pri navratu postavi znovu. */
    private var langAtAttach = ""

    override fun attachBaseContext(newBase: android.content.Context) {
        langAtAttach = UiLang.get(newBase)
        super.attachBaseContext(UiLang.wrap(newBase))
    }

    override fun onResume() {
        super.onResume()
        for (c in chevrons) c.reset()
        if (langAtAttach.isNotEmpty() && UiLang.get(this) != langAtAttach) recreate()
    }

    /** Prave otevrena bublina (napoveda, editor klavesy); nejvyse jedna. */
    var currentBubble: Bubble? = null

    /** OnBackInvokedCallback (Android 13+); typ Any, aby se na starsim systemu trida nehledala. */
    private var backCallback: Any? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        paintScreen()
        // Starsi Android pouziva onBackPressed nize.
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            val cb = OnBackInvokedCallback { handleBack() }
            onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, cb)
            backCallback = cb
        }
    }

    override fun onPause() {
        currentBubble?.hide(immediate = true)
        super.onPause()
    }

    override fun onDestroy() {
        currentBubble?.hide(immediate = true)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            (backCallback as? OnBackInvokedCallback)?.let { onBackInvokedDispatcher.unregisterOnBackInvokedCallback(it) }
        }
        backCallback = null
        super.onDestroy()
    }

    // Bez AndroidX: na Androidu 13+ ridi zpet OnBackInvokedCallback, na starsim tahle metoda.
    @SuppressLint("GestureBackNavigation")
    @Suppress("OVERRIDE_DEPRECATION", "DEPRECATION")
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() = handleBack()

    /** Zpet: nejdriv zavre otevrenou bublinu, pak necha obrazovku rozhodnout, jinak se zavre. */
    private fun handleBack() {
        val b = currentBubble
        if (b != null && b.isShowing) {
            b.hide()
            return
        }
        if (!onBackRequested()) finish()
    }

    /** Obrazovka muze zpet zachytit (true = zpracovano, napr. potvrzovaci dialog). */
    protected open fun onBackRequested(): Boolean = false

    internal fun dp(v: Float): Int = dpOf(resources.displayMetrics.density, v)

    internal fun rounded(color: Int, radius: Float) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = radius
    }

    /** Vybrana polozka: stejny tenky obrys jako kulicka prepinace (cerny na svetle, bily na tmave barve). */
    internal fun selectedPill(color: Int, radius: Float) = rounded(color, radius).apply {
        setStroke(maxOf(1, dp(0.75f)), if (Theme.luminance(color) > 0.5f) 0xFF000000.toInt() else 0xFFFFFFFF.toInt())
    }

    /** Kulate "?" vpravo dole nad obsahem obrazovky (volat az po nastaveni obsahu). */
    protected fun addHelpButton(description: CharSequence, onClick: () -> Unit) {
        val scroll = findViewById<ViewGroup>(android.R.id.content).getChildAt(0) ?: return
        (scroll.parent as? ViewGroup)?.removeView(scroll)
        val frame = android.widget.FrameLayout(this)
        frame.addView(scroll, android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        val onAccent = if (Theme.luminance(accent) > 0.55f) 0xFF111113.toInt() else 0xFFFFFFFF.toInt()
        val help = label("?", 24f, onAccent)
        help.gravity = Gravity.CENTER
        help.typeface = Typeface.DEFAULT_BOLD
        help.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(accent)
            setStroke(dp(2f), HELP_YELLOW)
        }
        help.elevation = dp(6f).toFloat()
        help.contentDescription = description
        help.setOnClickListener { onClick() }
        val lp = android.widget.FrameLayout.LayoutParams(dp(54f), dp(54f), Gravity.BOTTOM or Gravity.END)
        lp.setMargins(0, 0, dp(20f), dp(20f))
        frame.addView(help, lp)
        // Tlacitko nesmi lezet pod systemovou listou.
        frame.setOnApplyWindowInsetsListener { _, insets ->
            val bars = systemInsets(insets)
            lp.setMargins(0, 0, dp(20f) + bars.right, dp(20f) + bars.bottom)
            help.layoutParams = lp
            insets
        }
        setContentView(frame)
    }

    protected fun ensureMicrophone() {
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            android.widget.Toast.makeText(this, R.string.voice_permission, android.widget.Toast.LENGTH_SHORT).show()
            requestPermissions(arrayOf(android.Manifest.permission.RECORD_AUDIO), 3)
        }
    }

    internal fun label(s: CharSequence, size: Float = 15f, color: Int = text): TextView = TextView(this).apply {
        this.text = s
        setTextColor(color)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
    }

    internal fun rowParams() = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)

    /** Mensi tlumeny popisek pod radky (vysvetleni volby). */
    internal fun hintText(box: LinearLayout, s: CharSequence): TextView {
        val h = label(s, 12f, dim)
        h.setPadding(0, 0, 0, dp(10f))
        box.addView(h, rowParams())
        return h
    }

    /** Zpetna sipka: vyplni se cervene zleva doprava, vystreli doleva za okraj obrazovky a pak se provede `action`. */
    internal fun playBack(arrow: ChevronView, action: () -> Unit) {
        val loc = IntArray(2)
        arrow.getLocationOnScreen(loc)
        arrow.play(ChevronView.RED, false, -(loc[0] + arrow.width + dp(24f)).toFloat(), action)
    }

    /** Velky nadpis obrazovky se sipkou zpet. Vraci text nadpisu (kvuli animaci). */
    protected fun title(parent: LinearLayout, s: CharSequence): TextView {
        val row = LinearLayout(this)
        row.gravity = Gravity.CENTER_VERTICAL
        val arrow = chevron(false, 40f, back = true)
        arrow.contentDescription = getString(R.string.back)
        arrow.setOnClickListener { playBack(arrow) { if (!onBackRequested()) finish() else arrow.returnHome() } }
        row.addView(arrow, LinearLayout.LayoutParams(dp(40f), dp(40f)))
        row.addView(View(this), LinearLayout.LayoutParams(dp(8f), 1))
        val t = label(s, 26f)
        t.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        row.addView(t)
        parent.addView(row, rowParams())
        return t
    }

    /** Nadpis sekce + zaoblena karta, do ktere se vkladaji radky. */
    internal fun section(parent: LinearLayout, titleText: CharSequence, upper: Boolean = true): LinearLayout {
        val t = label(if (upper) titleText.toString().uppercase() else titleText, 12f, dim)
        t.letterSpacing = if (upper) 0.08f else 0.02f
        val lp = rowParams()
        lp.topMargin = dp(26f)
        lp.bottomMargin = dp(8f)
        lp.leftMargin = dp(6f)
        parent.addView(t, lp)
        return cardBox(parent)
    }

    internal fun cardBox(parent: LinearLayout): LinearLayout {
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.background = rounded(card, dp(16f).toFloat())
        box.setPadding(dp(16f), dp(6f), dp(16f), dp(6f))
        parent.addView(box, rowParams())
        return box
    }

    /**
     * Tlacitko pres celou sirku karty: normalni = vypln `field` s barevnym textem, nebezpecne
     * (barva `danger`) = jen cerveny obrys. Vraci TextView, aby volajici mohl menit text.
     */
    internal fun buttonRow(box: LinearLayout, s: CharSequence, color: Int = text, onClick: () -> Unit): TextView {
        val b = buttonView(s, color, onClick)
        val lp = rowParams()
        lp.topMargin = dp(5f)
        lp.bottomMargin = dp(5f)
        box.addView(b, lp)
        return b
    }

    /** Samotne tlacitko (vzhled viz `buttonRow`), bez vlozeni do karty. */
    internal fun buttonView(s: CharSequence, color: Int = text, onClick: () -> Unit): TextView {
        val b = label(s, 15f, color)
        b.gravity = Gravity.CENTER
        b.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        b.minHeight = dp(46f)
        b.setPadding(dp(14f), 0, dp(14f), 0)
        val radius = dp(12f).toFloat()
        val face = GradientDrawable().apply {
            cornerRadius = radius
            if (color == danger) {
                setColor(0x00000000)
                setStroke(dp(1.5f), danger)
            } else {
                setColor(field)
            }
        }
        val mask = GradientDrawable().apply {
            setColor(0xFFFFFFFF.toInt())
            cornerRadius = radius
        }
        b.background = RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), face, mask)
        b.setOnClickListener { onClick() }
        return b
    }

    /**
     * Potvrzovaci dialog s vlastnim vzhledem: zaoblena karta, volitelne cerveny obrys (nebo obrys barvy
     * `tint`), zprava a dve tlacitka (zrusit bez obrysu, potvrdit s obrysem). Bez `cancelLabel` je jen
     * jedno tlacitko a dialog nejde zavrit jinak. Okno je mimo kartu pruhledne.
     */
    internal fun confirmDialog(
        message: CharSequence, confirmLabel: CharSequence, cancelLabel: CharSequence?, red: Boolean, tint: Int = 0,
        onConfirm: () -> Unit,
    ) {
        val dialog = Dialog(this)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setPadding(dp(20f), dp(20f), dp(20f), dp(14f))
        root.background = GradientDrawable().apply {
            setColor(card)
            cornerRadius = dp(16f).toFloat()
            if (red) setStroke(dp(2f), danger) else if (tint != 0) setStroke(dp(2f), tint)
        }
        root.addView(label(message, 16f), rowParams())
        val row = LinearLayout(this)
        row.gravity = Gravity.END or Gravity.CENTER_VERTICAL
        val rlp = rowParams()
        rlp.topMargin = dp(18f)
        root.addView(row, rlp)
        fun dialogButton(t: CharSequence, color: Int, outlined: Boolean, action: () -> Unit) {
            val b = label(t, 15f, color)
            b.gravity = Gravity.CENTER
            b.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            b.minHeight = dp(44f)
            b.minWidth = dp(88f)
            b.setPadding(dp(16f), 0, dp(16f), 0)
            val face = GradientDrawable().apply {
                cornerRadius = dp(12f).toFloat()
                setColor(0x00000000)
                if (outlined) setStroke(dp(1.5f), color)
            }
            val mask = GradientDrawable().apply {
                setColor(0xFFFFFFFF.toInt())
                cornerRadius = dp(12f).toFloat()
            }
            b.background = RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), face, mask)
            b.setOnClickListener {
                dialog.dismiss()
                action()
            }
            val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            lp.leftMargin = dp(8f)
            row.addView(b, lp)
        }
        if (cancelLabel != null) dialogButton(cancelLabel, dim, false) {} else dialog.setCancelable(false)
        dialogButton(confirmLabel, if (red) danger else if (tint != 0) tint else accent, true, onConfirm)
        dialog.setContentView(root)
        dialog.window?.let { w ->
            w.setBackgroundDrawable(ColorDrawable(0x00000000))
            val width = minOf(resources.displayMetrics.widthPixels - dp(48f), dp(420f))
            w.setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        dialog.show()
    }

    /** Potvrzeni mazani / odchodu: cerveny obrys. */
    internal fun confirmDanger(message: CharSequence, confirmLabel: CharSequence, onConfirm: () -> Unit) =
        confirmDialog(message, confirmLabel, getString(R.string.cancel), true, onConfirm = onConfirm)

    /** Radek, ktery otevira dalsi obrazovku (text + sipka vpravo). */
    protected fun navRow(box: LinearLayout, s: CharSequence, icon: Int = 0, tint: Boolean = false, badge: TextView? = null, onClick: () -> Unit) {
        val row = LinearLayout(this)
        row.gravity = Gravity.CENTER_VERTICAL
        row.minimumHeight = dp(56f)
        if (icon != 0) {
            // Maly obrazek pred popiskem (maskot u Maker).
            val img = android.widget.ImageView(this)
            img.setImageResource(icon)
            img.scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
            // Bile carove ikony z obrazku se barvi podle motivu a jsou o neco vetsi (okolo je volne misto).
            if (tint) img.setColorFilter(text, android.graphics.PorterDuff.Mode.SRC_IN)
            val ilp = if (tint) LinearLayout.LayoutParams(dp(38f), dp(38f)) else LinearLayout.LayoutParams(dp(34f), dp(28f))
            ilp.rightMargin = dp(if (tint) 8f else 12f)
            row.addView(img, ilp)
        }
        if (badge == null) {
            row.addView(label(s, 16f), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        } else {
            // Odznak hned vedle popisku; zbytek sirky zustane volny pred sipkou.
            row.addView(label(s, 16f))
            row.addView(badge)
            row.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        }
        val arrow = chevron(true, 28f)
        row.addView(arrow, LinearLayout.LayoutParams(dp(28f), dp(28f)))
        // Klepnuti: sipka se zleva doprava vyplni zlutou, vyletí jiskry, odjede doprava a pak se obrazovka otevre.
        row.setOnClickListener {
            if (!arrow.isEnabled) return@setOnClickListener
            arrow.play(ChevronView.YELLOW, true, dp(18f).toFloat()) {
                onClick()
                arrow.postDelayed({ arrow.returnHome() }, 500L)
            }
        }
        box.addView(row, rowParams())
    }
}
