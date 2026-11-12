package app.pico.browser

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.app.DownloadManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.os.SystemClock
import android.print.PrintAttributes
import android.print.PrintManager
import android.text.Editable
import android.text.InputType
import android.text.TextUtils
import android.text.TextWatcher
import android.text.format.Formatter
import android.view.ActionMode
import android.view.Gravity
import android.view.KeyEvent
import android.view.Menu
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.webkit.CookieManager
import android.webkit.HttpAuthHandler
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.widget.AutoCompleteTextView
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import org.json.JSONArray
import org.json.JSONObject

class MainActivity : Activity() {

    lateinit var prefs: Prefs
    lateinit var store: Store
    lateinit var adBlocker: AdBlocker
    lateinit var siteRules: SiteRules
    lateinit var userScripts: UserScripts

    private val tabs = ArrayList<Tab>()
    private var current: Tab? = null
    private var nextId = 1
    private var appliedNight = false
    private var mobileUa = ""
    private var desktopUa = ""

    private lateinit var main: LinearLayout
    private lateinit var content: FrameLayout
    private lateinit var swipe: SwipeRefreshLayout
    private lateinit var startPage: View
    private lateinit var shortcuts: GridLayout
    private lateinit var topBar: View
    private lateinit var progressWrap: View
    private lateinit var bottomBar: View
    private lateinit var bottomDivider: View
    private lateinit var addressBar: AutoCompleteTextView
    private lateinit var siteIcon: ImageView
    private lateinit var btnReload: ImageView
    private lateinit var progressBar: ProgressBar
    private lateinit var btnBack: ImageView
    private lateinit var btnForward: ImageView
    private lateinit var tabCount: TextView
    private lateinit var findBar: View
    private lateinit var findInput: EditText
    private lateinit var findCount: TextView
    private lateinit var fullscreenHost: FrameLayout

    private var customView: View? = null
    private var customCallback: WebChromeClient.CustomViewCallback? = null
    private var savedUiFlags = 0
    private var filePathCallback: ValueCallback<Array<Uri>>? = null

    // Full-screen mode: when on, a double-tap on the page hides or shows the bars.
    private var fullscreenOn = false
    private var barsHidden = false
    private var barsAppliedHidden = false
    private var immersiveActive = false
    private var baseUiFlags = 0
    private var pullEnabled = true
    private var downTime = 0L
    private var downX = 0f
    private var downY = 0f
    private var lastTapTime = 0L
    private var lastTapX = 0f
    private var lastTapY = 0f
    private var swallowing = false

    // ---------------------------------------------------------------- lifecycle

    override fun onCreate(savedInstanceState: Bundle?) {
        prefs = Prefs(this)
        appliedNight = prefs.isNight(this)
        setTheme(if (appliedNight) R.style.Theme_Pico_Dark else R.style.Theme_Pico)
        super.onCreate(savedInstanceState)

        store = Store.get(this)
        adBlocker = AdBlocker(this)
        siteRules = SiteRules(prefs)
        userScripts = UserScripts(prefs)
        setContentView(R.layout.activity_main)

        main = findViewById(R.id.main)
        content = findViewById(R.id.content)
        swipe = findViewById(R.id.swipe)
        startPage = findViewById(R.id.startPage)
        shortcuts = findViewById(R.id.shortcuts)
        topBar = findViewById(R.id.topBar)
        progressWrap = findViewById(R.id.progressWrap)
        bottomBar = findViewById(R.id.bottomBar)
        bottomDivider = findViewById(R.id.bottomDivider)
        addressBar = findViewById(R.id.addressBar)
        siteIcon = findViewById(R.id.siteIcon)
        btnReload = findViewById(R.id.btnReload)
        progressBar = findViewById(R.id.progress)
        btnBack = findViewById(R.id.btnBack)
        btnForward = findViewById(R.id.btnForward)
        tabCount = findViewById(R.id.tabCount)
        findBar = findViewById(R.id.findBar)
        findInput = findViewById(R.id.findInput)
        findCount = findViewById(R.id.findCount)
        fullscreenHost = findViewById(R.id.fullscreenHost)

        fullscreenOn = prefs.fullscreen
        barsHidden = fullscreenOn
        pullEnabled = prefs.pullToRefresh

        computeUserAgents()
        setupAddressBar()
        setupTabSwipe()
        setupToolbar()
        setupFindBar()
        setupPullToRefresh()

        restoreSession(savedInstanceState)
        if (savedInstanceState == null) handleIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        if (prefs.isNight(this) != appliedNight) {
            recreate()
            return
        }
        siteRules.reload()
        userScripts.reload()
        if (prefs.fullscreen != fullscreenOn) {
            fullscreenOn = prefs.fullscreen
            barsHidden = fullscreenOn
        }
        pullEnabled = prefs.pullToRefresh
        applyAllSettings()
        current?.webView?.onResume()
        if (current?.isStart == true) refreshShortcuts()
        updateChrome()
        applyBars(true)
    }

