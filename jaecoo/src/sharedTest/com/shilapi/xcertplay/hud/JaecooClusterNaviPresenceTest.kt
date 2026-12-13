package com.shilapi.xcertplay.hud

import android.content.Context
import com.desaysv.ivi.vdb.event.VDEvent
import com.desaysv.ivi.vdb.event.id.carlan.bean.VDNaviDigitalInfo
import com.desaysv.ivi.vdb.event.id.carlan.bean.VDNaviDisplayArea
import com.desaysv.ivi.vdb.event.id.carlan.bean.VDNaviDisplayCluster
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [29])
class JaecooClusterNaviPresenceTest {
    private val events = mutableListOf<VDEvent>()
    private lateinit var app: Context

    @Before
    fun setUp() {
        app = RuntimeEnvironment.getApplication()
        events.clear()
        JaecooClusterNaviPresence.resetForTest({ event -> events += event; true }, app)
        events.clear()
    }

    @After
    fun tearDown() = JaecooClusterNaviPresence.resetForTest(null, null)

    @Test
    fun `announce publishes display-cluster and display-area`() {
        JaecooClusterNaviPresence.setClusterMapShown(true)

        assertTrue(events.any { it.id == VDNaviDisplayCluster.EVENT_ID })
        assertTrue(events.any { it.id == VDNaviDisplayArea.EVENT_ID })
        assertTrue(events.any { it.id == VDNaviDigitalInfo.EVENT_ID })

        @Suppress("DEPRECATION")
        val cluster = events.last { it.id == VDNaviDisplayCluster.EVENT_ID }
            .payload!!.getParcelable<VDNaviDisplayCluster>(VDNaviDisplayCluster.PAYLOAD_KEY)!!
        assertEquals("true", cluster.displayCluster)
        assertEquals("true", cluster.naviFrontDeskStatus)
        assertEquals(0, cluster.perspective)
        assertEquals("false", cluster.perspectiveResult)
        assertEquals("false", cluster.requestDisplayNaviArea)

        @Suppress("DEPRECATION")
        val area = events.last { it.id == VDNaviDisplayArea.EVENT_ID }
            .payload!!.getParcelable<VDNaviDisplayArea>(VDNaviDisplayArea.PAYLOAD_KEY)!!
        assertEquals(JaecooClusterNaviPresence.AREA_WELL, area.naviDisplayArea)
        assertEquals("true", area.naviDisplayAreaResult)

        @Suppress("DEPRECATION")
        val digital = events.last { it.id == VDNaviDigitalInfo.EVENT_ID }
            .payload!!.getParcelable<VDNaviDigitalInfo>(VDNaviDigitalInfo.PAYLOAD_KEY)!!
        assertEquals(JaecooClusterNaviPresence.STATUS_AVAILABLE, digital.naviStatus)
    }

    @Test
    fun `full meter slot uses area 10`() {
        JaecooClusterNaviPresence.onMeterSlot(available = true, full = true)

        @Suppress("DEPRECATION")
        val area = events.last { it.id == VDNaviDisplayArea.EVENT_ID }
            .payload!!.getParcelable<VDNaviDisplayArea>(VDNaviDisplayArea.PAYLOAD_KEY)!!
        assertEquals(JaecooClusterNaviPresence.AREA_FULL, area.naviDisplayArea)
    }

    @Test
    fun `hidden meter slot clears DisplayCluster`() {
        JaecooClusterNaviPresence.setClusterMapShown(true)
        events.clear()
        JaecooClusterNaviPresence.onMeterSlot(available = false, full = false)

        @Suppress("DEPRECATION")
        val cluster = events.last { it.id == VDNaviDisplayCluster.EVENT_ID }
            .payload!!.getParcelable<VDNaviDisplayCluster>(VDNaviDisplayCluster.PAYLOAD_KEY)!!
        assertEquals("false", cluster.displayCluster)
        assertEquals("false", cluster.naviFrontDeskStatus)
        assertTrue(events.none { it.id == VDNaviDisplayArea.EVENT_ID })
    }

    @Test
    fun `instrument area request is answered after delay with layout callback`() {
        val layouts = mutableListOf<Int>()
        JaecooClusterNaviPresence.setClusterMapShown(true)
        JaecooClusterNaviPresence.setAreaLayoutListener { layouts += it }
        events.clear()

        JaecooClusterNaviPresence.onAreaRequest(10)
        assertTrue(events.none { it.id == VDNaviDisplayArea.EVENT_ID })

        JaecooClusterNaviPresence.flushPendingAreaAnswerForTest()

        @Suppress("DEPRECATION")
        val area = events.last { it.id == VDNaviDisplayArea.EVENT_ID }
            .payload!!.getParcelable<VDNaviDisplayArea>(VDNaviDisplayArea.PAYLOAD_KEY)!!
        assertEquals(10, area.naviDisplayArea)
        assertEquals(listOf(10), layouts)
    }

