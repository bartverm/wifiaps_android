package app.wifiaps

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.util.zip.GZIPInputStream

/** Names: a JSON object BSSID -> name, same format as the desktop wifiaps' names.json. */
class NamesStore(context: Context) {
    private val file = File(context.filesDir, "names.json")

    fun load(): Map<String, String> = try {
        if (file.exists()) parse(file.readText()) else emptyMap()
    } catch (e: Exception) {
        emptyMap()
    }

    fun save(names: Map<String, String>) {
        val tmp = File(file.path + ".tmp")
        tmp.writeText(toJson(names))
        if (!tmp.renameTo(file)) throw java.io.IOException("cannot write ${file.path}")
    }

    companion object {
        /** Throws on anything that isn't a JSON object of strings. */
        fun parse(text: String): Map<String, String> {
            val o = JSONObject(text)
            val out = mutableMapOf<String, String>()
            for (k in o.keys()) {
                val v = o.optString(k, "")
                if (v.isNotEmpty()) out[k.lowercase()] = v
            }
            return out
        }

        fun toJson(names: Map<String, String>): String {
            val o = JSONObject()
            for ((k, v) in names.toSortedMap()) o.put(k, v)
            return o.toString(2) + "\n"
        }
    }
}

/** OUI -> short vendor name, from the bundled IEEE list (built by tools/make_oui.py). */
class Oui(context: Context) {
    private val map: Map<String, String> by lazy {
        val m = HashMap<String, String>(48_000)
        try {
            context.assets.open("oui.bin").use { raw ->
                GZIPInputStream(raw).bufferedReader().forEachLine { line ->
                    val tab = line.indexOf('\t')
                    if (tab == 6) m[line.substring(0, 6)] = line.substring(7)
                }
            }
        } catch (_: Exception) {
        }
        m
    }

    private fun lookup(mac: String) = map[mac.take(8).replace(":", "")]

    /**
     * Vendor of a MAC. A locally administered MAC has no registered OUI; APs derive those from their own MAC,
     * so take the vendor of a universal sibling among the known BSSIDs, if there is one.
     */
    fun vendor(mac: String, known: Collection<String>): String {
        if (!isLocal(mac)) return lookup(mac) ?: ""
        for (k in known) {
            if (!isLocal(k) && isSibling(mac, k)) lookup(k)?.let { return it }
        }
        return ""
    }

    @Volatile var ready = false
        private set

    fun warm() { map.size; ready = true }
}

data class Settings(
    val intervalSec: Int = 10,
    val keepSec: Int = 120,
    val keepScreenOn: Boolean = false,
    val grouped: Boolean = false,
    val sort: String = "signal",
)

class SettingsStore(context: Context) {
    private val p = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun load() = Settings(
        intervalSec = p.getInt("interval", 10),
        keepSec = p.getInt("keep", 120),
        keepScreenOn = p.getBoolean("keepScreenOn", false),
        grouped = p.getBoolean("grouped", false),
        sort = p.getString("sort", "signal") ?: "signal",
    )

    fun save(s: Settings) = p.edit()
        .putInt("interval", s.intervalSec)
        .putInt("keep", s.keepSec)
        .putBoolean("keepScreenOn", s.keepScreenOn)
        .putBoolean("grouped", s.grouped)
        .putString("sort", s.sort)
        .apply()
}
