package app.pico.browser

import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.os.Message
import android.view.View
import android.webkit.HttpAuthHandler
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import java.io.ByteArrayInputStream

/** Page loading, ad blocking, external links and error pages. */
class PicoClient(private val a: MainActivity, private val tab: Tab) : WebViewClient() {

    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
        if (!request.isForMainFrame && a.prefs.adBlock && a.adBlocker.isBlocked(request.url.host) &&
            !a.siteRules.adsAllowed(tab.host)
        ) {
            return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
        }
        return null
    }

    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
        tab.errorUrl = null
        val scheme = request.url.scheme?.lowercase()
        if (scheme == "http" || scheme == "https") {
            if (request.isForMainFrame) {
                val url = request.url.toString()
                if (scheme == "http") {
                    val upgraded = a.upgradeHttp(tab, url)
                    if (upgraded != url) {
                        a.applySiteRules(view, Urls.hostOf(upgraded))
                        view.loadUrl(upgraded, a.headers())
                        return true
                    }
                }
                // Per-site JavaScript and desktop-mode settings must be in place before the page loads.
                a.applySiteRules(view, Urls.hostOf(url))
            }
            return false
        }
        if (scheme == "about" || scheme == "blob" || scheme == "data" || scheme == "javascript") {
            return false
        }
        // Anything else (mailto:, tel:, intent:, market:, app deep links) leaves the browser, and only
        // when the user actually tapped something. Pages can't silently launch other apps.
        if (request.hasGesture()) a.openExternal(request.url.toString())
        return true
    }

    override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
        tab.url = url
        tab.progress = 5
        a.onTabChanged(tab)
        a.onProgress(tab)
    }

    override fun onPageFinished(view: WebView, url: String) {
        tab.url = url
        tab.title = view.title ?: tab.title
        tab.progress = 100
        if (url.startsWith("http") && url != tab.errorUrl) {
            if (!a.prefs.noTrace) a.store.addHistory(tab.title, url)
            a.runUserScripts(view, tab.host)
        }
        a.onTabChanged(tab)
        a.onProgress(tab)
    }

    override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
        tab.url = url
        a.onTabChanged(tab)
    }

    override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
        if (request.isForMainFrame) {
            a.showErrorPage(tab, view, request.url.toString(), error.description.toString())
        }
    }

    override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
        // Never offer "proceed anyway": a bad certificate means the connection can't be trusted.
        handler.cancel()
        if (error.url == tab.url || error.url == view.url) {
            a.showErrorPage(tab, view, error.url, "This site's security certificate isn't trusted, so the connection was blocked.")
        }
    }

    override fun onReceivedHttpAuthRequest(view: WebView, handler: HttpAuthHandler, host: String, realm: String) {
        a.askHttpAuth(handler, host, realm)
    }

    override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
        a.onRenderGone(tab, view)
        return true
    }
}

/** Progress, titles, pop-ups, file pickers and full-screen video. */
class PicoChrome(private val a: MainActivity, private val tab: Tab) : WebChromeClient() {

    override fun onProgressChanged(view: WebView, newProgress: Int) {
        tab.progress = newProgress
        a.onProgress(tab)
    }

    override fun onReceivedTitle(view: WebView, title: String?) {
        tab.title = title ?: ""
        a.onTabChanged(tab)
    }

    override fun onShowCustomView(view: View, callback: CustomViewCallback) {
        a.showCustomView(view, callback)
    }

    override fun onHideCustomView() {
        a.hideCustomView()
    }

    override fun onShowFileChooser(
        webView: WebView,
        filePathCallback: ValueCallback<Array<Uri>>,
        fileChooserParams: FileChooserParams
    ): Boolean = a.openFileChooser(filePathCallback, fileChooserParams)

    override fun onCreateWindow(view: WebView, isDialog: Boolean, isUserGesture: Boolean, resultMsg: Message): Boolean =
        a.createWindow(tab, isUserGesture, resultMsg)

    override fun onCloseWindow(window: WebView) {
        a.closeTabOf(window)
    }
}
