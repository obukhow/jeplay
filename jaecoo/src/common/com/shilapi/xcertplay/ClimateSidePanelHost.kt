package com.shilapi.xcertplay

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.shilapi.xcertplay.hud.ClimateOemResolver
import com.shilapi.xcertplay.hud.DesayHvacClient
import com.shilapi.xcertplay.hud.DesayHvacCodes

/**
 * Compact climate UI for the passenger-side third, styled after Desay SVHvac:
 * dark glass chips, large temperature, HVAC / Seat tabs, heat level pips.
 * Still drives carinfo VDB (Phase 2); optional OEM fullscreen sheet.
 */
class ClimateSidePanelHost(
    context: Context,
    private val primaryColor: () -> Int,
    private val secondaryColor: () -> Int,
    private val night: () -> Boolean = { true },
) : LinearLayout(context) {
    private val hvac = DesayHvacClient()
    private val embed = ClimateOemEmbedView(context)
    private val pages = FrameLayout(context)
    private val climatePage: LinearLayout
    private val seatsPage: LinearLayout
    private lateinit var tabHvac: TextView
    private lateinit var tabSeat: TextView
    private lateinit var tempLabel: TextView
    private lateinit var fanPips: TextView
    private lateinit var powerChip: TextView
    private lateinit var acChip: TextView
    private lateinit var autoChip: TextView
    private lateinit var driverHeat: TextView
    private lateinit var passengerHeat: TextView

    private var page = PAGE_HVAC
    private var powerOn = true
    private var acOn = false
    private var autoOn = false
    private var tempLevel = 22
    private var fanLevel = 3
    private var seatDriverLevel = 0
    private var seatPassengerLevel = 0

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        setPadding(dp(4), 0, dp(4), 0)
        hvac.initialize(context.applicationContext)

        addView(buildTabs(), LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        val embedFrame = FrameLayout(context).apply {
            addView(embed, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
            visibility = View.GONE
        }
        addView(embedFrame, LayoutParams(LayoutParams.MATCH_PARENT, dp(180)))

        climatePage = buildClimatePage()
        seatsPage = buildSeatsPage()
        pages.addView(climatePage, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        pages.addView(seatsPage, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        addView(pages, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        addView(
            ghostLink(context.getString(com.shilapi.xcertplay.host.R.string.climate_panel_oem_sheet)) {
                hvac.openOemPanel(context.applicationContext)
            },
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(6)
            },
        )

        applyTheme()
        showPage(PAGE_HVAC)
        tryOemEmbed(embedFrame)
        refreshLabels()
    }

    fun applyTheme() {
        paintTabs()
        paintChip(powerChip, powerOn, accent = ACCENT_POWER)
        paintChip(acChip, acOn, accent = ACCENT_COOL)
        paintChip(autoChip, autoOn, accent = ACCENT_COOL)
        tempLabel.setTextColor(if (night()) Color.WHITE else Color.BLACK)
        fanPips.setTextColor(secondaryColor())
        paintSeat(driverHeat, seatDriverLevel)
        paintSeat(passengerHeat, seatPassengerLevel)
    }

    fun release() {
        embed.release()
        hvac.release()
    }

    private fun tryOemEmbed(embedFrame: View) {
        val target = ClimateOemResolver.resolve(context)
        if (target != null && embed.tryEmbed(target)) {
            embedFrame.visibility = View.VISIBLE
            pages.visibility = View.GONE
        } else {
            embedFrame.visibility = View.GONE
            pages.visibility = View.VISIBLE
        }
    }

    private fun buildTabs(): LinearLayout {
        val row = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER
            background = glassBar()
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }
        tabHvac = tab(context.getString(com.shilapi.xcertplay.host.R.string.climate_panel_tab_hvac)) {
            showPage(PAGE_HVAC)
        }
        tabSeat = tab(context.getString(com.shilapi.xcertplay.host.R.string.climate_panel_tab_seat)) {
            showPage(PAGE_SEAT)
        }
        row.addView(tabHvac, LayoutParams(0, dp(36), 1f))
        row.addView(tabSeat, LayoutParams(0, dp(36), 1f).apply { marginStart = dp(4) })
        return row
    }

    private fun buildClimatePage(): LinearLayout {
        val page = LinearLayout(context).apply {
            orientation = VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(0, dp(12), 0, 0)
        }

        val tempRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        tempRow.addView(roundBtn("−") {
            tempLevel = (tempLevel - 1).coerceAtLeast(15)
            hvac.sendHvac(DesayHvacCodes.HvacCmd.TEMPERATURE, tempLevel)
            refreshLabels()
        }, LayoutParams(dp(48), dp(48)))
        tempLabel = TextView(context).apply {
            gravity = Gravity.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 44f)
            letterSpacing = 0.02f
        }
        tempRow.addView(tempLabel, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        tempRow.addView(roundBtn("+") {
            tempLevel = (tempLevel + 1).coerceAtMost(32)
            hvac.sendHvac(DesayHvacCodes.HvacCmd.TEMPERATURE, tempLevel)
            refreshLabels()
        }, LayoutParams(dp(48), dp(48)))
        page.addView(tempRow, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        fanPips = TextView(context).apply {
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(0, dp(8), 0, dp(4))
        }
        page.addView(fanPips, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        val fanRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER
        }
        fanRow.addView(chip("Fan −", active = false) {
            fanLevel = (fanLevel - 1).coerceAtLeast(0)
            hvac.sendHvac(DesayHvacCodes.HvacCmd.FAN, fanLevel)
            refreshLabels()
        }, LayoutParams(0, dp(40), 1f).apply { marginEnd = dp(4) })
        fanRow.addView(chip("Fan +", active = false) {
            fanLevel = (fanLevel + 1).coerceAtMost(8)
            hvac.sendHvac(DesayHvacCodes.HvacCmd.FAN, fanLevel)
            refreshLabels()
        }, LayoutParams(0, dp(40), 1f))
        page.addView(fanRow, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(4)
        })

        val modes = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(12), 0, 0)
        }
        powerChip = chip("PWR", powerOn, ACCENT_POWER) {
            powerOn = !powerOn
            hvac.sendHvac(
                DesayHvacCodes.HvacCmd.POWER,
                if (powerOn) DesayHvacCodes.HvacValue.POWER_ON else DesayHvacCodes.HvacValue.POWER_OFF,
            )
            refreshLabels()
        }
        acChip = chip("A/C", acOn, ACCENT_COOL) {
            acOn = !acOn
            hvac.sendHvac(DesayHvacCodes.HvacCmd.AC_PULSE, 1)
            refreshLabels()
        }
        autoChip = chip("AUTO", autoOn, ACCENT_COOL) {
            autoOn = !autoOn
            // OEM uses mode cmd family; pulse AC_PULSE-adjacent until live map confirms AUTO id.
            hvac.sendHvac(DesayHvacCodes.HvacCmd.AC, if (autoOn) 1 else 2)
            refreshLabels()
        }
        modes.addView(powerChip, LayoutParams(0, dp(44), 1f).apply { marginEnd = dp(4) })
        modes.addView(acChip, LayoutParams(0, dp(44), 1f).apply { marginEnd = dp(4) })
        modes.addView(autoChip, LayoutParams(0, dp(44), 1f))
        page.addView(modes, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        return page
    }

    private fun buildSeatsPage(): LinearLayout {
        val page = LinearLayout(context).apply {
            orientation = VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(0, dp(16), 0, 0)
            visibility = View.GONE
        }
        driverHeat = seatCard(
            context.getString(com.shilapi.xcertplay.host.R.string.climate_panel_seat_driver),
        ) {
            seatDriverLevel = nextHeat(seatDriverLevel)
            hvac.sendSeat(DesayHvacCodes.SeatCmd.FRONT_LEFT_HEAT, seatDriverLevel)
            refreshLabels()
        }
        passengerHeat = seatCard(
            context.getString(com.shilapi.xcertplay.host.R.string.climate_panel_seat_passenger),
        ) {
            seatPassengerLevel = nextHeat(seatPassengerLevel)
            hvac.sendSeat(DesayHvacCodes.SeatCmd.FRONT_RIGHT_HEAT, seatPassengerLevel)
            refreshLabels()
        }
        page.addView(driverHeat, LayoutParams(LayoutParams.MATCH_PARENT, dp(72)).apply {
            bottomMargin = dp(10)
        })
        page.addView(passengerHeat, LayoutParams(LayoutParams.MATCH_PARENT, dp(72)))
        return page
    }

    private fun showPage(which: Int) {
        page = which
        climatePage.visibility = if (which == PAGE_HVAC) View.VISIBLE else View.GONE
        seatsPage.visibility = if (which == PAGE_SEAT) View.VISIBLE else View.GONE
        paintTabs()
    }

    private fun refreshLabels() {
        tempLabel.text = context.getString(
            com.shilapi.xcertplay.host.R.string.climate_panel_temp_format,
            tempLevel,
        )
        fanPips.text = context.getString(
            com.shilapi.xcertplay.host.R.string.climate_panel_fan_format,
            fanGlyphs(fanLevel),
            fanLevel,
        )
        paintChip(powerChip, powerOn, ACCENT_POWER)
        paintChip(acChip, acOn, ACCENT_COOL)
        paintChip(autoChip, autoOn, ACCENT_COOL)
        paintSeat(driverHeat, seatDriverLevel)
        paintSeat(passengerHeat, seatPassengerLevel)
    }

    private fun paintTabs() {
        paintTab(tabHvac, page == PAGE_HVAC)
        paintTab(tabSeat, page == PAGE_SEAT)
    }

    private fun tab(label: String, onClick: () -> Unit): TextView =
        TextView(context).apply {
            text = label
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            isClickable = true
            setOnClickListener { onClick() }
        }

    private fun paintTab(view: TextView, selected: Boolean) {
        view.setTextColor(if (selected) Color.WHITE else secondaryColor())
        view.background = if (selected) {
            rounded(ACCENT_TAB, dp(10).toFloat())
        } else {
            rounded(Color.TRANSPARENT, dp(10).toFloat())
        }
    }

    private fun chip(
        label: String,
        active: Boolean = false,
        accent: Int = ACCENT_COOL,
        onClick: () -> Unit,
    ): TextView =
        TextView(context).apply {
            text = label
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            isClickable = true
            setOnClickListener { onClick() }
            paintChip(this, active, accent)
        }

    private fun paintChip(view: TextView, active: Boolean, accent: Int) {
        val fill = when {
            active -> accent
            night() -> CHIP_NIGHT
            else -> CHIP_DAY
        }
        view.setTextColor(if (active || night()) Color.WHITE else Color.BLACK)
        view.background = rounded(fill, dp(12).toFloat())
    }

    private fun roundBtn(label: String, onClick: () -> Unit): TextView =
        TextView(context).apply {
            text = label
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
            setTextColor(Color.WHITE)
            background = rounded(if (night()) CHIP_NIGHT else CHIP_DAY, dp(24).toFloat())
            isClickable = true
            setOnClickListener { onClick() }
        }

    private fun seatCard(title: String, onClick: () -> Unit): TextView =
        TextView(context).apply {
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            isClickable = true
            setOnClickListener { onClick() }
            tag = title
        }

    private fun paintSeat(view: TextView, level: Int) {
        val title = view.tag as? String ?: ""
        view.text = "$title\n${heatPips(level)}"
        val active = level > 0
        view.setTextColor(if (active) Color.WHITE else secondaryColor())
        view.background = rounded(if (active) ACCENT_HEAT else if (night()) CHIP_NIGHT else CHIP_DAY, dp(14).toFloat())
    }

    private fun ghostLink(label: String, onClick: () -> Unit): TextView =
        TextView(context).apply {
            text = label
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(secondaryColor())
            setPadding(0, dp(4), 0, dp(4))
            isClickable = true
            setOnClickListener { onClick() }
        }

    private fun glassBar() = rounded(if (night()) BAR_NIGHT else BAR_DAY, dp(14).toFloat())

    private fun rounded(color: Int, radius: Float) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = radius
    }

    private fun fanGlyphs(level: Int): String =
        buildString {
            for (i in 1..8) append(if (i <= level) '●' else '○')
        }

    private fun heatPips(level: Int): String =
        buildString {
            for (i in 1..3) append(if (i <= level) '▮' else '▯')
        }

    private fun nextHeat(level: Int): Int = if (level >= 3) 0 else level + 1

    private fun dp(value: Int): Int =
        Math.round(value * resources.displayMetrics.density)

    companion object {
        private const val PAGE_HVAC = 0
        private const val PAGE_SEAT = 1
        // OEM night glass / accents (approximated from SVHvac diy_hvac_bg + heat orange).
        private const val CHIP_NIGHT = 0x33FFFFFF
        private const val CHIP_DAY = 0x22000000
        private const val BAR_NIGHT = 0x22FFFFFF
        private const val BAR_DAY = 0x14000000
        private const val ACCENT_TAB = 0xFF3A7CA5.toInt()
        private const val ACCENT_COOL = 0xFF2F6F9F.toInt()
        private const val ACCENT_POWER = 0xFF3D8B6E.toInt()
        private const val ACCENT_HEAT = 0xFFC45C26.toInt()
    }
}
