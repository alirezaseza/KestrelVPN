package com.kestrel.vpn.ui.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Locale

class LocaleFormattersTest {
    private val en: Locale = Locale.US
    private val fa: Locale = Locale.forLanguageTag("fa")

    /** Numbers are wrapped in left-to-right isolates so they stay readable inside RTL text. */
    private fun iso(s: String) = "\u2066$s\u2069"

    @Test
    fun `digits are only localized for Persian`() {
        assertEquals("123", LocaleFormatters.localizeDigits("123", en))
        assertEquals("\u06F1\u06F2:\u06F3\u06F0", LocaleFormatters.localizeDigits("12:30", fa))
    }

    @Test
    fun `duration uses mm ss below one hour and hh mm ss above`() {
        assertEquals(iso("01:15"), LocaleFormatters.formatDuration(75, en))
        assertEquals(iso("01:02:05"), LocaleFormatters.formatDuration(3725, en))
        assertEquals(iso("00:00"), LocaleFormatters.formatDuration(0, en))
    }

    @Test
    fun `byte sizes pick the right unit`() {
        assertEquals(iso("512 B"), LocaleFormatters.formatBytes(512, en))
        assertEquals(iso("2 KB"), LocaleFormatters.formatBytes(2_048, en))
        assertEquals(iso("1.0 MB"), LocaleFormatters.formatBytes(1_048_576, en))
        assertEquals(iso("1.00 GB"), LocaleFormatters.formatBytes(1_073_741_824L, en))
    }

    @Test
    fun `live rate picks the right unit`() {
        assertEquals(iso("10 B/s"), LocaleFormatters.formatLiveRate(10, en))
        assertEquals(iso("2 KB/s"), LocaleFormatters.formatLiveRate(2_048, en))
        assertEquals(iso("1.0 MB/s"), LocaleFormatters.formatLiveRate(1_048_576, en))
    }

    @Test
    fun `approximate speed is null for missing or non positive values`() {
        assertNull(LocaleFormatters.formatApproxSpeedKbps(null, en))
        assertNull(LocaleFormatters.formatApproxSpeedKbps(0, en))
        assertNull(LocaleFormatters.formatApproxSpeedKbps(-5, en))
    }

    @Test
    fun `approximate speed is shown in megabits with adaptive precision`() {
        assertEquals(iso("~12 Mbit/s"), LocaleFormatters.formatApproxSpeedKbps(12_000, en))
        assertEquals(iso("~1.5 Mbit/s"), LocaleFormatters.formatApproxSpeedKbps(1_500, en))
        assertEquals(iso("~0.05 Mbit/s"), LocaleFormatters.formatApproxSpeedKbps(50, en))
    }

    @Test
    fun `minimum speed label`() {
        assertEquals(iso("0.20 Mbit/s"), LocaleFormatters.formatMbit(200, en))
        assertEquals(iso("10 Mbit/s"), LocaleFormatters.formatMbit(10_000, en))
    }

    @Test
    fun `ping shows a dash when unknown`() {
        assertEquals("\u2014", LocaleFormatters.formatPing(null, en))
        assertEquals(iso("42 ms"), LocaleFormatters.formatPing(42, en))
    }

    @Test
    fun `persian output uses persian digits inside the isolate`() {
        assertEquals(iso("\u06F4\u06F2 ms"), LocaleFormatters.formatPing(42, fa))
    }
}
