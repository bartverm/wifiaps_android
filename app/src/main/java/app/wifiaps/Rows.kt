package app.wifiaps

/** The list as shown: plain BSSIDs, or in the grouped view one row per name with its BSSIDs under it. */
sealed class ListRow {
    abstract val key: String

    data class Bss(val ap: Ap, val name: String, val connected: Boolean, val child: Boolean = false) : ListRow() {
        override val key get() = (if (child) "c:" else "b:") + ap.bssid
    }

    data class Group(val name: String, val members: List<Bss>, val connected: Boolean) : ListRow() {
        override val key get() = "g:$name"
        val best: Ap get() = members.maxBy { it.ap.signal ?: -999 }.ap
        val seen: Long get() = members.maxOf { it.ap.seen }
    }
}

val SORTS = listOf("signal", "name", "channel")

private val BAND_ORDER = mapOf("2.4" to 0, "5" to 1, "6" to 2)

fun buildRows(
    aps: List<Ap>,
    names: Map<String, String>,
    link: Link?,
    filter: String,
    sort: String,
    grouped: Boolean,
    expanded: Set<String>,
): List<ListRow> {
    var items = aps.map { ListRow.Bss(it, names[it.bssid].orEmpty(), link?.bssid == it.bssid) }
    if (filter.isNotBlank()) {
        val f = filter.trim().lowercase()
        items = items.filter { r ->
            listOf(r.name, r.ap.ssid, r.ap.bssid, r.ap.vendor).any { f in it.lowercase() }
        }
    }
    val bySignal = compareByDescending<ListRow.Bss> { it.ap.signal ?: -999 }
    items = when (sort) {
        "name" -> items.sortedWith(
            compareBy<ListRow.Bss> { it.name.isEmpty() }.thenBy { it.name.lowercase() }.then(bySignal)
        )
        "channel" -> items.sortedWith(
            compareBy<ListRow.Bss> { BAND_ORDER[it.ap.band] ?: 9 }.thenBy { it.ap.chan }.then(bySignal)
        )
        else -> items.sortedWith(bySignal.thenBy { it.ap.bssid })
    }
    if (!grouped) return items
    val groups = LinkedHashMap<String, MutableList<ListRow.Bss>>()
    for (r in items) groups.getOrPut(r.name.ifEmpty { r.ap.bssid }) { mutableListOf() }.add(r)
    val rows = mutableListOf<ListRow>()
    for ((k, members) in groups) {
        if (members.size == 1) {
            rows += members[0]
            continue
        }
        rows += ListRow.Group(k, members, members.any { it.connected })
        if (k in expanded) rows += members.map { it.copy(child = true) }
    }
    return rows
}
