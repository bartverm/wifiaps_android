package app.wifiaps

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val GOOD = Color(0xFF43A047)
private val FAIR = Color(0xFFF9A825)
private val WEAK = Color(0xFFE53935)

fun levelColor(sig: Int?) = when (signalLevel(sig)) { 0 -> GOOD; 1 -> FAIR; else -> WEAK }

/** A dialog the screen is showing. */
private sealed class Dlg {
    data class NameBss(val row: ListRow.Bss) : Dlg()
    data class NameGroup(val group: ListRow.Group) : Dlg()
    data class Siblings(val bssid: String, val name: String, val cands: List<ListRow.Bss>) : Dlg()
    data class UnnameGroup(val group: ListRow.Group) : Dlg()
    data object Settings : Dlg()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    vm: MainViewModel,
    state: MonitorState,
    names: Map<String, String>,
    settings: Settings,
    onImport: () -> Unit,
    onExport: () -> Unit,
    snackbar: SnackbarHostState,
) {
    val scope = rememberCoroutineScope()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) { now = System.currentTimeMillis(); delay(1000) }
    }
    var filter by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    val expanded = remember { mutableStateListOf<String>() }
    var dlg by remember { mutableStateOf<Dlg?>(null) }
    var menu by remember { mutableStateOf(false) }
    fun say(msg: String) { scope.launch { snackbar.showSnackbar(msg) } }

    val rows = buildRows(state.aps, names, state.link, filter, settings.sort, settings.grouped, expanded.toSet())
    val staleMs = maxOf(30, 2 * vm.effectiveInterval) * 1000L

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("wifiaps") },
                actions = {
                    IconButton(onClick = { searching = !searching; if (!searching) filter = "" }) {
                        Icon(Icons.Default.Search, "Filter")
                    }
                    IconButton(onClick = { vm.rescan(); say("rescanning…") }) {
                        Icon(Icons.Default.Refresh, "Rescan")
                    }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "More") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text("Import names…") }, onClick = { menu = false; onImport() })
                            DropdownMenuItem(text = { Text("Export names…") }, onClick = { menu = false; onExport() })
                            DropdownMenuItem(text = { Text("Settings") }, onClick = { menu = false; dlg = Dlg.Settings })
                        }
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { pad ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            item(key = "link") { LinkCard(state.link, names) }
            item(key = "status") { StatusLine(state, rows.size, filter, vm.effectiveInterval, now) }
            if (searching) item(key = "filter") {
                OutlinedTextField(
                    value = filter, onValueChange = { filter = it },
                    placeholder = { Text("Name, SSID, BSSID or vendor") },
                    singleLine = true,
                    trailingIcon = {
                        if (filter.isNotEmpty()) IconButton(onClick = { filter = "" }) { Icon(Icons.Default.Clear, "Clear") }
                    },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                )
            }
            item(key = "chips") {
                Row(
                    Modifier.padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = settings.grouped,
                        onClick = { vm.updateSettings(settings.copy(grouped = !settings.grouped)) },
                        label = { Text("Grouped") },
                    )
                    FilterChip(
                        selected = false,
                        onClick = {
                            vm.updateSettings(settings.copy(sort = SORTS[(SORTS.indexOf(settings.sort) + 1) % SORTS.size]))
                        },
                        label = { Text("Sort: ${settings.sort}") },
                    )
                }
            }
            if (rows.isEmpty()) item(key = "empty") {
                Text(
                    if (filter.isNotBlank()) "Nothing matches the filter." else "No access points yet…",
                    Modifier.padding(24.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            items(rows, key = { it.key }) { row ->
                when (row) {
                    is ListRow.Bss -> BssRow(row, now, staleMs) { dlg = Dlg.NameBss(row) }
                    is ListRow.Group -> GroupRow(
                        row, row.name in expanded, now, staleMs,
                        onToggle = { if (row.name in expanded) expanded.remove(row.name) else expanded.add(row.name) },
                        onEdit = { dlg = Dlg.NameGroup(row) },
                    )
                }
                HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
    }

    val existing = names.values.toSortedSet(String.CASE_INSENSITIVE_ORDER).toList()
    when (val d = dlg) {
        null -> {}
        is Dlg.NameBss -> NameDialog(
            title = "Name ${d.row.ap.ssid.ifEmpty { "<hidden>" }}",
            subtitle = d.row.ap.bssid,
            initial = d.row.name,
            choices = existing,
            canRemove = d.row.name.isNotEmpty(),
            onDismiss = { dlg = null },
            onRemove = {
                dlg = null
                if (vm.removeName(listOf(d.row.ap.bssid))) say("name removed")
            },
            onSave = { new ->
                if (new.isEmpty()) {
                    dlg = null
                    if (vm.removeName(listOf(d.row.ap.bssid))) say("name removed")
                    return@NameDialog
                }
                val cands = state.aps
                    .filter { isSibling(d.row.ap.bssid, it.bssid) && names[it.bssid] != new }
                    .sortedBy { it.bssid }
                    .map { ListRow.Bss(it, names[it.bssid].orEmpty(), false) }
                if (cands.isEmpty()) {
                    dlg = null
                    if (vm.setName(listOf(d.row.ap.bssid), new)) say("named 1 BSSID “$new”")
                } else {
                    dlg = Dlg.Siblings(d.row.ap.bssid, new, cands)
                }
            },
        )
        is Dlg.NameGroup -> NameDialog(
            title = "Rename “${d.group.name}”",
            subtitle = "${d.group.members.size} BSSIDs",
            initial = d.group.name,
            choices = existing,
            canRemove = true,
            onDismiss = { dlg = null },
            onRemove = { dlg = Dlg.UnnameGroup(d.group) },
            onSave = { new ->
                dlg = null
                val bssids = d.group.members.map { it.ap.bssid }
                if (new.isEmpty()) {
                    if (vm.removeName(bssids)) say("name removed")
                } else if (vm.setName(bssids, new)) {
                    expanded.remove(d.group.name)
                    say("named ${bssids.size} BSSIDs “$new”")
                }
            },
        )
        is Dlg.Siblings -> SiblingDialog(d.bssid, d.name, d.cands) { picked ->
            dlg = null
            val targets = listOf(d.bssid) + picked
            if (vm.setName(targets, d.name)) say("named ${targets.size} BSSID${if (targets.size != 1) "s" else ""} “${d.name}”")
        }
        is Dlg.UnnameGroup -> AlertDialog(
            onDismissRequest = { dlg = null },
            title = { Text("Remove name?") },
            text = { Text("Remove “${d.group.name}” from ${d.group.members.size} BSSIDs?") },
            confirmButton = {
                TextButton(onClick = {
                    dlg = null
                    if (vm.removeName(d.group.members.map { it.ap.bssid })) {
                        say("removed name from ${d.group.members.size} BSSIDs")
                    }
                }) { Text("Remove") }
            },
            dismissButton = { TextButton(onClick = { dlg = null }) { Text("Cancel") } },
        )
        Dlg.Settings -> SettingsDialog(settings, state.throttle, onDismiss = { dlg = null }) {
            vm.updateSettings(it)
            dlg = null
        }
    }
}

@Composable
private fun LinkCard(link: Link?, names: Map<String, String>) {
    Card(
        Modifier.fillMaxWidth().padding(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Column(Modifier.padding(16.dp)) {
            if (link == null) {
                Text("Not connected", color = MaterialTheme.colorScheme.onSurfaceVariant)
                return@Column
            }
            val name = names[link.bssid]
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(link.ssid.ifEmpty { "<hidden>" }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "via " + (name ?: link.bssid),
                        color = if (name != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSecondaryContainer,
                        fontWeight = if (name != null) FontWeight.Bold else FontWeight.Normal,
                        fontFamily = if (name == null) FontFamily.Monospace else null,
                    )
                }
                Text(
                    "${link.rssi ?: "?"} dBm",
                    style = MaterialTheme.typography.headlineSmall,
                    color = levelColor(link.rssi),
                    fontWeight = FontWeight.Bold,
                )
            }
            Spacer(Modifier.size(8.dp))
            SignalBar(link.rssi, Modifier.fillMaxWidth(), height = 8.dp)
            Spacer(Modifier.size(6.dp))
            val (band, chan) = freqToChannel(link.freq)
            Text(
                "${band}G ch $chan" + (if (link.mbps > 0) "  ·  ${link.mbps} Mbit/s" else "") +
                    (if (name != null) "  ·  ${link.bssid}" else ""),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun StatusLine(state: MonitorState, nRows: Int, filter: String, interval: Int, now: Long) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 2.dp)) {
        val scan = if (state.lastScan == 0L) "waiting for first scan…"
        else "scan ${fmtAge((now - state.lastScan) / 1000.0)} ago"
        Text(
            "${state.aps.size} BSSIDs" + (if (filter.isNotBlank()) " ($nRows shown)" else "") +
                "  ·  $scan" + (if (state.scanning) " (scanning…)" else "") + "  ·  every ${interval}s",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (state.note.isNotEmpty()) {
            Text(state.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
    }
}

@Composable
private fun BssRow(row: ListRow.Bss, now: Long, staleMs: Long, onClick: () -> Unit) {
    val a = row.ap
    val age = (now - a.seen).coerceAtLeast(0)
    val title = when {
        row.child -> a.ssid.ifEmpty { "<hidden>" }
        row.name.isNotEmpty() -> row.name
        else -> a.ssid.ifEmpty { "<hidden>" }
    }
    val named = row.name.isNotEmpty() && !row.child
    RowFrame(
        onClick = onClick,
        indent = if (row.child) 28.dp else 0.dp,
        dim = age > staleMs,
        connected = row.connected,
        title = title,
        titleColor = if (named) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        line2 = buildString {
            if (named) append(a.ssid.ifEmpty { "<hidden>" }).append("  ·  ")
            append("${a.band}G ${a.chan}  ·  ${a.sec.ifEmpty { "?" }}  ·  ${fmtAge(age / 1000.0)}")
        },
        mono = a.bssid,
        line3 = a.vendor,
        signal = a.signal,
        hist = a.hist,
    )
}

@Composable
private fun GroupRow(
    g: ListRow.Group, open: Boolean, now: Long, staleMs: Long,
    onToggle: () -> Unit, onEdit: () -> Unit,
) {
    val b = g.best
    val age = (now - g.seen).coerceAtLeast(0)
    val ms = g.members.map { it.ap }
    RowFrame(
        onClick = onToggle,
        indent = 0.dp,
        dim = age > staleMs,
        connected = g.connected,
        title = "${g.name} (${ms.size})",
        titleColor = MaterialTheme.colorScheme.primary,
        leading = {
            Icon(
                if (open) Icons.Default.KeyboardArrowDown else Icons.Default.KeyboardArrowRight,
                if (open) "Collapse" else "Expand",
                Modifier.size(20.dp),
            )
        },
        trailing = {
            IconButton(onClick = onEdit) { Icon(Icons.Default.Edit, "Rename group", Modifier.size(20.dp)) }
        },
        line2 = ms.map { it.ssid.ifEmpty { "<hidden>" } }.toSortedSet().joinToString(", "),
        mono = null,
        line3 = ms.map { it.band }.toSortedSet().joinToString("/") + "G  ·  " +
            (ms.map { it.vendor }.filter { it.isNotEmpty() }.toSortedSet().joinToString(", ").ifEmpty { "—" }) +
            "  ·  ${fmtAge(age / 1000.0)}",
        signal = b.signal,
        hist = b.hist,
    )
}

@Composable
private fun RowFrame(
    onClick: () -> Unit,
    indent: Dp,
    dim: Boolean,
    connected: Boolean,
    title: String,
    titleColor: Color,
    line2: String,
    mono: String?,
    line3: String,
    signal: Int?,
    hist: List<Int>,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .alpha(if (dim) 0.45f else 1f)
            .padding(start = 12.dp + indent, end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) { leading(); Spacer(Modifier.width(4.dp)) }
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (connected) {
                    Text("● ", color = GOOD, fontSize = 12.sp)
                }
                Text(
                    title, color = titleColor, fontWeight = if (connected) FontWeight.Bold else FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            Text(line2, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            // BSSID (monospace) and the rest share the third line
            Text(
                buildAnnotatedString {
                    if (mono != null) withStyle(SpanStyle(fontFamily = FontFamily.Monospace)) { append(mono) }
                    if (mono != null && line3.isNotEmpty()) append("  ·  ")
                    append(line3)
                },
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End, modifier = Modifier.width(96.dp)) {
            Text(
                if (signal == null) "? dBm" else "$signal dBm",
                color = levelColor(signal), fontWeight = FontWeight.Bold,
            )
            SignalBar(signal, Modifier.width(96.dp), height = 6.dp)
            Spacer(Modifier.size(4.dp))
            Sparkline(hist, Modifier.width(96.dp), height = 18.dp)
        }
        if (trailing != null) trailing()
    }
}

@Composable
fun SignalBar(sig: Int?, modifier: Modifier, height: Dp) {
    val track = MaterialTheme.colorScheme.surfaceVariant
    val color = levelColor(sig)
    Canvas(modifier.heightIn(min = height, max = height)) {
        val r = CornerRadius(size.height / 2, size.height / 2)
        drawRoundRect(track, cornerRadius = r)
        val w = size.width * signalFraction(sig)
        if (w > 0) drawRoundRect(color, size = Size(w, size.height), cornerRadius = r)
    }
}

/** Signal history, newest on the right, like the desktop sparkline: -95 dBm empty, -30 full. */
@Composable
fun Sparkline(hist: List<Int>, modifier: Modifier, height: Dp, slots: Int = 24) {
    val color = MaterialTheme.colorScheme.tertiary
    Canvas(modifier.heightIn(min = height, max = height)) {
        val vals = hist.takeLast(slots)
        val slotW = size.width / slots
        val barW = slotW * 0.7f
        vals.forEachIndexed { i, v ->
            val frac = ((v + 95) / 65f).coerceIn(0.05f, 1f)
            val x = size.width - (vals.size - i) * slotW
            val h = size.height * frac
            drawRect(color, topLeft = Offset(x, size.height - h), size = Size(barW, h))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NameDialog(
    title: String,
    subtitle: String,
    initial: String,
    choices: List<String>,
    canRemove: Boolean,
    onDismiss: () -> Unit,
    onRemove: () -> Unit,
    onSave: (String) -> Unit,
) {
    var text by remember { mutableStateOf(initial) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val typed = text.trim()
    val matches = choices.filter { it != typed && (typed.isEmpty() || it.startsWith(typed, ignoreCase = true)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column {
                Text(subtitle, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.size(12.dp))
                OutlinedTextField(
                    value = text, onValueChange = { text = it },
                    label = { Text("Name") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { onSave(typed) }),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
                if (matches.isNotEmpty()) {
                    Spacer(Modifier.size(8.dp))
                    Text("Existing names", style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        matches.take(12).forEach { c ->
                            AssistChip(onClick = { text = c }, label = { Text(c) })
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(typed) }) { Text("Save") } },
        dismissButton = {
            Row {
                if (canRemove) TextButton(onClick = onRemove) { Text("Remove name", color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}

@Composable
private fun SiblingDialog(bssid: String, name: String, cands: List<ListRow.Bss>, onDone: (List<String>) -> Unit) {
    // Pre-tick only close siblings that have no name yet; the others may be a neighbouring AP of the same make.
    val ticks = remember { mutableStateListOf(*cands.map { it.name.isEmpty() && isCloseSibling(bssid, it.ap.bssid) }.toTypedArray()) }
    AlertDialog(
        onDismissRequest = { onDone(emptyList()) },
        title = { Text("Same device?") },
        text = {
            Column {
                Text("Also name these “$name”:", style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.size(8.dp))
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    items(cands.size) { i ->
                        val c = cands[i].ap
                        Row(
                            Modifier.fillMaxWidth().clickable { ticks[i] = !ticks[i] }.padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = ticks[i], onCheckedChange = { ticks[i] = it })
                            Column(Modifier.weight(1f)) {
                                Text(c.bssid, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                                Text(
                                    "${c.ssid.ifEmpty { "<hidden>" }}  ·  ${c.band}G ${c.chan}  ·  ${c.signal ?: "?"} dBm",
                                    style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                                if (cands[i].name.isNotEmpty()) {
                                    Text("now: ${cands[i].name}", style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }
                TextButton(onClick = {
                    val v = !ticks.all { it }
                    for (i in ticks.indices) ticks[i] = v
                }) { Text("All / none") }
            }
        },
        confirmButton = {
            TextButton(onClick = { onDone(cands.filterIndexed { i, _ -> ticks[i] }.map { it.ap.bssid }) }) { Text("Apply") }
        },
        dismissButton = { TextButton(onClick = { onDone(emptyList()) }) { Text("Skip") } },
    )
}

@Composable
private fun SettingsDialog(s: Settings, throttle: Boolean, onDismiss: () -> Unit, onSave: (Settings) -> Unit) {
    var interval by remember { mutableStateOf(s.intervalSec.toFloat()) }
    var keep by remember { mutableStateOf(s.keepSec.toFloat()) }
    var screenOn by remember { mutableStateOf(s.keepScreenOn) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Settings") },
        text = {
            Column {
                Text("Scan every ${interval.roundToInt()} s")
                Slider(value = interval, onValueChange = { interval = it }, valueRange = 5f..120f, steps = 22)
                if (throttle) {
                    Text(
                        "Android's Wi-Fi scan throttling is on: at most 4 scans per 2 minutes, so wifiaps scans every 30 s " +
                            "or slower. Turn it off in Developer options → Wi-Fi scan throttling.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error,
                    )
                } else {
                    Text("Every scan briefly leaves your channel.", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.size(12.dp))
                Text("Keep unseen APs for ${keep.roundToInt()} s")
                Slider(value = keep, onValueChange = { keep = it }, valueRange = 30f..600f, steps = 18)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Keep screen on", Modifier.weight(1f))
                    Switch(checked = screenOn, onCheckedChange = { screenOn = it })
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(s.copy(intervalSec = interval.roundToInt(), keepSec = keep.roundToInt(), keepScreenOn = screenOn))
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
