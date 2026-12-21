package com.shilapi.xcertplay

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color
import com.shilapi.xcertplay.host.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class JaecooClimateDockThemeTest {
    private val app: Application get() = RuntimeEnvironment.getApplication()

    @Test fun nightKeepsLightGlyphsAndDayUsesDarkGlyphs() {
        val fan = R.drawable.oem_fan
        assertEquals(fan, JaecooClimateDockTheme.icon(app, fan, night = true))
        val day = JaecooClimateDockTheme.icon(app, fan, night = false)
        assertNotEquals(fan, day)
        assertEquals("oem_fan_on_light", app.resources.getResourceEntryName(day))
    }

    @Test fun darkPictureUsesNightChromeAndLightPictureUsesDayChrome() {
        assertTrue(JaecooClimateDockTheme.nightFromLuma(0.18f, previousNight = false))
        assertFalse(JaecooClimateDockTheme.nightFromLuma(0.82f, previousNight = true))
        assertTrue(JaecooClimateDockTheme.nightFromLuma(0.50f, previousNight = true))
        assertFalse(JaecooClimateDockTheme.nightFromLuma(0.50f, previousNight = false))
        assertTrue(JaecooClimateDockTheme.nightFromLuma(0.40f, previousNight = null))
        assertFalse(JaecooClimateDockTheme.nightFromLuma(0.60f, previousNight = null))
    }

    @Test fun pictureLumaReadsTheCarPlayBandAboveTheDock() {
        val dark = solid(Color.rgb(18, 28, 42))
        val light = solid(Color.rgb(232, 238, 246))
        assertTrue(JaecooClimateDockTheme.nightFromLuma(JaecooClimateDockTheme.luma(dark), null))
        assertFalse(JaecooClimateDockTheme.nightFromLuma(JaecooClimateDockTheme.luma(light), null))

        val mixed = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
        mixed.eraseColor(Color.rgb(18, 28, 42))
        for (y in 24 until 32) {
            for (x in 0 until 32) mixed.setPixel(x, y, Color.WHITE)
        }
        val luma = JaecooClimateDockTheme.luma(mixed, excludeBottomPx = 8)
        assertTrue(JaecooClimateDockTheme.nightFromLuma(luma, null))
        dark.recycle()
        light.recycle()
        mixed.recycle()
    }

    @Test fun dayPlateIsLightAndNightPlateIsDark() {
        assertTrue(luma(JaecooClimateDockTheme.plate(night = false)) > luma(JaecooClimateDockTheme.plate(night = true)))
        assertTrue(luma(JaecooClimateDockTheme.text(night = true)) > luma(JaecooClimateDockTheme.text(night = false)))
        assertEquals(0xCC, JaecooClimateDockTheme.plate(night = true) ushr 24)
        assertEquals(0xCC, JaecooClimateDockTheme.plate(night = false) ushr 24)
    }

    private fun solid(color: Int): Bitmap =
        Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888).also { it.eraseColor(color) }

    private fun luma(color: Int): Int {
        val r = color shr 16 and 0xFF
        val g = color shr 8 and 0xFF
        val b = color and 0xFF
        return r + g + b
    }
}
