package app.pico.browser

import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.os.Message
import android.view.View
import android.webkit.HttpAuthHandler
import android.webkit.JsPromptResult
import android.webkit.JsResult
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
        if (!request.isForMainFrame &&
            a.prefs.adBlock &&
            !a.prefs.isAdBlockPaused(tab.currentHost) &&
            a.adBlocker.isBlocked(request.url.host)
        ) {
            tab.blockedCount.incrementAndGet()
            return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(EMPTY_BYTES))
        }
        return null
    }

    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
        tab.errorUrl = null
        val scheme = request.url.scheme?.lowercase()
        if (scheme == "http" || scheme == "https" || scheme == "about" || scheme == "blob" ||
            scheme == "data" || scheme == "javascript"
        ) {
            return false
        }
        if (scheme == "file" || scheme == "content") return true
        // Anything else (mailto:, tel:, intent:, market:, app deep links) leaves the browser, and only
        // when the user actually tapped something. Pages can't silently launch other apps.
        if (request.hasGesture()) a.openExternal(request.url.toString())
        return true
    }

    override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
        tab.url = url
        tab.currentHost = Urls.hostOf(url)
        tab.blockedCount.set(0)
        tab.jsDialogCount = 0
        tab.mutedDialogs = false
        tab.progress = 5
        a.onTabChanged(tab)
        a.onProgress(tab)
    }

    override fun onPageFinished(view: WebView, url: String) {
        tab.url = url
        tab.currentHost = Urls.hostOf(url)
        tab.title = view.title ?: tab.title
        tab.progress = 100
        if (url.startsWith("http") && url != tab.errorUrl && !tab.incognito) {
            a.store.addHistory(tab.title, url)
        }
        a.onTabChanged(tab)
        a.onProgress(tab)
    }

    override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
        tab.url = url
        tab.currentHost = Urls.hostOf(url)
        a.onTabChanged(tab)
    }

    override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
        if (!request.isForMainFrame) return
        val desc = error.description?.toString().orEmpty()
        if (error.errorCode == ERROR_UNSUPPORTED_SCHEME || desc.contains("ERR_ABORTED", ignoreCase = true)) {
            return
        }
        a.showErrorPage(tab, view, request.url.toString(), desc)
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

    companion object {
        private val EMPTY_BYTES = ByteArray(0)
    }
}

/** Progress, titles, pop-ups, JS dialogs, file pickers and full-screen video. */
class PicoChrome(private val a: MainActivity, private val tab: Tab) : WebChromeClient() {

    override fun onProgressChanged(view: WebView, newProgress: Int) {
        tab.progress = newProgress
        a.onProgress(tab)
    }

    override fun onReceivedTitle(view: WebView, title: String?) {
        tab.title = title ?: ""
        a.onTabChanged(tab)
    }

    override fun onJsAlert(view: WebView, url: String?, message: String?, result: JsResult): Boolean {
        a.showJsDialog(tab, url, message.orEmpty(), isConfirm = false, promptDefault = null, result = result, promptResult = null)
        return true
    }

    override fun onJsConfirm(view: WebView, url: String?, message: String?, result: JsResult): Boolean {
        a.showJsDialog(tab, url, message.orEmpty(), isConfirm = true, promptDefault = null, result = result, promptResult = null)
        return true
    }

    override fun onJsPrompt(
        view: WebView,
        url: String?,
        message: String?,
        defaultValue: String?,
        result: JsPromptResult
    ): Boolean {
        a.showJsDialog(tab, url, message.orEmpty(), isConfirm = true, promptDefault = defaultValue.orEmpty(), result = null, promptResult = result)
        return true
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
