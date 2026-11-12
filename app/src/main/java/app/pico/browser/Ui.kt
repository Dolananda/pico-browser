package app.pico.browser

import android.content.Context
import android.graphics.drawable.Drawable
import android.util.TypedValue

fun Context.dp(v: Int): Int = (v * resources.displayMetrics.density + 0.5f).toInt()

fun Context.dpF(v: Int): Float = v * resources.displayMetrics.density

/** Resolves a theme colour attribute (R.attr.pBg etc.) to an ARGB int. */
fun Context.attrColor(attr: Int): Int {
    val tv = TypedValue()
    theme.resolveAttribute(attr, tv, true)
    return tv.data
}

/** The standard ripple used for tappable rows. */
fun Context.selectableBg(): Drawable? {
    val a = obtainStyledAttributes(intArrayOf(android.R.attr.selectableItemBackground))
    val d = a.getDrawable(0)
    a.recycle()
    return d
}
