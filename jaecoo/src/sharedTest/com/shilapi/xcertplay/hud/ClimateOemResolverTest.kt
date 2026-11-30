package com.shilapi.xcertplay.hud

import android.content.ComponentName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class ClimateOemResolverTest {
    @Test fun parseFlattenedComponent() {
        val c = ClimateOemResolver.parseComponent("com.desaysv.svhvac/.MainActivity")
        assertEquals(ComponentName("com.desaysv.svhvac", "com.desaysv.svhvac.MainActivity"), c)
    }

    @Test fun parsePackageSlashClass() {
        val c = ClimateOemResolver.parseComponent("com.android.car.hvac/com.android.car.hvac.HvacActivity")
        assertEquals(ComponentName("com.android.car.hvac", "com.android.car.hvac.HvacActivity"), c)
    }

    @Test fun parseBlankIsNull() {
        assertNull(ClimateOemResolver.parseComponent(null))
        assertNull(ClimateOemResolver.parseComponent("  "))
    }

    @Test fun candidatePackagesAreDocumentedOemTargets() {
        assertEquals(
            listOf("com.desaysv.svhvac", "com.android.car.hvac"),
            ClimateOemResolver.CANDIDATE_PACKAGES,
        )
    }
}
