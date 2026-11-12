package app.pico.browser

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

/** One plain scrolling list of settings, built in code so there's no extra library or XML to maintain. */
class SettingsActivity : Activity() {

    private lateinit var prefs: Prefs
    private lateinit var scripts: UserScripts
    private lateinit var list: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        prefs = Prefs(this)
        scripts = UserScripts(prefs)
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
        action(
            "Custom search address",
            if (Urls.isValidCustom(prefs.customSearch)) prefs.customSearch else "Used when the search engine is set to Custom. Put %s where the search words go."
        ) { editCustomSearch() }
        choice("Theme", listOf("System default", "Light", "Dark"), prefs.theme) {
            prefs.theme = it
            recreate()
        }
        val sizes = listOf(80, 90, 100, 110, 120, 140)
        choice("Text size", sizes.map { "$it%" }, sizes.indexOf(prefs.textZoom).let { if (it < 0) 2 else it }) {
            prefs.textZoom = sizes[it]
        }

        section("Privacy")
        toggle("Block ads and trackers", "Blocks requests to known ad and tracking domains", prefs.adBlock) { prefs.adBlock = it }
        toggle("HTTPS-only mode", "Opens http:// links as https://, and asks before using plain HTTP", prefs.httpsOnly) { prefs.httpsOnly = it }
        toggle("Block third-party cookies", "Stops cross-site tracking cookies", prefs.blockThirdPartyCookies) { prefs.blockThirdPartyCookies = it }
        toggle("Send Do Not Track", "Also sends the Global Privacy Control signal", prefs.sendDnt) { prefs.sendDnt = it }
        toggle("Block pop-ups", "Only allow new windows you tap to open", prefs.blockPopups) { prefs.blockPopups = it }
        toggle("Clear data on exit", "Wipes cookies, cache and history when you tap Exit", prefs.clearOnExit) { prefs.clearOnExit = it }
        toggle("No-trace mode", "Don't save history or open tabs; clear everything on exit", prefs.noTrace) {
            prefs.noTrace = it
            if (it) prefs.savedTabs = ""
        }
        action("Clear browsing data now", "Cookies, cache, site data and history") {
            AlertDialog.Builder(this)
                .setTitle("Clear browsing data?")
                .setMessage("Cookies, cache, site data and history will be deleted.")
                .setPositiveButton("Clear") { _, _ ->
                    WebData.clearAll(this, emptyList())
                    toast("Data cleared")
                }
                .setNegativeButton("Cancel", null)
                .show()
        }

        section("Content")
        toggle("JavaScript", "Turning this off breaks many sites. You can also do it per site from the menu", prefs.javascript) { prefs.javascript = it }
        toggle("Block images", "Saves data and memory", prefs.noImages) { prefs.noImages = it }
        toggle("Desktop mode", "Ask sites for their desktop version", prefs.desktopMode) { prefs.desktopMode = it }
        toggle("Restore tabs on launch", "Reopen the tabs you had open last time", prefs.restoreTabs) { prefs.restoreTabs = it }

        section("Gestures and screen")
        toggle("Full screen", "Hide the bars. Double-tap the page to show or hide them", prefs.fullscreen) { prefs.fullscreen = it }
        toggle("Pull to refresh", "Drag down at the top of a page to reload it", prefs.pullToRefresh) { prefs.pullToRefresh = it }

        section("Tools")
        action("Userscripts", "${scripts.all().size} saved. Small scripts that run on sites you choose") { showScripts() }
        action("Export bookmarks and settings", "Save a backup file you can keep or move to another phone") { exportBackup() }
        action("Import bookmarks and settings", "Restore from a backup file") { importBackup() }

        section("About")
        action("Set as default browser", "Open links from other apps in Pico") {
            try {
                startActivity(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
            } catch (e: Exception) {
                Toast.makeText(this, "Open Android Settings > Apps > Default apps", Toast.LENGTH_LONG).show()
            }
        }
        info("Pico Browser 0.2.0", "Built on Android System WebView. Keep \"Android System WebView\" updated in the Play Store for security fixes.")
        info("Ad list", "Based on the AdAway hosts list (CC BY 3.0).")
    }

    // ------------------------------------------------------------ dialogs

