package com.shilapi.xcertplay

import android.os.Bundle
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class LauncherMapStreamTest {
    @Test fun virtualStreamUsesExplicitOptionsAndResetsOnRevocation() {
        val context = RuntimeEnvironment.getApplication()
        AirPlayPersistence.saveLauncherMapSharing(context, true)
        val original = LauncherMapStream.config(context)
        assertEquals(1280, original.widthPixels)
        assertEquals(720, original.heightPixels)
        val options = Bundle().apply {
            putInt("widthPixels", 1920)
            putInt("heightPixels", 720)
            putInt("scalePercent", 83)
            putInt("markerXPercent", 25)
            putInt("markerYPercent", 75)
        }
        val attach = Bundle().apply { putBundle("streamConfig", options) }
        assertTrue(LauncherMapStream.accept(context, attach))
        val stream = LauncherMapStream.config(context)
        assertEquals(1600, stream.widthPixels)
        assertEquals(600, stream.heightPixels)
        assertEquals(800, stream.safeArea?.right)
        assertEquals(300, stream.safeArea?.top)
        options.putInt("heightPixels", 0)
        assertFalse(LauncherMapStream.accept(context, attach))
        assertTrue(LauncherMapStream.accept(context, Bundle()))
        assertEquals(stream, LauncherMapStream.config(context))
        AirPlayPersistence.saveLauncherMapSharing(context, false)
        AirPlayPersistence.saveLauncherMapSharing(context, true)
        assertEquals(original, LauncherMapStream.config(context))
    }
}
