package app.pico.browser

import android.os.Bundle
import android.webkit.WebView
import java.util.concurrent.atomic.AtomicInteger

/**
 * One browser tab. The WebView is created lazily and thrown away when memory is tight; [state]
 * keeps back/forward history so the tab can be rebuilt exactly where it was.
 */
class Tab(val id: Int, var url: String, val incognito: Boolean = false) {
    var title: String = ""
    var parentId: Int = -1
    var progress: Int = 100
    var webView: WebView? = null
    var state: Bundle? = null
    var lastUsed: Long = 0L
    var errorUrl: String? = null

    @Volatile
    var currentHost: String? = Urls.hostOf(url)

    val blockedCount = AtomicInteger(0)
    var jsDialogCount: Int = 0
    var mutedDialogs: Boolean = false

    /** An empty URL means "show the start page". */
    val isStart: Boolean get() = url.isEmpty()
    val isBlank: Boolean get() = url.isEmpty() || url == "about:blank"
}
