package com.shilapi.xcertplay

import com.shilapi.xcertplay.host.R
import com.shilapi.xcertplay.hud.DesayHvacCodes

enum class JaecooClimateDockActionKind {
    LEVEL_0_3,
    TOGGLE,
    LAUNCH,
}

enum class JaecooClimateDockAction(
    val id: String,
    val titleRes: Int,
    val iconRes: Int,
    val levelIcons: IntArray? = null,
    val module: Int,
    val cmd: Int,
    val kind: JaecooClimateDockActionKind,
    val wireOn: Int = DesayHvacCodes.HvacValue.TOGGLE_ON,
    val wireOff: Int = DesayHvacCodes.HvacValue.TOGGLE_OFF,
    val textRes: Int = 0,
) {
    SEAT_HEAT_DRIVER(
        "seat_heat_l",
        R.string.jaecoo_dock_seat_heat_driver,
        R.drawable.oem_seat_heat_l_0,
        intArrayOf(
            R.drawable.oem_seat_heat_l_0,
            R.drawable.oem_seat_heat_l_1,
            R.drawable.oem_seat_heat_l_2,
            R.drawable.oem_seat_heat_l_3,
        ),
        DesayHvacCodes.MODULE_CAR_SETTING,
        DesayHvacCodes.SeatCmd.FRONT_LEFT_HEAT,
        JaecooClimateDockActionKind.LEVEL_0_3,
    ),
    SEAT_HEAT_PASSENGER(
        "seat_heat_r",
        R.string.jaecoo_dock_seat_heat_passenger,
        R.drawable.oem_seat_heat_r_0,
        intArrayOf(
            R.drawable.oem_seat_heat_r_0,
            R.drawable.oem_seat_heat_r_1,
            R.drawable.oem_seat_heat_r_2,
            R.drawable.oem_seat_heat_r_3,
        ),
        DesayHvacCodes.MODULE_CAR_SETTING,
        DesayHvacCodes.SeatCmd.FRONT_RIGHT_HEAT,
        JaecooClimateDockActionKind.LEVEL_0_3,
    ),
    SEAT_VENT_DRIVER(
        "seat_vent_l",
        R.string.jaecoo_dock_seat_vent_driver,
        R.drawable.oem_seat_vent_l_0,
        intArrayOf(
            R.drawable.oem_seat_vent_l_0,
            R.drawable.oem_seat_vent_l_1,
            R.drawable.oem_seat_vent_l_2,
            R.drawable.oem_seat_vent_l_3,
        ),
        DesayHvacCodes.MODULE_CAR_SETTING,
        DesayHvacCodes.SeatCmd.FRONT_LEFT_VENT,
        JaecooClimateDockActionKind.LEVEL_0_3,
    ),
    SEAT_VENT_PASSENGER(
        "seat_vent_r",
        R.string.jaecoo_dock_seat_vent_passenger,
        R.drawable.oem_seat_vent_r_0,
        intArrayOf(
            R.drawable.oem_seat_vent_r_0,
            R.drawable.oem_seat_vent_r_1,
            R.drawable.oem_seat_vent_r_2,
            R.drawable.oem_seat_vent_r_3,
        ),
        DesayHvacCodes.MODULE_CAR_SETTING,
        DesayHvacCodes.SeatCmd.FRONT_RIGHT_VENT,
        JaecooClimateDockActionKind.LEVEL_0_3,
    ),
    STEER_WHEEL_HEAT(
        "steer_heat",
        R.string.jaecoo_dock_steer_heat,
        R.drawable.oem_steer_heat_n,
        intArrayOf(
            R.drawable.oem_steer_heat_n,
            R.drawable.oem_steer_heat_f,
        ),
        DesayHvacCodes.MODULE_CAR_SETTING,
        DesayHvacCodes.CarSettingCmd.STEER_WHEEL_HEAT,
        JaecooClimateDockActionKind.TOGGLE,
    ),
    REAR_WINDOW_HEAT(
        "rear_window",
        R.string.jaecoo_dock_rear_window,
        R.drawable.oem_rear_defrost_n,
        intArrayOf(
            R.drawable.oem_rear_defrost_n,
            R.drawable.oem_rear_defrost_f,
        ),
        DesayHvacCodes.MODULE_CAR_SETTING,
        DesayHvacCodes.CarSettingCmd.REAR_WINDOW_HEAT,
        JaecooClimateDockActionKind.TOGGLE,
    ),
    FRONT_GLASS_HEAT(
        "front_glass_heat",
        R.string.jaecoo_dock_front_glass_heat,
        R.drawable.oem_windshield_heat_n,
        intArrayOf(
            R.drawable.oem_windshield_heat_n,
            R.drawable.oem_windshield_heat_f,
        ),
        DesayHvacCodes.MODULE_HVAC,
        DesayHvacCodes.HvacCmd.FRONT_GLASS_HEAT,
        JaecooClimateDockActionKind.TOGGLE,
    ),
    FRONT_DEFROST(
        "front_defrost",
        R.string.jaecoo_dock_front_defrost,
        R.drawable.oem_front_defrost_n,
        intArrayOf(
            R.drawable.oem_front_defrost_n,
            R.drawable.oem_front_defrost_f,
        ),
        DesayHvacCodes.MODULE_HVAC,
        DesayHvacCodes.HvacCmd.FRONT_DEFROST_MAX,
        JaecooClimateDockActionKind.TOGGLE,
    ),
    CLIMATE_POWER(
        "climate_power",
        R.string.jaecoo_dock_climate_power,
        R.drawable.jaecoo_dock_hvac_off,
        intArrayOf(
            R.drawable.jaecoo_dock_hvac_off,
            R.drawable.jaecoo_dock_hvac_on,
        ),
        DesayHvacCodes.MODULE_HVAC,
        DesayHvacCodes.HvacCmd.POWER,
        JaecooClimateDockActionKind.TOGGLE,
    ),
    CLIMATE_SYNC(
        "sync",
        R.string.jaecoo_dock_climate_sync,
        R.drawable.oem_sync,
        intArrayOf(
            R.drawable.oem_sync,
            R.drawable.oem_sync,
        ),
        DesayHvacCodes.MODULE_HVAC,
        DesayHvacCodes.HvacCmd.SYNC_DUAL,
        JaecooClimateDockActionKind.TOGGLE,
        wireOn = DesayHvacCodes.SyncDual.SYNCED,
        wireOff = DesayHvacCodes.SyncDual.DUAL,
    ),
    RECIRC(
        "recirc",
        R.string.jaecoo_dock_recirc,
        R.drawable.oem_recirc_n,
        intArrayOf(
            R.drawable.oem_recirc_n,
            R.drawable.oem_recirc_f,
        ),
        DesayHvacCodes.MODULE_HVAC,
        DesayHvacCodes.HvacCmd.RECIRC,
        JaecooClimateDockActionKind.TOGGLE,
        wireOn = DesayHvacCodes.Circulation.INTERNAL,
        wireOff = DesayHvacCodes.Circulation.EXTERNAL,
    ),
    AROUND_VIEW(
        "around_view",
        R.string.jaecoo_dock_360,
        iconRes = 0,
        module = 0,
        cmd = 0,
        kind = JaecooClimateDockActionKind.LAUNCH,
        textRes = R.string.jaecoo_dock_360,
    ),
    ;

    fun wireFromLevel(level: Int): Int = if (level == 0) wireOff else wireOn

    fun levelFromWire(raw: Int): Int = when (kind) {
        JaecooClimateDockActionKind.LEVEL_0_3 -> raw.coerceIn(0, 3)
        JaecooClimateDockActionKind.TOGGLE -> if (raw == wireOn) 1 else 0
        JaecooClimateDockActionKind.LAUNCH -> 0
    }

    companion object {
        fun fromId(id: String?): JaecooClimateDockAction? = entries.firstOrNull { it.id == id }

        val palette: List<JaecooClimateDockAction> = entries.toList()
    }
}
