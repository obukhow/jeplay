package com.shilapi.xcertplay

import android.app.Application
import com.shilapi.xcertplay.hud.JaecooSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class JaecooClimatePanelUiTest {
    private lateinit var app: Application

    @Before fun setup() {
        app = RuntimeEnvironment.getApplication()
        JaecooSettings.setClimatePanel(app, false)
        SidePanelSettings.setEnabled(app, false)
        SidePanelSettings.setSixths(app, CarPlayViewAreas.DEFAULT_SIDE_PANEL_SIXTHS)
    }

    @Test fun climatePanelDefaultsOff() {
        assertFalse(JaecooClimatePanelUi.enabled(app))
        assertFalse(JaecooClimatePanelUi.activeInSidePanel(app))
    }

    @Test fun enablingPinsSidePanelAndTwoThirdsCarPlay() {
        SidePanelSettings.setSixths(app, 2)
        JaecooClimatePanelUi.setEnabled(app, true)
        assertTrue(JaecooSettings.climatePanel(app))
        assertTrue(SidePanelSettings.enabled(app))
        assertEquals(4, SidePanelSettings.sixths(app))
        assertTrue(JaecooClimatePanelUi.activeInSidePanel(app))
    }

    @Test fun disablingClimateLeavesSidePanelAlone() {
        JaecooClimatePanelUi.setEnabled(app, true)
        JaecooClimatePanelUi.setEnabled(app, false)
        assertFalse(JaecooSettings.climatePanel(app))
        assertTrue(SidePanelSettings.enabled(app))
        assertFalse(JaecooClimatePanelUi.activeInSidePanel(app))
    }
}
