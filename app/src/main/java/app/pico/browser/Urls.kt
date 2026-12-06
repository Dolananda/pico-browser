package app.pico.browser

import android.net.Uri
import android.util.Patterns

object Urls {
    val engineNames = listOf("DuckDuckGo", "Brave Search", "Startpage", "Qwant", "Google", "Bing")

    private val engineUrls = listOf(
        "[https://duckduckgo.com/?q=%s](https://duckduckgo.com/?q=%s)",
        "[https://search.brave.com/search?q=%s](https://search.brave.com/search?q=%s)",
        "[https://www.startpage.com/sp/search?query=%s](https://www.startpage.com/sp/search?query=%s)",
        "[https://www.qwant.com/?q=%s](https://www.qwant.com/?q=%s)",
        "[https://www.google.com/search?q=%s](https://www.google.com/search?q=%s)",
        "[https://www.bing.com/search?q=%s](https://www.bing.com/search?q=%s)"
    )

    private val ipv4 = Regex("^(\\d{1,3}\\.){3}\\d{1,3}(:\\d+)?(/.*)?$")

    fun searchUrl(engine: Int, query: String): String =
        engineUrls[engine.coerceIn(0, engineUrls.lastIndex)].replace("%s", Uri.encode(query))

    /** Turns whatever was typed into a URL: a web address, or a search if it isn't one. */
    fun resolve(raw: String, engine: Int): String {
        val s = raw.trim()
        if (s.isEmpty()) return ""
        val lower = s.lowercase()
        val hasSpace = s.any { it.isWhitespace() }
        if (!hasSpace) {
            if (lower.startsWith("http://") || lower.startsWith("https://")) return s
            if (lower == "about:blank") return s
            if (isLocal(lower)) return "http://$s"
            if (Patterns.WEB_URL.matcher(s).matches()) return "https://$s"
        }
        return searchUrl(engine, s)
    }

    private fun isLocal(lower: String): Boolean {
        val hostPart = lower.substringBefore('/')
        val hostOnly = hostPart.substringBefore(':')
        return hostOnly == "localhost" || hostOnly.endsWith(".local") || ipv4.matches(lower)
    }

    /** Short text for the address bar when it isn't being edited. */
    fun displayHost(url: String): String {
        val host = try {
            Uri.parse(url).host
        } catch (_: Exception) {
            null
        }
        return host?.removePrefix("www.") ?: url
    }
}
