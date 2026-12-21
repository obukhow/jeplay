package com.shilapi.xcertplay

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.SurfaceView
import android.view.TextureView
import android.view.View

/**
 * Climate-bar chrome follows the CarPlay picture the driver sees.
 * The requested day/night flag is only a fallback until a frame can be read:
 * the iPhone can stay dark while the head unit is still in day mode.
 */
object JaecooClimateDockLook {
    private const val SAMPLE_MS = 1_500L
    private const val RETRY_MS = 250L
    private const val SAMPLE_W = 64
    private const val SAMPLE_H = 36

    private val main = Handler(Looper.getMainLooper())
    private var generation = 0
    private var running = false
    private var inFlight = false
    private var picturedNight: Boolean? = null

    private var activity: Activity? = null
    private var video: View? = null
    private var surface: SurfaceView? = null
    private var dockHeightPx = 0
    private var fallbackNight = false

    private val tick = Runnable { sample() }
    private val copyTimeout = Runnable {
        if (!inFlight) return@Runnable
        inFlight = false
        generation++
        if (running) schedule(RETRY_MS)
    }

    fun current(fallback: Boolean): Boolean = picturedNight ?: fallback

    fun sync(
        activity: Activity,
        enabled: Boolean,
        video: View?,
        surface: SurfaceView?,
        dockHeightPx: Int,
        fallbackNight: Boolean,
    ): Boolean {
        this.fallbackNight = fallbackNight
        if (!enabled) {
            stopSampling()
            return current(fallbackNight)
        }
        this.activity = activity
        this.video = video
        this.surface = surface
        this.dockHeightPx = dockHeightPx.coerceAtLeast(0)
        if (!running) {
            running = true
            generation++
            main.removeCallbacks(tick)
            main.post(tick)
        }
        return current(fallbackNight)
    }

    fun bind(video: View?, surface: SurfaceView?) {
        if (!running) return
        this.video = video
        this.surface = surface
    }

    fun stop() {
        stopSampling()
    }

    private fun stopSampling() {
        running = false
        inFlight = false
        generation++
        activity = null
        video = null
        surface = null
        main.removeCallbacks(tick)
        main.removeCallbacks(copyTimeout)
    }

    private fun sample() {
        if (!running || inFlight) return
        val host = activity
        if (host == null || host.isFinishing || host.isDestroyed) {
            stopSampling()
            return
        }
        val surfaceView = surface
        if (surfaceView != null) {
            sampleSurface(surfaceView)
            return
        }
        val texture = video as? TextureView
        if (texture == null || texture.width <= 0 || texture.height <= 0 || !texture.isAvailable) {
            schedule(RETRY_MS)
            return
        }
        val picture = runCatching { texture.getBitmap(SAMPLE_W, SAMPLE_H) }.getOrNull()
        if (picture == null) {
            schedule(RETRY_MS)
            return
        }
        accept(picture, excludeBottom(texture.height, picture.height))
        schedule(SAMPLE_MS)
    }

    private fun sampleSurface(surfaceView: SurfaceView) {
        val width = surfaceView.width
        val height = surfaceView.height
        if (width <= 0 || height <= 0 || !surfaceView.holder.surface.isValid) {
            schedule(RETRY_MS)
            return
        }
        val bottom = contentBottom(height)
        val picture = Bitmap.createBitmap(SAMPLE_W, SAMPLE_H, Bitmap.Config.ARGB_8888)
        val token = generation
        inFlight = true
        val started = runCatching {
            PixelCopy.request(
                surfaceView,
                Rect(0, 0, width, bottom),
                picture,
                { result ->
                    main.removeCallbacks(copyTimeout)
                    if (token != generation) {
                        picture.recycle()
                        return@request
                    }
                    inFlight = false
                    if (result == PixelCopy.SUCCESS) {
                        accept(picture, excludeBottomPx = 0)
                    } else {
                        picture.recycle()
                    }
                    if (running) schedule(if (result == PixelCopy.SUCCESS) SAMPLE_MS else RETRY_MS)
                },
                main,
            )
        }.isSuccess
        if (!started) {
            inFlight = false
            picture.recycle()
            schedule(RETRY_MS)
        } else {
            main.postDelayed(copyTimeout, 1_000L)
        }
    }

    private fun accept(picture: Bitmap, excludeBottomPx: Int) {
        val night = JaecooClimateDockTheme.nightFromLuma(
            JaecooClimateDockTheme.luma(picture, excludeBottomPx),
            picturedNight,
        )
        picture.recycle()
        if (picturedNight == night) return
        picturedNight = night
        JaecooClimateDockHost.applyNight(night)
    }

    private fun contentBottom(viewHeight: Int): Int {
        if (viewHeight <= 1) return 1
        val reserved = dockHeightPx.coerceAtMost(viewHeight / 3)
        return (viewHeight - reserved).coerceAtLeast(viewHeight / 2)
    }

    private fun excludeBottom(viewHeight: Int, bitmapHeight: Int): Int {
        if (viewHeight <= 0 || bitmapHeight <= 0) return 0
        val kept = contentBottom(viewHeight)
        val excluded = viewHeight - kept
        return (excluded.toFloat() / viewHeight * bitmapHeight).toInt().coerceIn(0, bitmapHeight - 1)
    }

    private fun schedule(delayMs: Long) {
        main.removeCallbacks(tick)
        if (running) main.postDelayed(tick, delayMs)
    }
}
