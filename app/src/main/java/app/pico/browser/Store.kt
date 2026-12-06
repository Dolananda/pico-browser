package app.pico.browser

import android.content.Context
import android.content.SharedPreferences
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewDatabase
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.Executors

data class Site(val title: String, val url: String) {
    // AutoCompleteTextView uses toString() when the user picks a suggestion.
    override fun toString(): String = url
}

/** Bookmarks and history. Thread-safe snapshots with off-main-thread JSON persistence. */
class Store private constructor(context: Context) {
    private val sp: SharedPreferences =
        context.getSharedPreferences("pico_data", Context.MODE_PRIVATE)
    private val lock = Any()
    private val io = Executors.newSingleThreadExecutor()

    private val bookmarks = ArrayList<Site>()
    private val history = ArrayList<Site>() // newest first

    init {
        synchronized(lock) {
            if (!sp.getBoolean("seeded", false)) {
                bookmarks.addAll(
                    listOf(
                        Site("Wikipedia", "[https://en.m.wikipedia.org/](https://en.m.wikipedia.org/)"),
                        Site("Reddit", "[https://old.reddit.com/](https://old.reddit.com/)"),
                        Site("YouTube", "[https://m.youtube.com/](https://m.youtube.com/)"),
                        Site("GitHub", "[https://github.com/](https://github.com/)")
                    )
                )
                saveAsync("bookmarks", bookmarks.toList())
                sp.edit().putBoolean("seeded", true).apply()
            } else {
                load("bookmarks", bookmarks)
            }
            load("history", history)
        }
    }

    fun bookmarksSnapshot(): List<Site> = synchronized(lock) { bookmarks.toList() }

    fun historySnapshot(): List<Site> = synchronized(lock) { history.toList() }

    fun isBookmarked(url: String): Boolean = synchronized(lock) { bookmarks.any { it.url == url } }

    /** Returns true if the page was added, false if it was removed. */
    fun toggleBookmark(title: String, url: String): Boolean {
        val snapshot: List<Site>
        val added: Boolean
        synchronized(lock) {
            if (bookmarks.any { it.url == url }) {
                bookmarks.removeAll { it.url == url }
                added = false
            } else {
                bookmarks.add(Site(title.ifBlank { url }, url))
                added = true
            }
            snapshot = bookmarks.toList()
        }
        saveAsync("bookmarks", snapshot)
        return added
    }

    fun removeBookmark(url: String) {
        val snapshot = synchronized(lock) {
            bookmarks.removeAll { it.url == url }
            bookmarks.toList()
        }
        saveAsync("bookmarks", snapshot)
    }

    fun addHistory(title: String, url: String) {
        val snapshot = synchronized(lock) {
            history.removeAll { it.url == url }
            history.add(0, Site(title.ifBlank { url }, url))
            while (history.size > MAX_HISTORY) history.removeAt(history.size - 1)
            history.toList()
        }
        saveAsync("history", snapshot)
    }

    fun clearHistory() {
        synchronized(lock) { history.clear() }
        saveAsync("history", emptyList())
    }

    private fun load(key: String, out: MutableList<Site>) {
        val raw = sp.getString(key, null) ?: return
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                out.add(Site(o.optString("t"), o.optString("u")))
            }
        } catch (_: Exception) {
            // Corrupt data: start empty rather than crash.
        }
    }

    private fun saveAsync(key: String, snapshot: List<Site>) {
        io.execute {
            val arr = JSONArray()
            for (s in snapshot) arr.put(JSONObject().put("t", s.title).put("u", s.url))
            sp.edit().putString(key, arr.toString()).apply()
        }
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
            try {
                val tmp = WebView(context)
                tmp.clearCache(true)
                tmp.destroy()
            } catch (_: Exception) {
                // Ignore if WebView provider is temporarily unavailable.
            }
        }
        Store.get(context).clearHistory()
    }
}
