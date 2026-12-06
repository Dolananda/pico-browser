package app.pico.browser

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.BaseAdapter
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.Switch
import android.widget.TextView

/** A LinearLayout that never grows taller than [maxHeight] (so long lists scroll inside the sheet). */
class MaxHeightLayout(context: Context, private val maxHeight: Int) : LinearLayout(context) {
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val size = MeasureSpec.getSize(heightMeasureSpec)
        val mode = MeasureSpec.getMode(heightMeasureSpec)
        val capped = if (mode == MeasureSpec.UNSPECIFIED) {
            MeasureSpec.makeMeasureSpec(maxHeight, MeasureSpec.AT_MOST)
        } else {
            MeasureSpec.makeMeasureSpec(minOf(size, maxHeight), mode)
        }
        super.onMeasure(widthMeasureSpec, capped)
    }
}

/** Base for Via-style bottom sheets: rounded top, slides up from the bottom edge. */
open class Sheet(act: Activity) : Dialog(act) {
    protected val root = MaxHeightLayout(context, (act.resources.displayMetrics.heightPixels * 0.72f).toInt())

    init {
        requestWindowFeature(Window.FEATURE_NO_TITLE)
        root.orientation = LinearLayout.VERTICAL
        val r = context.dpF(16)
        root.background = GradientDrawable().apply {
            setColor(context.attrColor(R.attr.pBar))
            cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
        }
        setContentView(root)
        window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setGravity(Gravity.BOTTOM)
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            setWindowAnimations(R.style.SheetAnim)
        }
    }
}

class MenuEntry(
    val icon: Int,
    val label: String,
    val active: Boolean = false,
    val action: () -> Unit
)

