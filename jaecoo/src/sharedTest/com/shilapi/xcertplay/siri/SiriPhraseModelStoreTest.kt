package com.shilapi.xcertplay.siri

import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class SiriPhraseModelStoreTest {
    private val app: Context get() = RuntimeEnvironment.getApplication()

    @Test fun notReadyWithoutFiles() {
        assertFalse(SiriPhraseModelStore.isReady(app))
        assertEquals(SiriPhraseModelStore.Status.MISSING, SiriPhraseModelStore.status(app))
        assertEquals("vosk=missing", SiriPhraseModelStore.statusLine(app))
    }

    @Test fun readyRequiresMarkerAndLayout() {
        val dir = SiriPhraseModelStore.modelDir(app)
        dir.mkdirs()
        java.io.File(dir, "am").mkdir()
        java.io.File(dir, "graph").mkdir()
        java.io.File(dir, "conf").mkdir()
        assertFalse(SiriPhraseModelStore.isReady(app))
        java.io.File(dir, ".ready").writeText("ok\n")
        assertEquals(SiriPhraseModelStore.Status.READY, SiriPhraseModelStore.status(app))
        assertEquals("vosk=ready", SiriPhraseModelStore.statusLine(app))
    }
}
