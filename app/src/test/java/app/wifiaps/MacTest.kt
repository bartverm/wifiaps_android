package app.wifiaps

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MacTest {
    @Test fun localBitInFirstByte() {
        assertTrue(isLocal("7a:11:22:33:44:55"))
        assertFalse(isLocal("74:11:22:33:44:55"))
    }

    @Test fun firstByteMayDifferWhenLocal() {
        assertTrue(isSibling("74:ac:b9:c7:10:20", "7a:ac:b9:c7:10:20"))
        assertTrue(isSibling("74:ac:b9:c7:10:20", "82:ac:b9:c7:10:20"))
        // both universal: first byte must match
        assertFalse(isSibling("74:ac:b9:c7:10:20", "70:ac:b9:c7:10:20"))
    }

    @Test fun oneOtherByteMayDiffer() {
        assertTrue(isSibling("74:ac:b9:c7:10:20", "74:ac:b9:c8:10:20"))
        assertFalse(isSibling("74:ac:b9:c7:10:20", "74:ac:b9:c8:11:20"))
    }

    @Test fun fourthAndLastWithLastOneApart() {
        assertTrue(isSibling("62:00:00:16:a1:bd", "62:00:00:26:a1:be"))
        assertFalse(isSibling("62:00:00:16:a1:bd", "62:00:00:26:a1:bf"))
    }

    @Test fun notItself() {
        assertFalse(isSibling("74:ac:b9:c7:10:20", "74:ac:b9:c7:10:20"))
        assertFalse(isSibling("garbage", "74:ac:b9:c7:10:20"))
    }

    @Test fun closeSiblingIsLastByteWithinOne() {
        assertTrue(isCloseSibling("74:ac:b9:c7:10:20", "74:ac:b9:c7:10:21"))
        assertTrue(isCloseSibling("74:ac:b9:c7:10:20", "7a:ac:b9:c7:10:20"))
        assertTrue(isSibling("74:ac:b9:c7:10:20", "74:ac:b9:c7:10:24"))
        assertFalse(isCloseSibling("74:ac:b9:c7:10:20", "74:ac:b9:c7:10:24"))
    }

    @Test fun channels() {
        assertEquals("2.4" to 1, freqToChannel(2412))
        assertEquals("2.4" to 14, freqToChannel(2484))
        assertEquals("5" to 36, freqToChannel(5180))
        assertEquals("6" to 1, freqToChannel(5955))
        assertEquals("?" to 0, freqToChannel(60480))
    }

    @Test fun security() {
        assertEquals("WPA2", securityLabel("[WPA2-PSK-CCMP][RSN-PSK-CCMP][ESS]"))
        assertEquals("WPA2/3", securityLabel("[RSN-PSK+SAE-CCMP][ESS]"))
        assertEquals("WPA3", securityLabel("[RSN-SAE-CCMP][ESS]"))
        assertEquals("WPA2-Ent", securityLabel("[WPA2-EAP/SHA1-CCMP][RSN-EAP/SHA1-CCMP][ESS]"))
        assertEquals("OWE", securityLabel("[RSN-OWE-CCMP][ESS]"))
        assertEquals("WPA", securityLabel("[WPA-PSK-TKIP][ESS]"))
        assertEquals("WEP", securityLabel("[WEP][ESS]"))
        assertEquals("Open", securityLabel("[ESS]"))
    }
}
