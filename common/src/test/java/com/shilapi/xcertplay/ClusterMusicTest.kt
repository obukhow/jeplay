package com.shilapi.xcertplay

import android.app.Activity
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.Looper
import android.view.View
import android.widget.LinearLayout
import com.shilapi.xcertplay.media.CarPlayNowPlaying
import java.io.File
import java.time.Duration
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.util.ReflectionHelpers

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ClusterMusicTest {
    private val context get() = RuntimeEnvironment.getApplication()
    private fun idle() = shadowOf(Looper.getMainLooper()).idle()
    @Before fun clear() {
        context.getSharedPreferences("xcertplay_airplay", 0).edit().clear().commit()
        ClusterMusicWindow.setSmallWindow(false)
        ClusterMusicState.publish(CarPlayNowPlaying(), null)
        idle()
    }

    @Test fun temporaryExpiresDespitePositionAndLateArtworkThenNewTrackShowsAgain() {
        val controller = Robolectric.buildActivity(Activity::class.java).setup().visible()
        val view = ClusterMusicView(controller.get())
        controller.get().setContentView(view)
        ClusterMusicSettings.saveEnabled(context, false); idle()
        assertFalse(ClusterMusicSettings.enabled(context))
        ClusterMusicSettings.saveEnabled(context, true)
        ClusterMusicSettings.savePermanent(context, false)
        val track = CarPlayNowPlaying(title = "Song", artist = "Artist", playing = true)
        ClusterMusicState.publish(track, null); idle()
        assertEquals(View.VISIBLE, view.visibility)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(6))
        ClusterMusicState.publish(track.copy(elapsedMillis = 6_000), null); idle()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(3))
        assertEquals(View.GONE, view.visibility)
        val art = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
        ClusterMusicState.publish(track.copy(artworkTransferId = 7), art); idle()
        assertEquals(View.GONE, view.visibility)
        ClusterMusicState.publish(track.copy(title = "Next song"), null); idle()
        assertEquals(View.VISIBLE, view.visibility)
        ClusterMusicState.publish(CarPlayNowPlaying(), null); idle()
        assertEquals(View.GONE, view.visibility)
        controller.pause().stop().destroy()
    }

    @Test fun permanentKeepsCaptionAndCoverAndDisableAndDisconnectClearItAndReattachKeepsDeadline() {
        val controller = Robolectric.buildActivity(Activity::class.java).setup().visible()
        val view = ClusterMusicView(controller.get())
        controller.get().setContentView(view)
        ClusterMusicSettings.saveEnabled(context, true)
        ClusterMusicSettings.savePermanent(context, true)
        val track = CarPlayNowPlaying(title = "Paused song", artist = "Artist", playing = false)
        ClusterMusicState.publish(track, null); idle()
        assertEquals(View.VISIBLE, view.visibility)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(9))
        assertEquals(View.VISIBLE, view.visibility)
        ClusterMusicState.publish(track.copy(artworkTransferId = 7), Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)); idle()
        assertEquals(View.VISIBLE, view.visibility)
        ClusterMusicState.publish(track.copy(title = "New song"), null); idle()
        assertEquals(View.VISIBLE, view.visibility)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(9))
        assertEquals(View.VISIBLE, view.visibility)
        ClusterMusicSettings.saveEnabled(context, false); idle()
        assertEquals(View.GONE, view.visibility)
        ClusterMusicSettings.saveEnabled(context, true); idle()
        assertEquals(View.VISIBLE, view.visibility)
        ClusterMusicState.publish(CarPlayNowPlaying(), null); idle()
        assertEquals(View.GONE, view.visibility)
        ClusterMusicSettings.savePermanent(context, false); idle()
        ClusterMusicState.publish(track, null); idle()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(10))
        val replacement = ClusterMusicView(controller.get())
        controller.get().setContentView(replacement); idle()
        assertEquals(View.GONE, replacement.visibility)
        controller.pause().stop().destroy()
    }

    @Test fun smallWindowHidesAPermanentCardUntilTheTrackChanges() {
        ClusterMusicWindow.setSmallWindow(true)
        val controller = Robolectric.buildActivity(Activity::class.java).setup().visible()
        val view = ClusterMusicView(controller.get())
        controller.get().setContentView(view)
        ClusterMusicSettings.saveEnabled(context, true)
        ClusterMusicSettings.savePermanent(context, true)
        val track = CarPlayNowPlaying(title = "Song", artist = "Artist", playing = true)
        ClusterMusicState.publish(track, null); idle()
        assertEquals(View.VISIBLE, view.visibility)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(9))
        assertEquals(View.GONE, view.visibility)
        ClusterMusicState.publish(track.copy(elapsedMillis = 12_000), null); idle()
        assertEquals(View.GONE, view.visibility)
        ClusterMusicState.publish(track.copy(title = "Next song"), null); idle()
        assertEquals(View.VISIBLE, view.visibility)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(9))
        assertEquals(View.GONE, view.visibility)
        ClusterMusicWindow.setSmallWindow(false)
        assertEquals(View.VISIBLE, view.visibility)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(9))
        assertEquals(View.VISIBLE, view.visibility)
        controller.pause().stop().destroy()
    }

    @Test fun sameMillisecondTrackChangesHaveDistinctRevisionAndSettingsClamp() {
        val captured = mutableListOf<ClusterMusicState.Snapshot>()
        val stop = ClusterMusicState.observe { captured.add(it) }
        ClusterMusicState.publish(CarPlayNowPlaying(title = "A"), null)
        ClusterMusicState.publish(CarPlayNowPlaying(title = "B"), null); idle()
        assertNotEquals(captured[captured.lastIndex - 1].revision, captured.last().revision)
        stop()
        ClusterMusicSettings.save(context, "x", 999)
        ClusterMusicSettings.save(context, "y", -5)
        ClusterMusicSettings.save(context, "size", 999)
        assertEquals(95, ClusterMusicSettings.x(context))
        assertEquals(5, ClusterMusicSettings.y(context))
        assertEquals(150, ClusterMusicSettings.size(context))
        assertFalse(ClusterMusicSettings.backdrop(context))
        ClusterMusicSettings.saveBackdrop(context, true)
        assertTrue(ClusterMusicSettings.backdrop(context))
        ClusterMusicSettings.saveBackdrop(context, false)
        assertFalse(ClusterMusicSettings.backdrop(context))
    }

    @Test fun backdropPaintsAPlateAroundTheCoverAndCaption() {
        ClusterMusicSettings.saveEnabled(context, true)
        ClusterMusicSettings.savePermanent(context, true)
        ClusterMusicSettings.saveBackdrop(context, false)
        val controller = Robolectric.buildActivity(Activity::class.java).setup().visible()
        val card = ClusterMusicView(controller.get())
        controller.get().setContentView(card)
        val art = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(92, 70, 164)) }
        ClusterMusicState.publish(CarPlayNowPlaying(title = "Wooden Heart", artist = "Giallo"), art); idle()
        card.measure(View.MeasureSpec.makeMeasureSpec(1280, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(480, View.MeasureSpec.EXACTLY))
        card.layout(0, 0, 1280, 480)
        val without = snapshot(card)
        ClusterMusicSettings.saveBackdrop(context, true); idle()
        val with = snapshot(card)
        var plated = 0
        for (y in 0 until without.height step 2) for (x in 0 until without.width step 2) {
            if (Color.alpha(without.getPixel(x, y)) == 0 && Color.alpha(with.getPixel(x, y)) > 80) plated++
        }
        assertTrue(plated > 200)
        val side = ClusterMusicView.tileSide(1280, 480, ClusterMusicSettings.size(context))
        val coverLeft = (1280 * ClusterMusicSettings.x(context) / 100f - side / 2).coerceIn(0f, 1280 - side)
        val coverTop = (480 * ClusterMusicSettings.y(context) / 100f - side / 2).coerceIn(0f, 480 - side)
        val rim = with.getPixel((coverLeft + 2).toInt(), (coverTop + side / 2).toInt())
        assertEquals(Color.rgb(92, 70, 164), Color.rgb(Color.red(rim), Color.green(rim), Color.blue(rim)))
        var textRight = 0
        var plateRight = 0
        for (y in 0 until with.height) for (x in 0 until with.width) {
            val pixel = with.getPixel(x, y)
            if (Color.alpha(pixel) > 80) plateRight = maxOf(plateRight, x)
            if (Color.alpha(pixel) > 180 && Color.red(pixel) > 180 && Color.green(pixel) > 180 && Color.blue(pixel) > 180) {
                textRight = maxOf(textRight, x)
            }
        }
        assertTrue(textRight < plateRight)
        val shortPlateRight = plateRight
        ClusterMusicState.publish(CarPlayNowPlaying(title = "Hi", artist = "A"), art); idle()
        val short = snapshot(card)
        var shortRight = 0
        for (y in 0 until short.height) for (x in 0 until short.width) {
            if (Color.alpha(short.getPixel(x, y)) > 80) shortRight = maxOf(shortRight, x)
        }
        assertEquals(shortPlateRight, shortRight)
        write(card, "cluster-1280x480-with-backdrop")
        short.recycle()
        ClusterMusicSettings.saveBackdrop(context, false); idle()
        val restored = snapshot(card)
        assertEquals(without.getPixel(40, 40), restored.getPixel(40, 40))
        without.recycle(); with.recycle(); restored.recycle()
        controller.pause().stop().destroy()
    }

    @Test fun rendersRealSettingsCompactFullAndRtlWithLargeFontsAndClusterCard() {
        for ((locale, width) in listOf("es" to 600, "es" to 1280, "ar" to 600)) {
            RuntimeEnvironment.setQualifiers("$locale-w${width}dp-h960dp")
            val old = Configuration(context.resources.configuration)
            context.resources.updateConfiguration(Configuration(old).apply { fontScale = 1.5f }, context.resources.displayMetrics)
            ClusterMusicSettings.saveEnabled(context, true)
            val controller = Robolectric.buildActivity(DiPlayActivity::class.java,
                Intent(context, DiPlayActivity::class.java).putExtra("page", "settings")).setup()
            val activity = controller.get()
            activity.applicationInfo.flags = activity.applicationInfo.flags or android.content.pm.ApplicationInfo.FLAG_SUPPORTS_RTL
            val card = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundColor(Color.rgb(20, 27, 38))
                layoutDirection = if (locale == "ar") View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
            }
            ReflectionHelpers.callInstanceMethod<Unit>(activity, "clusterMusicControls",
                ReflectionHelpers.ClassParameter(LinearLayout::class.java, card))
            val px = (width * context.resources.displayMetrics.density).toInt()
            card.measure(View.MeasureSpec.makeMeasureSpec(px, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
            card.layout(0, 0, card.measuredWidth, card.measuredHeight)
            for (i in 0 until card.childCount) assertTrue(card.getChildAt(i).height > 0)
            write(card, "$locale-$width-settings")
            controller.pause().stop().destroy()
            context.resources.updateConfiguration(old, context.resources.displayMetrics)
        }
        RuntimeEnvironment.setQualifiers("es")
        ClusterMusicSettings.savePermanent(context, true)
        val controller = Robolectric.buildActivity(Activity::class.java).setup().visible()
        val card = ClusterMusicView(controller.get())
        controller.get().setContentView(card)
        val art = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(92, 70, 164)) }
        ClusterMusicState.publish(CarPlayNowPlaying(title = "Canción de prueba", artist = "Artista de prueba"), art); idle()
        card.measure(View.MeasureSpec.makeMeasureSpec(1280, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(480, View.MeasureSpec.EXACTLY))
        card.layout(0, 0, 1280, 480)
        write(card, "cluster-1280x480")
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(9))
        assertEquals(View.VISIBLE, card.visibility)
        write(card, "cluster-1280x480-with-caption")
        ClusterMusicSettings.saveBackdrop(context, true); idle()
        write(card, "cluster-1280x480-with-backdrop")
        controller.pause().stop().destroy()
    }

    @Test fun squareMatchesDefaultSpeedometerHeightAndFitsNarrowProjection() {
        val speed = com.shilapi.xcertplay.airplay.ClusterSpeedometerOverlay.rect(1280, 480, 82, 30, 50)
        assertEquals(speed.height.toFloat(), ClusterMusicView.tileSide(1280, 480, 100), 0.01f)
        assertTrue(ClusterMusicView.tileSide(60, 200, 150) <= 60f)
    }

    private fun snapshot(view: View): Bitmap {
        assertTrue(view.width > 0 && view.height > 0)
        return Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also {
            view.draw(Canvas(it))
        }
    }

    private fun write(view: View, name: String) {
        val bitmap = snapshot(view)
        val directory = File("build/reports/cluster-music-ui").apply { mkdirs() }
        File(directory, "$name.png").outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        bitmap.recycle()
    }
}
