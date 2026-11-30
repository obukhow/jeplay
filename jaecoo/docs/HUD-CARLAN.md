# HUD / CarLan / home media card

Status: **HUD arrows + lanes + cluster presence implemented.** Home-screen
CarPlay «now playing» card via Desay Media VDB is **still open**.

CarLan vs Media publish rules (do not break again): [`../README.md`](../README.md).

## Pipeline

```
iAP2 0x5201 / 0x5202 / 0x5204
  → BydNavigationOutputs / JaecooHudBridge
  → DesayHudOutput → DesayVdbClient → com.desaysv.ivi.vds.carlan
```

| Event | Bean | Role |
|------:|------|------|
| 721698 | `VDNaviRoadInfo` | Maneuver, distance, street |
| 721708 | `VDDistNaviContent` | Distance to next turn |
| 721700 | `VDNaviTotalInfo` | Route remaining m / time left / ETA (`HH:mm`) from iAP2 `0x5201` 0x05–0x07 — **opt-in**, off by default |
| 721701 | `VDNaviDigitalInfo` | 0 idle / **3** guiding / **4** present |
| 721697 | `VDNaviLaneInfo` | Lane strip |
| 721699 / 721702 / 721705 | display cluster/area | «карта есть» — [CLUSTER-WELL.md](CLUSTER-WELL.md) |

Fallback: `AUTONAVI_STANDARD_BROADCAST_SEND`. Stock Desay CarPlay does **not**
publish HUD events (no toggle left off) — HUD is a JePlay feature.

**Route progress / ETA (721700):** gated by Settings → **HUD route remaining /
ETA (experimental)** (`JaecooSettings.hudRouteProgress`, default **off**). Field
report after enabling it: turn hints on the projection regularly blanked as if
the HUD can show either the progress strip or the maneuver card, not both.
Until that conflict is mapped (event order / meter layout), keep the toggle off;
arrows + lanes keep working without TotalInfo.

Maneuver codes: Desay table (`DesayManeuverCodes`) — left=2, right=3 — **not**
BYD Gaode (that swapped L/R on Jaecoo).

Full CarLan ↔ QNX PPS object map (navi + ADAS/settings/OTA/phone + responses):
[HUD-CARLAN-PPS.md](HUD-CARLAN-PPS.md).

## Roundabout icons (CarPlay has exits; JePlay collapses them)

HUD assets `qz_arhud/resource/images/turn/<n>.png` include a full AutoNavi-style
set. Confirmed glyphs:

| `RoadIcon` | Glyph |
|-----------:|-------|
| 9 | plain straight arrow (no ring) |
| 11 | enter / leave-right on ring |
| 12 | **straight through** the ring (generic leave) |
| 28 | U-turn / full loop on ring |
| 29–38 | numbered ring exits **1–10** |

Apple iAP2 **does** send numbered exits: `RouteGuidanceManeuverType` **28–46**
= exit 1…19 (`exit = type - 27`). BYD / FCE paths already map those
(`BydManeuverCodes`, `FceManeuverCodes`).

`DesayManeuverCodes` maps Apple 28–37 → `RoadIcon` **29–38** (RHD exits 1–10)
and 28–37 with `drivingSide=1` → **39–48** (LHD). Apple type `7` (leave without
a number) and exits **> 10** stay on generic **12**. Glyph IDs match
`qz_arhud/resource/images/turn/<n>.png` (inferred from assets, not a published
Desay table) — confirm on a live CarPlay roundabout after update.

If the HUD shows a **plain** straight arrow (icon 9) with no ring, that is a
different Apple type (`3` / continue-style) mapped to `STRAIGHT`, not a
roundabout type.

## iAP2 parsing decisions

- Identify must advertise `0x5204` + `MaxLaneGuidanceStorageCapacity` (and
  description length) or iOS never sends lanes.
- Street: `0x5202` TLV `0x04` (`AfterManeuverRoadName`) — preserve last name
  when a later `0x5202` omits `0x04` (used to wipe).
- Lane show gated by `0x5201` TLV `0x12`; Yandex often omits it → first
  non-empty `0x5204` auto-shows.
- **Parser bug (fixed ~0.2.21.33):** repeated outer lane TLVs overwrote each
  other → only rightmost lane. Accumulate repeats; angles are 6-byte repeats
  inside a lane.
- Yandex CarPlay metadata can be a simplified blob vs the in-map picture —
  cannot always invert HUD from map UI.
- iAP2 has **no** speed-limit field in these messages.

Diagnostics: `HUD 0x5202…` / `HUD 0x5204 … lanes=…` via `AsyncDiagnosticLog`.
Lane **test** UI removed (2026-11-28); live lane output kept.

## Home widget media card (OPEN)

`BigMediaCard` reads **VDB type 18 (CARPLAY)**, not MediaSession alone.

| Attempt | Result |
|---------|--------|
| MediaSession title/artist/artwork | Correct session; card still empty |
| `DesayMediaOutput` inject (`MEDIA_MIN` + `InjectEventID`) | Needed for media `set`; CarLan Parcelables on inject → ClassNotFound / silent drop if mis-wired |
| Mimic BT (`key_source_id=42` / type 13) | HU tried to play CarPlay as Bluetooth — **rolled back** 0.2.21.31 |
| Firmware `SourceIdConversionUtils` | Fixed table: `60→18` CarPlay, `42→13` BT; unknown → type 1 |

Preferred next path: PhoneLink ID3 like OEM (`MSG_ID3` / image / instant) so
type 18 is published in-process. Keep media on inject; **never** default CarLan
to inject.

Sources: [CarPlay audio integration](24a417f9-d838-45ca-a28c-399a982212fc),
[HUD regression](b0b63750-a256-480f-b818-a2208cb04f53).

## Wheel VR via SMS VDB

Not an Android `KeyEvent`. `com.desaysv.ivi.vds.sms` / event **65537**,
`KEYCODE_VR=6` + `ACTION_RELEASE=3` → `DesaySmsKeys` → `requestSiri()` 2→3.

Bus is **fan-out** — car assistant also sees the press (accepted).

**Do not disable** the DriveLabs / infrastructure reference package via
installer or runtime kill — it hosts second-display WelcomeMeter, media keys,
~18 VDB subscriptions, providers; disabling broke the cluster screen and
buttons. Safer: `am force-stop` bisect, deny `RECORD_AUDIO` via appops, or
disable only accessibility components.

Wheel-key assignment UI is hidden on Jaecoo when SMS keys are available
(`JaecooWheelKeysUi`).

Sources: [Siri / steering keys](87baae58-a064-433e-baee-808150576ddd),
[Ya nav / HUD](89901bb3-91b2-440c-b39a-9f8b1d88776b),
[Lane parsing](31bae57d-ed93-4768-b9de-581713c936de).
