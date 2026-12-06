package app.pico.browser

import android.content.Context
import android.os.Looper
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Process-wide host-based ad/tracker blocker. Loads assets/blocklist.txt once on a
 * background thread; WebView's background request thread waits until the list is ready
 * so early requests don't leak past the blocker.
 */
class AdBlocker private constructor(context: Context) {
    @Volatile
    private var hosts: HashSet<String> = HashSet()
    private val ready = CountDownLatch(1)

    init {
        val appContext = context.applicationContext
        Thread({
            val set = HashSet<String>(16384)
            try {
                appContext.assets.open("blocklist.txt").bufferedReader().useLines { lines ->
                    for (line in lines) {
                        val t = line.trim()
                        if (t.isNotEmpty() && t[0] != '#') set.add(t)
                    }
                }
            } catch (_: Exception) {
                // No list available: blocking simply stays off.
            } finally {
                hosts = set
                ready.countDown()
            }
        }, "pico-adblock-load").start()
    }

    /** True if [host] or any parent domain of it is on the list (ads.example.com -> example.com). */
    fun isBlocked(host: String?): Boolean {
        if (host.isNullOrEmpty()) return false
        if (ready.count > 0 && Looper.myLooper() != Looper.getMainLooper()) {
            try {
                ready.await(3, TimeUnit.SECONDS)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
            }
        }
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

    companion object {
        @Volatile
        private var instance: AdBlocker? = null

        fun get(context: Context): AdBlocker =
            instance ?: synchronized(this) {
                instance ?: AdBlocker(context.applicationContext).also { instance = it }
            }
    }
}
