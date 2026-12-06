package app.pico.browser

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

/** One plain scrolling list of settings, built in code so there's no extra library or XML to maintain. */
class SettingsActivity : Activity() {

    private lateinit var prefs: Prefs
    private lateinit var list: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        prefs = Prefs(this)
        setTheme(if (prefs.isNight(this)) R.style.Theme_Pico_Dark else R.style.Theme_Pico)
        super.onCreate(savedInstanceState)

        val page = LinearLayout(this)
        page.orientation = LinearLayout.VERTICAL
        page.setBackgroundColor(attrColor(R.attr.pBg))

        val bar = LinearLayout(this)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.setBackgroundColor(attrColor(R.attr.pBar))
        val back = ImageView(this)
        back.setImageResource(R.drawable.ic_back)
        back.setPadding(dp(14), dp(14), dp(14), dp(14))
        back.background = selectableBg()
        back.setOnClickListener { finish() }
        bar.addView(back, LinearLayout.LayoutParams(dp(52), dp(52)))
        val title = TextView(this)
        title.text = "Settings"
        title.textSize = 18f
        title.setTextColor(attrColor(R.attr.pText))
        title.setTypeface(title.typeface, Typeface.BOLD)
        bar.addView(title)
        page.addView(bar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52)))

        list = LinearLayout(this)
        list.orientation = LinearLayout.VERTICAL
        list.setPadding(0, 0, 0, dp(24))
        val scroll = ScrollView(this)
        scroll.addView(list)
        page.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        setContentView(page)
        build()
    }

    private fun build() {
        list.removeAllViews()

        section("General")
        choice("Search engine", Urls.engineNames, prefs.searchEngine) { prefs.searchEngine = it }
        choice("Theme", listOf("System default", "Light", "Dark"), prefs.theme) {
            prefs.theme = it
            recreate()
        }
        val sizes = listOf(80, 90, 100, 110, 120, 140)
        choice("Text size", sizes.map { "$it%" }, sizes.indexOf(prefs.textZoom).let { if (it < 0) 2 else it }) {
            prefs.textZoom = sizes[it]
        }
        toggle("Address bar at bottom", "Move the address bar above the bottom toolbar", prefs.bottomAddressBar) {
            prefs.bottomAddressBar = it
        }

        section("Privacy")
        toggle("Block ads and trackers", "Blocks requests to known ad and tracking domains", prefs.adBlock) { prefs.adBlock = it }
        toggle("Block third-party cookies", "Stops cross-site tracking cookies", prefs.blockThirdPartyCookies) { prefs.blockThirdPartyCookies = it }
        toggle("Send Do Not Track", "Also sends the Global Privacy Control signal", prefs.sendDnt) { prefs.sendDnt = it }
        toggle("Block pop-ups", "Only allow new windows you tap to open", prefs.blockPopups) { prefs.blockPopups = it }
        toggle("Clear data on exit", "Wipes cookies, cache and history when you exit", prefs.clearOnExit) {
            prefs.clearOnExit = it
            if (!it) prefs.pendingWipe = false
        }
        action("Clear browsing data now", "Cookies, cache, site data and history") {
            AlertDialog.Builder(this)
                .setTitle("Clear browsing data?")
                .setMessage("Cookies, cache, site data and history will be deleted.")
                .setPositiveButton("Clear") { _, _ ->
                    WebData.clearAll(this, emptyList())
                    prefs.pendingClearWebViews = true
                    Toast.makeText(this, "Data cleared", Toast.LENGTH_SHORT).show()
                }
                .setNegativeButton("Cancel", null)
                .show()
        }

        section("Content")
        toggle("JavaScript", "Turning this off breaks many sites", prefs.javascript) { prefs.javascript = it }
        toggle("Block images", "Saves data and memory", prefs.noImages) { prefs.noImages = it }
        toggle("Desktop mode", "Ask sites for their desktop version", prefs.desktopMode) { prefs.desktopMode = it }
        toggle("Restore tabs on launch", "Reopen normal tabs you had open last time", prefs.restoreTabs) { prefs.restoreTabs = it }

        section("Bookmarks")
        action("Export bookmarks", "Save bookmarks to a JSON file") { exportBookmarks() }
        action("Import bookmarks", "Restore bookmarks from a JSON file") { importBookmarks() }

        section("About")
        action("Set as default browser", "Open links from other apps in Pico") {
            try {
                startActivity(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
            } catch (_: Exception) {
                Toast.makeText(this, "Open Android Settings > Apps > Default apps", Toast.LENGTH_LONG).show()
            }
        }
        val versionName = try {
            if (Build.VERSION.SDK_INT >= 33) {
                packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0)).versionName
            } else {
                @Suppress("DEPRECATION")
                packageManager.getPackageInfo(packageName, 0).versionName
            } ?: ""
        } catch (_: Exception) {
            ""
        }
        info("Pico Browser $versionName".trim(), "Built on Android System WebView. Keep \"Android System WebView\" updated in the Play Store for security fixes.")
        info("Ad list", "Based on the AdAway hosts list (CC BY 3.0).")
    }

    private fun exportBookmarks() {
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/json"
            putExtra(Intent.EXTRA_TITLE, "pico-bookmarks.json")
        }
        try {
            @Suppress("DEPRECATION")
            startActivityForResult(intent, REQ_EXPORT)
        } catch (_: Exception) {
            Toast.makeText(this, "No file picker available", Toast.LENGTH_SHORT).show()
        }
    }

    private fun importBookmarks() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
        }
        try {
            @Suppress("DEPRECATION")
            startActivityForResult(intent, REQ_IMPORT)
        } catch (_: Exception) {
            Toast.makeText(this, "No file picker available", Toast.LENGTH_SHORT).show()
        }
    }

    @Suppress("OVERRIDE_DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (resultCode != RESULT_OK || data?.data == null) {
            super.onActivityResult(requestCode, resultCode, data)
            return
        }
        val uri = data.data!!
        when (requestCode) {
            REQ_EXPORT -> {
                try {
                    val json = Store.get(this).exportBookmarksJson()
                    contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                        ?: throw IllegalStateException("OutputStream unavailable")
                    Toast.makeText(this, "Bookmarks exported", Toast.LENGTH_SHORT).show()
                } catch (_: Exception) {
                    Toast.makeText(this, "Export failed", Toast.LENGTH_SHORT).show()
                }
            }
            REQ_IMPORT -> {
                try {
                    val raw = contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                        ?: throw IllegalStateException("InputStream unavailable")
                    val count = Store.get(this).importBookmarksJson(raw)
                    val msg = if (count == 0) "No new bookmarks found" else "Imported $count bookmark" + if (count == 1) "" else "s"
                    Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
                } catch (_: Exception) {
                    Toast.makeText(this, "Invalid bookmarks file", Toast.LENGTH_SHORT).show()
                }
            }
            else -> super.onActivityResult(requestCode, resultCode, data)
        }
    }

    // ------------------------------------------------------------ row builders

    private fun section(label: String) {
        val tv = TextView(this)
        tv.text = label
        tv.textSize = 13f
        tv.setTypeface(tv.typeface, Typeface.BOLD)
        tv.setTextColor(attrColor(R.attr.pAccent))
        tv.setPadding(dp(20), dp(22), dp(20), dp(6))
        list.addView(tv)
    }

    private fun addRow(
        title: String,
        summary: String?,
        trailing: View? = null,
        onClick: (() -> Unit)? = null
    ): TextView? {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(dp(20), dp(13), dp(20), dp(13))
        if (onClick != null) {
            row.background = selectableBg()
            row.setOnClickListener { onClick() }
        }
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        val t = TextView(this)
        t.text = title
        t.textSize = 16f
        t.setTextColor(attrColor(R.attr.pText))
        col.addView(t)
        var summaryView: TextView? = null
        if (!summary.isNullOrEmpty()) {
            val s = TextView(this)
            s.text = summary
            s.textSize = 13f
            s.setTextColor(attrColor(R.attr.pSub))
            s.setPadding(0, dp(2), 0, 0)
            col.addView(s)
            summaryView = s
        }
        row.addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        if (trailing != null) row.addView(trailing)
        list.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        return summaryView
    }

    private fun toggle(title: String, summary: String?, value: Boolean, onChange: (Boolean) -> Unit) {
        val sw = Switch(this)
        sw.isChecked = value
        sw.setOnCheckedChangeListener { _, checked -> onChange(checked) }
        addRow(title, summary, sw) { sw.toggle() }
    }

    private fun choice(title: String, labels: List<String>, selected: Int, onPick: (Int) -> Unit) {
        var current = selected.coerceIn(0, labels.size - 1)
        var summaryView: TextView? = null
        summaryView = addRow(title, labels[current]) {
            AlertDialog.Builder(this)
                .setTitle(title)
                .setSingleChoiceItems(labels.toTypedArray(), current) { dialog, which ->
                    dialog.dismiss()
                    current = which
                    summaryView?.text = labels[which]
                    onPick(which)
                }
                .show()
        }
    }

    private fun action(title: String, summary: String?, onClick: () -> Unit) {
        addRow(title, summary, null, onClick)
    }

    private fun info(title: String, summary: String) {
        addRow(title, summary)
    }

    companion object {
        private const val REQ_EXPORT = 10
        private const val REQ_IMPORT = 11
    }
}
