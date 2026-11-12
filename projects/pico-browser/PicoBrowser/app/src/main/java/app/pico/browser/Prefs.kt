package app.pico.browser

import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import org.json.JSONObject
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

/** All user settings, stored in one SharedPreferences file. */
class Prefs(context: Context) {
    private val sp: SharedPreferences =
        context.applicationContext.getSharedPreferences("pico_settings", Context.MODE_PRIVATE)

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
    var customSearch by strPref("customSearch", "")

    var adBlock by boolPref("adBlock", true)
    var blockThirdPartyCookies by boolPref("blockTpc", true)
    var sendDnt by boolPref("dnt", true)
    var blockPopups by boolPref("popups", true)
    var httpsOnly by boolPref("httpsOnly", true)
    var clearOnExit by boolPref("clearOnExit", false)

    var javascript by boolPref("js", true)
    var noImages by boolPref("noImages", false)
    var desktopMode by boolPref("desktop", false)
    var restoreTabs by boolPref("restoreTabs", true)
    var noTrace by boolPref("noTrace", false)
    var pullToRefresh by boolPref("pullRefresh", true)
    var fullscreen by boolPref("fullscreen", false)

    var savedTabs by strPref("tabs", "")
    var siteRulesJson by strPref("siteRules", "{}")
    var scriptsJson by strPref("scripts", "[]")

    fun isNight(ctx: Context): Boolean = when (theme) {
        1 -> false
        2 -> true
        else -> (ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
    }

    /** Settings that go into a backup file. Open tabs and history are deliberately left out. */
    fun exportSettings(): JSONObject {
        val o = JSONObject()
        for ((key, type) in SCHEMA) {
            if (!sp.contains(key)) continue
            when (type) {
                'b' -> o.put(key, sp.getBoolean(key, false))
                'i' -> o.put(key, sp.getInt(key, 0))
                else -> o.put(key, sp.getString(key, "") ?: "")
            }
        }
        return o
    }

    /** Only known keys with the right type are accepted, so a bad file can't break the app. */
    fun importSettings(o: JSONObject) {
        val e = sp.edit()
        for ((key, type) in SCHEMA) {
            if (!o.has(key)) continue
            try {
                when (type) {
                    'b' -> e.putBoolean(key, o.getBoolean(key))
                    'i' -> e.putInt(key, o.getInt(key))
                    else -> e.putString(key, o.getString(key))
                }
            } catch (ex: Exception) {
                // Skip values of the wrong type.
            }
        }
        e.apply()
    }

    companion object {
        val SCHEMA: Map<String, Char> = mapOf(
            "engine" to 'i', "theme" to 'i', "textZoom" to 'i', "customSearch" to 's',
            "adBlock" to 'b', "blockTpc" to 'b', "dnt" to 'b', "popups" to 'b', "httpsOnly" to 'b',
            "clearOnExit" to 'b', "js" to 'b', "noImages" to 'b', "desktop" to 'b', "restoreTabs" to 'b',
            "noTrace" to 'b', "pullRefresh" to 'b', "fullscreen" to 'b',
            "siteRules" to 's', "scripts" to 's'
        )
    }
}
