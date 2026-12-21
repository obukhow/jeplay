package com.shilapi.xcertplay

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.DragEvent
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.shilapi.xcertplay.host.R
import com.shilapi.xcertplay.hud.DesayHvacClient
import com.shilapi.xcertplay.hud.DesayHvacCodes
import com.shilapi.xcertplay.hud.DesayHvacTemp
import com.shilapi.xcertplay.hud.DesayRvcClient

/**
 * JeHome-style climate bar drawn in the reserved dock band.
 * Long-press a slot to reassign climate actions or apps.
 */
class JaecooClimateDockBar(
    private val activity: Activity,
    night: Boolean,
) : FrameLayout(activity) {
    private val store = JaecooClimateDockSlots(activity)
    private val hvac = DesayHvacClient()
    private val rvc = DesayRvcClient()
    private val main = Handler(Looper.getMainLooper())
    private val levels = mutableMapOf<String, Int>()
    private val leftSlots = mutableListOf<FrameLayout>()
    private val rightSlots = mutableListOf<FrameLayout>()
    private val fanPips = mutableListOf<View>()

    private var driverStep = 7
    private var passengerStep = 7
    private var fanLevel = 3
    private var climatePowerOn = true
    private var editing = false
    private var pendingAssign: String? = null
    private var palette: View? = null

    private var night = night
    private val tintedText = mutableListOf<TextView>()
    private val dividers = mutableListOf<View>()

    private lateinit var driverValue: TextView
    private lateinit var passengerValue: TextView
    private lateinit var driverMinus: TextView
    private lateinit var driverPlus: TextView
    private lateinit var passengerMinus: TextView
    private lateinit var passengerPlus: TextView
    private lateinit var leftHost: LinearLayout
    private lateinit var rightHost: LinearLayout
    private lateinit var barRow: LinearLayout
    private lateinit var chrome: FrameLayout
    private lateinit var fanIcon: ImageView

    private val poll = object : Runnable {
        override fun run() {
            syncFromCar()
            main.postDelayed(this, POLL_MS)
        }
    }

    init {
        setBackgroundColor(Color.TRANSPARENT)
        isClickable = true
        hvac.initialize(activity)
        rvc.initialize(activity)
        barRow = buildBar()
        chrome = FrameLayout(activity).apply {
            clipToOutline = true
            addView(
                barRow,
                LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT),
            )
        }
        addView(
            chrome,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT).also {
                val h = dp(JaecooClimateDockTheme.INSET_H_DP)
                val v = dp(JaecooClimateDockTheme.INSET_V_DP)
                it.setMargins(h, v, h, v)
            },
        )
        applyNight(night)
        rebuildSlots()
        main.post(poll)
    }

    fun applyNight(night: Boolean) {
        if (this.night == night && chrome.background != null) return
        this.night = night
        chrome.background = GradientDrawable().apply {
            setColor(JaecooClimateDockTheme.plate(night))
            cornerRadius = dp(JaecooClimateDockTheme.CORNER_DP).toFloat()
        }
        val text = JaecooClimateDockTheme.text(night)
        tintedText.forEach { it.setTextColor(text) }
        dividers.forEach { it.setBackgroundColor(JaecooClimateDockTheme.divider(night)) }
        if (::fanIcon.isInitialized) {
            fanIcon.setImageResource(JaecooClimateDockTheme.icon(activity, R.drawable.oem_fan, night))
        }
        applyTempAppearance()
        refreshFanPips()
        if (::leftHost.isInitialized) rebuildSlots()
        if (editing) {
            hidePalette()
            showPalette()
        }
    }

    fun release() {
        main.removeCallbacks(poll)
        hidePalette()
        hvac.release()
        rvc.release()
    }

    private fun buildBar(): LinearLayout {
        val row = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), 0, dp(10), 0)
        }
        row.addView(tempZone(driver = true))
        row.addView(divider())
        leftHost = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL or Gravity.START
        }
        row.addView(leftHost, LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        row.addView(fanControl())
        rightHost = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL or Gravity.END
        }
        row.addView(rightHost, LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        row.addView(divider())
        row.addView(tempZone(driver = false))
        return row
    }

    private fun tempZone(driver: Boolean): LinearLayout {
        val zone = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val minus = tempButton("‹") {
            ensureClimateOn()
            applyTempStep(driver, (if (driver) driverStep else passengerStep) - 1)
        }
        val value = TextView(activity).apply {
            text = DesayHvacTemp.formatCelsius(if (driver) driverStep else passengerStep)
            setTextColor(JaecooClimateDockTheme.text(night))
            textSize = 26f
            gravity = Gravity.CENTER
            includeFontPadding = false
            setOnClickListener { hvac.openOemPanel(activity) }
            setOnLongClickListener {
                hvac.openOemPanel(activity)
                true
            }
        }
        tintedText += value
        if (driver) {
            driverValue = value
            driverMinus = minus
            driverPlus = tempButton("›") {
                ensureClimateOn()
                applyTempStep(true, driverStep + 1)
            }
        } else {
            passengerValue = value
            passengerMinus = minus
            passengerPlus = tempButton("›") {
                ensureClimateOn()
                applyTempStep(false, passengerStep + 1)
            }
        }
        val plus = if (driver) driverPlus else passengerPlus
        zone.addView(minus, LinearLayout.LayoutParams(dp(28), LayoutParams.MATCH_PARENT))
        zone.addView(value, LinearLayout.LayoutParams(dp(64), LayoutParams.MATCH_PARENT))
        zone.addView(plus, LinearLayout.LayoutParams(dp(28), LayoutParams.MATCH_PARENT))
        return zone
    }

    private fun tempButton(label: String, click: () -> Unit): TextView =
        TextView(activity).apply {
            text = label
            setTextColor(JaecooClimateDockTheme.text(night))
            textSize = 26f
            gravity = Gravity.CENTER
            includeFontPadding = false
            scaleY = 1.55f
            setOnClickListener { click() }
        }

    private fun divider(): View = View(activity).apply {
        setBackgroundColor(JaecooClimateDockTheme.divider(night))
        layoutParams = LinearLayout.LayoutParams(dp(1), dp(40)).also {
            it.marginStart = dp(8)
            it.marginEnd = dp(8)
        }
        dividers += this
    }

    private fun fanControl(): LinearLayout {
        val fan = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(10), 0, dp(10), 0)
            setOnLongClickListener {
                hvac.openOemPanel(activity)
                true
            }
        }
        val icon = ImageView(activity).apply {
            setImageResource(JaecooClimateDockTheme.icon(activity, R.drawable.oem_fan, night))
            scaleType = ImageView.ScaleType.FIT_CENTER
            setOnClickListener {
                ensureClimateOn()
                val next = if (fanLevel >= DesayHvacCodes.Fan.MAX) DesayHvacCodes.Fan.MIN else fanLevel + 1
                setFanLevel(next)
            }
        }
        fanIcon = icon
        fan.addView(icon, LinearLayout.LayoutParams(dp(32), dp(32)))
        val pips = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        repeat(DesayHvacCodes.Fan.MAX) { index ->
            val pip = View(activity)
            pip.setOnClickListener {
                ensureClimateOn()
                setFanLevel(index + 1)
            }
            val lp = LinearLayout.LayoutParams(dp(6), dp(8))
            if (index > 0) lp.marginStart = dp(3)
            pips.addView(pip, lp)
            fanPips += pip
        }
        fan.addView(pips, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).also {
            it.topMargin = dp(4)
        })
        refreshFanPips()
        return fan
    }

    private fun rebuildSlots() {
        leftHost.removeAllViews()
        rightHost.removeAllViews()
        leftSlots.clear()
        rightSlots.clear()
        store.left().forEachIndexed { index, id ->
            leftSlots += addSlot(leftHost, "L", index, id)
        }
        store.right().forEachIndexed { index, id ->
            rightSlots += addSlot(rightHost, "R", index, id)
        }
    }

    private fun addSlot(host: LinearLayout, side: String, index: Int, slotId: String?): FrameLayout {
        val slot = FrameLayout(activity)
        addSlotFace(slot, labelSp = 16f)
        bindSlot(slot, slotId)
        slot.setOnClickListener {
            if (editing) {
                val assign = pendingAssign
                if (assign != null) {
                    if (side == "L") store.setLeft(index, assign) else store.setRight(index, assign)
                    pendingAssign = null
                    rebuildSlots()
                } else {
                    showSlotEditor(side, index)
                }
                return@setOnClickListener
            }
            val id = currentSlotId(side, index)
            when {
                id.isNullOrBlank() ->
                    Toast.makeText(activity, R.string.jaecoo_dock_edit_hold_hint, Toast.LENGTH_SHORT).show()
                JaecooClimateDockSlots.isApp(id) -> launchApp(id)
                else -> JaecooClimateDockAction.fromId(id)?.let { activate(it) }
            }
        }
        slot.setOnLongClickListener {
            enterEditMode()
            true
        }
        slot.setOnDragListener { v, event ->
            when (event.action) {
                DragEvent.ACTION_DRAG_STARTED -> editing
                DragEvent.ACTION_DRAG_ENTERED -> {
                    v.alpha = 0.7f
                    true
                }
                DragEvent.ACTION_DRAG_EXITED, DragEvent.ACTION_DRAG_ENDED -> {
                    v.alpha = 1f
                    true
                }
                DragEvent.ACTION_DROP -> {
                    v.alpha = 1f
                    val actionId = event.clipData?.getItemAt(0)?.text?.toString()
                    if (side == "L") store.setLeft(index, actionId) else store.setRight(index, actionId)
                    rebuildSlots()
                    true
                }
                else -> false
            }
        }
        val size = (height.takeIf { it > 0 } ?: dp(110)) - dp(JaecooClimateDockTheme.INSET_V_DP * 2 + 12)
        host.addView(slot, LinearLayout.LayoutParams(size.coerceAtLeast(dp(56)), LayoutParams.MATCH_PARENT).also {
            it.marginStart = dp(2)
            it.marginEnd = dp(2)
        })
        return slot
    }

    /** Icon, label and empty placeholder. Palette tiles use the same three children. */
    private fun addSlotFace(slot: FrameLayout, labelSp: Float) {
        val icon = ImageView(activity).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        val label = TextView(activity).apply {
            setTextColor(JaecooClimateDockTheme.text(night))
            textSize = labelSp
            gravity = Gravity.CENTER
        }
        val empty = TextView(activity).apply {
            text = "+"
            setTextColor(JaecooClimateDockTheme.muted(night))
            textSize = 22f
            gravity = Gravity.CENTER
        }
        slot.addView(icon, LayoutParams(dp(32), dp(32), Gravity.CENTER))
        slot.addView(label, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        slot.addView(empty, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    private fun bindSlot(slot: FrameLayout, slotId: String?) {
        val icon = slot.getChildAt(0) as? ImageView ?: return
        val label = slot.getChildAt(1) as? TextView ?: return
        val empty = slot.getChildAt(2) as? TextView ?: return
        if (slotId.isNullOrBlank()) {
            icon.visibility = GONE
            label.visibility = GONE
            empty.visibility = VISIBLE
            empty.setTextColor(JaecooClimateDockTheme.muted(night))
            slot.background = if (editing) editBackground() else null
            return
        }
        empty.visibility = GONE
        if (JaecooClimateDockSlots.isApp(slotId)) {
            label.visibility = GONE
            icon.visibility = VISIBLE
            icon.setImageDrawable(activity.packageManager.getApplicationIconSafe(JaecooClimateDockSlots.appPackage(slotId)))
            slot.background = if (editing) editBackground() else null
            return
        }
        val action = JaecooClimateDockAction.fromId(slotId)
        if (action == null) {
            icon.visibility = GONE
            label.visibility = GONE
            empty.visibility = VISIBLE
            empty.setTextColor(JaecooClimateDockTheme.muted(night))
            slot.background = if (editing) editBackground() else null
            return
        }
        val level = levels[action.id] ?: 0
        if (action.textRes != 0) {
            icon.visibility = GONE
            label.visibility = VISIBLE
            label.setText(action.textRes)
            label.setTextColor(JaecooClimateDockTheme.text(night))
        } else {
            label.visibility = GONE
            icon.visibility = VISIBLE
            val icons = action.levelIcons
            val raw = if (icons == null) action.iconRes else icons[level.coerceIn(0, icons.lastIndex)]
            icon.setImageResource(JaecooClimateDockTheme.icon(activity, raw, night))
        }
        slot.background = when {
            editing -> editBackground()
            action.kind != JaecooClimateDockActionKind.LAUNCH && level > 0 -> activeBackground()
            else -> null
        }
    }

    private fun currentSlotId(side: String, index: Int): String? =
        if (side == "L") store.left().getOrNull(index) else store.right().getOrNull(index)

    private fun activate(action: JaecooClimateDockAction) {
        if (action.kind == JaecooClimateDockActionKind.LAUNCH) {
            if (action == JaecooClimateDockAction.AROUND_VIEW) openAroundView()
            return
        }
        val current = levels[action.id] ?: 0
        val next = when (action.kind) {
            JaecooClimateDockActionKind.LEVEL_0_3 -> (current + 1) % 4
            JaecooClimateDockActionKind.TOGGLE -> if (current == 0) 1 else 0
            JaecooClimateDockActionKind.LAUNCH -> 0
        }
        levels[action.id] = next
        val wire = when (action.kind) {
            JaecooClimateDockActionKind.LEVEL_0_3 -> next
            JaecooClimateDockActionKind.TOGGLE -> action.wireFromLevel(next)
            JaecooClimateDockActionKind.LAUNCH -> 0
        }
        hvac.send(action.module, action.cmd, wire)
        if (action == JaecooClimateDockAction.CLIMATE_POWER) {
            climatePowerOn = next == 1
            applyTempAppearance()
            refreshFanPips()
        }
        rebuildSlots()
    }

    private fun enterEditMode() {
        if (editing) return
        editing = true
        rebuildSlots()
        showPalette()
    }

    private fun exitEditMode() {
        editing = false
        pendingAssign = null
        hidePalette()
        rebuildSlots()
    }

    private fun showPalette() {
        if (palette != null) return
        val wrap = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(JaecooClimateDockTheme.palette(night))
                cornerRadius = dp(JaecooClimateDockTheme.CORNER_DP).toFloat()
            }
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }
        val header = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(
            TextView(activity).apply {
                text = activity.getString(R.string.jaecoo_dock_edit_hint)
                setTextColor(JaecooClimateDockTheme.muted(night))
                textSize = 14f
            },
            LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f),
        )
        header.addView(
            TextView(activity).apply {
                text = activity.getString(R.string.jaecoo_dock_pick_app)
                setTextColor(JaecooClimateDockTheme.text(night))
                textSize = 14f
                setPadding(dp(12), dp(8), dp(12), dp(8))
                setOnClickListener { pickAppForPendingSlot() }
            },
        )
        header.addView(
            TextView(activity).apply {
                text = activity.getString(R.string.jaecoo_dock_clear_slot)
                setTextColor(JaecooClimateDockTheme.text(night))
                textSize = 14f
                setPadding(dp(12), dp(8), dp(12), dp(8))
                setOnClickListener { pendingAssign = "" }
            },
        )
        header.addView(
            TextView(activity).apply {
                text = activity.getString(R.string.jaecoo_dock_done_edit)
                setTextColor(JaecooClimateDockTheme.text(night))
                textSize = 14f
                setPadding(dp(16), dp(8), dp(16), dp(8))
                background = activeBackground()
                setOnClickListener { exitEditMode() }
            },
        )
        wrap.addView(header)
        val row = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
        JaecooClimateDockAction.palette.forEach { action ->
            val item = FrameLayout(activity)
            addSlotFace(item, labelSp = 14f)
            bindSlot(item, action.id)
            item.background = null
            item.setOnClickListener {
                pendingAssign = action.id
                Toast.makeText(activity, R.string.jaecoo_dock_tap_slot, Toast.LENGTH_SHORT).show()
            }
            item.setOnLongClickListener {
                val data = ClipData.newPlainText("bar_action", action.id)
                it.startDragAndDrop(data, DragShadowBuilder(it), action.id, 0)
                true
            }
            row.addView(item, LinearLayout.LayoutParams(dp(64), dp(64)).also { it.marginEnd = dp(6) })
        }
        val scroller = HorizontalScrollView(activity).apply {
            isHorizontalScrollBarEnabled = false
            addView(row)
        }
        wrap.addView(scroller, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).also {
            it.topMargin = dp(8)
        })
        val parent = parent as? ViewGroup ?: return
        parent.addView(
            wrap,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM).also {
                it.bottomMargin = height.coerceAtLeast(dp(110))
            },
        )
        palette = wrap
    }

    private fun hidePalette() {
        val view = palette ?: return
        (view.parent as? ViewGroup)?.removeView(view)
        palette = null
    }

    private fun showSlotEditor(side: String, index: Int) {
        val labels = arrayOf(
            activity.getString(R.string.jaecoo_dock_pick_app),
            activity.getString(R.string.jaecoo_dock_clear_slot),
        )
        AlertDialog.Builder(activity)
            .setItems(labels) { _, which ->
                when (which) {
                    0 -> pickApp(side, index)
                    1 -> {
                        if (side == "L") store.setLeft(index, null) else store.setRight(index, null)
                        rebuildSlots()
                    }
                }
            }
            .show()
    }

    private fun pickAppForPendingSlot() {
        pickApp(null, -1)
    }

    private fun pickApp(side: String?, index: Int) {
        val pm = activity.packageManager
        val launch = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = pm.queryIntentActivities(launch, PackageManager.MATCH_ALL)
            .map { it.activityInfo }
            .distinctBy { it.packageName }
            .sortedBy { it.loadLabel(pm).toString().lowercase() }
        if (apps.isEmpty()) {
            Toast.makeText(activity, R.string.jaecoo_dock_no_apps, Toast.LENGTH_SHORT).show()
            return
        }
        val labels = apps.map { it.loadLabel(pm).toString() }.toTypedArray()
        AlertDialog.Builder(activity)
            .setTitle(R.string.jaecoo_dock_pick_app)
            .setItems(labels) { _, which ->
                val info = apps[which]
                val id = JaecooClimateDockSlots.appId(info.packageName, info.name)
                if (side != null && index >= 0) {
                    if (side == "L") store.setLeft(index, id) else store.setRight(index, id)
                    rebuildSlots()
                } else {
                    pendingAssign = id
                    Toast.makeText(activity, R.string.jaecoo_dock_tap_slot, Toast.LENGTH_SHORT).show()
                }
            }
            .show()
    }

    private fun launchApp(slotId: String) {
        val pkg = JaecooClimateDockSlots.appPackage(slotId)
        val activityName = JaecooClimateDockSlots.appActivity(slotId)
        val intent = if (activityName != null) {
            Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER)
                .setClassName(pkg, activityName)
        } else {
            activity.packageManager.getLaunchIntentForPackage(pkg)
        }
        if (intent == null) {
            Toast.makeText(activity, R.string.jaecoo_dock_app_missing, Toast.LENGTH_SHORT).show()
            return
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { activity.startActivity(intent) }
            .onFailure {
                Toast.makeText(activity, R.string.jaecoo_dock_app_missing, Toast.LENGTH_SHORT).show()
            }
    }

    private fun openAroundView() {
        if (!rvc.available(activity) || !rvc.openAroundView()) {
            Toast.makeText(activity, R.string.jaecoo_dock_360_missing, Toast.LENGTH_SHORT).show()
        }
    }

    private fun setFanLevel(level: Int) {
        fanLevel = level.coerceIn(DesayHvacCodes.Fan.MIN, DesayHvacCodes.Fan.MAX)
        hvac.sendHvac(DesayHvacCodes.HvacCmd.FAN, fanLevel)
        refreshFanPips()
    }

    private fun refreshFanPips() {
        val activeCount = if (climatePowerOn) fanLevel else 0
        fanPips.forEachIndexed { i, pip ->
            pip.setBackgroundResource(
                when {
                    night && i < activeCount -> R.drawable.jaecoo_dock_fan_pip_on
                    night -> R.drawable.jaecoo_dock_fan_pip_off
                    i < activeCount -> R.drawable.jaecoo_dock_fan_pip_on_light
                    else -> R.drawable.jaecoo_dock_fan_pip_off_light
                },
            )
            pip.alpha = if (climatePowerOn) 1f else 0.45f
        }
    }

    private fun ensureClimateOn() {
        if (climatePowerOn) return
        climatePowerOn = true
        levels[JaecooClimateDockAction.CLIMATE_POWER.id] = 1
        hvac.sendHvac(DesayHvacCodes.HvacCmd.POWER, DesayHvacCodes.HvacValue.POWER_ON)
        applyTempAppearance()
        rebuildSlots()
        refreshFanPips()
    }

    private fun applyTempStep(driver: Boolean, step: Int) {
        val next = step.coerceIn(0, DesayHvacTemp.MAX_STEP_WHOLE)
        if (driver) {
            if (driverStep == next) return
            driverStep = next
            hvac.sendHvac(DesayHvacCodes.HvacCmd.TEMPERATURE, driverStep)
        } else {
            if (passengerStep == next) return
            passengerStep = next
            hvac.sendHvac(DesayHvacCodes.HvacCmd.TEMP_PASSENGER, passengerStep)
        }
        bindTempLabels()
        applyTempAppearance()
    }

    private fun applyTempAppearance() {
        val color = if (climatePowerOn) {
            JaecooClimateDockTheme.text(night)
        } else {
            JaecooClimateDockTheme.muted(night)
        }
        driverValue.setTextColor(color)
        passengerValue.setTextColor(color)
        driverMinus.setTextColor(color)
        driverPlus.setTextColor(color)
        passengerMinus.setTextColor(color)
        passengerPlus.setTextColor(color)
        if (::fanIcon.isInitialized) fanIcon.alpha = if (climatePowerOn) 1f else 0.45f
    }

    private fun bindTempLabels() {
        driverValue.text = DesayHvacTemp.formatCelsius(driverStep)
        passengerValue.text = DesayHvacTemp.formatCelsius(passengerStep)
    }

    private fun syncFromCar() {
        hvac.readHvac(DesayHvacCodes.HvacCmd.TEMPERATURE)?.let {
            if (it in 0..DesayHvacTemp.MAX_STEP_WHOLE) driverStep = it
        }
        hvac.read(DesayHvacCodes.MODULE_HVAC, DesayHvacCodes.HvacCmd.TEMP_PASSENGER)?.let {
            if (it in 0..DesayHvacTemp.MAX_STEP_WHOLE) passengerStep = it
        }
        hvac.readHvac(DesayHvacCodes.HvacCmd.FAN)?.let {
            if (it in DesayHvacCodes.Fan.MIN..DesayHvacCodes.Fan.MAX) fanLevel = it
        }
        for (action in JaecooClimateDockAction.entries) {
            if (action.kind == JaecooClimateDockActionKind.LAUNCH) continue
            hvac.read(action.module, action.cmd)?.let { raw ->
                levels[action.id] = action.levelFromWire(raw)
            }
        }
        climatePowerOn = (levels[JaecooClimateDockAction.CLIMATE_POWER.id] ?: 1) == 1
        bindTempLabels()
        applyTempAppearance()
        refreshFanPips()
        store.left().forEachIndexed { i, id -> leftSlots.getOrNull(i)?.let { bindSlot(it, id) } }
        store.right().forEachIndexed { i, id -> rightSlots.getOrNull(i)?.let { bindSlot(it, id) } }
    }

    private fun editBackground() = GradientDrawable().apply {
        setColor(JaecooClimateDockTheme.slotEdit(night))
        setStroke(dp(2), Color.parseColor("#3D8BFF"))
        cornerRadius = dp(14).toFloat()
    }

    private fun activeBackground() = GradientDrawable().apply {
        setColor(JaecooClimateDockTheme.slotActive(night))
        cornerRadius = dp(14).toFloat()
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    companion object {
        private const val POLL_MS = 1000L
    }
}

private fun PackageManager.getApplicationIconSafe(packageName: String) =
    runCatching { getApplicationIcon(packageName) }.getOrNull()
