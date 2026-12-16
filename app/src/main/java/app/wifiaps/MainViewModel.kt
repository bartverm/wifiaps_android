package app.wifiaps

import android.annotation.SuppressLint
import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.location.LocationManager
import android.net.wifi.WifiManager
import android.os.Build
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

const val HISTORY = 60  // signal samples kept per BSSID

data class Ap(
    val bssid: String,
    val ssid: String,
    val freq: Int,
    val band: String,
    val chan: Int,
    val sec: String,
    val signal: Int?,
    val seen: Long,          // wall clock ms of the newest sighting
    val hist: List<Int>,
    val vendor: String = "",
)

data class Link(val bssid: String, val ssid: String, val rssi: Int?, val freq: Int, val mbps: Int)

data class MonitorState(
    val aps: List<Ap> = emptyList(),
    val link: Link? = null,
    val lastScan: Long = 0L,
    val scanning: Boolean = false,
    val note: String = "",
    val throttle: Boolean = false,      // Android's scan throttling is on
)

private class MutAp(val bssid: String) {
    var ssid = ""
    var freq = 0
    var band = "?"
    var chan = 0
    var sec = ""
    var signal: Int? = null
    var seen = 0L
    var histT = 0L
    val hist = ArrayDeque<Int>()

    fun push(sig: Int, now: Long) {
        hist.addLast(sig)
        while (hist.size > HISTORY) hist.removeFirst()
        histT = now
    }

    fun freeze(vendor: String) = Ap(bssid, ssid, freq, band, chan, sec, signal, seen, hist.toList(), vendor)
}

