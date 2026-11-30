package com.shilapi.xcertplay.media

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JaecooCallAudioTest {
    @Test fun carPhoneAudioForcedOnForJePlay() {
        assertTrue(JaecooCallAudio.useCarPhoneAudio())
        assertFalse(JaecooCallAudio.routeCallViaNavHeadrest())
    }
}