    @Test
    fun `cabin lan json parse extracts RequestNaviAreaDisplay`() {
        assertEquals(
            10,
            JaecooClusterNaviPresence.parseCabinLanNaviArea("""{"RequestNaviAreaDisplay":10}"""),
        )
        assertEquals(
            9,
            JaecooClusterNaviPresence.parseCabinLanNaviArea("""{"RequestNaviAreaDisplay": 9}"""),
        )
        assertNull(JaecooClusterNaviPresence.parseCabinLanNaviArea("""{"foo":1}"""))
        assertNull(JaecooClusterNaviPresence.parseCabinLanNaviArea(null))
    }

    @Test
    fun `non map area codes are ignored`() {
        val layouts = mutableListOf<Int>()
        JaecooClusterNaviPresence.setAreaLayoutListener { layouts += it }
        events.clear()

        JaecooClusterNaviPresence.onAreaRequest(1)
        JaecooClusterNaviPresence.flushPendingAreaAnswerForTest()

        assertTrue(layouts.isEmpty())
        assertTrue(events.none { it.id == VDNaviDisplayArea.EVENT_ID })
    }

    @Test
    fun `circle map mode toggles well to full`() {
        JaecooClusterNaviPresence.setClusterMapShown(true)
        JaecooClusterNaviPresence.onMeterSlot(available = true, full = false)
        events.clear()

        JaecooClusterNaviPresence.onCircleMapMode()
        JaecooClusterNaviPresence.flushPendingAreaAnswerForTest()

        @Suppress("DEPRECATION")
        val area = events.last { it.id == VDNaviDisplayArea.EVENT_ID }
            .payload!!.getParcelable<VDNaviDisplayArea>(VDNaviDisplayArea.PAYLOAD_KEY)!!
        assertEquals(JaecooClusterNaviPresence.AREA_FULL, area.naviDisplayArea)
    }

    @Test
    fun `circle map mode re-acks toggle target without layout when not allowed`() {
        val layouts = mutableListOf<Int>()
        JaecooClusterNaviPresence.setClusterMapShown(true)
        JaecooClusterNaviPresence.onMeterSlot(available = true, full = false) // WELL
        JaecooClusterNaviPresence.setAreaLayoutListener { layouts += it }
        events.clear()

        JaecooClusterNaviPresence.onCircleMapMode(presentationIsWell = true, allowed = false)
        JaecooClusterNaviPresence.flushPendingAreaAnswerForTest()

        @Suppress("DEPRECATION")
        val area = events.last { it.id == VDNaviDisplayArea.EVENT_ID }
            .payload!!.getParcelable<VDNaviDisplayArea>(VDNaviDisplayArea.PAYLOAD_KEY)!!
        // QNX asked for the toggle (FULL); answering WELL freezes the meter.
        assertEquals(JaecooClusterNaviPresence.AREA_FULL, area.naviDisplayArea)
        assertTrue(layouts.isEmpty())
    }

    @Test
    fun `circle map mode prefers presentation slot over drifted lastArea`() {
        val layouts = mutableListOf<Int>()
        JaecooClusterNaviPresence.setClusterMapShown(true)
        JaecooClusterNaviPresence.onMeterSlot(available = true, full = true) // lastArea=10
        JaecooClusterNaviPresence.setAreaLayoutListener { layouts += it }
        events.clear()

        // Visual well while CarLan still thinks full — toggle must go to FULL.
        JaecooClusterNaviPresence.onCircleMapMode(presentationIsWell = true)
        JaecooClusterNaviPresence.flushPendingAreaAnswerForTest()

        @Suppress("DEPRECATION")
        val area = events.last { it.id == VDNaviDisplayArea.EVENT_ID }
            .payload!!.getParcelable<VDNaviDisplayArea>(VDNaviDisplayArea.PAYLOAD_KEY)!!
        assertEquals(JaecooClusterNaviPresence.AREA_FULL, area.naviDisplayArea)
        assertEquals(listOf(JaecooClusterNaviPresence.AREA_FULL), layouts)
    }

    @Test
    fun `presence stop keeps layout listener for meter rebind`() {
        val layouts = mutableListOf<Int>()
        JaecooClusterNaviPresence.setClusterMapShown(true)
        JaecooClusterNaviPresence.setAreaLayoutListener { layouts += it }

        JaecooClusterNaviPresence.stop()
        JaecooClusterNaviPresence.start(app)
        JaecooClusterNaviPresence.setClusterMapShown(true)
        events.clear()

        JaecooClusterNaviPresence.onAreaRequest(10)
        JaecooClusterNaviPresence.flushPendingAreaAnswerForTest()

        assertEquals(listOf(10), layouts)
    }
}