/** The grid menu that opens from the bottom toolbar. */
class MenuSheet(act: Activity, entries: List<MenuEntry>) : Sheet(act) {
    init {
        val grid = GridLayout(context)
        grid.columnCount = 4
        grid.setPadding(context.dp(8), context.dp(12), context.dp(8), context.dp(12))
        val accent = context.attrColor(R.attr.pAccent)
        val sub = context.attrColor(R.attr.pSub)
        for (e in entries) {
            val cell = LinearLayout(context)
            cell.orientation = LinearLayout.VERTICAL
            cell.gravity = Gravity.CENTER_HORIZONTAL
            cell.setPadding(0, context.dp(12), 0, context.dp(12))
            cell.background = context.selectableBg()

            val icon = ImageView(context)
            icon.setImageResource(e.icon)
            if (e.active) icon.setColorFilter(accent)
            cell.addView(icon, LinearLayout.LayoutParams(context.dp(24), context.dp(24)))

            val label = TextView(context)
            label.text = e.label
            label.textSize = 11f
            label.gravity = Gravity.CENTER
            label.maxLines = 1
            label.ellipsize = TextUtils.TruncateAt.END
            label.setPadding(context.dp(2), context.dp(6), context.dp(2), 0)
            label.setTextColor(if (e.active) accent else sub)
            cell.addView(label, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

            cell.setOnClickListener {
                dismiss()
                e.action()
            }
            val lp = GridLayout.LayoutParams(
                GridLayout.spec(GridLayout.UNDEFINED),
                GridLayout.spec(GridLayout.UNDEFINED, 1f)
            )
            lp.width = 0
            grid.addView(cell, lp)
        }
        root.addView(grid, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }
}

/** Compact sheet shown when tapping the address-bar lock/info icon. */
class SiteInfoSheet(
    act: Activity,
    host: String,
    url: String,
    isHttps: Boolean,
    blockedCount: Int,
    globalAdBlockEnabled: Boolean,
    adBlockPausedForSite: Boolean,
    onToggleSiteAdBlock: (Boolean) -> Unit,
    onCopyUrl: () -> Unit
) : Sheet(act) {
    init {
        val textCol = context.attrColor(R.attr.pText)
        val subCol = context.attrColor(R.attr.pSub)
        val accentCol = context.attrColor(R.attr.pAccent)

        val body = LinearLayout(context)
        body.orientation = LinearLayout.VERTICAL
        body.setPadding(context.dp(20), context.dp(18), context.dp(20), context.dp(20))

        val title = TextView(context)
        title.text = host
        title.textSize = 17f
        title.setTypeface(title.typeface, Typeface.BOLD)
        title.setTextColor(textCol)
        title.maxLines = 1
        title.ellipsize = TextUtils.TruncateAt.END
        body.addView(title)

        val security = TextView(context)
        security.text = if (isHttps) "Connection is secure (HTTPS)" else "Connection is not secure (HTTP)"
        security.textSize = 13f
        security.setTextColor(if (isHttps) accentCol else 0xFFE53935.toInt())
        security.setPadding(0, context.dp(4), 0, 0)
        body.addView(security)

        val urlView = TextView(context)
        urlView.text = url
        urlView.textSize = 12f
        urlView.setTextColor(subCol)
        urlView.maxLines = 2
        urlView.ellipsize = TextUtils.TruncateAt.END
        urlView.setPadding(0, context.dp(6), 0, context.dp(12))
        urlView.background = context.selectableBg()
        urlView.setOnClickListener {
            onCopyUrl()
            dismiss()
        }
        body.addView(urlView)

        val divider = View(context)
        divider.setBackgroundColor(context.attrColor(R.attr.pDivider))
        body.addView(divider, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, context.dp(1)))

        val row = LinearLayout(context)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(0, context.dp(14), 0, context.dp(4))

        val col = LinearLayout(context)
        col.orientation = LinearLayout.VERTICAL
        val label = TextView(context)
        label.text = "Block ads on this site"
        label.textSize = 15f
        label.setTextColor(textCol)
        col.addView(label)

        val count = TextView(context)
        count.text = when {
            !globalAdBlockEnabled -> "Ad blocker is turned off in Settings"
            adBlockPausedForSite -> "Paused for $host"
            blockedCount == 1 -> "1 ad or tracker blocked on this page"
            else -> "$blockedCount ads and trackers blocked on this page"
        }
        count.textSize = 13f
        count.setTextColor(subCol)
        count.setPadding(0, context.dp(2), 0, 0)
        col.addView(count)

        row.addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        val sw = Switch(context)
        sw.isEnabled = globalAdBlockEnabled
        sw.isChecked = globalAdBlockEnabled && !adBlockPausedForSite
        sw.setOnCheckedChangeListener { _, checked ->
            dismiss()
            onToggleSiteAdBlock(checked)
        }
        row.addView(sw)
        if (globalAdBlockEnabled) {
            row.background = context.selectableBg()
            row.setOnClickListener { sw.toggle() }
        }
        body.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        root.addView(body)
    }
}

class Row(val title: String, val sub: String, val tag: Any? = null, val active: Boolean = false)

/** A scrolling list in a bottom sheet: used for tabs, bookmarks and history. */
class ListSheet(
    act: Activity,
    title: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    private val provider: () -> List<Row>,
    private val onClick: (Row) -> Unit,
    private val onRemove: ((Row) -> Unit)? = null,
    private val onLongClick: ((Row) -> Unit)? = null,
    private val extraActions: List<Pair<String, () -> Unit>> = emptyList(),
    emptyText: String = ""
) : Sheet(act) {

    private var rows: List<Row> = provider()
    private val adapter = RowAdapter()
    private val empty = TextView(context)

    init {
        val header = LinearLayout(context)
        header.orientation = LinearLayout.HORIZONTAL
        header.gravity = Gravity.CENTER_VERTICAL
        header.setPadding(context.dp(20), context.dp(14), context.dp(12), context.dp(8))

        val titleView = TextView(context)
        titleView.text = title
        titleView.textSize = 17f
        titleView.setTextColor(context.attrColor(R.attr.pText))
        titleView.paint.isFakeBoldText = true
        header.addView(titleView, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        if (actionLabel != null && onAction != null) {
            val action = TextView(context)
            action.text = actionLabel
            action.textSize = 14f
            action.setTextColor(context.attrColor(R.attr.pAccent))
            action.setPadding(context.dp(12), context.dp(8), context.dp(12), context.dp(8))
            action.background = context.selectableBg()
            action.setOnClickListener { onAction() }
            header.addView(action)
        }
        root.addView(header)

        if (extraActions.isNotEmpty()) {
            val strip = LinearLayout(context)
            strip.orientation = LinearLayout.HORIZONTAL
            strip.setPadding(context.dp(16), 0, context.dp(16), context.dp(8))
            for ((label, run) in extraActions) {
                val btn = TextView(context)
                btn.text = label
                btn.textSize = 13f
                btn.setTextColor(context.attrColor(R.attr.pText))
                btn.setPadding(context.dp(12), context.dp(6), context.dp(12), context.dp(6))
                btn.background = GradientDrawable().apply {
                    setColor(context.attrColor(R.attr.pField))
                    cornerRadius = context.dpF(16)
                }
                btn.setOnClickListener { run() }
                val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                lp.marginEnd = context.dp(8)
                strip.addView(btn, lp)
            }
            root.addView(strip)
        }

        empty.text = emptyText
        empty.textSize = 14f
        empty.gravity = Gravity.CENTER
        empty.setTextColor(context.attrColor(R.attr.pSub))
        empty.setPadding(0, context.dp(32), 0, context.dp(40))
        root.addView(empty)

        val list = ListView(context)
        list.divider = null
        list.adapter = adapter
        list.setOnItemClickListener { _, _, position, _ ->
            val row = rows.getOrNull(position)
            if (row != null) onClick(row)
        }
        if (onLongClick != null) {
            list.setOnItemLongClickListener { _, _, position, _ ->
                val row = rows.getOrNull(position) ?: return@setOnItemLongClickListener false
                onLongClick.invoke(row)
                true
            }
        }
        root.addView(list, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        updateEmpty()
    }

    fun refresh() {
        rows = provider()
        adapter.notifyDataSetChanged()
        updateEmpty()
    }

    private fun updateEmpty() {
        empty.visibility = if (rows.isEmpty() && empty.text.isNotEmpty()) View.VISIBLE else View.GONE
    }

    private inner class RowAdapter : BaseAdapter() {
        override fun getCount(): Int = rows.size
        override fun getItem(position: Int): Row = rows[position]
        override fun getItemId(position: Int): Long = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val v = (convertView as? RowView) ?: RowView(context)
            v.bind(rows[position])
            return v
        }
    }

    private inner class RowView(ctx: Context) : LinearLayout(ctx) {
        private val titleView = TextView(ctx)
        private val subView = TextView(ctx)
        private val close = ImageView(ctx)

        init {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(ctx.dp(20), ctx.dp(8), ctx.dp(8), ctx.dp(8))
            background = ctx.selectableBg()

            val col = LinearLayout(ctx)
            col.orientation = VERTICAL
            titleView.textSize = 15f
            titleView.maxLines = 1
            titleView.ellipsize = TextUtils.TruncateAt.END
            subView.textSize = 12f
            subView.maxLines = 1
            subView.ellipsize = TextUtils.TruncateAt.END
            subView.setTextColor(ctx.attrColor(R.attr.pSub))
            col.addView(titleView)
            col.addView(subView)
            addView(col, LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

            close.setImageResource(R.drawable.ic_close)
            close.setPadding(ctx.dp(10), ctx.dp(10), ctx.dp(10), ctx.dp(10))
            close.background = ctx.selectableBg()
            addView(close, LayoutParams(ctx.dp(44), ctx.dp(44)))
        }

        fun bind(row: Row) {
            titleView.text = row.title
            titleView.setTextColor(context.attrColor(if (row.active) R.attr.pAccent else R.attr.pText))
            titleView.paint.isFakeBoldText = row.active
            subView.text = row.sub
            val remove = onRemove
            if (remove == null) {
                close.visibility = View.GONE
            } else {
                close.visibility = View.VISIBLE
                close.setOnClickListener {
                    remove(row)
                    refresh()
                }
            }
        }
    }
}
