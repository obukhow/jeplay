package com.shilapi.xcertplay.hud

/**
 * Desay HVAC / seat identifiers from live SVHvac + carinfo VDB.
 *
 * Write schema (OEM `VDB-EXTRA-CarInfoProxy`):
 * `VDEvent(module)` + Bundle `CMD_ID` (int) + `VALUE` (int[]).
 */
object DesayHvacCodes {
    /** [VDEventCarInfo.MODULE_HVAC]. */
    const val MODULE_HVAC = 327690
    /** [VDEventCarInfo.MODULE_CAR_SETTING] — seat heat/vent levels. */
    const val MODULE_CAR_SETTING = 327681

    const val CARINFO_MIN = 327680
    const val CARINFO_MAX = 393215

    const val KEY_CMD_ID = "CMD_ID"
    const val KEY_VALUE = "VALUE"

    /** OEM HvacService StringExtra `type` values (not Intent.action). */
    const val SVHVAC_PACKAGE = "com.desaysv.svhvac"
    const val SVHVAC_SERVICE = "com.desaysv.svhvac.service.HvacService"
    const val TYPE_OPEN_PANEL = "com.desaysv.svhvac.OPEN_PANEL"
    const val TYPE_CLOSE_PANEL = "com.desaysv.svhvac.CLOSE_PANEL"
    const val EXTRA_TYPE = "type"
    const val EXTRA_PAGE = "page"

    /**
     * HVAC module command ids (SVHvac HvacModel, config.e()==0 path).
     * Temperature is CMD **10** (read `f(10)`, write S0/U0/z); wind/fan is CMD **12**
     * (`onWindSpeedStatus` / m0). Do not swap — live JePlay mixed them once.
     */
    object HvacCmd {
        const val POWER = 9
        const val AC = 1
        const val AC_PULSE = 4
        const val TEMPERATURE = 10
        const val FAN = 12
        const val RECIRC = 8
        /** Dual-zone: 0 = SYNC on (zones linked), 1 = dual/independent. */
        const val SYNC_DUAL = 3
        const val TEMP_PASSENGER = 13
        const val FRONT_DEFROST_MAX = 24
        const val FRONT_GLASS_HEAT = 65
        const val REAR_DEFROST = 80
    }

    object CarSettingCmd {
        const val REAR_WINDOW_HEAT = 159
        const val STEER_WHEEL_HEAT = 160
    }

    object Fan {
        const val MIN = 1
        const val MAX = 7
    }

    object SyncDual {
        const val SYNCED = 0
        const val DUAL = 1
    }

    object Circulation {
        const val INTERNAL = 0
        const val EXTERNAL = 1
    }

    object HvacValue {
        const val POWER_ON = 1
        const val POWER_OFF = 2
        const val TOGGLE_ON = 1
        const val TOGGLE_OFF = 2
    }

    /**
     * Seat heat/vent on [MODULE_CAR_SETTING] (display levels 0–3).
     *
     * Live SVHvac ChairPageView → ChairModel write map (not the earlier guess):
     * front vent 93/94, front heat 95/96; rear heat 139/141, rear vent 142/144.
     */
    object SeatCmd {
        const val FRONT_LEFT_VENT = 93
        const val FRONT_RIGHT_VENT = 94
        const val FRONT_LEFT_HEAT = 95
        const val FRONT_RIGHT_HEAT = 96
        const val REAR_LEFT_HEAT = 139
        const val REAR_RIGHT_HEAT = 141
        const val REAR_LEFT_VENT = 142
        const val REAR_RIGHT_VENT = 144
    }

    /** Legacy VR air vocabulary (CarDefs.VR_AirMsg) — not the carinfo CMD_ID map. */
    object VrAir {
        const val OPEN_AIR = 100
        const val CLOSE_AIR = 101
        const val TEMPERATURE_RISE = 105
        const val TEMPERATURE_DECLINE = 106
        const val FAN_RISE = 112
        const val FAN_DECLINE = 113
        const val OPEN_AC = 127
        const val CLOSE_AC = 159
        const val MAIN_CHAIR_HOT_OPEN = 134
        const val MAIN_CHAIR_HOT_CLOSE = 135
        const val PASSENGER_CHAIR_HOT_OPEN = 136
        const val PASSENGER_CHAIR_HOT_CLOSE = 137
        const val FRONT_ROW_CHAIR_HOT_OPEN = 138
        const val FRONT_ROW_CHAIR_HOT_CLOSE = 139
    }
}
