package com.shilapi.xcertplay

import android.hardware.display.DisplayManager
import android.view.Display
import com.shilapi.xcertplay.airplay.AirPlayDisplayConfig
import java.util.concurrent.ExecutorService
import org.junit.Assert.*
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDisplayManager

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class VirtualClusterDisplayTest {
    private lateinit var activity: CarPlayHostActivity

    @Before fun setUp() {
        activity = Robolectric.buildActivity(CarPlayHostActivity::class.java).get()
        AirPlayPersistence.saveClusterMapEnabled(activity, false)
        AirPlayPersistence.saveLauncherMapSharing(activity, false)
        AirPlayPersistence.saveCenterMapOverlay(activity, false)
    }

    @After fun tearDown() {
        MapMirrors.streamAspect = MapMirrors.PHYSICAL_STREAM_ASPECT
        for (name in listOf("teardownExecutor", "airPlayCommandExecutor")) {
            val executor = activity.javaClass.getDeclaredField(name).apply { isAccessible = true }
                .get(activity) as ExecutorService
            executor.shutdownNow()
        }
    }

    @Test fun virtualStreamRemainsOptIn() { assertNull(config()) }

    @Test fun launcherSharingRequestsVirtualStreamWithoutClusterMap() {
        AirPlayPersistence.saveLauncherMapSharing(activity, true)
        assertVirtualStream()
    }

    @Test fun centreCardRequestsVirtualStreamWithoutClusterMap() {
        AirPlayPersistence.saveCenterMapOverlay(activity, true)
        assertVirtualStream()
    }

    @Test fun absentPhysicalClusterNegotiates16By9AndSetsMirrorAspect() {
        AirPlayPersistence.saveClusterMapEnabled(activity, true)
        assertVirtualStream()
    }

    @Test fun jaecooClusterDisplayDoesNotSizeALauncherOnlyStream() {
        val id = ShadowDisplayManager.addDisplay("w1920dp-h720dp-mdpi", 5)
        val manager = activity.getSystemService(DisplayManager::class.java)
        shadowOf(manager.getDisplay(id)).apply {
            setName("HDMI Screen")
            setFlags(Display.FLAG_PRESENTATION)
        }
        try {
            AirPlayPersistence.saveLauncherMapSharing(activity, true)
            assertVirtualStream()
        } finally {
            ShadowDisplayManager.removeDisplay(id)
        }
    }

    private fun assertVirtualStream() {
        MapMirrors.streamAspect = MapMirrors.PHYSICAL_STREAM_ASPECT
        val display = config()!!
        assertEquals(1280, display.widthPixels)
        assertEquals(720, display.heightPixels)
        assertEquals(16.0 / 9, MapMirrors.streamAspect, 0.00001)
        assertEquals(display.safeArea!!.left, display.safeArea!!.right)
    }

    private fun config(): AirPlayDisplayConfig? = activity.javaClass
        .getDeclaredMethod("clusterDisplayConfig").apply { isAccessible = true }.invoke(activity) as AirPlayDisplayConfig?
}
