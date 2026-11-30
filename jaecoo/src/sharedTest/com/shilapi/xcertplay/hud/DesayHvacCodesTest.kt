package com.shilapi.xcertplay.hud

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DesayHvacCodesTest {
    @Test fun moduleHvacMatchesCarInfoConstant() {
        assertEquals(327690, DesayHvacCodes.MODULE_HVAC)
        assertEquals(327681, DesayHvacCodes.MODULE_CAR_SETTING)
        assertTrue(DesayHvacCodes.MODULE_HVAC in DesayHvacCodes.CARINFO_MIN..DesayHvacCodes.CARINFO_MAX)
    }

    @Test fun oemPanelTypeExtras() {
        assertEquals("com.desaysv.svhvac.OPEN_PANEL", DesayHvacCodes.TYPE_OPEN_PANEL)
        assertEquals("com.desaysv.svhvac.CLOSE_PANEL", DesayHvacCodes.TYPE_CLOSE_PANEL)
        assertEquals("type", DesayHvacCodes.EXTRA_TYPE)
        assertEquals("CMD_ID", DesayHvacCodes.KEY_CMD_ID)
        assertEquals("VALUE", DesayHvacCodes.KEY_VALUE)
    }

    @Test fun hvacAndSeatCmdIds() {
        assertEquals(9, DesayHvacCodes.HvacCmd.POWER)
        assertEquals(12, DesayHvacCodes.HvacCmd.TEMPERATURE)
        assertEquals(93, DesayHvacCodes.SeatCmd.FRONT_LEFT_HEAT)
        assertEquals(94, DesayHvacCodes.SeatCmd.FRONT_RIGHT_HEAT)
    }
}
