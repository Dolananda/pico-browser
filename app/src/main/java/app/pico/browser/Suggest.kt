package app.pico.browser

import android.content.Context
import android.text.TextUtils
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.Filter
import android.widget.Filterable
import android.widget.LinearLayout
import android.widget.TextView

/** Address-bar suggestions from bookmarks and history. */
class SuggestAdapter(private val ctx: Context, private val store: Store) : BaseAdapter(), Filterable {
    private var items: List<Site> = emptyList()

    override fun getCount(): Int = items.size
    override fun getItem(position: Int): Site = items[position]
    override fun getItemId(position: Int): Long = position.toLong()

    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        val row = (convertView as? LinearLayout) ?: build()
        val site = items[position]
        (row.getChildAt(0) as TextView).text = site.title.ifBlank { site.url }
        (row.getChildAt(1) as TextView).text = site.url
        return row
    }

    private fun build(): LinearLayout {
        val row = LinearLayout(ctx)
        row.orientation = LinearLayout.VERTICAL
        row.setPadding(ctx.dp(16), ctx.dp(8), ctx.dp(16), ctx.dp(8))
        val title = TextView(ctx)
        title.textSize = 15f
        title.maxLines = 1
        title.ellipsize = TextUtils.TruncateAt.END
        title.setTextColor(ctx.attrColor(R.attr.pText))
        val sub = TextView(ctx)
        sub.textSize = 12f
        sub.maxLines = 1
        sub.ellipsize = TextUtils.TruncateAt.END
        sub.setTextColor(ctx.attrColor(R.attr.pSub))
        row.addView(title)
        row.addView(sub)
        return row
    }

    override fun getFilter(): Filter = object : Filter() {
        override fun performFiltering(constraint: CharSequence?): FilterResults {
            val result = FilterResults()
            val out = ArrayList<Site>()
            val q = constraint?.toString()?.trim()?.lowercase().orEmpty()
            if (q.isNotEmpty()) {
                try {
                    val seen = HashSet<String>()
                    for (s in store.bookmarksSnapshot() + store.historySnapshot()) {
                        if (out.size >= 6) break
                        if (!seen.add(s.url)) continue
                        if (s.url.lowercase().contains(q) || s.title.lowercase().contains(q)) out.add(s)
                    }
                } catch (_: Exception) {
                    out.clear()
                }
            }
            result.values = out
            result.count = out.size
            return result
        }

        @Suppress("UNCHECKED_CAST")
        override fun publishResults(constraint: CharSequence?, results: FilterResults) {
            items = (results.values as? List<Site>) ?: emptyList()
            notifyDataSetChanged()
        }
    }
}