    override fun onPause() {
        current?.webView?.onPause()
        CookieManager.getInstance().flush()
        prefs.savedTabs = if (prefs.noTrace || !prefs.restoreTabs) "" else serializeTabs()
        super.onPause()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        // The system can clear immersive mode when we lose focus; put it back.
        if (hasFocus && barsAppliedHidden) applyImmersive(true)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("session", serializeTabs())
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // Only the theme needs reacting to; rotation and size changes are handled by the WebViews.
        if (prefs.isNight(this) != appliedNight) recreate()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW && level != ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
            for (t in tabs.toList()) if (t !== current) discardWebView(t, keepState = true)
        }
    }

    override fun onDestroy() {
        filePathCallback?.onReceiveValue(null)
        filePathCallback = null
        for (t in tabs) {
            val wv = t.webView ?: continue
            t.webView = null
            (wv.parent as? ViewGroup)?.removeView(wv)
            wv.destroy()
        }
        super.onDestroy()
    }

    @Suppress("OVERRIDE_DEPRECATION")
    override fun onBackPressed() {
        when {
            customView != null -> hideCustomView()
            addressBar.hasFocus() -> {
                hideKeyboard()
                main.requestFocus()
            }
            findBar.visibility == View.VISIBLE -> closeFind()
            else -> goBack(fromSystem = true)
        }
    }

    @Suppress("OVERRIDE_DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode == REQ_FILE) {
            filePathCallback?.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(resultCode, data))
            filePathCallback = null
        } else {
            super.onActivityResult(requestCode, resultCode, data)
        }
    }

    /** Adds a "Search" action to the text-selection toolbar so selected words open a search in a new tab. */
    override fun onActionModeStarted(mode: ActionMode?) {
        super.onActionModeStarted(mode)
        val wv = current?.webView
        if (mode == null || wv == null || !wv.hasFocus()) return
        try {
            val item = mode.menu.add(Menu.NONE, MENU_SEARCH, 0, "Search")
            item.setOnMenuItemClickListener {
                wv.evaluateJavascript("(window.getSelection() || '').toString()") { raw ->
                    val text = try {
                        JSONArray("[$raw]").getString(0)
                    } catch (e: Exception) {
                        ""
                    }
                    if (text.isNotBlank() && text != "null") {
                        newTab(Urls.searchUrl(prefs.searchEngine, text.trim().take(200), prefs.customSearch), current, true)
                    }
                }
                mode.finish()
                true
            }
        } catch (e: Exception) {
            // Some selection toolbars don't allow extra items; the standard actions still work.
        }
    }

    // ---------------------------------------------------------------- session

    private fun serializeTabs(): String {
        val arr = JSONArray()
        for (t in tabs) arr.put(JSONObject().put("u", t.url).put("t", t.title))
        return JSONObject().put("cur", tabs.indexOf(current).coerceAtLeast(0)).put("tabs", arr).toString()
    }

    private fun restoreSession(state: Bundle?) {
        val raw = state?.getString("session")
            ?: if (prefs.restoreTabs && !prefs.noTrace) prefs.savedTabs else ""
        var restored = false
        if (raw.isNotEmpty()) {
            try {
                val obj = JSONObject(raw)
                val arr = obj.getJSONArray("tabs")
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    newTab(o.optString("u"), null, false).title = o.optString("t")
                }
                if (tabs.isNotEmpty()) {
                    selectTab(tabs[obj.optInt("cur", 0).coerceIn(0, tabs.size - 1)])
                    restored = true
                }
            } catch (e: Exception) {
                tabs.clear()
            }
        }
        if (!restored) newTab("")
    }

    private fun handleIntent(i: Intent?) {
        if (i == null || i.action != Intent.ACTION_VIEW) return
        val url = i.dataString ?: return
        if (!url.startsWith("http://") && !url.startsWith("https://")) return
        val cur = current
        if (cur != null && cur.isStart && tabs.size == 1) navigate(url) else newTab(url)
    }

    // ---------------------------------------------------------------- tabs

    fun newTab(url: String = "", parent: Tab? = null, select: Boolean = true): Tab {
        val t = Tab(nextId++, url)
        if (parent != null) t.parentId = parent.id
        val index = if (parent != null) tabs.indexOf(parent) + 1 else tabs.size
        tabs.add(index.coerceIn(0, tabs.size), t)
        if (select) selectTab(t) else updateChrome()
        return t
    }

    private fun selectTab(t: Tab) {
        current?.let { hideTab(it) }
        current = t
        t.lastUsed = SystemClock.elapsedRealtime()
        closeFind()
        if (addressBar.hasFocus()) main.requestFocus()
        if (t.isStart) {
            showStart()
        } else {
            showWeb(ensureWebView(t))
        }
        updateChrome()
        trimWebViews()
    }

    private fun switchTab(delta: Int) {
        val i = tabs.indexOf(current)
        val j = i + delta
        if (i < 0 || j < 0 || j >= tabs.size) return
        selectTab(tabs[j])
    }

    private fun hideTab(t: Tab) {
        t.webView?.let {
            it.onPause()
            content.removeView(it)
        }
    }

    private fun showStart() {
        startPage.visibility = View.VISIBLE
        refreshShortcuts()
    }

    private fun showWeb(wv: WebView) {
        startPage.visibility = View.GONE
        if (wv.parent == null) content.addView(wv, 0)
        wv.visibility = View.VISIBLE
        wv.onResume()
    }

    fun closeTab(t: Tab) {
        val index = tabs.indexOf(t)
        if (index < 0) return
        val wasCurrent = t === current
        discardWebView(t, keepState = false)
        tabs.removeAt(index)
        if (tabs.isEmpty()) {
            current = null
            newTab("")
            return
        }
        if (wasCurrent) {
            current = null
            val next = tabs.firstOrNull { it.id == t.parentId } ?: tabs[minOf(index, tabs.size - 1)]
            selectTab(next)
        } else {
            updateChrome()
        }
    }

    private fun closeAllTabs() {
        for (t in tabs.toList()) discardWebView(t, keepState = false)
        tabs.clear()
        current = null
        newTab("")
    }

    fun closeTabOf(window: WebView) {
        tabs.firstOrNull { it.webView === window }?.let { closeTab(it) }
    }

    /** Opens a pop-up window a page asked for (only after a tap, unless pop-ups are allowed). */
    fun createWindow(from: Tab, userGesture: Boolean, msg: Message): Boolean {
        if (!userGesture && prefs.blockPopups) {
            toast("Pop-up blocked")
            return false
        }
        val t = newTab("about:blank", from, true)
        val wv = t.webView ?: return false
        (msg.obj as WebView.WebViewTransport).webView = wv
        msg.sendToTarget()
        return true
    }

    // Keep the current tab plus two others alive; the rest are rebuilt from saved state when opened.
    private fun trimWebViews() {
        val background = tabs.filter { it.webView != null && it !== current }.sortedBy { it.lastUsed }
        val excess = background.size - MAX_BACKGROUND_WEBVIEWS
        for (i in 0 until excess) discardWebView(background[i], keepState = true)
    }

    private fun discardWebView(t: Tab, keepState: Boolean) {
        val wv = t.webView ?: return
        if (keepState && !t.isBlank) {
            val b = Bundle()
            wv.saveState(b)
            t.state = b
        } else {
            t.state = null
        }
        t.webView = null
        (wv.parent as? ViewGroup)?.removeView(wv)
        wv.stopLoading()
        wv.destroy()
    }

    fun onRenderGone(tab: Tab, view: WebView) {
        if (tab.webView !== view) return
        discardWebView(tab, keepState = false)
        if (tab === current) {
            toast("Page ran out of memory and was reloaded")
            selectTab(tab)
        }
    }

    // ---------------------------------------------------------------- WebView

    private fun computeUserAgents() {
        val def = WebSettings.getDefaultUserAgent(this)
        val major = Regex("Chrome/(\\d+)").find(def)?.groupValues?.get(1) ?: "120"
        // Reduced UA like current Chrome: no device model, no "wv" marker, so sites treat us as a normal browser.
        mobileUa = "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/$major.0.0.0 Mobile Safari/537.36"
        desktopUa = "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/$major.0.0.0 Safari/537.36"
    }

    fun headers(): Map<String, String> =
        if (prefs.sendDnt) mapOf("DNT" to "1", "Sec-GPC" to "1") else emptyMap()

    fun ensureWebView(t: Tab): WebView {
        t.webView?.let { return it }
        val wv = createWebView(t)
        t.webView = wv
        val st = t.state
        t.state = null
        if (st != null) {
            if (wv.restoreState(st) == null && !t.isBlank) wv.loadUrl(t.url, headers())
        } else if (!t.isBlank) {
            wv.loadUrl(t.url, headers())
        }
        return wv
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun createWebView(t: Tab): WebView {
        val wv = WebView(this)
        wv.layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        wv.setBackgroundColor(attrColor(R.attr.pBg))
        applySettings(wv)
        applySiteRules(wv, t.host)
        wv.webViewClient = PicoClient(this, t)
        wv.webChromeClient = PicoChrome(this, t)
        wv.setDownloadListener { url, ua, cd, mime, _ -> startDownload(url, ua, cd, mime) }
        wv.setOnLongClickListener { onLongPress(wv) }
        wv.setOnTouchListener { _, e -> onPageTouch(e) }
        wv.setFindListener { active, matches, _ ->
            if (t === current) findCount.text = if (matches == 0) "0/0" else "${active + 1}/$matches"
        }
        return wv
    }

    private fun applySettings(wv: WebView) {
        val s = wv.settings
        s.domStorageEnabled = true
        s.allowFileAccess = false
        s.allowContentAccess = false
        s.setSupportMultipleWindows(true)
        s.javaScriptCanOpenWindowsAutomatically = false
        s.mediaPlaybackRequiresUserGesture = true
        s.setSupportZoom(true)
        s.builtInZoomControls = true
        s.displayZoomControls = false
        s.useWideViewPort = true
        s.loadWithOverviewMode = true
        s.textZoom = prefs.textZoom
        s.blockNetworkImage = prefs.noImages
        s.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        CookieManager.getInstance().setAcceptThirdPartyCookies(wv, !prefs.blockThirdPartyCookies)
        applyDark(wv)
    }

    /** JavaScript and desktop mode depend on the site, so they're set per page load. */
    @SuppressLint("SetJavaScriptEnabled")
    fun applySiteRules(wv: WebView, host: String?) {
        val rule = if (host.isNullOrEmpty()) null else siteRules.find(host)
        val s = wv.settings
        s.javaScriptEnabled = prefs.javascript && rule?.jsOff != true
        s.userAgentString = if (prefs.desktopMode || rule?.desktop == true) desktopUa else mobileUa
    }

    @Suppress("DEPRECATION")
    private fun applyDark(wv: WebView) {
        if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
            WebSettingsCompat.setAlgorithmicDarkeningAllowed(wv.settings, appliedNight)
        } else if (WebViewFeature.isFeatureSupported(WebViewFeature.FORCE_DARK)) {
            WebSettingsCompat.setForceDark(
                wv.settings,
                if (appliedNight) WebSettingsCompat.FORCE_DARK_ON else WebSettingsCompat.FORCE_DARK_OFF
            )
        }
    }

    private fun applyAllSettings() {
        for (t in tabs) {
            val wv = t.webView ?: continue
            applySettings(wv)
            applySiteRules(wv, t.host)
        }
    }

    fun runUserScripts(view: WebView, host: String) {
        if (!prefs.javascript) return
        for (s in userScripts.forHost(host)) {
            view.evaluateJavascript("(function(){try{\n" + s.code + "\n}catch(e){}})();", null)
        }
    }

    /** With HTTPS-only on, plain http:// pages are opened as https:// instead. */
    fun upgradeHttp(t: Tab, url: String): String {
        if (!prefs.httpsOnly || !url.startsWith("http://", ignoreCase = true)) return url
        val host = Urls.hostOf(url)
        if (host.isEmpty() || Urls.isLocalHost(host) || host == t.allowHttpHost) return url
        val https = "https://" + url.substring(7)
        t.upgradedFrom = url
        t.upgradedTo = https
        return https
    }

    fun navigate(rawUrl: String) {
        val t = current ?: return
        val lower = rawUrl.lowercase()
        if (!lower.startsWith("http://") && !lower.startsWith("https://") && lower != "about:blank") return
        t.errorUrl = null
        t.upgradedFrom = null
        t.upgradedTo = null
        val url = upgradeHttp(t, rawUrl)
        val existing = t.webView
        t.url = url
        if (existing == null) {
            t.state = null
            showWeb(ensureWebView(t))
        } else {
            applySiteRules(existing, t.host)
            showWeb(existing)
            existing.loadUrl(url, headers())
        }
        updateChrome()
    }

    private fun hex(c: Int): String = String.format("#%06X", 0xFFFFFF and c)

    fun showErrorPage(tab: Tab, view: WebView, url: String, message: String) {
        tab.errorUrl = url
        tab.progress = 100
        var httpLink = ""
        val httpUrl = tab.upgradedFrom
        if (httpUrl != null && tab.upgradedTo == url) {
            // We upgraded this page to HTTPS and it failed: let the user choose the insecure version.
            tab.allowHttpHost = Urls.hostOf(httpUrl)
            httpLink = "<br><a class=\"alt\" href=\"${TextUtils.htmlEncode(httpUrl)}\">Open insecure HTTP version</a>"
        }
        val html = "<html><head><meta name=\"viewport\" content=\"width=device-width,initial-scale=1\"><style>" +
            "body{background:${hex(attrColor(R.attr.pBg))};color:${hex(attrColor(R.attr.pText))};" +
            "font-family:sans-serif;padding:36px 24px}h2{font-weight:500;margin:0 0 16px}" +
            "p{color:${hex(attrColor(R.attr.pSub))};word-break:break-all;margin:8px 0}" +
            "a{display:inline-block;margin-top:20px;padding:10px 26px;border-radius:22px;" +
            "background:${hex(attrColor(R.attr.pAccent))};color:#fff;text-decoration:none}" +
            "a.alt{background:transparent;color:${hex(attrColor(R.attr.pSub))};border:1px solid ${hex(attrColor(R.attr.pSub))}}" +
            "</style></head><body><h2>Can't open this page</h2><p>${TextUtils.htmlEncode(message)}</p>" +
            "<p>${TextUtils.htmlEncode(url)}</p><a href=\"${TextUtils.htmlEncode(url)}\">Retry</a>$httpLink</body></html>"
        view.loadDataWithBaseURL(url, html, "text/html", "utf-8", url)
    }

    fun askHttpAuth(handler: HttpAuthHandler, host: String, realm: String) {
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(24), dp(8), dp(24), 0)
        val user = EditText(this)
        user.hint = "Username"
        user.inputType = InputType.TYPE_CLASS_TEXT
        val pass = EditText(this)
        pass.hint = "Password"
        pass.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        box.addView(user)
        box.addView(pass)
        AlertDialog.Builder(this)
            .setTitle("Sign in to $host")
            .setMessage(realm)
            .setView(box)
            .setPositiveButton("Sign in") { _, _ -> handler.proceed(user.text.toString(), pass.text.toString()) }
            .setNegativeButton("Cancel") { _, _ -> handler.cancel() }
            .setOnCancelListener { handler.cancel() }
            .show()
    }

    fun openExternal(url: String) {
        val intent: Intent = try {
            if (url.startsWith("intent:")) {
                Intent.parseUri(url, Intent.URI_INTENT_SCHEME).apply {
                    addCategory(Intent.CATEGORY_BROWSABLE)
                    component = null
                    selector = null
                }
            } else {
                Intent(Intent.ACTION_VIEW, Uri.parse(url))
            }
        } catch (e: Exception) {
            return
        }
        val fallback = intent.getStringExtra("browser_fallback_url")
        AlertDialog.Builder(this)
            .setTitle("Open in another app?")
            .setMessage(url.take(160))
            .setPositiveButton("Open") { _, _ ->
                try {
                    startActivity(intent)
                } catch (e: Exception) {
                    if (fallback != null && fallback.startsWith("http")) navigate(fallback)
                    else toast("No app can open this link")
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    fun openFileChooser(cb: ValueCallback<Array<Uri>>, params: WebChromeClient.FileChooserParams): Boolean {
        filePathCallback?.onReceiveValue(null)
        filePathCallback = cb
        return try {
            startActivityForResult(params.createIntent(), REQ_FILE)
            true
        } catch (e: Exception) {
            filePathCallback = null
            false
        }
    }

    private fun startDownload(url: String, ua: String?, contentDisposition: String?, mime: String?) {
        if (!url.startsWith("http")) {
            toast("This kind of link can't be downloaded")
            return
        }
        val name = URLUtil.guessFileName(url, contentDisposition, mime)
        AlertDialog.Builder(this)
            .setTitle("Download file?")
            .setMessage(name)
            .setPositiveButton("Download") { _, _ ->
                try {
                    val req = DownloadManager.Request(Uri.parse(url))
                    if (!mime.isNullOrEmpty()) req.setMimeType(mime)
                    if (!ua.isNullOrEmpty()) req.addRequestHeader("User-Agent", ua)
                    CookieManager.getInstance().getCookie(url)?.let { req.addRequestHeader("Cookie", it) }
                    req.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    req.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name)
                    (getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(req)
                    toast("Downloading $name")
                } catch (e: Exception) {
                    toast("Download failed")
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun onLongPress(wv: WebView): Boolean {
        val result = wv.hitTestResult
        val extra = result.extra ?: return false
        when (result.type) {
            WebView.HitTestResult.SRC_ANCHOR_TYPE -> showLinkMenu(extra, null)
            WebView.HitTestResult.IMAGE_TYPE -> showLinkMenu(null, extra)
            WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE -> {
                val msg = Handler(Looper.getMainLooper()) { m ->
                    showLinkMenu(m.data.getString("url") ?: extra, extra)
                    true
                }.obtainMessage()
                wv.requestFocusNodeHref(msg)
            }
            else -> return false
        }
        return true
    }

    private fun showLinkMenu(link: String?, image: String?) {
        val options = ArrayList<LinkOption>()
        if (link != null) {
            options.add(LinkOption("Open in new tab") {
                newTab(link, current, false)
                toast("Opened in a new tab")
            })
            options.add(LinkOption("Copy link") { copyText(link) })
            options.add(LinkOption("Share link") { shareText(link) })
        }
        if (image != null) {
            options.add(LinkOption("Save image") { startDownload(image, mobileUa, null, null) })
            options.add(LinkOption("Open image in new tab") { newTab(image, current, false) })
        }
        AlertDialog.Builder(this)
            .setTitle((link ?: image ?: "").take(70))
            .setItems(options.map { it.label }.toTypedArray()) { _, which -> options[which].run() }
            .show()
    }

    private class LinkOption(val label: String, val run: () -> Unit)

    // ---------------------------------------------------------------- full screen (hide bars, double-tap to bring back)

    /**
     * Watches touches on the page while full-screen mode is on. A quick second tap close to the first
     * toggles the bars; that second tap is swallowed so it doesn't also zoom the page.
     */
    private fun onPageTouch(e: MotionEvent): Boolean {
        if (!fullscreenOn) return false
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val second = lastTapTime != 0L &&
                    e.eventTime - lastTapTime < ViewConfiguration.getDoubleTapTimeout() &&
                    Math.abs(e.x - lastTapX) < dp(60) && Math.abs(e.y - lastTapY) < dp(60)
                downTime = e.eventTime
                downX = e.x
                downY = e.y
                swallowing = second
                if (second) lastTapTime = 0L
                return second
            }
            MotionEvent.ACTION_UP -> {
                if (swallowing) {
                    swallowing = false
                    toggleBars()
                    return true
                }
                val slop = ViewConfiguration.get(this).scaledTouchSlop
                if (e.eventTime - downTime < 250 && Math.abs(e.x - downX) < slop && Math.abs(e.y - downY) < slop) {
                    lastTapTime = e.eventTime
                    lastTapX = e.x
                    lastTapY = e.y
                } else {
                    lastTapTime = 0L
                }
                return false
            }
            MotionEvent.ACTION_CANCEL -> {
                val was = swallowing
                swallowing = false
                return was
            }
            else -> return swallowing
        }
    }

    private fun toggleBars() {
        barsHidden = !barsHidden
        applyBars(true)
    }

    private fun toggleFullscreen() {
        prefs.fullscreen = !prefs.fullscreen
        fullscreenOn = prefs.fullscreen
        barsHidden = fullscreenOn
        if (fullscreenOn) toast("Double-tap the page to show or hide the bars")
        applyBars(true)
    }

    /** Bars stay visible on the start page, since the address bar is how you get anywhere from there. */
    private fun applyBars(force: Boolean = false) {
        val hide = fullscreenOn && barsHidden && current?.isStart != true
        if (!force && hide == barsAppliedHidden) return
        barsAppliedHidden = hide
        val vis = if (hide) View.GONE else View.VISIBLE
        topBar.visibility = vis
        progressWrap.visibility = vis
        bottomBar.visibility = vis
        bottomDivider.visibility = vis
        applyImmersive(hide)
    }

    @Suppress("DEPRECATION")
    private fun applyImmersive(on: Boolean) {
        if (customView != null) return
        val decor = window.decorView
        if (on) {
            if (!immersiveActive) {
                baseUiFlags = decor.systemUiVisibility
                immersiveActive = true
            }
            decor.systemUiVisibility = baseUiFlags or
                View.SYSTEM_UI_FLAG_FULLSCREEN or
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        } else if (immersiveActive) {
            immersiveActive = false
            decor.systemUiVisibility = baseUiFlags
        }
    }

    // ---------------------------------------------------------------- chrome (address bar, toolbar)

    private fun setupAddressBar() {
        addressBar.setAdapter(SuggestAdapter(this, store))
        addressBar.setOnItemClickListener { parent, _, position, _ ->
            val site = parent.getItemAtPosition(position) as Site
            submitAddress(site.url)
        }
        addressBar.setOnEditorActionListener { v, actionId, event ->
            val enter = event != null && event.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN
            if (actionId == EditorInfo.IME_ACTION_GO || actionId == EditorInfo.IME_ACTION_DONE || enter) {
                submitAddress(v.text.toString())
                true
            } else {
                false
            }
        }
        addressBar.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus) {
                val t = current
                if (t != null && !t.isBlank) addressBar.setText(t.url, false)
                addressBar.post { addressBar.selectAll() }
            } else {
                addressBar.dismissDropDown()
                hideKeyboard()
            }
            updateChrome()
        }
        btnReload.setOnClickListener {
            val t = current ?: return@setOnClickListener
            when {
                addressBar.hasFocus() -> addressBar.setText("")
                t.progress < 100 -> {
                    t.webView?.stopLoading()
                    t.progress = 100
                    onProgress(t)
                }
                else -> t.webView?.reload()
            }
        }
    }

    /** Swipe sideways on the (unfocused) address bar to move between tabs. */
    @SuppressLint("ClickableViewAccessibility")
    private fun setupTabSwipe() {
        var startX = 0f
        var startY = 0f
        var startTime = 0L
        addressBar.setOnTouchListener { _, e ->
            if (!addressBar.hasFocus()) {
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        startX = e.x
                        startY = e.y
                        startTime = e.eventTime
                    }
                    MotionEvent.ACTION_UP -> {
                        val dx = e.x - startX
                        val dy = e.y - startY
                        val quick = e.eventTime - startTime < 600
                        if (quick && Math.abs(dx) > dp(60) && Math.abs(dx) > Math.abs(dy) * 1.5f) {
                            switchTab(if (dx < 0) 1 else -1)
                        }
                    }
                }
            }
            false
        }
    }

    private fun setupToolbar() {
        btnBack.setOnClickListener { goBack(fromSystem = false) }
        btnForward.setOnClickListener {
            val wv = current?.webView
            if (wv != null && wv.canGoForward()) wv.goForward()
        }
        findViewById<View>(R.id.btnMenu).setOnClickListener { showMenu() }
        val tabsButton = findViewById<View>(R.id.btnTabs)
        tabsButton.setOnClickListener { showTabs() }
        tabsButton.setOnLongClickListener {
            showTabActions()
            true
        }
        findViewById<View>(R.id.btnHome).setOnClickListener { goHome() }
    }

    private fun setupPullToRefresh() {
        swipe.setColorSchemeColors(attrColor(R.attr.pAccent))
        swipe.setProgressBackgroundColorSchemeColor(attrColor(R.attr.pBar))
        // Only start a refresh when the page itself is scrolled to the very top.
        swipe.setOnChildScrollUpCallback { _, _ ->
            val wv = current?.webView
            wv == null || wv.canScrollVertically(-1)
        }
        swipe.setOnRefreshListener {
            swipe.isRefreshing = false // the thin progress bar shows the load; no extra spinner needed
            current?.webView?.reload()
        }
    }

    private fun setupFindBar() {
        findInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val q = s?.toString().orEmpty()
                val wv = current?.webView ?: return
                if (q.isEmpty()) {
                    wv.clearMatches()
                    findCount.text = ""
                } else {
                    wv.findAllAsync(q)
                }
            }
        })
        findInput.setOnEditorActionListener { _, _, _ ->
            current?.webView?.findNext(true)
            true
        }
        findViewById<View>(R.id.findNext).setOnClickListener { current?.webView?.findNext(true) }
        findViewById<View>(R.id.findPrev).setOnClickListener { current?.webView?.findNext(false) }
        findViewById<View>(R.id.findClose).setOnClickListener { closeFind() }
    }

    private fun submitAddress(text: String) {
        val url = Urls.resolve(text, prefs.searchEngine, prefs.customSearch)
        if (url.isEmpty()) return
        main.requestFocus()
        navigate(url)
    }

    private fun hideKeyboard() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(addressBar.windowToken, 0)
    }

    fun onTabChanged(t: Tab) {
        if (t === current) updateChrome()
    }

    fun onProgress(t: Tab) {
        if (t === current) updateProgress()
    }

    private fun updateProgress() {
        val t = current ?: return
        val loading = t.progress < 100
        progressBar.visibility = if (loading) View.VISIBLE else View.GONE
        progressBar.progress = t.progress
        refreshReloadIcon()
    }

    private fun refreshReloadIcon() {
        val t = current
        val editing = addressBar.hasFocus()
        val loading = t != null && t.progress < 100
        btnReload.visibility = if (t == null || (t.isStart && !editing)) View.GONE else View.VISIBLE
        btnReload.setImageResource(if (editing || loading) R.drawable.ic_close else R.drawable.ic_refresh)
    }

    private fun updateChrome() {
        val t = current ?: return
        val wv = t.webView
        if (!addressBar.hasFocus()) {
            addressBar.setText(if (t.isBlank) "" else Urls.displayHost(t.url), false)
        }
        siteIcon.setImageResource(
            when {
                t.isBlank -> R.drawable.ic_search
                t.url.startsWith("https://") -> R.drawable.ic_lock
                else -> R.drawable.ic_info
            }
        )
        val canBack = !t.isStart && ((wv?.canGoBack() == true) || tabs.any { it.id == t.parentId })
        btnBack.alpha = if (canBack) 1f else 0.35f
        btnForward.alpha = if (!t.isStart && wv?.canGoForward() == true) 1f else 0.35f
        tabCount.text = tabs.size.toString()
        swipe.isEnabled = pullEnabled && !t.isStart
        updateProgress()
        applyBars()
    }

    private fun goBack(fromSystem: Boolean) {
        val t = current ?: return
        val wv = t.webView
        if (!t.isStart && wv != null && wv.canGoBack()) {
            wv.goBack()
            return
        }
        if (tabs.any { it.id == t.parentId }) {
            closeTab(t)
            return
        }
        if (fromSystem) moveTaskToBack(true)
    }

    private fun goHome() {
        val t = current ?: return
        if (t.isStart) return
        discardWebView(t, keepState = false)
        t.url = ""
        t.title = ""
        t.progress = 100
        t.errorUrl = null
        closeFind()
        showStart()
        updateChrome()
    }

    // ---------------------------------------------------------------- start page

    private fun refreshShortcuts() {
        shortcuts.removeAllViews()
        val sub = attrColor(R.attr.pSub)
        for (site in store.bookmarks.take(16)) {
            val cell = LinearLayout(this)
            cell.orientation = LinearLayout.VERTICAL
            cell.gravity = Gravity.CENTER_HORIZONTAL
            cell.setPadding(0, dp(8), 0, dp(8))
            cell.background = selectableBg()

            val badge = TextView(this)
            badge.text = (site.title.firstOrNull { it.isLetterOrDigit() } ?: '?').uppercase()
            badge.gravity = Gravity.CENTER
            badge.textSize = 18f
            badge.setTextColor(Color.WHITE)
            badge.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(BADGE_COLORS[Math.floorMod(Urls.displayHost(site.url).hashCode(), BADGE_COLORS.size)])
            }
            cell.addView(badge, LinearLayout.LayoutParams(dp(48), dp(48)))

            val label = TextView(this)
            label.text = site.title
            label.textSize = 12f
            label.gravity = Gravity.CENTER
            label.maxLines = 1
            label.ellipsize = TextUtils.TruncateAt.END
            label.setTextColor(sub)
            label.setPadding(dp(4), dp(6), dp(4), 0)
            cell.addView(label, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

            cell.setOnClickListener { navigate(site.url) }
            cell.setOnLongClickListener {
                AlertDialog.Builder(this)
                    .setTitle(site.title)
                    .setMessage("Remove this shortcut?")
                    .setPositiveButton("Remove") { _, _ ->
                        store.removeBookmark(site.url)
                        refreshShortcuts()
                    }
                    .setNegativeButton("Cancel", null)
                    .show()
                true
            }
            val lp = GridLayout.LayoutParams(GridLayout.spec(GridLayout.UNDEFINED), GridLayout.spec(GridLayout.UNDEFINED, 1f))
            lp.width = 0
            shortcuts.addView(cell, lp)
        }
    }

    // ---------------------------------------------------------------- menu and sheets

    private fun showMenu() {
        val t = current
        val onPage = t != null && !t.isBlank
        val bookmarked = onPage && store.isBookmarked(t!!.url)
        val items = listOf(
            MenuEntry(R.drawable.ic_add, "New tab") { newTab() },
            MenuEntry(R.drawable.ic_bookmark, "Bookmarks") { showBookmarks() },
            MenuEntry(R.drawable.ic_history, "History") { showHistory() },
            MenuEntry(R.drawable.ic_download, "Downloads") { showDownloads() },
            MenuEntry(
                if (bookmarked) R.drawable.ic_star else R.drawable.ic_star_border,
                if (bookmarked) "Bookmarked" else "Bookmark",
                bookmarked
            ) { toggleBookmark() },
            MenuEntry(R.drawable.ic_moon, "Night mode", appliedNight) { toggleNight() },
            MenuEntry(R.drawable.ic_desktop, "Desktop", prefs.desktopMode) { toggleDesktop() },
            MenuEntry(R.drawable.ic_image, "No images", prefs.noImages) { toggleNoImages() },
            MenuEntry(R.drawable.ic_find, "Find") { openFind() },
            MenuEntry(R.drawable.ic_share, "Share") { shareCurrent() },
            MenuEntry(R.drawable.ic_reader, "Reader") { readerMode() },
            MenuEntry(R.drawable.ic_print, "Save PDF") { savePdf() },
            MenuEntry(R.drawable.ic_fullscreen, "Full screen", fullscreenOn) { toggleFullscreen() },
            MenuEntry(R.drawable.ic_tune, "Site settings") { showSiteSettings() },
            MenuEntry(R.drawable.ic_no_trace, "No trace", prefs.noTrace) { toggleNoTrace() },
            MenuEntry(R.drawable.ic_delete, "Clear data") { confirmClear() },
            MenuEntry(R.drawable.ic_close_all, "Close all") { confirmCloseAll() },
            MenuEntry(R.drawable.ic_settings, "Settings") { startActivity(Intent(this, SettingsActivity::class.java)) },
            MenuEntry(R.drawable.ic_exit, "Exit") { exitApp() }
        )
        MenuSheet(this, items).show()
    }

    private fun showTabs() {
        lateinit var sheet: ListSheet
        sheet = ListSheet(
            act = this,
            title = "Tabs",
            actionLabel = "+ New tab",
            onAction = {
                sheet.dismiss()
                newTab()
            },
            provider = {
                tabs.map { t ->
                    Row(
                        title = t.title.ifBlank { if (t.isStart) "New tab" else Urls.displayHost(t.url) },
                        sub = if (t.isStart) "Start page" else t.url,
                        tag = t,
                        active = t === current
                    )
                }
            },
            onClick = { row ->
                sheet.dismiss()
                selectTab(row.tag as Tab)
            },
            onRemove = { row -> closeTab(row.tag as Tab) }
        )
        sheet.show()
    }

    private fun showTabActions() {
        AlertDialog.Builder(this)
            .setItems(arrayOf("New tab", "Close this tab", "Close all tabs")) { _, which ->
                when (which) {
                    0 -> newTab()
                    1 -> current?.let { closeTab(it) }
                    else -> confirmCloseAll()
                }
            }
            .show()
    }

    private fun confirmCloseAll() {
        AlertDialog.Builder(this)
            .setTitle("Close all tabs?")
            .setPositiveButton("Close all") { _, _ -> closeAllTabs() }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showBookmarks() {
        lateinit var sheet: ListSheet
        sheet = ListSheet(
            act = this,
            title = "Bookmarks",
            provider = { store.bookmarks.map { Row(it.title.ifBlank { it.url }, it.url, it) } },
            onClick = { row ->
                sheet.dismiss()
                navigate((row.tag as Site).url)
            },
            onRemove = { row ->
                store.removeBookmark((row.tag as Site).url)
                if (current?.isStart == true) refreshShortcuts()
            },
            emptyText = "No bookmarks yet"
        )
        sheet.show()
    }

    private fun showHistory() {
        lateinit var sheet: ListSheet
        sheet = ListSheet(
            act = this,
            title = "History",
            actionLabel = "Clear",
            onAction = {
                store.clearHistory()
                sheet.refresh()
            },
            provider = { store.history.map { Row(it.title.ifBlank { it.url }, it.url, it) } },
            onClick = { row ->
                sheet.dismiss()
                navigate((row.tag as Site).url)
            },
            onRemove = null,
            emptyText = if (prefs.noTrace) "No-trace mode is on, so nothing is being saved" else "No history yet"
        )
        sheet.show()
    }

    // ---------------------------------------------------------------- downloads list

    private fun showDownloads() {
        val dm = getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        lateinit var sheet: ListSheet
        sheet = ListSheet(
            act = this,
            title = "Downloads",
            actionLabel = "Refresh",
            onAction = { sheet.refresh() },
            provider = { queryDownloads(dm) },
            onClick = { row -> openDownload(dm, row.tag as Long) },
            onRemove = { row -> confirmDeleteDownload(dm, row, sheet) },
            emptyText = "No downloads yet"
        )
        sheet.show()
    }

    private fun queryDownloads(dm: DownloadManager): List<Row> {
        val out = ArrayList<Row>()
        try {
            dm.query(DownloadManager.Query())?.use { c ->
                val iId = c.getColumnIndex(DownloadManager.COLUMN_ID)
                val iTitle = c.getColumnIndex(DownloadManager.COLUMN_TITLE)
                val iStatus = c.getColumnIndex(DownloadManager.COLUMN_STATUS)
                val iTotal = c.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
                val iDone = c.getColumnIndex(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
                while (c.moveToNext()) {
                    val total = c.getLong(iTotal)
                    val done = c.getLong(iDone)
                    val sub = when (c.getInt(iStatus)) {
                        DownloadManager.STATUS_SUCCESSFUL -> Formatter.formatShortFileSize(this, total)
                        DownloadManager.STATUS_FAILED -> "Failed"
                        DownloadManager.STATUS_PAUSED -> "Paused"
                        DownloadManager.STATUS_PENDING -> "Waiting…"
                        else -> if (total > 0) "Downloading ${done * 100 / total}%" else "Downloading…"
                    }
                    out.add(Row(c.getString(iTitle) ?: "Download", sub, c.getLong(iId)))
                }
            }
        } catch (e: Exception) {
            // Download manager unavailable: show an empty list.
        }
        return out
    }

    private fun openDownload(dm: DownloadManager, id: Long) {
        val uri = dm.getUriForDownloadedFile(id)
        if (uri == null) {
            toast("This file isn't available")
            return
        }
        val view = Intent(Intent.ACTION_VIEW)
        view.setDataAndType(uri, dm.getMimeTypeForDownloadedFile(id) ?: "*/*")
        view.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            startActivity(view)
        } catch (e: Exception) {
            toast("No app can open this file")
        }
    }

    private fun confirmDeleteDownload(dm: DownloadManager, row: Row, sheet: ListSheet) {
        AlertDialog.Builder(this)
            .setTitle("Delete download?")
            .setMessage(row.title)
            .setPositiveButton("Delete") { _, _ ->
                dm.remove(row.tag as Long)
                sheet.refresh()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    // ---------------------------------------------------------------- page tools

    private fun showSiteSettings() {
        val t = current
        if (t == null || t.isBlank || t.host.isEmpty()) {
            toast("Open a page first")
            return
        }
        val host = t.host
        val old = siteRules.find(host)
        val checked = booleanArrayOf(old?.adsAllowed == true, old?.jsOff == true, old?.desktop == true)
        AlertDialog.Builder(this)
            .setTitle(host)
            .setMultiChoiceItems(
                arrayOf("Allow ads and trackers", "Turn off JavaScript", "Always use desktop site"),
                checked
            ) { _, which, isChecked -> checked[which] = isChecked }
            .setPositiveButton("Save") { _, _ -> saveSiteRule(t, host, SiteRule(checked[0], checked[1], checked[2])) }
            .setNeutralButton("Reset") { _, _ -> saveSiteRule(t, host, SiteRule(false, false, false)) }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun saveSiteRule(t: Tab, host: String, rule: SiteRule) {
        siteRules.set(host, rule)
        val wv = t.webView ?: return
        applySiteRules(wv, host)
        wv.reload()
    }

    private fun savePdf() {
        val t = current
        val wv = t?.webView
        if (t == null || t.isBlank || wv == null) {
            toast("Open a page first")
            return
        }
        val name = t.title.ifBlank { t.host }.ifBlank { "page" }.replace(Regex("[^A-Za-z0-9 _-]"), "_").take(40)
        try {
            val pm = getSystemService(Context.PRINT_SERVICE) as PrintManager
            pm.print(name, wv.createPrintDocumentAdapter(name), PrintAttributes.Builder().build())
        } catch (e: Exception) {
            toast("Couldn't start printing")
        }
    }

    private fun readerMode() {
        val t = current
        val wv = t?.webView
        if (t == null || t.isBlank || wv == null) {
            toast("Open a page first")
            return
        }
        val js = READER_JS
            .replace("__BG__", hex(attrColor(R.attr.pBg)))
            .replace("__FG__", hex(attrColor(R.attr.pText)))
            .replace("__SUB__", hex(attrColor(R.attr.pSub)))
            .replace("__ACC__", hex(attrColor(R.attr.pAccent)))
        wv.evaluateJavascript(js) { result ->
            if (result != null && result.contains("ok")) toast("Reader view. Reload to leave it")
            else toast("Couldn't find an article on this page")
        }
    }

    private fun toggleBookmark() {
        val t = current
        if (t == null || t.isBlank) {
            toast("Open a page first")
            return
        }
        val added = store.toggleBookmark(t.title, t.url)
        toast(if (added) "Bookmarked" else "Bookmark removed")
    }

    private fun toggleNight() {
        prefs.theme = if (appliedNight) 1 else 2
        recreate() // theme is applied at start-up; tabs are restored from the saved session
    }

    private fun toggleDesktop() {
        prefs.desktopMode = !prefs.desktopMode
        applyAllSettings()
        current?.webView?.reload()
        toast(if (prefs.desktopMode) "Desktop mode on" else "Desktop mode off")
    }

    private fun toggleNoImages() {
        prefs.noImages = !prefs.noImages
        applyAllSettings()
        current?.webView?.reload()
        toast(if (prefs.noImages) "Images blocked" else "Images allowed")
    }

    private fun toggleNoTrace() {
        prefs.noTrace = !prefs.noTrace
        if (prefs.noTrace) {
            prefs.savedTabs = ""
            toast("No trace: history isn't saved and data is cleared on exit")
        } else {
            toast("No-trace mode off")
        }
    }

    private fun openFind() {
        val t = current
        if (t == null || t.isStart) {
            toast("Open a page first")
            return
        }
        findBar.visibility = View.VISIBLE
        findInput.requestFocus()
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.showSoftInput(findInput, InputMethodManager.SHOW_IMPLICIT)
    }

    private fun closeFind() {
        if (findBar.visibility != View.VISIBLE) return
        findBar.visibility = View.GONE
        findInput.setText("")
        findCount.text = ""
        current?.webView?.clearMatches()
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(findInput.windowToken, 0)
        main.requestFocus()
    }

    private fun shareCurrent() {
        val t = current
        if (t == null || t.isBlank) {
            toast("Open a page first")
            return
        }
        shareText(t.url)
    }

    private fun shareText(text: String) {
        val send = Intent(Intent.ACTION_SEND)
        send.type = "text/plain"
        send.putExtra(Intent.EXTRA_TEXT, text)
        startActivity(Intent.createChooser(send, "Share"))
    }

    private fun copyText(text: String) {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("link", text))
        toast("Copied")
    }

    private fun confirmClear() {
        AlertDialog.Builder(this)
            .setTitle("Clear browsing data?")
            .setMessage("Cookies, cache, site data and history will be deleted.")
            .setPositiveButton("Clear") { _, _ ->
                WebData.clearAll(this, tabs.mapNotNull { it.webView })
                toast("Data cleared")
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun exitApp() {
        if (prefs.clearOnExit || prefs.noTrace) WebData.clearAll(this, tabs.mapNotNull { it.webView })
        finishAndRemoveTask()
    }

    // ---------------------------------------------------------------- full-screen video

    @Suppress("DEPRECATION")
    fun showCustomView(view: View, callback: WebChromeClient.CustomViewCallback) {
        if (customView != null) {
            callback.onCustomViewHidden()
            return
        }
        customView = view
        customCallback = callback
        fullscreenHost.addView(view, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        fullscreenHost.visibility = View.VISIBLE
        savedUiFlags = window.decorView.systemUiVisibility
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_FULLSCREEN or
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
    }

    @Suppress("DEPRECATION")
    fun hideCustomView() {
        val v = customView ?: return
        fullscreenHost.removeView(v)
        fullscreenHost.visibility = View.GONE
        customView = null
        window.decorView.systemUiVisibility = savedUiFlags
        customCallback?.onCustomViewHidden()
        customCallback = null
    }

    // ---------------------------------------------------------------- helpers

    private fun toast(msg: String) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }

    companion object {
        private const val REQ_FILE = 1
        private const val MENU_SEARCH = 0x5EA
        private const val MAX_BACKGROUND_WEBVIEWS = 2
        private val BADGE_COLORS = intArrayOf(
            0xFF1E88E5.toInt(), 0xFF43A047.toInt(), 0xFFE53935.toInt(), 0xFF8E24AA.toInt(),
            0xFFF4511E.toInt(), 0xFF00897B.toInt(), 0xFF3949AB.toInt(), 0xFF6D4C41.toInt()
        )

        /** Finds the main article on a page and rebuilds it as clean, readable text. Returns 'ok' or 'fail'. */
        private val READER_JS = """
(function () {
  try {
    var ps = document.querySelectorAll('p');
    var map = new Map();
    for (var i = 0; i < ps.length; i++) {
      var t = (ps[i].innerText || '').trim();
      if (t.length < 40) continue;
      var p = ps[i].parentElement;
      if (p) map.set(p, (map.get(p) || 0) + t.length);
    }
    var best = null, bestLen = 0;
    map.forEach(function (v, k) { if (v > bestLen) { bestLen = v; best = k; } });
    var art = document.querySelector('article');
    if (art && (art.innerText || '').length > 400 && (!best || art.contains(best) || (art.innerText || '').length > bestLen)) best = art;
    if (!best || (bestLen < 200 && best !== art)) return 'fail';
    var out = document.createElement('div');
    var nodes = best.querySelectorAll('h1,h2,h3,h4,p,li,blockquote,pre,img');
    for (var j = 0; j < nodes.length; j++) {
      var n = nodes[j], tag = n.tagName.toLowerCase();
      if (tag === 'img') {
        var src = n.currentSrc || n.src;
        if (src && n.naturalWidth > 200) { var im = document.createElement('img'); im.src = src; out.appendChild(im); }
        continue;
      }
      if (tag === 'p' && n.parentElement && n.parentElement.closest('blockquote,li')) continue;
      var txt = (n.innerText || '').trim();
      if (!txt) continue;
      var e = document.createElement(tag === 'li' ? 'p' : tag);
      e.textContent = (tag === 'li' ? '• ' : '') + txt;
      out.appendChild(e);
    }
    if (!out.childNodes.length) return 'fail';
    var ttl = document.title;
    var h = document.createElement('h1');
    h.textContent = ttl;
    document.head.innerHTML = '<meta name="viewport" content="width=device-width,initial-scale=1"><style>' +
      'html,body{background:__BG__;color:__FG__}' +
      'body{margin:0 auto;padding:20px 18px 64px;max-width:720px;font:18px/1.7 sans-serif;word-wrap:break-word}' +
      'h1{font-size:1.55em;line-height:1.3;margin:.2em 0 .8em}h2,h3,h4{line-height:1.3;margin:1.4em 0 .5em}' +
      'p{margin:0 0 1em}img{max-width:100%;height:auto;border-radius:6px;margin:12px 0;display:block}' +
      'blockquote{margin:1em 0;padding-left:14px;border-left:3px solid __ACC__;color:__SUB__}' +
      'pre{white-space:pre-wrap;overflow-x:auto;font-size:14px}</style>';
    document.title = ttl;
    document.body.removeAttribute('class');
    document.body.removeAttribute('style');
    document.body.innerHTML = '';
    document.body.appendChild(h);
    document.body.appendChild(out);
    window.scrollTo(0, 0);
    return 'ok';
  } catch (err) { return 'fail'; }
})();
"""
    }
}
