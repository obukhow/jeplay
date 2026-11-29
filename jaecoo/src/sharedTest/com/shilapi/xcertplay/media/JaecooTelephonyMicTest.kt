package com.shilapi.xcertplay.media

import org.junit.Assert.assertTrue
import org.junit.Test

class JaecooTelephonyMicTest {
    @Test fun oemCallPathIsOnForJePlay() {
        assertTrue(JaecooTelephonyMic.useOemMicPath())
        assertTrue(JaecooTelephonyMic.skipCommunicationMode())
        assertTrue(JaecooTelephonyMic.routeSiriDownlinkViaMedia())
    }
}
