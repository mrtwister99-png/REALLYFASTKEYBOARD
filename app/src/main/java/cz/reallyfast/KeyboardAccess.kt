package cz.reallyfast

import android.graphics.Rect
import android.os.Bundle
import android.view.MotionEvent
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityNodeProvider
import cz.reallyfast.KeyboardView.Companion.CODE_LETTERS
import cz.reallyfast.KeyboardView.Companion.CODE_SYMBOLS2
import cz.reallyfast.KeyboardView.Companion.KIND_BACKSPACE
import cz.reallyfast.KeyboardView.Companion.KIND_ENTER
import cz.reallyfast.KeyboardView.Companion.KIND_MACRO
import cz.reallyfast.KeyboardView.Companion.KIND_MODE
import cz.reallyfast.KeyboardView.Companion.KIND_SHIFT
import cz.reallyfast.KeyboardView.Companion.KIND_SPACE
import cz.reallyfast.KeyboardView.Companion.PUNCT_CHARS
import cz.reallyfast.KeyboardView.Key

// TalkBack: virtualni uzly klaves a jejich cteni.
// Presunuto z KeyboardView.kt (rozsireni tridy).

/**
 * Hover (S Pen nad displejem, mys) nesmi nic stisknout. Vyjimka je TalkBack
 * (explore-by-touch): hover oznamuje klavesy a zvednuti prstu klavesu potvrdi.
 */
internal fun KeyboardView.handleHover(e: MotionEvent): Boolean {
    val am = accessibility
    if (preview || am == null || !am.isEnabled || !am.isTouchExplorationEnabled) return false
    val k = keyAt(e.x, e.y)
    val index = if (k == null) -1 else keys.indexOf(k)
    when (e.actionMasked) {
        MotionEvent.ACTION_HOVER_ENTER, MotionEvent.ACTION_HOVER_MOVE -> if (index != hoveredIndex) {
            if (hoveredIndex >= 0) sendVirtualEvent(hoveredIndex, AccessibilityEvent.TYPE_VIEW_HOVER_EXIT)
            hoveredIndex = index
            if (index >= 0) sendVirtualEvent(index, AccessibilityEvent.TYPE_VIEW_HOVER_ENTER)
        }
        MotionEvent.ACTION_HOVER_EXIT -> {
            if (hoveredIndex >= 0) {
                sendVirtualEvent(hoveredIndex, AccessibilityEvent.TYPE_VIEW_HOVER_EXIT)
                keys.getOrNull(hoveredIndex)?.let {
                    listener?.onPressFeedback(it)
                    listener?.onKeyTap(it)
                }
            }
            hoveredIndex = -1
        }
    }
    return true
}

/** Popis klavesy pro TalkBack v jazyce aplikace; pismena a ostatni znaky se ctou tak, jak jsou. */
internal fun KeyboardView.spokenName(k: Key): String {
    val id = when (k.kind) {
        KIND_SHIFT -> R.string.key_desc_shift
        KIND_BACKSPACE -> R.string.key_desc_delete
        KIND_MODE -> when (k.code) {
            CODE_LETTERS -> R.string.key_desc_letters
            CODE_SYMBOLS2 -> R.string.key_desc_more_symbols
            else -> R.string.key_desc_symbols
        }
        KIND_ENTER -> R.string.key_desc_enter
        KIND_SPACE -> R.string.key_desc_space
        KIND_MACRO -> R.string.key_desc_macros
        else -> 0
    }
    if (id != 0) return context.getString(id)
    val at = if (k.code in 1..0xFFFF) PUNCT_CHARS.indexOf(k.code.toChar()) else -1
    return if (at >= 0) context.resources.getStringArray(R.array.key_desc_punct).getOrElse(at) { k.desc } else k.desc
}

@Suppress("DEPRECATION") // nahrada obtain() existuje az od API 30, minSdk je 33

internal fun KeyboardView.sendVirtualEvent(index: Int, type: Int) {
    val k = keys.getOrNull(index) ?: return
    val event = AccessibilityEvent.obtain(type)
    event.packageName = context.packageName
    event.className = "android.widget.Button"
    event.contentDescription = spokenName(k)
    event.setSource(this, index)
    parent?.requestSendAccessibilityEvent(this, event)
}

internal fun KeyboardView.buildNodeProvider(): AccessibilityNodeProvider = object : AccessibilityNodeProvider() {
    private val tmp = IntArray(2)

    @Suppress("DEPRECATION") // nahrada obtain() existuje az od API 30, minSdk je 33
    override fun createAccessibilityNodeInfo(virtualViewId: Int): AccessibilityNodeInfo? {
        if (virtualViewId == HOST_VIEW_ID) {
            val info = AccessibilityNodeInfo.obtain(this@buildNodeProvider)
            onInitializeAccessibilityNodeInfo(info)
            for (i in keys.indices) info.addChild(this@buildNodeProvider, i)
            return info
        }
        val k = keys.getOrNull(virtualViewId) ?: return null
        val info = AccessibilityNodeInfo.obtain()
        info.setSource(this@buildNodeProvider, virtualViewId)
        info.setParent(this@buildNodeProvider)
        info.packageName = context.packageName
        info.className = "android.widget.Button"
        info.contentDescription = spokenName(k)
        val r = Rect(k.x.toInt(), k.y.toInt(), (k.x + k.w).toInt(), (k.y + k.h).toInt())
        @Suppress("DEPRECATION")
        info.setBoundsInParent(r)
        getLocationOnScreen(tmp)
        r.offset(tmp[0], tmp[1])
        info.setBoundsInScreen(r)
        info.isEnabled = true
        info.isVisibleToUser = true
        info.isClickable = true
        info.isFocusable = true
        info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_CLICK)
        info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_ACCESSIBILITY_FOCUS)
        return info
    }

    override fun performAction(virtualViewId: Int, action: Int, arguments: Bundle?): Boolean {
        val k = keys.getOrNull(virtualViewId) ?: return false
        return when (action) {
            AccessibilityNodeInfo.ACTION_CLICK -> {
                listener?.onPressFeedback(k)
                listener?.onKeyTap(k)
                true
            }
            AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS -> {
                sendVirtualEvent(virtualViewId, AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUSED)
                true
            }
            else -> false
        }
    }
}
