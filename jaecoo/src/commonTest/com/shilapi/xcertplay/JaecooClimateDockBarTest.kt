package com.shilapi.xcertplay

import android.app.Activity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class JaecooClimateDockBarTest {
    @Test fun longPressOnASlotOpensTheEditorWithoutCrashing() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val bar = JaecooClimateDockBar(activity, night = true)
        activity.setContentView(bar, ViewGroup.LayoutParams(1920, 110))
        bar.measure(
            View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(110, View.MeasureSpec.EXACTLY),
        )
        bar.layout(0, 0, 1920, 110)
        val slot = firstSlot(bar)
        assertTrue(slot.performLongClick())
        assertTrue(paletteVisible(activity))
        bar.release()
    }

    private fun firstSlot(root: View): FrameLayout {
        val found = ArrayList<FrameLayout>()
        collectSlots(root, found)
        return found.first { it.childCount == 3 && it.isLongClickable }
    }

    private fun collectSlots(view: View, out: MutableList<FrameLayout>) {
        if (view is FrameLayout && view.childCount == 3) out += view
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) collectSlots(view.getChildAt(i), out)
        }
    }

    private fun paletteVisible(activity: Activity): Boolean {
        val content = activity.findViewById<ViewGroup>(android.R.id.content)
        return content.childCount > 1 || hasEditorChrome(content)
    }

    private fun hasEditorChrome(view: View): Boolean {
        if (view is android.widget.TextView && view.text == activityString(view, "jaecoo_dock_done_edit")) {
            return true
        }
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) if (hasEditorChrome(view.getChildAt(i))) return true
        }
        return false
    }

    private fun activityString(view: View, name: String): String {
        val id = view.resources.getIdentifier(name, "string", view.context.packageName)
        return if (id != 0) view.context.getString(id) else ""
    }
}
