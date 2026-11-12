package app.pico.browser

import android.content.Context

/**
 * Host-based ad/tracker blocker. Loads assets/blocklist.txt (one domain per line) on a
 * background thread, then answers "is this host blocked?" with a hash lookup per domain suffix.
 */
class AdBlocker(context: Context) {
    @Volatile
    private var hosts: HashSet<String> = HashSet()

    init {
        val appContext = context.applicationContext
        Thread {
            val set = HashSet<String>(16384)
            try {
                appContext.assets.open("blocklist.txt").bufferedReader().useLines { lines ->
                    for (line in lines) {
                        val t = line.trim()
                        if (t.isNotEmpty() && t[0] != '#') set.add(t)
                    }
                }
            } catch (e: Exception) {
                // No list available: blocking simply stays off.
            }
            hosts = set
        }.start()
    }

    /** True if [host] or any parent domain of it is on the list (ads.example.com -> example.com). */
    fun isBlocked(host: String?): Boolean {
        if (host == null) return false
        val set = hosts
        if (set.isEmpty()) return false
        var h = host.lowercase()
        while (true) {
            if (set.contains(h)) return true
            val dot = h.indexOf('.')
            if (dot < 0) return false
            h = h.substring(dot + 1)
            if (h.indexOf('.') < 0) return false // never test a bare TLD
        }
    }
}
