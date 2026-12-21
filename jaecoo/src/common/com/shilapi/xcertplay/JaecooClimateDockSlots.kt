package com.shilapi.xcertplay

import android.content.Context

/** Left/right climate-dock slots. Same defaults as the JeHome launcher bar. */
class JaecooClimateDockSlots(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun left(): List<String?> = (0 until LEFT_COUNT).map { read("L", it, defaultLeft(it)) }

    fun right(): List<String?> = (0 until RIGHT_COUNT).map { read("R", it, defaultRight(it)) }

    fun setLeft(index: Int, actionId: String?) {
        prefs.edit().putString(key("L", index), actionId ?: "").apply()
    }

    fun setRight(index: Int, actionId: String?) {
        prefs.edit().putString(key("R", index), actionId ?: "").apply()
    }

    private fun read(side: String, index: Int, default: String?): String? {
        if (!prefs.contains(key(side, index))) return default
        return prefs.getString(key(side, index), "")?.ifBlank { null }
    }

    private fun key(side: String, index: Int) = "slot_${side}_$index"

    companion object {
        private const val PREFS = "jaecoo_climate_dock_slots"
        const val LEFT_COUNT = 4
        const val RIGHT_COUNT = 5
        const val APP_PREFIX = "app:"

        fun isApp(id: String?): Boolean = id?.startsWith(APP_PREFIX) == true

        fun appPackage(id: String): String = id.removePrefix(APP_PREFIX).substringBefore('/')

        fun appActivity(id: String): String? {
            val rest = id.removePrefix(APP_PREFIX)
            return rest.substringAfter('/', missingDelimiterValue = "").ifBlank { null }
        }

        fun appId(packageName: String, activity: String? = null): String =
            if (activity.isNullOrBlank()) "$APP_PREFIX$packageName"
            else "$APP_PREFIX$packageName/$activity"

        fun defaultLeft(index: Int): String? = when (index) {
            0 -> JaecooClimateDockAction.SEAT_HEAT_DRIVER.id
            else -> null
        }

        fun defaultRight(index: Int): String? = when (index) {
            RIGHT_COUNT - 1 -> JaecooClimateDockAction.SEAT_HEAT_PASSENGER.id
            else -> null
        }
    }
}
