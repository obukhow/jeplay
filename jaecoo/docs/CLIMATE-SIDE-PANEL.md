# Climate beside CarPlay (OEM embed → HVAC fallback)

Goal: keep CarPlay on ~⅔ of a landscape screen and put climate / seat &
steering heat in the passenger-side ~⅓ side panel
([SIDE_PANEL.md](../../docs/SIDE_PANEL.md)). Prefer embedding the OEM climate
UI; if that fails, drive Desay HVAC over carinfo VDB with a compact JePlay UI.

## Phase 0 — OEM discovery

### Live dumpsys (on the car)

With the climate curtain open (bottom swipe / climate bar):

```bash
adb shell dumpsys activity activities | rg -i 'climate|hvac|seat|heat|control|panel|curtain|desaysv|ClimateBar'
adb shell dumpsys window windows | rg -i 'climate|hvac|ClimateBar|mCurrentFocus|mFocusedApp|svhvac'
adb shell dumpsys activity top | head -80
```

Then probe launchability from the JePlay UID:

```bash
adb shell am startservice -n com.desaysv.svhvac/.service.HvacService \
  --es type com.desaysv.svhvac.OPEN_PANEL --ei page 0
adb shell am startservice -n com.desaysv.svhvac/.service.HvacService \
  --es type com.desaysv.svhvac.CLOSE_PANEL
adb shell dumpsys package com.desaysv.svhvac | rg -i 'exported|permission|sharedUserId|Activity|Service'
```

### Live result (DesaySV / Jaecoo, 2026-11-30)

| Field | Value |
|-------|--------|
| Date / build | `com.desaysv.svhvac` versionName `Chery-8155_11_62e6594b_2024-11-06_2411111852_R` |
| Device | `model:DesaySV` (`g7ph_t22_int`), JePlay resumed (`ru.jeplay.app` / `CarPlayHostActivity`) |
| Climate UI | **Not an Activity.** Full-screen overlay window `com.desaysv.svhvac`, `ty=2100`, `fmt=TRANSLUCENT`, UID **system** (`sharedUserId=android.uid.system`) |
| Package / APK | `com.desaysv.svhvac` → `/product/app/SVHvac/SVHvac.apk` (label HVAC) |
| Service | `com.desaysv.svhvac/.service.HvacService` (**exported**, foreground) |
| Open / close | `startService` + **StringExtra `type`** (not Intent.action): `com.desaysv.svhvac.OPEN_PANEL` / `CLOSE_PANEL`; optional IntExtra `page` (default 0). Also `CLOSE_HVAC_BT`. |
| Activities | **None** (`pm` / manifest: only BootCompleteReceiver + HvacService) |
| Embeddable in ActivityView/TaskView? | **No** — system overlay window, not an Activity. Phase 1 Activity embed is a dead end on this build. |
| SystemUI | Separate `SystemUI_Container` window also `ty=2100`; curtain content is owned by **svhvac**, not a ClimateBar Activity |

Confirmed carinfo VDB write from decompiled SVHvac (`VDB-EXTRA-CarInfoProxy`):

```text
VDEvent(id = MODULE_HVAC = 327690)
Bundle {
  "CMD_ID" : int
  "VALUE"  : int[]   // usually one element
}
```

Verified from decompiled SVHvac ChairModel / HvacModel write paths
(readback via IVDBus.get on the car still being exercised in-app):

| Module | CMD_ID | Meaning |
|--------|--------|---------|
| 327690 HVAC | 9 / 1 | Power on |
| 327690 HVAC | 9 / 2 | Power off |
| 327690 HVAC | **10** | Temperature **step index** (not °C). Whole-degree: °C = 15 + step (0…16; OEM LO/HI via 0/15/16). Half-degree: °C = 15.5 + step×0.5 |
| 327690 HVAC | **12** | Fan / wind speed (`onWindSpeedStatus`) |
| 327690 HVAC | 1 | AC toggle (values 1/2) |
| 327690 HVAC | 4 | AC-related pulse |
| 327681 CAR_SETTING | **93** | Front left **vent** (was wrongly labeled heat in the first map) |
| 327681 CAR_SETTING | **94** | Front right **vent** |
| 327681 CAR_SETTING | **95** | Front left **heat** |
| 327681 CAR_SETTING | **96** | Front right **heat** |
| 327681 CAR_SETTING | 139 / 141 | Rear left / right **heat** |
| 327681 CAR_SETTING | 142 / 144 | Rear left / right **vent** |

Seat heat/vent lives on **`MODULE_CAR_SETTING = 327681`**. Display levels 0–3.
OEM UI writes `getNextLevel()+1` (wire often 1–4); JePlay reads 0–3 and writes the same.

### OTA / system.img inventory (pre-live)

| Candidate | Notes |
|-----------|--------|
| `com.desaysv.svhvac` | Confirmed live as the curtain host (service + overlay). |
| `com.android.car.hvac` | Present on image; not the open curtain on this car. |
| SystemUI `ClimateBarAlt` | Window-manager field name; curtain content is svhvac overlay. |

## Phase 1 — OEM embed in side panel

- Setting: **Climate panel beside CarPlay** (experimental, off by default).
- Enabling it turns on the side panel, pins CarPlay to **4/6** (panel **⅓**),
  **reconnects immediately**, and keeps the passenger strip **open for the whole
  session** (drag-close / fullscreen ignored while climate is on). Generic side
  panel (climate off) still uses the edge tab / in-session **Side panel** on the
  Connection page of the swipe menu.
- Host still tries `ActivityView` if a launchable Activity appears (pref override /
  other packages). On current Jaecoo builds that fails → Phase 2.
- Optional: `startService` OPEN_PANEL can raise the **fullscreen** OEM curtain
  (not a true in-panel embed). Touches stay on the system overlay, not inside
  the JePlay strip.

Success criterion for true embed: climate + steering/seat heat controls visible
and tappable in the right third without leaving the CarPlay session — **not met**
with ActivityView on this firmware.

## Phase 2 — Compact UI + Desay HVAC VDB

When embed is unavailable:

1. Bind carinfo VDB (`DesayHvacClient`, event id `327690` / `327681`, payload
   `CMD_ID` + `VALUE` int array; no Media inject). **Get** via IVDBus.get for
   readback; poll ~1s so the strip tracks the OEM curtain.
2. Compact controls styled after SVHvac (A/C | Seat tabs, large temperature,
   seat silhouettes + heat/vent gear icons from SVHvac mipmaps). Temp uses
   OEM **step** encoding (`DesayHvacTemp`).
3. Optional “Full OEM climate” opens the system overlay via HvacService.
4. Seat cmd map corrected (heat ≠ vent); prune unconfirmed rear/wheel until
   live write checks pass.

## Out of scope (first iteration)

- Bottom-third landscape panel.
- Pixel-perfect OEM curtain clone (assets are a thin subset, not a full clone).
- Committing third-party switcher names (local notes only under `agent_docs/`).