    private fun editCustomSearch() {
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(24), dp(8), dp(24), 0)
        val input = EditText(this)
        input.hint = "https://example.com/search?q=%s"
        input.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        input.setText(prefs.customSearch)
        box.addView(input)
        AlertDialog.Builder(this)
            .setTitle("Custom search address")
            .setMessage("Use %s where the search words should go.")
            .setView(box)
            .setPositiveButton("Save") { _, _ ->
                val value = input.text.toString().trim()
                if (value.isEmpty() || Urls.isValidCustom(value)) {
                    prefs.customSearch = value
                    if (value.isNotEmpty()) prefs.searchEngine = Urls.customIndex
                    build()
                } else {
                    toast("The address must start with http(s):// and contain %s")
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showScripts() {
        lateinit var sheet: ListSheet
        sheet = ListSheet(
            act = this,
            title = "Userscripts",
            actionLabel = "+ Add",
            onAction = { editScript(-1) { sheet.refresh() } },
            provider = {
                scripts.all().mapIndexed { i, s ->
                    Row(s.name.ifBlank { "Untitled" }, if (s.match.isBlank()) "All sites" else s.match, i)
                }
            },
            onClick = { row -> editScript(row.tag as Int) { sheet.refresh() } },
            onRemove = { row ->
                val l = scripts.all().toMutableList()
                l.removeAt(row.tag as Int)
                scripts.save(l)
            },
            emptyText = "No scripts yet. A script runs after the page finishes loading, so make it safe to run more than once."
        )
        sheet.setOnDismissListener { build() }
        sheet.show()
    }

    /** index = -1 adds a new script. */
    private fun editScript(index: Int, done: () -> Unit) {
        val existing = scripts.all().getOrNull(index)
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(20), dp(8), dp(20), 0)

        val name = EditText(this)
        name.hint = "Name"
        name.inputType = InputType.TYPE_CLASS_TEXT
        name.setText(existing?.name ?: "")
        val match = EditText(this)
        match.hint = "Sites, e.g. youtube.com (empty = all sites)"
        match.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        match.setText(existing?.match ?: "")
        val code = EditText(this)
        code.hint = "JavaScript"
        code.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        code.minLines = 6
        code.gravity = Gravity.TOP
        code.typeface = Typeface.MONOSPACE
        code.textSize = 13f
        code.setText(existing?.code ?: "")
        box.addView(name)
        box.addView(match)
        box.addView(code)
        val scroll = ScrollView(this)
        scroll.addView(box)

        val builder = AlertDialog.Builder(this)
            .setTitle(if (existing == null) "New userscript" else "Edit userscript")
            .setView(scroll)
            .setPositiveButton("Save") { _, _ ->
                val s = UserScript(name.text.toString().trim(), match.text.toString().trim(), code.text.toString())
                val l = scripts.all().toMutableList()
                if (index >= 0 && index < l.size) l[index] = s else l.add(s)
                scripts.save(l)
                done()
            }
            .setNegativeButton("Cancel", null)
        if (existing != null) {
            builder.setNeutralButton("Delete") { _, _ ->
                val l = scripts.all().toMutableList()
                l.removeAt(index)
                scripts.save(l)
                done()
            }
        }
        builder.show()
    }

    // ------------------------------------------------------------ backup

    private fun exportBackup() {
        val i = Intent(Intent.ACTION_CREATE_DOCUMENT)
        i.addCategory(Intent.CATEGORY_OPENABLE)
        i.type = "application/json"
        i.putExtra(Intent.EXTRA_TITLE, "pico-backup.json")
        try {
            startActivityForResult(i, REQ_EXPORT)
        } catch (e: Exception) {
            toast("No file picker available")
        }
    }

    private fun importBackup() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT)
        i.addCategory(Intent.CATEGORY_OPENABLE)
        i.type = "*/*"
        try {
            startActivityForResult(i, REQ_IMPORT)
        } catch (e: Exception) {
            toast("No file picker available")
        }
    }

    @Suppress("OVERRIDE_DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data
        if (resultCode != RESULT_OK || uri == null) return
        try {
            if (requestCode == REQ_EXPORT) {
                contentResolver.openOutputStream(uri)?.use { it.write(Backup.export(this).toByteArray(Charsets.UTF_8)) }
                toast("Backup saved")
            } else if (requestCode == REQ_IMPORT) {
                val text = contentResolver.openInputStream(uri)?.use { it.bufferedReader().readText() } ?: ""
                if (Backup.import(this, text)) {
                    scripts.reload()
                    toast("Backup restored")
                    build()
                } else {
                    toast("That isn't a Pico backup file")
                }
            }
        } catch (e: Exception) {
            toast("Couldn't read or write that file")
        }
    }

    // ------------------------------------------------------------ row builders

    private fun toast(msg: String) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }

    private fun section(label: String) {
        val tv = TextView(this)
        tv.text = label
        tv.textSize = 13f
        tv.setTypeface(tv.typeface, Typeface.BOLD)
        tv.setTextColor(attrColor(R.attr.pAccent))
        tv.setPadding(dp(20), dp(22), dp(20), dp(6))
        list.addView(tv)
    }

    private fun addRow(title: String, summary: String?, trailing: View? = null, onClick: (() -> Unit)? = null) {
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
        if (!summary.isNullOrEmpty()) {
            val s = TextView(this)
            s.text = summary
            s.textSize = 13f
            s.setTextColor(attrColor(R.attr.pSub))
            s.setPadding(0, dp(2), 0, 0)
            col.addView(s)
        }
        row.addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        if (trailing != null) row.addView(trailing)
        list.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    private fun toggle(title: String, summary: String?, value: Boolean, onChange: (Boolean) -> Unit) {
        val sw = Switch(this)
        sw.isChecked = value
        sw.setOnCheckedChangeListener { _, checked -> onChange(checked) }
        addRow(title, summary, sw) { sw.toggle() }
    }

    private fun choice(title: String, labels: List<String>, selected: Int, onPick: (Int) -> Unit) {
        val index = selected.coerceIn(0, labels.size - 1)
        addRow(title, labels[index]) {
            AlertDialog.Builder(this)
                .setTitle(title)
                .setSingleChoiceItems(labels.toTypedArray(), index) { dialog, which ->
                    dialog.dismiss()
                    onPick(which)
                    build()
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
        private const val REQ_EXPORT = 11
        private const val REQ_IMPORT = 12
    }
}
