package com.shilapi.xcertplay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JaecooDockOverlapTest {
    @Test fun extraPixelsAreTwenty() {
        assertEquals(20, JaecooDockOverlap.EXTRA_PIXELS)
    }

    @Test fun twentyPixelOverlapStaysOff() {
        assertFalse(JaecooDockOverlap.enabled())
    }

    @Test fun appliesOnlyWhenEnabledAndTheDockIsVisible() {
        assertTrue(JaecooDockOverlap.applies(false, false, false, true))
        assertFalse(JaecooDockOverlap.applies(false, false, false, false))
        assertFalse(JaecooDockOverlap.applies(true, false, false, true))
        assertFalse(JaecooDockOverlap.applies(false, true, false, true))
        assertFalse(JaecooDockOverlap.applies(false, false, true, true))
    }

    @Test fun fullscreenSafeAreaAppliesWhileTheDockIsVisible() {
        assertTrue(JaecooDockOverlap.fullscreenApplies(false, false, true))
        assertFalse(JaecooDockOverlap.fullscreenApplies(false, false, false))
        assertFalse(JaecooDockOverlap.fullscreenApplies(true, false, true))
        assertFalse(JaecooDockOverlap.fullscreenApplies(false, true, true))
        assertTrue(JaecooDockOverlap.climateDockApplies(false, false, true))
        assertTrue(JaecooDockOverlap.climateDockApplies(true, false, true))
        assertFalse(JaecooDockOverlap.climateDockApplies(false, true, true))
        assertFalse(JaecooDockOverlap.climateDockApplies(false, false, false))
        assertTrue(JaecooDockOverlap.fullscreenOrClimateApplies(true, false, false, true))
        assertTrue(JaecooDockOverlap.fullscreenOrClimateApplies(false, false, true, false))
        assertFalse(JaecooDockOverlap.fullscreenOrClimateApplies(true, false, true, false))
        assertFalse(JaecooDockOverlap.fullscreenOrClimateApplies(false, true, true, true))
        assertTrue(JaecooDockOverlap.drawsUnderDock(true, false))
        assertTrue(JaecooDockOverlap.drawsUnderDock(false, true))
        assertFalse(JaecooDockOverlap.drawsUnderDock(false, false))
        assertTrue(JaecooDockOverlap.usesDockPanel(true, false))
        assertTrue(JaecooDockOverlap.usesDockPanel(false, true))
        assertFalse(JaecooDockOverlap.usesDockPanel(false, false))
        assertTrue(JaecooDockOverlap.drawOutsideSafeArea(true, false, false))
        assertFalse(JaecooDockOverlap.drawOutsideSafeArea(true, true, true))
        assertFalse(JaecooDockOverlap.drawOutsideSafeArea(false, false, false))
        assertTrue(JaecooDockOverlap.drawOutsideSafeArea(false, false, true))
        val layout = JaecooDockOverlap.underDockLayoutFlags()
        assertTrue(layout and android.view.View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION != 0)
        assertTrue(layout and android.view.View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN != 0)
        assertTrue(layout and android.view.View.SYSTEM_UI_FLAG_HIDE_NAVIGATION == 0)
    }

    @Test fun bottomPaddingLeavesTwentyPixelsOfTheNavigationInset() {
        assertEquals(90, JaecooDockOverlap.bottomPadding(110))
        assertEquals(0, JaecooDockOverlap.bottomPadding(10))
        assertEquals(0, JaecooDockOverlap.bottomPadding(0))
    }

    @Test fun dockSafeAreaKeepsTheDockHeightClearOfControls() {
        assertEquals(110, JaecooDockOverlap.scaledDockInset(110, 720, 720))
        assertEquals(55, JaecooDockOverlap.scaledDockInset(110, 720, 360))
        assertEquals(110, JaecooDockOverlap.reservedBottomInset(0, 110, 720))
        assertEquals(120, JaecooDockOverlap.reservedBottomInset(120, 110, 720))
        assertEquals(110, JaecooDockOverlap.reservedBottomInset(0, 109, 720))
    }
}
