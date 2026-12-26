package com.shilapi.xcertplay

import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE)
class VideoRateMigrationTest {
    private val context get() = RuntimeEnvironment.getApplication()
    private val prefs get() = context.getSharedPreferences("xcertplay_airplay", Context.MODE_PRIVATE)

    @Before fun clearPreferences() = prefs.edit().clear().apply()

    @Test fun defaultsAndMigratesOnce() {
        assertEquals(30, AirPlayPersistence.loadFps(context))
        prefs.edit().putInt("display_fps", 55).apply()
        assertEquals(30, AirPlayPersistence.loadFps(context))
        assertEquals(30, prefs.getInt("display_fps", -1))
        AirPlayPersistence.saveFps(context, 55)
        assertEquals(55, AirPlayPersistence.loadFps(context))
    }

    @Test fun keepsOtherRates() {
        prefs.edit().putInt("display_fps", 60).apply()
        assertEquals(60, AirPlayPersistence.loadFps(context))
    }
}
