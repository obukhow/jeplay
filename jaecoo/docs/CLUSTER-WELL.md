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

Steering-wheel circle is Desay SMS `KEYCODE_PLAY_OR_PAUSE` (26) **long-press**.
QNX asks via CabinLan `RequestNaviAreaDisplay` (9/10). CarLan `721705` often
never reaches JePlay; without a `721699`/`721702` answer the meter freezes and
never emits `desay.broadcast.map.meter.interaction`.

JePlay mitigations:

- Keep the 721705 subscription across HUD worker restarts (do not stop presence
  when guidance clears).
- On 721705 **or** circle long-press: wait ~400 ms (same as the local HUD
  reference APK), answer area 9/10, and apply WELL/FULL via
  `JaecooClusterMeter.applyNaviArea` even if the meter broadcast is missing.
- Circle SMS fires only on `ACTION_LONG_PRESS` (action=1). Ignoring
  `ACTION_LONG_RELEASE` (action=4) — otherwise the same hold toggles FULL then
  WELL ~1 s later when the finger lifts.

CarLan vs Media publish rules: [`../README.md`](../README.md) (do not wrap CarLan
in `InjectEventID`).

## Pitfalls

- Old saved shift prefs are not overwritten by newer defaults — reset if the hole
  looks wrong after an update.
- SurfaceView often ignores `translation`; offset uses layout margins + pivot scale.
- Cluster music card: WELL shows ~8 s after track change; FULL keeps «Постоянно».
- OEM `com.desaysv.vehicle.carplayapp` can fight JePlay for hotspot / display —
  installer disables it.
- Short press on the circle may still be media play/pause; only long-press is
  treated as map mode.

## Source chats

- [Map display mode / well](f81011d9-8e93-4960-926a-9f95060e52f0)
- [Remote debug — CarLan display](5fe6f05b-6b3c-47a4-be30-6e0d596850e0)
- [Well after reconnect / shift](a789b4e8-3e07-4a0c-aadf-8c28adbe1675)

## Open

- [ ] First-run guess when panel is really FULL.
- [ ] When area **11** is required vs **9**.
- [ ] Optional CabinLan `1114113` subscribe if SMS circle path is insufficient.
