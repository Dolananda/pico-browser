package app.pico.browser

import android.net.Uri
import android.util.Patterns

object Urls {
    /** The last entry, "Custom", uses the template saved in Settings. */
    val engineNames = listOf("DuckDuckGo", "Brave Search", "Startpage", "Qwant", "Google", "Bing", "Custom")
    val customIndex: Int get() = engineNames.lastIndex

    private val engineUrls = listOf(
        "https://duckduckgo.com/?q=%s",
        "https://search.brave.com/search?q=%s",
        "https://www.startpage.com/sp/search?query=%s",
        "https://www.qwant.com/?q=%s",
        "https://www.google.com/search?q=%s",
        "https://www.bing.com/search?q=%s"
    )

    private val ipv4 = Regex("^(\\d{1,3}\\.){3}\\d{1,3}(:\\d+)?(/.*)?$")
    private val ipv4Host = Regex("^(\\d{1,3}\\.){3}\\d{1,3}$")

    fun isValidCustom(template: String): Boolean =
        template.contains("%s") && (template.startsWith("https://") || template.startsWith("http://"))

    fun searchUrl(engine: Int, query: String, custom: String = ""): String {
        val template = if (engine == customIndex && isValidCustom(custom)) {
            custom
        } else {
            engineUrls[engine.coerceIn(0, engineUrls.lastIndex)]
        }
        return template.replace("%s", Uri.encode(query))
    }

    /** Turns whatever was typed into a URL: a web address, or a search if it isn't one. */
    fun resolve(raw: String, engine: Int, custom: String = ""): String {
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
        return searchUrl(engine, s, custom)
    }

    private fun isLocal(lower: String): Boolean {
        val hostPart = lower.substringBefore('/')
        return lower.startsWith("localhost") || ipv4.matches(lower) || hostPart.endsWith(".local")
    }

    fun isLocalHost(host: String): Boolean =
        host == "localhost" || ipv4Host.matches(host) || host.endsWith(".local")

    /** Host of a URL without "www.", or "" if there isn't one. */
    fun hostOf(url: String): String {
        return try {
            Uri.parse(url).host?.lowercase()?.removePrefix("www.") ?: ""
        } catch (e: Exception) {
            ""
        }
    }

    /** Short text for the address bar when it isn't being edited. */
    fun displayHost(url: String): String {
        val host = hostOf(url)
        return if (host.isEmpty()) url else host
    }
}
