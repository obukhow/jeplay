package com.shilapi.xcertplay.hud

/**
 * HARD invariants for the Jaecoo instrument-cluster map. Do not weaken these.
 *
 * 1. Only a **CarPlay** cluster Presentation may own the map slot
 *    ([JaecooClusterNaviPresence.setCarPlayOwnsClusterMap]).
 * 2. Echo CarLan 721705 for WELL↔FULL. Never infer an area from a steering key.
 * 3. Meter mapping: `map_status==1 && map_area==1` → FULL, else WELL
 *    (status 0 is the normal well — never HIDDEN).
 * 4. Recovery may answer a single area but must not drive Presentation layout.
 *
 * All CarLan area publishes go through [JaecooClusterNaviPresence].
 */
internal object JaecooClusterMapPolicy {
    fun isMapArea(area: Int): Boolean =
        area == JaecooClusterNaviPresence.AREA_WELL || area == JaecooClusterNaviPresence.AREA_FULL
}
