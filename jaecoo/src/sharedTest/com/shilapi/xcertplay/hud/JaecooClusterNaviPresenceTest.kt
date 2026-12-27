package com.shilapi.xcertplay.hud

import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageInfo
import android.os.Binder
import android.os.IBinder
import android.os.Looper
import android.os.Parcel
import android.os.Process
import com.desaysv.ivi.vdb.event.VDEvent
import com.desaysv.ivi.vdb.event.base.VDKey
import com.desaysv.ivi.vdb.event.id.carlan.bean.VDNaviAreaDisplay
import com.desaysv.ivi.vdb.event.id.carlan.bean.VDNaviDisplayArea
import com.desaysv.ivi.vdb.event.id.carlan.bean.VDNaviDisplayCluster
import com.desaysv.ivi.vdb.event.id.sms.VDValueKey
import java.time.Duration
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [29])
class JaecooClusterNaviPresenceTest {
    private val events = mutableListOf<VDEvent>()
    private val layouts = mutableListOf<Int>()
    private val subscriptions = mutableListOf<List<Int>>()
    private val presence = JaecooClusterNaviPresence
    private val name = ComponentName(DesayVdbClient.CARLAN_PACKAGE, "CarLanService")
    private lateinit var app: Context
    private lateinit var connection: ServiceConnection
    private lateinit var callback: IBinder

