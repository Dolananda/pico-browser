package app.pico.browser

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

class SiteRule(val adsAllowed: Boolean, val jsOff: Boolean, val desktop: Boolean) {
    val isDefault: Boolean get() = !adsAllowed && !jsOff && !desktop
}

/**
 * Per-site overrides. Looked up once per page load (and once per blocked-request check), with a plain
 * hash lookup, so it costs nothing measurable. A rule for example.com also covers sub.example.com.
 */
class SiteRules(private val prefs: Prefs) {
    @Volatile
    private var rules: Map<String, SiteRule> = load()

    private fun load(): Map<String, SiteRule> {
        val out = HashMap<String, SiteRule>()
        try {
            val obj = JSONObject(prefs.siteRulesJson)
            for (host in obj.keys()) {
                val r = obj.getJSONObject(host)
                out[host] = SiteRule(r.optInt("a") == 1, r.optInt("j") == 1, r.optInt("d") == 1)
            }
        } catch (e: Exception) {
            // Corrupt data: start with no rules.
        }
        return out
    }

    fun reload() {
        rules = load()
    }

    fun find(host: String): SiteRule? {
        val map = rules
        if (map.isEmpty()) return null
        var h = host
        while (h.isNotEmpty()) {
            val hit = map[h]
            if (hit != null) return hit
            val dot = h.indexOf('.')
            if (dot < 0) break
            h = h.substring(dot + 1)
        }
        return null
    }

    fun adsAllowed(host: String): Boolean = find(host)?.adsAllowed == true

    fun set(host: String, rule: SiteRule) {
        val copy = HashMap(rules)
        if (rule.isDefault) copy.remove(host) else copy[host] = rule
        rules = copy
        val obj = JSONObject()
        for ((h, r) in copy) {
            obj.put(h, JSONObject().put("a", if (r.adsAllowed) 1 else 0).put("j", if (r.jsOff) 1 else 0).put("d", if (r.desktop) 1 else 0))
        }
        prefs.siteRulesJson = obj.toString()
    }
}

class UserScript(val name: String, val match: String, val code: String)

/** Small JavaScript snippets the user writes; each runs after a page finishes loading on matching sites. */
class UserScripts(private val prefs: Prefs) {
    private var list: List<UserScript> = load()

    private fun load(): List<UserScript> {
        val out = ArrayList<UserScript>()
        try {
            val arr = JSONArray(prefs.scriptsJson)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                out.add(UserScript(o.optString("n"), o.optString("m"), o.optString("c")))
            }
        } catch (e: Exception) {
            // Corrupt data: start empty.
        }
        return out
    }

    fun reload() {
        list = load()
    }

    fun all(): List<UserScript> = list

    fun save(newList: List<UserScript>) {
        list = ArrayList(newList)
        val arr = JSONArray()
        for (s in newList) arr.put(JSONObject().put("n", s.name).put("m", s.match).put("c", s.code))
        prefs.scriptsJson = arr.toString()
    }

    fun forHost(host: String): List<UserScript> {
        if (list.isEmpty()) return emptyList()
        return list.filter { it.code.isNotBlank() && (it.match.isBlank() || it.match == "*" || host.contains(it.match.trim(), ignoreCase = true)) }
    }
}

/** Export and import of bookmarks and settings as one JSON file. History and open tabs are not included. */
object Backup {
    fun export(ctx: Context): String {
        val bookmarks = JSONArray()
        for (s in Store.get(ctx).bookmarks) bookmarks.put(JSONObject().put("t", s.title).put("u", s.url))
        return JSONObject()
            .put("app", "pico")
            .put("version", 1)
            .put("settings", Prefs(ctx).exportSettings())
            .put("bookmarks", bookmarks)
            .toString(2)
    }

    fun import(ctx: Context, text: String): Boolean {
        return try {
            val o = JSONObject(text)
            if (o.optString("app") != "pico") return false
            o.optJSONObject("settings")?.let { Prefs(ctx).importSettings(it) }
            val arr = o.optJSONArray("bookmarks")
            if (arr != null) {
                val list = ArrayList<Site>()
                for (i in 0 until arr.length()) {
                    val b = arr.getJSONObject(i)
                    val url = b.optString("u")
                    // Only web links: a backup file must never be able to plant javascript: shortcuts.
                    if (url.startsWith("http://") || url.startsWith("https://")) list.add(Site(b.optString("t"), url))
                }
                Store.get(ctx).replaceBookmarks(list)
            }
            true
        } catch (e: Exception) {
            false
        }
    }
}