@SuppressLint("MissingPermission")
@Suppress("DEPRECATION")
class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val wifi = app.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
    private val location = app.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private val namesStore = NamesStore(app)
    private val settingsStore = SettingsStore(app)
    private val oui = Oui(app)

    private val aps = HashMap<String, MutAp>()
    private var link: Link? = null
    private var lastScan = 0L
    private var scanning = false
    private var note = ""
    private val known = HashSet<String>()     // every BSSID seen or named, to find universal siblings for vendors
    private val vendors = HashMap<String, String>()

    private val _state = MutableStateFlow(MonitorState())
    val state: StateFlow<MonitorState> = _state
    private val _names = MutableStateFlow(namesStore.load())
    val names: StateFlow<Map<String, String>> = _names
    private val _settings = MutableStateFlow(settingsStore.load())
    val settings: StateFlow<Settings> = _settings

    private var jobs: List<Job> = emptyList()
    private var receiverOn = false
    private val wake = MutableStateFlow(0)

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            val updated = i.getBooleanExtra(WifiManager.EXTRA_RESULTS_UPDATED, false)
            if (updated) lastScan = System.currentTimeMillis()
            scanning = false
            ingestResults()
        }
    }

    init {
        viewModelScope.launch {
            withContext(Dispatchers.Default) { oui.warm() }
            vendors.clear()
            publish()
        }
    }

    val throttleOn: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && wifi.isScanThrottleEnabled

    /** Seconds between scans: the user's choice, but at least 30 while Android throttles to 4 scans per 2 minutes. */
    val effectiveInterval: Int
        get() = if (throttleOn) maxOf(_settings.value.intervalSec, 30) else _settings.value.intervalSec

    fun start() {
        if (jobs.isNotEmpty()) return
        if (!receiverOn) {
            ContextCompat.registerReceiver(
                getApplication(), receiver, IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION),
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
            receiverOn = true
        }
        ingestResults()     // whatever Android has cached, straight away
        jobs = listOf(
            viewModelScope.launch { scanLoop() },
            viewModelScope.launch { linkLoop() },
        )
    }

    fun stop() {
        jobs.forEach { it.cancel() }
        jobs = emptyList()
        if (receiverOn) {
            try { getApplication<Application>().unregisterReceiver(receiver) } catch (_: Exception) {}
            receiverOn = false
        }
    }

    override fun onCleared() = stop()

    fun rescan() { wake.value++ }

    private suspend fun scanLoop() {
        while (viewModelScope.isActive) {
            note = when {
                !wifi.isWifiEnabled && !wifi.isScanAlwaysAvailable -> "Wi-Fi is off"
                !location.isLocationEnabled -> "Location is off: Android hides scan results without it"
                else -> ""
            }
            val ok = try { wifi.startScan() } catch (_: Exception) { false }
            if (ok) {
                scanning = true
            } else {
                if (note.isEmpty()) note = "scan refused, showing cached results" +
                    if (throttleOn) " (scan throttling is on)" else ""
                ingestResults()
            }
            publish()
            val w = wake.value
            val until = SystemClock.elapsedRealtime() + effectiveInterval * 1000L
            while (SystemClock.elapsedRealtime() < until && wake.value == w) delay(200)
            if (scanning && SystemClock.elapsedRealtime() >= until) scanning = false
        }
    }

    private suspend fun linkLoop() {
        while (viewModelScope.isActive) {
            val info = try { wifi.connectionInfo } catch (_: Exception) { null }
            val now = System.currentTimeMillis()
            val bssid = info?.bssid?.lowercase()
            link = if (info == null || bssid == null || bssid == "02:00:00:00:00:00" || info.networkId == -1 && info.rssi <= -127) {
                null
            } else {
                val ssid = info.ssid.orEmpty().removeSurrounding("\"").let { if (it == "<unknown ssid>") "" else it }
                Link(bssid, ssid, info.rssi.takeIf { it > -127 }, info.frequency, info.linkSpeed)
            }
            link?.let { l ->
                if (l.rssi != null) {
                    // The cached scan entry of the associated AP can be minutes old, so the link is the live source for it.
                    val a = aps.getOrPut(l.bssid) { MutAp(l.bssid) }
                    val (band, chan) = freqToChannel(l.freq)
                    if (l.ssid.isNotEmpty()) a.ssid = l.ssid
                    a.freq = l.freq; a.band = band; a.chan = chan
                    a.signal = l.rssi
                    a.seen = now
                    if (now - a.histT >= effectiveInterval * 1000L) a.push(l.rssi, now)
                }
            }
            publish()
            delay(1000)
        }
    }

    private fun ingestResults() {
        val results = try { wifi.scanResults } catch (_: SecurityException) { return }
        val now = System.currentTimeMillis()
        val bootNow = SystemClock.elapsedRealtime()
        for (r in results) {
            val bssid = r.BSSID?.lowercase() ?: continue
            val seen = now - (bootNow - r.timestamp / 1000)
            val a = aps.getOrPut(bssid) { MutAp(bssid) }
            a.ssid = r.SSID.orEmpty()
            a.freq = r.frequency
            freqToChannel(r.frequency).let { a.band = it.first; a.chan = it.second }
            a.sec = securityLabel(r.capabilities.orEmpty())
            if (seen <= a.seen + 500) continue      // no newer sighting than we already have
            a.seen = seen
            a.signal = r.level
            a.push(r.level, now)
        }
        publish()
    }

    private fun publish() {
        val now = System.currentTimeMillis()
        val keep = maxOf(_settings.value.keepSec, effectiveInterval) * 1000L
        aps.values.removeAll { now - it.seen > keep }
        val k = HashSet(known).apply { addAll(_names.value.keys); addAll(aps.keys) }
        if (k != known) {
            known.clear(); known.addAll(k); vendors.clear()
        }
        val list = aps.values.map {
            it.freeze(if (oui.ready) vendors.getOrPut(it.bssid) { oui.vendor(it.bssid, known) } else "")
        }
        _state.value = MonitorState(list, link, lastScan, scanning, note, throttleOn)
    }

    // ------------------------------------------------------------ names

    fun setName(bssids: Collection<String>, name: String): Boolean = updateNames { m ->
        bssids.forEach { m[it] = name }
    }

    fun removeName(bssids: Collection<String>): Boolean = updateNames { m -> bssids.forEach { m.remove(it) } }

    private fun updateNames(change: (MutableMap<String, String>) -> Unit): Boolean {
        val m = _names.value.toMutableMap()
        change(m)
        return try {
            namesStore.save(m)
            _names.value = m
            viewModelScope.launch { publish() }
            true
        } catch (e: Exception) {
            false
        }
    }

    /** Merge a names.json from the desktop wifiaps; imported names win. Returns how many entries were read. */
    suspend fun importNames(text: String): Int {
        val imported = withContext(Dispatchers.Default) { NamesStore.parse(text) }
        if (!updateNames { it.putAll(imported) }) throw java.io.IOException("could not save names")
        return imported.size
    }

    fun exportNames(): String = NamesStore.toJson(_names.value)

    fun updateSettings(s: Settings) {
        _settings.value = s
        settingsStore.save(s)
        publish()
    }
}
