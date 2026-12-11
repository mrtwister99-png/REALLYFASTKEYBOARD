package cz.reallyfast

import android.app.AlertDialog
import android.graphics.drawable.GradientDrawable
import android.view.WindowManager

// Spolecne kousky oken: ramecek ukazek, okna mimo snimky obrazovky a okna, ktera se zavrou az po spravnem zadani.

/** Tmave zaoblene pozadi okna s ukazkou nebo vyberem; `border` != 0 prida obrys. */
internal fun BaseScreen.frameDialog(dialog: AlertDialog, border: Int = 0) {
    dialog.window?.setBackgroundDrawable(GradientDrawable().apply {
        setColor(0xFF1B1B1F.toInt())
        cornerRadius = dp(16f).toFloat()
        if (border != 0) setStroke(dp(2f), border)
    })
}

/** Okno s heslem nebo slovy: nesmi do snimku obrazovky ani do nahledu aplikaci. */
internal fun AlertDialog.Builder.showSecure(): AlertDialog {
    val dialog = create()
    dialog.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
    dialog.show()
    return dialog
}

/**
 * Okno, jehoz potvrzovaci tlacitko ho samo nezavre: zavre ho az `onOk`, kdyz zadani sedi (jinak napsany text
 * zustane). Tlacitko se v builderu zadava s `null`. `secure` = nesmi do snimku obrazovky.
 */
internal fun AlertDialog.Builder.showChecked(secure: Boolean, onOk: (AlertDialog) -> Unit): AlertDialog {
    val dialog = create()
    if (secure) dialog.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
    dialog.setOnShowListener {
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener { onOk(dialog) }
    }
    dialog.show()
    return dialog
}
