package cz.reallyfast

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup

// Uvod po spusteni z plochy: na bilem pozadi se zviditelni brokovnice s nazvem, ozve se vystrel (zpetny raz a zablesk),
// pak nabiti (predpazbi jede kratce dozadu a zpet) a vse se rozplyne do hlavni obrazovky. Klepnuti uvod preskoci.

private const val FADE_IN_MS = 600L
private const val SHOT_AT_MS = 750L
private const val RECOIL_MS = 420L
private const val FLASH_MS = 140L
private const val RELOAD_AT_MS = 1750L
/** Predpazbi: zacatek a konec pohybu dozadu a zpet (podle zvuku nabiti). */
private const val PUMP_BACK_FROM_MS = 170L
private const val PUMP_BACK_TO_MS = 360L
private const val PUMP_FWD_FROM_MS = 520L
private const val PUMP_FWD_TO_MS = 810L
private const val FADE_OUT_AT_MS = 2950L
private const val FADE_OUT_MS = 450L
private const val BACKGROUND = 0xFFFFFFFF.toInt()

/** Rozmery obrazku brokovnice a poloha predpazbi v nem (body obrazku). */
private const val GUN_W = 1810f
private const val GUN_H = 400f
private const val PUMP_X = 1183f
private const val PUMP_Y = 108f
/** Jak daleko predpazbi jede dozadu: zamerne kratce, aby odkryta trubka zustala v rozumne delce. */
private const val PUMP_TRAVEL = 70f
/** Usti hlavne (zablesk) a bod, kolem ktereho se brokovnice pri razu natoci. */
private const val MUZZLE_X = 1800f
private const val MUZZLE_Y = 70f
private const val PIVOT_X = 200f
private const val PIVOT_Y = 260f
/** Sirka nazvu pod brokovnici vuci sirce brokovnice. */
private const val NAME_RATIO = 0.34f
private const val NAME_GAP = 40f

@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
internal class SplashView(context: Context) : View(context) {
    private val gun = BitmapFactory.decodeResource(resources, R.drawable.splash_gun)
    private val pump = BitmapFactory.decodeResource(resources, R.drawable.splash_pump)
    private val name = BitmapFactory.decodeResource(resources, R.drawable.logo_nazev)
    private val picture = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val flash = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private val sound = IntroSound(context)
    private var startAt = 0L
    private var shotPlayed = false
    private var reloadPlayed = false

    private val tick = object : Runnable {
        override fun run() {
            val t = SystemClock.uptimeMillis() - startAt
            if (t >= FADE_OUT_AT_MS + FADE_OUT_MS) {
                close()
                return
            }
            if (!shotPlayed && t >= SHOT_AT_MS) {
                shotPlayed = true
                sound.play(IntroSound.SHOT)
            }
            if (!reloadPlayed && t >= RELOAD_AT_MS) {
                reloadPlayed = true
                sound.play(IntroSound.RELOAD)
            }
            if (t > FADE_OUT_AT_MS) alpha = 1f - (t - FADE_OUT_AT_MS).toFloat() / FADE_OUT_MS
            invalidate()
            postOnAnimation(this)
        }
    }

    private fun close() {
        removeCallbacks(tick)
        sound.release()
        (parent as? ViewGroup)?.removeView(this)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        startAt = SystemClock.uptimeMillis()
        postOnAnimation(tick)
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(tick)
        sound.release()
        super.onDetachedFromWindow()
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_UP) close()
        return true
    }

    private fun smooth(q: Float): Float {
        val c = q.coerceIn(0f, 1f)
        return c * c * (3f - 2f * c)
    }

    /** Vzdalenost predpazbi od klidove polohy (0 az PUMP_TRAVEL) v `ms` od zacatku nabiti. */
    private fun pumpBack(ms: Long): Float {
        val back = smooth((ms - PUMP_BACK_FROM_MS).toFloat() / (PUMP_BACK_TO_MS - PUMP_BACK_FROM_MS))
        val fwd = smooth((ms - PUMP_FWD_FROM_MS).toFloat() / (PUMP_FWD_TO_MS - PUMP_FWD_FROM_MS))
        return PUMP_TRAVEL * (back - fwd)
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(BACKGROUND)
        if (gun == null || pump == null || width == 0) return
        val t = SystemClock.uptimeMillis() - startAt
        val nameW = GUN_W * NAME_RATIO
        val nameH = if (name != null) nameW * name.height / name.width else 0f
        val totalH = GUN_H + NAME_GAP + nameH
        val scale = minOf(width * 0.94f / GUN_W, height * 0.8f / totalH)
        val left = (width - GUN_W * scale) / 2f
        val top = (height - totalH * scale) / 2f
        picture.alpha = (255f * smooth(t.toFloat() / FADE_IN_MS)).toInt()

        // Zpetny raz: kratky ostry ucek dozadu a nahoru, pak plynuly navrat.
        val since = t - SHOT_AT_MS
        var kick = 0f
        if (since in 0 until RECOIL_MS) {
            val q = since.toFloat() / RECOIL_MS
            kick = if (q < 0.2f) q / 0.2f else 1f - smooth((q - 0.2f) / 0.8f)
        }
        canvas.save()
        canvas.translate(left, top)
        canvas.scale(scale, scale)
        canvas.translate(-18f * kick, 0f)
        canvas.rotate(-1.6f * kick, PIVOT_X, PIVOT_Y)
        canvas.drawBitmap(gun, 0f, 0f, picture)
        val back = if (t >= RELOAD_AT_MS) pumpBack(t - RELOAD_AT_MS) else 0f
        canvas.drawBitmap(pump, PUMP_X - back, PUMP_Y, picture)
        // Zablesk u usti hlavne.
        if (since in 0 until FLASH_MS) {
            val q = since.toFloat() / FLASH_MS
            val r = 46f + 70f * q
            flash.color = 0xFFFFB020.toInt()
            flash.alpha = (230f * (1f - q)).toInt()
            canvas.drawCircle(MUZZLE_X, MUZZLE_Y, r, flash)
            flash.color = 0xFFFFFFFF.toInt()
            flash.alpha = (255f * (1f - q)).toInt()
            canvas.drawCircle(MUZZLE_X, MUZZLE_Y, r * 0.5f, flash)
        }
        canvas.restore()
        if (name != null) {
            val nx = left + (GUN_W - nameW) / 2f * scale
            val ny = top + (GUN_H + NAME_GAP) * scale
            rect.set(nx, ny, nx + nameW * scale, ny + nameH * scale)
            canvas.drawBitmap(name, null, rect, picture)
        }
    }
}
