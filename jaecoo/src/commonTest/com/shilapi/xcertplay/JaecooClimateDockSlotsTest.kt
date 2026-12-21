package com.shilapi.xcertplay

import android.app.Application
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class JaecooClimateDockSlotsTest {
    private lateinit var app: Application

    @Before fun setup() {
        app = RuntimeEnvironment.getApplication()
        app.getSharedPreferences("jaecoo_climate_dock_slots", 0).edit().clear().commit()
    }

    @Test fun defaultsPutSeatHeatOnTheOuterSlots() {
        val store = JaecooClimateDockSlots(app)
        assertEquals(JaecooClimateDockAction.SEAT_HEAT_DRIVER.id, store.left()[0])
        assertNull(store.left()[1])
        assertEquals(JaecooClimateDockAction.SEAT_HEAT_PASSENGER.id, store.right().last())
        assertNull(store.right()[0])
    }

    @Test fun assignedSlotsPersist() {
        val store = JaecooClimateDockSlots(app)
        store.setLeft(1, JaecooClimateDockAction.RECIRC.id)
        store.setRight(0, JaecooClimateDockSlots.appId("com.example.app"))
        val again = JaecooClimateDockSlots(app)
        assertEquals(JaecooClimateDockAction.RECIRC.id, again.left()[1])
        assertEquals("app:com.example.app", again.right()[0])
        store.setLeft(1, null)
        assertNull(JaecooClimateDockSlots(app).left()[1])
    }
}