    // Emulate VDBinder, not the Kotlin request handler: a customized subscription
    // can return success and still receive none of the published events.
    private val service = object : Binder() {
        override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
            data.enforceInterface("com.desaysv.ivi.vdb.IVDBus")
            when (code) {
                3 -> {
                    val ids = data.createIntArray()!!.toList()
                    subscriptions += ids
                    assertEquals(Process.myPid(), data.readInt())
                    assertEquals(app.packageName, data.readString())
                    val endpoint = data.readStrongBinder()!!
                    if (ids.isEmpty()) assertSame(callback, endpoint) else callback = endpoint
                }
                2 -> {
                    assertEquals(1, data.readInt())
                    events += VDEvent.CREATOR.createFromParcel(data)
                }
                else -> throw AssertionError("Unexpected CarLan transaction $code")
            }
            reply!!.writeNoException()
            return true
        }
    }

    @Before fun setUp() {
        val base = RuntimeEnvironment.getApplication()
        shadowOf(base.packageManager).installPackage(PackageInfo().apply { packageName = name.packageName })
        app = object : ContextWrapper(base) {
            override fun getApplicationContext(): Context = this
            override fun bindService(service: Intent, conn: ServiceConnection, flags: Int): Boolean {
                assertEquals(name.packageName, service.`package`)
                assertEquals(DesayVdbClient.CARLAN_ACTION, service.action)
                connection = conn
                return true
            }
            override fun unbindService(conn: ServiceConnection) = assertSame(connection, conn)
        }
        presence.start(app)
        connection.onServiceConnected(name, service)
        presence.setAreaLayoutListener { layouts += it }
        presence.setCarPlayOwnsClusterMap(true)
        assertAvailability(true)
        events.clear()
    }

    private fun assertAvailability(available: Boolean) {
        assertEquals(listOf(721699), events.map { it.id })
        @Suppress("DEPRECATION")
        val cluster = events.single().payload!!.getParcelable<VDNaviDisplayCluster>("data")!!
        assertEquals(available.toString(), cluster.displayCluster)
        assertEquals("false", cluster.requestDisplayNaviArea)
    }

    private fun detachMap() {
        presence.setCarPlayOwnsClusterMap(false)
        assertAvailability(false)
        events.clear()
    }

    @Test fun `attach after a negative well reply announces readiness once without selecting an area`() {
        detachMap()
        request(9)
        advance(400)
        assertNegativeAnswer()
        events.clear()
        presence.setCarPlayOwnsClusterMap(true)
        presence.setCarPlayOwnsClusterMap(true)
        presence.start(app)
        advance(1000)
        assertAvailability(true)
        assertTrue(layouts.isEmpty())
    }

    @Test fun `window attached before subscription waits for the callback endpoint`() {
        presence.stop()
        events.clear()
        presence.start(app)
        presence.setCarPlayOwnsClusterMap(true)
        assertTrue(events.isEmpty())
        connection.onServiceConnected(name, service)
        assertAvailability(true)
    }

    @After fun tearDown() {
        presence.setAreaLayoutListener(null)
        presence.stop()
    }

    private fun request(area: Int, endpoint: IBinder = callback, code: Int = 2) {
        val data = Parcel.obtain()
        val reply = if (code == 1) Parcel.obtain() else null
        try {
            data.writeInterfaceToken("com.desaysv.ivi.vdb.IVDBusCallback")
            data.writeInt(1)
            VDNaviAreaDisplay.createEvent(VDNaviAreaDisplay().apply {
                setRequestNaviAreaDisplay(area)
            }).writeToParcel(data, 0)
            assertTrue(endpoint.transact(code, data, reply, if (code == 1) 0 else IBinder.FLAG_ONEWAY))
            reply?.readException()
        } finally {
            reply?.recycle()
            data.recycle()
        }
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun advance(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    @Test fun `regular subscription answers the requested well once in wire order`() {
        presence.start(app)
        assertEquals(listOf(listOf(721705)), subscriptions)
        request(9)
        advance(250)
        request(9)
        advance(149)
        assertTrue(events.isEmpty())
        advance(1)
        assertEquals(listOf(721702, 721699), events.map { it.id })
        assertEquals(listOf(9), layouts)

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
    }

    @Test fun `newest area wins and a repeated reply does not loop`() {
        request(9)
        advance(150)
        request(10)
        advance(400)
        request(10)
        advance(600)
        assertEquals(listOf(10), layouts)
        assertEquals(listOf(721702, 721699), events.map { it.id })
        request(9)
        advance(400)
        assertEquals(listOf(10, 9), layouts)
    }

    @Test fun `leaving navigation prevents a delayed full screen takeover`() {
        request(10)
        advance(300)
        request(1)
        advance(500)
        assertEquals(listOf(1), layouts)
        assertTrue(events.isEmpty())
        request(9)
        advance(400)
        assertEquals(listOf(1, 9), layouts)
    }

    @Test fun `close all and unknown areas invalidate pending work`() {
        request(10)
        presence.cancelRequests()
        advance(500)
        request(10)
        request(42)
        advance(500)
        assertTrue(events.isEmpty())
        assertTrue(layouts.isEmpty())
    }

    @Test fun `no stale answer after a window replacement`() {
        request(10)
        presence.setCarPlayOwnsClusterMap(false)
        assertNegativeAnswer()
        events.clear()
        presence.setCarPlayOwnsClusterMap(true)
        advance(500)
        assertAvailability(true)
        assertTrue(layouts.isEmpty())
    }

    @Test fun `first well request is not lost while the window attaches`() {
        detachMap()
        request(9)
        advance(250)
        presence.setCarPlayOwnsClusterMap(true)
        advance(150)
        assertEquals(listOf(9), layouts)
        assertEquals(listOf(721702, 721699), events.map { it.id })
    }

    @Test fun `without a map only a negative result is returned`() {
        detachMap()
        request(10)
        advance(400)
        assertNegativeAnswer()
    }

    private fun assertNegativeAnswer() {
        assertTrue(layouts.isEmpty())
        assertEquals(listOf(721702, 721699), events.map { it.id })
        @Suppress("DEPRECATION")
        assertEquals("false", events.first().payload!!.getParcelable<VDNaviDisplayArea>("data")!!.naviDisplayAreaResult)
        @Suppress("DEPRECATION")
        assertEquals("false", events.last().payload!!.getParcelable<VDNaviDisplayCluster>("data")!!.displayCluster)
    }

    @Test fun `stop unregisters the same endpoint and does not replay on restart`() {
        request(10)
        advance(400)
        val old = callback
        presence.stop()
        assertEquals(listOf(listOf(721705), emptyList()), subscriptions)
        assertEquals(listOf(721702, 721699, 721699), events.map { it.id })
        events.clear()
        presence.start(app)
        connection.onServiceConnected(name, service)
        presence.setCarPlayOwnsClusterMap(true)
        request(9, old)
        advance(1000)
        assertAvailability(true)
        request(9)
        advance(400)
        assertEquals(listOf(10, 9), layouts)
    }

    @Test fun `dead service and synchronous callbacks cannot move the window`() {
        request(10)
        connection.onServiceDisconnected(name)
        connection.onServiceConnected(name, service)
        request(10, code = 1)
        advance(500)
        assertAvailability(true)
        request(9)
        advance(400)
        assertEquals(listOf(9), layouts)
    }

    @Test fun `wheel subscription leaves circle to the instrument`() {
        val types = DesaySmsKeys.subscribeEvent().payload!!.getIntArray(VDKey.TYPE)!!
        assertTrue(VDValueKey.KEYCODE_PLAY_OR_PAUSE !in types)
        assertTrue(VDValueKey.KEYCODE_VR in types)
        assertTrue(VDValueKey.KEYCODE_ANSWER_PHONE in types)
    }

    @Test fun `manual recovery cannot override a real request or force a second area`() {
        request(9)
        presence.unfreezeMeter(10)
        advance(1000)
        presence.unfreezeMeter(10)
        advance(1000)
        assertEquals(listOf(9), layouts)
        assertEquals(listOf(721702, 721699, 721702, 721699), events.map { it.id })
    }
}
