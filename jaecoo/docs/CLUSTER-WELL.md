# Instrument cluster «колодец» (well)

Status: **implemented** (resize + shift fits, slot persistence, CarLan
«карта есть» handshake). Defaults favour **SHIFT** so WELL↔FULL does not
force a CarPlay reconnect.

Code: `JaecooClusterMeter`, `JaecooClusterNaviPresence`, `JaecooSettings`,
`ClusterMapPresentation.setContentOffset`.

## Geometry

Reference panel (Jaecoo J8 cluster `displayId=2`): **1920×720**.

Measured well hole (same fraction on other panel sizes):

| | px |
|--|---:|
| `WELL_X` | 1300 |
| `WELL_Y` | 0 |
| `WELL_WIDTH` | 500 |
| `WELL_HEIGHT` | 620 |
| Centre | (1550, 310) ≈ 81% / 43% of panel |

**500×620 is the hole**, not a CarPlay encode size. Stream 111 is usually the
full panel (or 83% → ~1600×600) unless resize-fit advertises the well size.

Third-party navigators learn the hole via a signed content-provider call such as
`show_cluster?x=1300&y=0&width=500&height=620` — they do **not** talk to Desay
directly. A local reference APK listens to Desay’s meter broadcast and then
queries that provider. JePlay drives the CarPlay Presentation itself instead.

## How Desay tells the slot

Broadcast: `desay.broadcast.map.meter.interaction`

| Extra | Meaning |
|-------|---------|
| `map_area` | area code |
| `map_status` | status |
| `close_all_variants` | hide |

`JaecooClusterMeter.layoutOf`:

- `close_all` → **HIDDEN**
- `map_status==1 && map_area==1` → **FULL**
- else → **WELL**

Settings small-window mode: Off = always FULL, On = always WELL (unless hidden),
**Auto** (default) = follow Desay.

### Desay never restates the current slot

Broadcasts only on **change**. No sticky / query API. After reconnect or process
death the instrument may already be in the well with silence from Desay.

JePlay mitigations:

- Persist last layout (`JaecooSettings` / `cluster_meter_layout`).
- In Auto with unknown slot, assume **WELL**.
- Re-apply offset on every broadcast even when the slot is unchanged.
- Re-apply on Presentation / surface attach.

Gap: first install while the panel is actually FULL stays wrong until the next
Desay event.

## Two fits

### RESIZE

- Shrink Presentation to well × scale (scale 85% ≈ 588×729; 100% = 500×620).
- Lower % → larger window around the hole (more map visible).
- Advertise well size on stream 111 → **WELL↔FULL needs full reconnect**.
- Without reconnect the phone keeps encoding ultrawide and Android squashes it.

### SHIFT (default)

- Stream and Presentation stay full-panel.
- Slide/scale **map content** so the car marker lands on the well centre
  (`setContentOffset`). WindowManager will not place a full-size window at
  `x>0` on the cluster display — moving the window alone does nothing.
- No reconnect; FULL clears the offset.
- Defaults (v0.2.21.43 era): marker ~50%/45%, shiftX **65**, shiftY **57**,
  shift scale **70%**.
- Settings: **«Тест сдвига колодца (20 с)»** forces WELL+shift for
  `SHIFT_PROBE_MS` so drivers can tune on a FULL panel.

## Stream 111

- Alt-screen type **111** is fixed for the session from `/info`.
- Jaecoo default encode scale **83%** → 1920×720 → ~1600×600.
- Stock Desay CarPlay has empty `viewAreas` / no cluster-map UI — cluster map is
  a JePlay feature.

## CarLan «карта есть» (meter said «карт нет» while map streamed)

Not a package whitelist. Handshake in `JaecooClusterNaviPresence`:

| Event | Bean | Role |
|------:|------|------|
| **721705** | `VDNaviAreaDisplay` | Instrument asks (subscribe) |
| **721699** | `VDNaviDisplayCluster` | Answer: cluster display true/false |
| **721702** | `VDNaviDisplayArea` | Area + result true |
| 721701 | `VDNaviDigitalInfo` | 0 idle / **3** guiding / **4** present not guiding |

Area codes JePlay sends: **10** = full, **9** = well. Reference APK sometimes
uses **11** for another well variant — meaning unresolved; JePlay never sends 11.

Publish via `DesayVdbClient` (real CarLan event ids — **not** Media inject).
Retry every 3 s on failure; re-announce on meter slot; teardown →
`DisplayCluster=false`. Shipped in **v0.2.21.45**.

### Circle WELL↔FULL (freeze without answer)

Shipped **v0.2.21.72** (answer + layout) / **v0.2.21.73** (LONG_PRESS-only).

Steering-wheel circle is Desay SMS `KEYCODE_PLAY_OR_PAUSE` (26) **long-press**.
QNX asks via CabinLan `RequestNaviAreaDisplay` (9/10). CarLan `721705` often
never reaches JePlay; without a `721699`/`721702` answer the meter freezes and
never emits `desay.broadcast.map.meter.interaction`.

