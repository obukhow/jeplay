package com.shilapi.xcertplay.hud

import org.junit.Assert.assertEquals
import org.junit.Test

class DesayHvacTempTest {
    @Test fun wholeDegreeRoundTrip() {
        assertEquals(0, DesayHvacTemp.stepFromWholeCelsius(15))
        assertEquals(7, DesayHvacTemp.stepFromWholeCelsius(22))
        assertEquals(16, DesayHvacTemp.stepFromWholeCelsius(31))
        assertEquals(22, DesayHvacTemp.wholeCelsiusFromStep(7))
        assertEquals("22°", DesayHvacTemp.formatCelsius(7))
    }

    @Test fun halfDegreeRoundTrip() {
        assertEquals(0, DesayHvacTemp.stepFromCelsius(15.5f, halfDegree = true))
        assertEquals(13, DesayHvacTemp.stepFromCelsius(22f, halfDegree = true))
        assertEquals(22.0f, DesayHvacTemp.celsiusFromStep(13, halfDegree = true), 0.01f)
    }

    @Test fun clampsOutOfRange() {
        assertEquals(0, DesayHvacTemp.stepFromWholeCelsius(10))
        assertEquals(DesayHvacTemp.MAX_STEP_WHOLE, DesayHvacTemp.stepFromWholeCelsius(40))
    }
}
