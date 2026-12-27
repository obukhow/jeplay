# Instrument cluster «колодец» (well)

Status: **implemented** (resize + shift fits, slot persistence, CarLan
«карта есть» handshake). Defaults favour **SHIFT** so WELL↔FULL does not
force a CarPlay reconnect.

Code: `JaecooClusterMeter`, `JaecooClusterNaviPresence`, `JaecooClusterPlaceholder`,
`JaecooSettings`, `ClusterMapPresentation.setContentOffset`.

## HARD: who may open/toggle the cluster map

**Invariant (do not weaken):** only a CarPlay cluster Presentation
(`JaecooClusterMeter.attach(..., forCarPlay = true)`) sets
`JaecooClusterNaviPresence.setCarPlayOwnsClusterMap(true)`.

The instrument decides what a long press means in the selected widget. JePlay
does not subscribe to SMS key 26 or map gestures. It follows **721705** and
applies the result directly, without broadcasting a second slot change.
The Desay display fallback accepts a named cluster or an 8:3 HDMI panel
(`HDMI Screen` / `Экран HDMI`, 1920×720 on J8, `displayId=2`), not an
arbitrary passenger screen or a 1080p HDMI panel. The cluster Presentation is
`FLAG_NOT_FOCUSABLE`.

Code: `DesayClusterBus`, `JaecooClusterMapPolicy`, `JaecooClusterNaviPresence`.
`JaecooClusterNaviPresenceTest` exercises the Binder transactions in both directions.

## Early placeholder (before CarPlay)

As soon as JePlay opens (home screen) with cluster map enabled, `JaecooClusterPlaceholder`
binds the meter and CarLan listeners **without** a Presentation on display #2.

`CarPlayHostActivity.ensureClusterPresentation` attaches the real map window.
Once both a real map window and the ordinary 721705 subscription are ready,
publish 721699 (`DisplayCluster=true`, `RequestDisplayNaviArea=false`) once.
This updates a negative reply sent before CarPlay connected, even if the driver
stays in the well. Repeat on CarLan resubscription. If a request is pending,
its ordered 721702 → 721699 reply carries availability instead. Attaching
a window alone never selects WELL or FULL.
Launcher sharing or the centre-screen card can request the CarPlay map stream
while the cluster map is off; that path does not start this placeholder and
does not answer `DisplayCluster=true`.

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

`JaecooClusterMeter.layoutOf` (Desay HUD reference mapping — do not “fix”):

- `close_all` → **HIDDEN**
- `map_status==1 && map_area==1` → **FULL**
- else → **WELL** (live cars often use `map_status=0` for the well hole)

Settings small-window mode: Off = FULL, On = WELL, **Auto** (default) = follow
Desay. An explicit close hides the window in all three modes.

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
| **721702** | `VDNaviDisplayArea` | Requested area + availability result |

### Circle WELL↔FULL

The steering-wheel circle is owned by the instrument. A long press on a well
activity is a system event: the instrument asks the meter, and a navigator that
only listens to `desay.broadcast.map.meter.interaction` can expand or shrink
without joining CarLan. A CarLan client that claims `DisplayCluster=true` and
then misses the next `721705` leaves QNX waiting, which freezes the cluster.

CarLan translates CabinLan message type 8196, subtype 1 into `publish(721705)`.
`IVDBus.subscribe` (transaction **3**, event ID array, PID, package, callback)
registers for this publication. The service calls `IVDBusCallback.onVDBusNotify`
(one-way **2**). Unregister with the same callback and an empty array. The SMS
`subscribeCustomizedEvent` path (transaction **4**, `IVDBusNotify`) returns
success on CarLan, but `onSubscribeCustomizedEvent` is empty, so **721705 never
arrives**. That was the freeze: the old client logged a successful subscribe,
while the cabin dispatcher still showed `RequestNaviAreaDisplay`.

CabinLan `1114113` / `CABIN_LAN_MSG_COMMON` carries the same JSON. Finding that
service through `ServiceManager` is SELinux-denied for an untrusted app, so
JePlay does not use it. No direct CabinLan access is required once CarLan
delivers `721705`.

- **9** = WELL, **10** = FULL. After 400 ms answer `721702` then `721699` on
  the same subscribed binder. Leave `721701` to guidance. With no CarPlay map
  the response is negative and no window opens.
- A duplicate does not extend the delay. Ignore same-area echoes within 500 ms
  of answering. A newer request supersedes an older one.
- **1** leaves navigation. Cancel the pending answer and hide the map; never
  echo `1` as a map area. Unknown areas also cancel pending work.
- `close_all_variants`, window replacement and disconnect invalidate pending work.
  Detaching the last owner releases a previously announced map.
- Do not invent WELL↔FULL from SMS `KEYCODE_PLAY_OR_PAUSE` (26). Do not mirror
  the meter broadcast. Do not overwrite HUD guidance with `721701`.
- The manual recovery command may send only one area for an owned window.
  It never overrides a pending instrument request or toggles the layout.

Parked confirmation on J8 (2026-12-19, serial `28cb3585`): after the ordinary
subscribe, logcat showed `CarLan subscribe [721705] via IVDBusCallback`, then
`9 → WELL`, `10 → FULL`, `9 → WELL`, `1 → HIDDEN`, and WELL/FULL again, with
`areaOk=true clusterOk=true`. The well map opened fullscreen without a freeze,
and another well widget stayed uncovered.

Install on Chery: `jaecoo/install-via-session.sh` (LocalInstall).

CarLan vs Media publish rules: [`../README.md`](../README.md) (do not wrap CarLan
in `InjectEventID`).

### Coexistence with another CarLan HUD / «карта есть» app