Root cause of the freeze (live DesaySV, 2026-11-30): QNX waits on the area
answer after CabinLan `RequestNaviAreaDisplay`. Force-stop
`com.desaysv.meterinteraction` recovers a stuck meter. Enabling OEM TurboDog
does **not** fix it.

JePlay mitigations:

- Keep the 721705 subscription across HUD worker restarts (do not stop presence
  when guidance clears — `JaecooHudBridge.clear` / `BydNavigationOutputs.endNow`
  must not tear it down while the cluster map is still up).
- On 721705 **or** circle long-press: wait ~400 ms (same as the local HUD
  reference APK), answer area 9/10 (`721699` + `721702` + digital status 4),
  and apply WELL/FULL via `JaecooClusterMeter.applyNaviArea` even if the meter
  broadcast is missing.
- Circle path: `DesaySmsKeys` → `DesaySmsKeyPolicy.togglesClusterMapMode` →
  `JaecooClusterNaviPresence.onCircleMapMode` (toggles 9↔10) → delayed answer.
- Circle SMS fires only on `ACTION_LONG_PRESS` (action=1). Ignoring
  `ACTION_LONG_RELEASE` (action=4) — otherwise the same hold toggles FULL then
  WELL ~1 s later when the finger lifts (seen on device: action=1 → area 10,
  action=4 → area 9). Dedup window 1.5 s as a safety net.
- Circle toggle only while JePlay’s map owns the **well or full** slot
  (`allowsCircleMapToggle`). If another activity is in the well (`HIDDEN` /
  no Presentation), ignore the key — do not publish area 10 and kick it out.
  Local reference HUD APKs typically only answer `721705`, they do not invent
  a circle toggle.
- Short press on the circle stays media play/pause.
- `JaecooClusterMeter` owns the area→Presentation listener. `Presence.stop()` must
  **not** clear it — after a session recycle CarLan still answered 9/10 while the
  map stayed shifted in the well (no `navi area=` / `content offset` logs).
  Re-bind on meter `start` / `attach`. Toggle direction prefers
  `showsWell()` over drifted `lastArea`.

Wire-up: `CarPlayMediaKeys` passes `onCircleMapMode` into `DesaySmsKeys.start`
while CarPlay is active. Install on Chery: `jaecoo/install-via-session.sh`
(LocalInstall; plain `adb install` is blocked).

CarLan vs Media publish rules: [`../README.md`](../README.md) (do not wrap CarLan
in `InjectEventID`).

### Coexistence with another CarLan HUD / «карта есть» app

VDB SMS and CarLan are fan-out: several apps can subscribe to the same events.
Another HUD APK that also answers `721705` with the **requested** area after
~400 ms will publish the same `721699`/`721702` pair JePlay does — that is
redundant, not a fight, as long as both echo the instrument’s area code.

Conflicts to expect if both stay enabled:

| Surface | Risk |
|---------|------|
| Circle / area answer | Low for the freeze path: JePlay’s SMS long-press is a backup when `721705` is missing; a peer that only answers `721705` usually sends the same 9/10. |
| HUD arrows (`721701` / `721708` / `721698` / `721697`) | **High** — last publisher wins; arrows / distance can flicker or stick. |
| Cluster map pixels | **High** — JePlay owns the CarPlay Presentation; a peer that also draws on display 2 will overlap or steal focus. |
| SoftAP / wireless CarPlay | Possible fight for hotspot / OEM CarPlay packages (installer already disables stock Desay CarPlay). |

Practical rule: run **one** app as the cluster-map + HUD owner. JePlay does not
detect or disable peer HUD packages. Optional later: subscribe CabinLan
`1114113` so JePlay can answer the QNX request without relying on SMS when a
peer already owns `721705`.

## Pitfalls

- Old saved shift prefs are not overwritten by newer defaults — reset if the hole
  looks wrong after an update.
- SurfaceView often ignores `translation`; offset uses layout margins + pivot scale.
- Cluster music card: WELL shows ~8 s after track change; FULL keeps «Постоянно».
- OEM `com.desaysv.vehicle.carplayapp` can fight JePlay for hotspot / display —
  installer disables it.
- Short press on the circle may still be media play/pause; only long-press is
  treated as map mode.
- Do not also treat `ACTION_LONG_RELEASE` as a map toggle.

## Source chats

- [Map display mode / well](f81011d9-8e93-4960-926a-9f95060e52f0)
- [Remote debug — CarLan display](5fe6f05b-6b3c-47a4-be30-6e0d596850e0)
- [Well after reconnect / shift](a789b4e8-3e07-4a0c-aadf-8c28adbe1675)
- Cluster freeze / circle WELL↔FULL (this thread, 2026-11-30) → v0.2.21.72–.73

## Open

- [ ] First-run guess when panel is really FULL.
- [ ] When area **11** is required vs **9**.
- [ ] Optional CabinLan `1114113` subscribe if SMS circle path is insufficient.
- [ ] Harden dual-HUD coexistence (or document “disable peer HUD”) if users keep
      another CarLan presence app installed alongside JePlay.
