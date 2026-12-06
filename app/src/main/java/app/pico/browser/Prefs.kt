package app.pico.browser

import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

/** All user settings, stored in one SharedPreferences file. */
class Prefs(context: Context) {
    private val sp: SharedPreferences =
        context.applicationContext.getSharedPreferences("pico_settings", Context.MODE_PRIVATE)

    @Volatile
    private var whitelistCache: Set<String> = loadWhitelist()

    private fun boolPref(key: String, def: Boolean): ReadWriteProperty<Any?, Boolean> =
        object : ReadWriteProperty<Any?, Boolean> {
            override fun getValue(thisRef: Any?, property: KProperty<*>): Boolean = sp.getBoolean(key, def)
            override fun setValue(thisRef: Any?, property: KProperty<*>, value: Boolean) {
                sp.edit().putBoolean(key, value).apply()
            }
        }

    private fun intPref(key: String, def: Int): ReadWriteProperty<Any?, Int> =
        object : ReadWriteProperty<Any?, Int> {
            override fun getValue(thisRef: Any?, property: KProperty<*>): Int = sp.getInt(key, def)
            override fun setValue(thisRef: Any?, property: KProperty<*>, value: Int) {
                sp.edit().putInt(key, value).apply()
            }
        }

    private fun strPref(key: String, def: String): ReadWriteProperty<Any?, String> =
        object : ReadWriteProperty<Any?, String> {
            override fun getValue(thisRef: Any?, property: KProperty<*>): String = sp.getString(key, def) ?: def
            override fun setValue(thisRef: Any?, property: KProperty<*>, value: String) {
                sp.edit().putString(key, value).apply()
            }
        }

    var searchEngine by intPref("engine", 0)
    var theme by intPref("theme", 0) // 0 = follow system, 1 = light, 2 = dark
    var textZoom by intPref("textZoom", 100)
    var bottomAddressBar by boolPref("bottomBar", false)

    var adBlock by boolPref("adBlock", true)
    var blockThirdPartyCookies by boolPref("blockTpc", true)
    var sendDnt by boolPref("dnt", true)
    var blockPopups by boolPref("popups", true)
    var clearOnExit by boolPref("clearOnExit", false)

    var javascript by boolPref("js", true)
    var noImages by boolPref("noImages", false)
    var desktopMode by boolPref("desktop", false)
    var restoreTabs by boolPref("restoreTabs", true)

    var savedTabs by strPref("tabs", "")
    var pendingWipe by boolPref("pendingWipe", false)
    var pendingClearWebViews by boolPref("pendingClearWebViews", false)

    private fun loadWhitelist(): Set<String> =
        sp.getStringSet(KEY_ADBLOCK_ALLOW, null)?.toSet() ?: emptySet()

    fun isAdBlockPaused(host: String?): Boolean {
        if (host.isNullOrEmpty()) return false
        return whitelistCache.contains(host.lowercase())
    }

    /** Sets whether AdBlock is paused for [host]. */
    fun setAdBlockPaused(host: String, paused: Boolean) {
        val h = host.lowercase()
        val updated = HashSet(whitelistCache)
        if (paused) updated.add(h) else updated.remove(h)
        whitelistCache = updated.toSet()
        sp.edit().putStringSet(KEY_ADBLOCK_ALLOW, updated).apply()
    }

    fun isNight(ctx: Context): Boolean = when (theme) {
        1 -> false
        2 -> true
        else -> (ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
    }

    companion object {
        private const val KEY_ADBLOCK_ALLOW = "adblock_allow"
    }
}
