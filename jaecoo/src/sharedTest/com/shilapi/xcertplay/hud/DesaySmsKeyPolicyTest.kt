package com.shilapi.xcertplay.hud

import com.desaysv.ivi.vdb.event.id.sms.VDValueAction
import com.desaysv.ivi.vdb.event.id.sms.VDValueKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DesaySmsKeyPolicyTest {
    @Test
    fun opensSiriOnVrReleaseOnly() {
        assertTrue(
            DesaySmsKeyPolicy.opensSiri(VDValueKey.KEYCODE_VR, VDValueAction.ACTION_RELEASE),
        )
        assertFalse(
            DesaySmsKeyPolicy.opensSiri(VDValueKey.KEYCODE_VR, VDValueAction.ACTION_PRESS),
        )
        assertFalse(
            DesaySmsKeyPolicy.opensSiri(VDValueKey.KEYCODE_VR, VDValueAction.ACTION_LONG_PRESS),
        )
        assertFalse(
            DesaySmsKeyPolicy.opensSiri(VDValueKey.KEYCODE_MEDIA_NEXT, VDValueAction.ACTION_RELEASE),
        )
        assertFalse(
            DesaySmsKeyPolicy.opensSiri(VDValueKey.KEYCODE_PLAY_OR_PAUSE, VDValueAction.ACTION_RELEASE),
        )
    }

    @Test
    fun circleLongPressTogglesClusterMapMode() {
        assertTrue(
            DesaySmsKeyPolicy.togglesClusterMapMode(
                VDValueKey.KEYCODE_PLAY_OR_PAUSE,
                VDValueAction.ACTION_LONG_PRESS,
            ),
        )
        // LONG_RELEASE is the finger-up after the same hold — must not toggle again.
        assertFalse(
            DesaySmsKeyPolicy.togglesClusterMapMode(
                VDValueKey.KEYCODE_PLAY_OR_PAUSE,
                VDValueAction.ACTION_LONG_RELEASE,
            ),
        )
        assertFalse(
            DesaySmsKeyPolicy.togglesClusterMapMode(
                VDValueKey.KEYCODE_PLAY_OR_PAUSE,
                VDValueAction.ACTION_RELEASE,
            ),
        )
        assertFalse(
            DesaySmsKeyPolicy.togglesClusterMapMode(
                VDValueKey.KEYCODE_VR,
                VDValueAction.ACTION_LONG_PRESS,
            ),
        )
    }

    @Test
    fun callKeysIdlePass() {
        assertEquals(
            DesaySmsKeyPolicy.CallKeyAction.NONE,
            DesaySmsKeyPolicy.callKeyAction(
                VDValueKey.KEYCODE_MEDIA_PREVIOUS,
                VDValueAction.ACTION_RELEASE,
                callActive = false,
            ),
        )
        assertEquals(
            DesaySmsKeyPolicy.CallKeyAction.NONE,
            DesaySmsKeyPolicy.callKeyAction(
                VDValueKey.KEYCODE_MEDIA_NEXT,
                VDValueAction.ACTION_RELEASE,
                callActive = false,
            ),
        )
    }

    @Test
    fun callKeysDuringCallMapPrevNext() {
        assertEquals(
            DesaySmsKeyPolicy.CallKeyAction.HANG_UP,
            DesaySmsKeyPolicy.callKeyAction(
                VDValueKey.KEYCODE_MEDIA_PREVIOUS,
                VDValueAction.ACTION_RELEASE,
                callActive = true,
            ),
        )
        assertEquals(
            DesaySmsKeyPolicy.CallKeyAction.ANSWER,
            DesaySmsKeyPolicy.callKeyAction(
                VDValueKey.KEYCODE_MEDIA_NEXT,
                VDValueAction.ACTION_RELEASE,
                callActive = true,
            ),
        )
        assertEquals(
            DesaySmsKeyPolicy.CallKeyAction.NONE,
            DesaySmsKeyPolicy.callKeyAction(
                VDValueKey.KEYCODE_MEDIA_PREVIOUS,
                VDValueAction.ACTION_PRESS,
                callActive = true,
            ),
        )
    }

    @Test
    fun callKeysAlsoAcceptOemPhoneCodes() {
        assertEquals(
            DesaySmsKeyPolicy.CallKeyAction.HANG_UP,
            DesaySmsKeyPolicy.callKeyAction(
                VDValueKey.KEYCODE_HANGUP_PHONE,
                VDValueAction.ACTION_RELEASE,
                callActive = true,
            ),
        )
        assertEquals(
            DesaySmsKeyPolicy.CallKeyAction.ANSWER,
            DesaySmsKeyPolicy.callKeyAction(
                VDValueKey.KEYCODE_ANSWER_PHONE,
                VDValueAction.ACTION_RELEASE,
                callActive = true,
            ),
        )
    }
}
