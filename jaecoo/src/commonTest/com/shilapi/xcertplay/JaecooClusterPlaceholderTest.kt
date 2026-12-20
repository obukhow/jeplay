package com.shilapi.xcertplay

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], manifest = Config.NONE)
class JaecooClusterPlaceholderTest {
    @Test
    fun `shouldShow follows cluster map preference`() {
        val app = RuntimeEnvironment.getApplication()
        AirPlayPersistence.saveClusterMapEnabled(app, false)
        AirPlayPersistence.saveLauncherMapSharing(app, true)
        AirPlayPersistence.saveCenterMapOverlay(app, true)
        assertFalse(JaecooClusterPlaceholder.shouldShow(app))
        AirPlayPersistence.saveClusterMapEnabled(app, true)
        // DiLink 5.1 / ADB cluster paths are off under plain Robolectric — expect eligible.
        assertTrue(JaecooClusterPlaceholder.shouldShow(app))
        AirPlayPersistence.saveLauncherMapSharing(app, false)
        AirPlayPersistence.saveCenterMapOverlay(app, false)
    }

    @Test
    fun `carPlay ownership blocks ensure without crashing`() {
        val app = RuntimeEnvironment.getApplication()
        AirPlayPersistence.saveClusterMapEnabled(app, true)
        JaecooClusterPlaceholder.onCarPlayClusterShown()
        assertFalse(JaecooClusterPlaceholder.isShowing())
        JaecooClusterPlaceholder.onCarPlayClusterGone()
        JaecooClusterPlaceholder.dismiss()
    }
}
