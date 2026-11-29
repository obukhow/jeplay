package com.shilapi.xcertplay.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class JaecooHfpCallGuardTest {
    @Test fun headsetClientMaskIsBitSixteen() {
        assertEquals(1L shl 16, JaecooHfpCallGuard.HEADSET_CLIENT_MASK)
        assertEquals(16, JaecooHfpCallGuard.PROFILE_HEADSET_CLIENT)
    }

    @Test fun withHeadsetClientDisabledSetsBit() {
        assertEquals(0x1_0000L, JaecooHfpCallGuard.withHeadsetClientDisabled(0L))
        assertEquals(0x1_0001L, JaecooHfpCallGuard.withHeadsetClientDisabled(1L))
        assertEquals(0x1_0000L, JaecooHfpCallGuard.withHeadsetClientDisabled(0x1_0000L))
    }

    @Test fun withoutHeadsetClientDisabledClearsOnlyOurBit() {
        assertEquals(0L, JaecooHfpCallGuard.withoutHeadsetClientDisabled(0x1_0000L, ourBitWasSet = true))
        assertEquals(1L, JaecooHfpCallGuard.withoutHeadsetClientDisabled(0x1_0001L, ourBitWasSet = true))
        assertEquals(0x1_0000L, JaecooHfpCallGuard.withoutHeadsetClientDisabled(0x1_0000L, ourBitWasSet = false))
        assertTrue(JaecooHfpCallGuard.headsetClientMask() == JaecooHfpCallGuard.HEADSET_CLIENT_MASK)
    }
}
