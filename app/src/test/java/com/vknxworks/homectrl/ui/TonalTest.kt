package com.vknxworks.homectrl.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.vknxworks.homectrl.ui.theme.Tonal
import org.junit.Assert.assertEquals
import org.junit.Test

/** HomeCtrl's cyan gives the same tones as HomeCtrl for Linux (theme.rs, "the Android formula"). */
class TonalTest {
    private fun hex(c: Color) = "#%06X".format(c.toArgb() and 0xFFFFFF)

    @Test
    fun cyanTones() {
        val seed = Color(0xFF22D3EE)
        val d = Tonal.fromSeed(seed, true)
        assertEquals("#0C1011", hex(d.background))
        assertEquals("#181F20", hex(d.surface))
        assertEquals("#A6E8F2", hex(d.primary))
        assertEquals("#285A62", hex(d.primaryContainer))
        val l = Tonal.fromSeed(seed, false)
        assertEquals("#F7FAFB", hex(l.background))
        assertEquals("#227987", hex(l.primary))
        assertEquals("#DAE5E7", hex(l.highest))
    }
}
