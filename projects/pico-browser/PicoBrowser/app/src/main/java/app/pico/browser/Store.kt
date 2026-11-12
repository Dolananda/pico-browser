package app.pico.browser

import android.content.Context
import android.content.SharedPreferences
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewDatabase
import org.json.JSONArray
import org.json.JSONObject

data class Site(val title: String, val url: String) {
    // AutoCompleteTextView uses toString() when the user picks a suggestion.
    override fun toString(): String = url
}

/** Bookmarks and history. One shared instance so every screen sees the same lists. */
class Store private constructor(context: Context) {
    private val sp: SharedPreferences =
        context.getSharedPreferences("pico_data", Context.MODE_PRIVATE)

    val bookmarks = ArrayList<Site>()
    val history = ArrayList<Site>() // newest first

    init {
        if (!sp.getBoolean("seeded", false)) {
            bookmarks.addAll(
                listOf(
                    Site("Wikipedia", "https://en.m.wikipedia.org/"),
                    Site("Reddit", "https://old.reddit.com/"),
                    Site("YouTube", "https://m.youtube.com/"),
                    Site("GitHub", "https://github.com/")
                )
            )
            save("bookmarks", bookmarks)
            sp.edit().putBoolean("seeded", true).apply()
        } else {
            load("bookmarks", bookmarks)
        }
        load("history", history)
    }

    fun isBookmarked(url: String): Boolean = bookmarks.any { it.url == url }

    /** Returns true if the page was added, false if it was removed. */
    fun toggleBookmark(title: String, url: String): Boolean {
        return if (isBookmarked(url)) {
            removeBookmark(url)
            false
        } else {
            bookmarks.add(Site(title.ifBlank { url }, url))
            save("bookmarks", bookmarks)
            true
        }
    }

    fun removeBookmark(url: String) {
        bookmarks.removeAll { it.url == url }
        save("bookmarks", bookmarks)
    }

    fun replaceBookmarks(list: List<Site>) {
        bookmarks.clear()
        bookmarks.addAll(list)
        save("bookmarks", bookmarks)
    }

    fun addHistory(title: String, url: String) {
        history.removeAll { it.url == url }
        history.add(0, Site(title.ifBlank { url }, url))
        while (history.size > MAX_HISTORY) history.removeAt(history.size - 1)
        save("history", history)
    }

    fun clearHistory() {
        history.clear()
        save("history", history)
    }

    private fun load(key: String, out: MutableList<Site>) {
        val raw = sp.getString(key, null) ?: return
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                out.add(Site(o.optString("t"), o.optString("u")))
            }
        } catch (e: Exception) {
            // Corrupt data: start empty rather than crash.
        }
    }

    private fun save(key: String, list: List<Site>) {
        val arr = JSONArray()
        for (s in list) arr.put(JSONObject().put("t", s.title).put("u", s.url))
        sp.edit().putString(key, arr.toString()).apply()
    }

    companion object {
        private const val MAX_HISTORY = 300

        @Volatile
        private var instance: Store? = null

        fun get(context: Context): Store =
            instance ?: synchronized(this) {
                instance ?: Store(context.applicationContext).also { instance = it }
            }
    }
}

/** Wipes everything the web engine and the app remember. */
object WebData {
    @Suppress("DEPRECATION")
    fun clearAll(context: Context, liveViews: List<WebView>) {
        CookieManager.getInstance().removeAllCookies(null)
        CookieManager.getInstance().flush()
        WebStorage.getInstance().deleteAllData()
        WebViewDatabase.getInstance(context).clearHttpAuthUsernamePassword()
        if (liveViews.isNotEmpty()) {
            liveViews[0].clearCache(true) // the cache is shared by every WebView in the app
            for (v in liveViews) {
                v.clearHistory()
                v.clearFormData()
            }
        } else {
            val tmp = WebView(context)
            tmp.clearCache(true)
            tmp.destroy()
        }
        Store.get(context).clearHistory()
    }
}
