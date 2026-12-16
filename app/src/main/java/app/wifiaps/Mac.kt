package app.wifiaps

/** MAC, channel and security helpers, ported from the desktop wifiaps. Pure functions: unit-tested on the JVM. */

fun macBytes(mac: String): IntArray? {
    val parts = mac.split(":")
    if (parts.size != 6) return null
    return IntArray(6) { parts[it].toIntOrNull(16) ?: return null }
}

/** Locally administered MAC (bit 1 of the first byte), as APs use for their extra BSSIDs. */
fun isLocal(mac: String): Boolean = (mac.take(2).toIntOrNull(16) ?: 0) and 0x02 != 0

/**
 * Same device, other BSSID. APs derive extra (virtual) BSSIDs from their base MAC by setting the
 * locally-administered bit and often changing more bits of the first byte (74:.. -> 7a/7e/82:..),
 * and per band by changing one other byte (..:c7:.. -> ..:c8:..). Some change the fourth byte per SSID
 * and step the last byte by one per band (62:..:16:a1:bd -> 62:..:26:a1:be). So: the first byte may differ
 * freely if either MAC is locally administered; of the other five bytes at most one may differ, or the
 * fourth and the last, with the last one apart.
 */
fun isSibling(a: String, b: String): Boolean {
    if (a == b) return false
    val x = macBytes(a) ?: return false
    val y = macBytes(b) ?: return false
    if (x[0] != y[0] && (x[0] or y[0]) and 0x02 == 0) return false
    val diff = (1..5).filter { x[it] != y[it] }
    return diff.size <= 1 || (diff == listOf(3, 5) && kotlin.math.abs(x[5] - y[5]) == 1)
}

/**
 * A sibling whose last byte is equal or one apart. Neighbouring APs bought together often differ only a few
 * steps in the last byte, which isSibling can't tell from a sibling; these closer ones are pre-ticked in the
 * "Same device?" picker, the others are offered unticked.
 */
fun isCloseSibling(a: String, b: String): Boolean {
    if (!isSibling(a, b)) return false
    return kotlin.math.abs(macBytes(a)!![5] - macBytes(b)!![5]) <= 1
}

/** Band ("2.4", "5", "6" or "?") and channel number for a frequency in MHz. */
fun freqToChannel(freq: Int): Pair<String, Int> = when {
    freq == 2484 -> "2.4" to 14
    freq in 2412..2472 -> "2.4" to (freq - 2407) / 5
    freq in 5150..5895 -> "5" to (freq - 5000) / 5
    freq in 5925..7125 -> "6" to (freq - 5950) / 5
    else -> "?" to 0
}

/** Short security label from Android's ScanResult.capabilities, e.g. "[WPA2-PSK-CCMP][RSN-SAE-CCMP][ESS]". */
fun securityLabel(caps: String): String {
    val c = caps.uppercase()
    return when {
        "OWE" in c -> "OWE"
        "EAP" in c -> if ("SUITE_B" in c || "SUITE-B" in c) "WPA3-Ent" else "WPA2-Ent"
        "SAE" in c -> if ("PSK" in c) "WPA2/3" else "WPA3"
        "RSN" in c || "WPA2" in c -> "WPA2"
        "WPA" in c -> "WPA"
        "WEP" in c -> "WEP"
        else -> "Open"
    }
}

fun fmtAge(ageSec: Double): String = when {
    ageSec < 60 -> "${ageSec.toInt()}s"
    ageSec < 3600 -> "${(ageSec / 60).toInt()}m"
    else -> "${(ageSec / 3600).toInt()}h"
}

/** 0 good (> -60 dBm), 1 fair (> -75), 2 weak. */
fun signalLevel(sig: Int?): Int = when {
    sig == null -> 2
    sig > -60 -> 0
    sig > -75 -> 1
    else -> 2
}

/** Fraction 0..1 for the signal bar: -100 dBm is empty, -30 full. */
fun signalFraction(sig: Int?): Float = if (sig == null) 0f else ((sig + 100) / 70f).coerceIn(0f, 1f)
