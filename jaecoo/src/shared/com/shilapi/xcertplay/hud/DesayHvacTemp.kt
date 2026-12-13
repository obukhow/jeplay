package com.shilapi.xcertplay.hud

/**
 * OEM SVHvac temperature encoding for carinfo [DesayHvacCodes.HvacCmd.TEMPERATURE].
 *
 * VALUE is a **step index**, not °C. Whole-degree cars (common): °C = 15 + step,
 * step 0..[maxStep]. Half-degree: °C = 15.5 + step×0.5 (maxStep 30).
 * Matches `com.desaysv.svhvaclib.a` display helpers.
 */
object DesayHvacTemp {
    const val MIN_C_WHOLE = 15
    const val MAX_STEP_WHOLE = 16
    const val MAX_STEP_HALF = 30

    fun celsiusFromStep(step: Int, halfDegree: Boolean = false): Float =
        if (halfDegree) 15.5f + step * 0.5f
        else (MIN_C_WHOLE + step).toFloat()

    fun stepFromCelsius(celsius: Float, halfDegree: Boolean = false): Int =
        if (halfDegree) {
            ((celsius - 15.5f) / 0.5f).toInt().coerceIn(0, MAX_STEP_HALF)
        } else {
            (celsius.toInt() - MIN_C_WHOLE).coerceIn(0, MAX_STEP_WHOLE)
        }

    fun wholeCelsiusFromStep(step: Int): Int =
        celsiusFromStep(step, halfDegree = false).toInt()

    fun stepFromWholeCelsius(celsius: Int): Int =
        stepFromCelsius(celsius.toFloat(), halfDegree = false)

    /** Display label: whole degrees as int, half as one decimal. */
    fun formatCelsius(step: Int, halfDegree: Boolean = false): String {
        val c = celsiusFromStep(step, halfDegree)
        return if (halfDegree) {
            if (c == c.toInt().toFloat()) "${c.toInt()}°" else "${"%.1f".format(c)}°"
        } else {
            "${c.toInt()}°"
        }
    }
}