VDB SMS and CarLan are fan-out: several apps can subscribe to the same events.
Multiple responders can disagree about availability even for the same area.

Conflicts to expect if both stay enabled:

| Surface | Risk |
|---------|------|
| Circle / area answer | Conflicting availability results if only one map is active. |
| HUD arrows (`721701` / `721708` / `721698` / `721697`) | **High** — last publisher wins; arrows / distance can flicker or stick. |
| Cluster map pixels | **High** — JePlay owns the CarPlay Presentation; a peer that also draws on display 2 will overlap or steal focus. |
| SoftAP / wireless CarPlay | Possible fight for hotspot / OEM CarPlay packages (installer already disables stock Desay CarPlay). |

Practical rule: run **one** app as the cluster-map + HUD owner. JePlay does not
detect or disable peer HUD packages.

## Pitfalls

- Old saved shift prefs are not overwritten by newer defaults — reset if the hole
  looks wrong after an update.
- SurfaceView often ignores `translation`; offset uses layout margins + pivot scale.
- Cluster music card: WELL shows ~8 s after track change; FULL keeps «Постоянно».
  Default horizontal position is 75% (was 85%). A saved `cluster_music_x` is not
  overwritten by the new default. «Выводить информацию о треке на подложке»
  (`cluster_music_backdrop`, default off) draws a semi-transparent rounded plate
  around the cover, title and artist; the cover's own rim is omitted while the
  plate is on. In that mode the plate keeps a fixed wider caption column, so its
  width does not follow the track title. The change applies immediately.
- OEM `com.desaysv.vehicle.carplayapp` can fight JePlay for hotspot / display —
  installer disables it.
- Circle map mode is CarLan 721705 only — JePlay must not invent from SMS key 26.
- Parked check: `adb logcat -s DiPlay-JaecooNavi DiPlay-Cluster`. With Auto and
  SHIFT, expect `721705 RequestNaviAreaDisplay=10`, `answer area=10` with both
  results true, then `navi area=10 → FULL`. Repeat for `9` → WELL. Switch to
  the trip counter and hold the circle: there must be no synthetic FULL.

## Source chats

- [Map display mode / well](f81011d9-8e93-4960-926a-9f95060e52f0)
- [Remote debug — CarLan display](5fe6f05b-6b3c-47a4-be30-6e0d596850e0)
- [Well after reconnect / shift](a789b4e8-3e07-4a0c-aadf-8c28adbe1675)
- Cluster freeze / circle WELL↔FULL (this thread, 2026-11-30) → v0.2.21.72–.73
- [Cluster subscribe and circle WELL↔FULL](18ccd3ce-6568-4af1-9649-6ca017e8436f)

## Open / historical experiments (superseded by the protocol above)

- [ ] First-run guess when panel is really FULL.
- [ ] When area **11** is required vs **9**.
- [x] CabinLan `1114113` subscribe (echo area) — v0.2.21.76.
- [x] SMS LONG_PRESS invent-toggle when CabinLan SELinux-blocked — v0.2.21.77.
- [x] Early display-2 waiting stub before CarPlay (`JaecooClusterPlaceholder`) — v0.2.21.80.
- [x] Stub must not enable circle invent-toggle (`forCarPlay = false`) — v0.2.21.81.
- [x] Circle when not allowed still re-acks area (no freeze, no toggle) — v0.2.21.83.
- [x] SMS circle guard before CarPlay (`JaecooDesayWheelGuard`) — v0.2.21.84.
- [x] Circle re-ack must echo toggle target (not lastArea); no proactive «карта есть» until map shown — v0.2.21.85.
- [x] Circle !allowed: yield presence / ignore — never steal well (v0.2.21.87).
- [x] HARD ownership gate `carPlayOwnsClusterMap` / [JaecooClusterMapPolicy] — v0.2.21.88.
- [x] Revert bad `map_status!=1`→HIDDEN (blank well / «информация отсутствует») — v0.2.21.90.
- [x] Remove SMS circle invent; 721705 echo + meter mirror like HUD reference — v0.2.21.91.
- [x] SMS circle = anti-freeze re-ack same area (no WELL↔FULL invent) — v0.2.21.92.
- [x] Circle anti-freeze uses delayed FULL→WELL `unfreezeMeter` path (CabinLan
  `RequestNaviAreaDisplay` unheard under SELinux; immediate presence alone left
  QNX waiting) — v0.2.21.96.
- [x] Force unfreeze/anti-freeze must not yield `DisplayCluster=false` after ack
  (that undid thaw when CarPlay ownership was off) — v0.2.21.97.
- [x] Circle SMS must not publish 721702 / FULL→WELL when CabinLan denied (OEM
  navi never joins handshake; our publishes spawn unheard QNX asks) — v0.2.21.98.
  Meter mirror scoped to JePlay package so OEM navi is not driven.
- [x] CarLan `subscribeCustomizedEvent` returns success and delivers no `721705`.
  Subscribe `[721705]` with `IVDBus.subscribe` / `IVDBusCallback`, answer
  `721702` then `721699`, and stop inventing the circle from SMS — confirmed on
  the parked car, shipped in v0.2.21.99.
- [ ] Harden dual-HUD coexistence (or document “disable peer HUD”) if users keep
      another CarLan presence app installed alongside JePlay.

### Virtual map for launchers

[ATTACH streamConfig](../../docs/LAUNCHER_INTEGRATION.md#3-embedded-live-map-for-launcher-developers)
sets the shared virtual stream 111 geometry at the next negotiation. LauncherMapStream
persists the last explicit request until sharing is disabled. The host publishes the
rounded stream aspect to both mirrors. Physical panel sizing stays independent.
