package app.pico.browser

import android.os.Bundle
import android.webkit.WebView

/**
 * One browser tab. The WebView is created lazily and thrown away when memory is tight; [state]
 * keeps back/forward history so the tab can be rebuilt exactly where it was.
 */
class Tab(val id: Int, initialUrl: String) {
    var url: String = initialUrl
        set(value) {
            field = value
            host = Urls.hostOf(value)
        }

    /** Host of [url] (no "www."). Read from the WebView's background thread, hence @Volatile. */
    @Volatile
    var host: String = Urls.hostOf(initialUrl)
        private set

    var title: String = ""
    var parentId: Int = -1
    var progress: Int = 100
    var webView: WebView? = null
    var state: Bundle? = null
    var lastUsed: Long = 0L
    var errorUrl: String? = null

    // HTTPS-only bookkeeping
    var upgradedFrom: String? = null
    var upgradedTo: String? = null
    var allowHttpHost: String? = null

    /** An empty URL means "show the start page". */
    val isStart: Boolean get() = url.isEmpty()
    val isBlank: Boolean get() = url.isEmpty() || url == "about:blank"
}
