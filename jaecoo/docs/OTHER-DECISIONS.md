# Other JePlay decisions (video, Android Auto, process)

## Jaecoo compatible video decode

Status: **implemented**, on by default. Advanced → Video and audio; reconnects.

OEM Desay looks sharp via its `ProjectionRenderer`. DiPlay’s generic path was
blocky / stalled on this HU. When the setting is on:

- Always `SurfaceView`
- Separate output thread at `URGENT_DISPLAY`
- Release frames immediately (`releaseOutputBuffer(true)`), no smooth pacing
- No proactive backlog reset. On overflow, discard queued frames and wait for a keyframe.
- On input stall, request a keyframe and skip dependent frames without recreating the codec.
- `SCALE_TO_FIT` + `KEY_FRAME_RATE`

Code: `JaecooSettings`, video path in `AndroidMediaSink` / `VideoDecodeQueue`,
UI in `DiPlayActivity`.

Source: [Video decode comparison](90b2d721-aaa2-4aef-9301-c17e5e37565d).

### Phone probe, 2026-12-26

With compatible decode enabled, the 55 fps H.264 request and Qualcomm AVC
output both measured 2340×1080 with full crop. A screenshot showed stale
blocks across the launcher. During two speech-recognition windows, main
rx/shown fps were 54.9/35.2 and 54.3/37.5 with zero recoveries. Receive
logs showed no sequence gaps. The virtual cluster has separate stats.

The OEM renderer takes the stream dimensions at runtime and sets MediaFormat
frame-rate to 30. This does not establish the sender rate. Its input queue
is unbounded. The previous compatible VideoDecodeQueue silently rejected new frames at
60 pending frames or over 8 MiB. A lost reference could persist until a key
frame. The observed counters cannot confirm a queue rejection. The new default is 30 fps. On upgrade, 55 fps changes to 30 once. Later explicit choices take precedence.
The test phone was set to 30 fps with the same canvas. Check `queue overflow`
for evictions and bytes, `stalls=` for input timeouts, and `keyframe queued`
for the end of recovery. Keyframe requests are rate limited to one per second.

After installation the phone requested 30 fps and decoded 2340×1080.
Seven launcher swipes left a clean screenshot on the previously damaged page.
One active five-second window measured 22.4 received and 22.2 shown fps.
No overflow or stall was logged. This run did not exercise recovery or Siri.

## Main-screen height and the J8 climate dock

Status: **hidden**. Display no longer offers Use 20 extra pixels above the dock.
The mode never drew under the climate bar on this firmware, so a saved on value
is ignored and CarPlay stays at the ordinary dock inset unless full screen with
a dock safe area is on.

Physical panel is 1920×720. Status bar is 70 px (JePlay already hides it). Navigation /
climate dock window is 110 px at `[0,610][1920,720]`, so WindowManager gives third-party
apps 1920×610. OEM apps ignore that inset and draw under the dock; their content ends
near y=639.

The dock background (`img_dock_bg.png`, 1920×110) is nearly transparent for the top
~29 rows. Visible dock starts around screen y=639. The unused band y=610–634 is the
uniform dark gap under CarPlay.

The hidden 20 px setting tried to draw with `decorFitsSystemWindows=false` and
keep `navInset − 20` px at the bottom, aiming for a 1920×630 canvas. That layout
never left the 610 px window on this firmware, so the control is gone and the
saved value is ignored.

A second opt-in, Display → Full screen with a dock safe area, gives the iPhone the
full 1920×720 panel. The dock height (the live navigation inset, 110 px on this HU)
is advertised as the CarPlay safe area. `drawUIOutsideSafeArea` stays on so the map
and app backgrounds can paint under the dock; buttons and other controls stay inside
the safe area. If both settings are on, full screen wins. Square-corners /
disable-safe-area does not drop this dock safe area, and the iPhone corner mask still
forces draw-outside off.

On-car check, 2026-12-19: with the setting on, `/info` advertised 1920×720 and a
1920×610 safe area. The view hierarchy and SurfaceView buffer were also 1920×720,
but the window visible frame stayed `[0,0][1920,610]`. Screenshot rows y=610–639
were the same head-unit gap under a 610 px window. `decorFitsSystemWindows=false`
is not enough on this firmware.

On-car check, 2026-12-20, build 0.2.21.100: CarPlayHost set
`LAYOUT_STABLE | LAYOUT_HIDE_NAVIGATION | LAYOUT_FULLSCREEN` (`systemUiVisibility`
`0x1700`) and stopped fitting system-bar insets, without hiding the dock. The
content and visible frames stayed `[0,0][1920,610]`, and Apple Maps still ended
at y=609. OEM Settings (`uid 1000`) still painted through y=610–638. A third-party
activity was clipped at y=610 the same way. Hiding the navigation bar let the
same CarPlay window use `[0,0][1920,720]`, and map pixels continued through
y=719. The clip exists only while the dock is visible. Layout flags do not
remove it.

A `TYPE_APPLICATION_OVERLAY` from a non-system package can be 1920×720 and paint
under the dock; the navigation bar stays above it. That overlay also covers an
activity dialog, so it is the wrong host for CarPlay. A
`TYPE_APPLICATION_PANEL` attached to the activity token can also be 1920×720,
paints under the dock, and leaves the activity dialog visible and above the
panel. When the full-screen dock safe area is on, CarPlayHost moves its
content into that panel and returns the content to the activity on pause.
`drawUIOutsideSafeArea` stays on so the map and app backgrounds can use the
extra height; controls stay in the safe area. Layout flags are still applied
while the dock layout is on.

On-car check of the panel build, 2026-12-20: the panel frame was
`[0,0][1920,720]`. `/info` advertised 1920×720 with
`safeArea` 1920×610 and `drawUIOutsideSafeArea=true`. Apple Maps pixels at
x=400 continued from y=609 `(204,188,171)` through y=638 `(189,179,165)`;
y=639 was the dock. The CarPlay home cards ended around y=598. A tap on the
panel opened the CarPlay app grid. The first panel build still let the
CarPlay settings sheet run under the dock: opening the sheet rebuilds it
with a fresh full-height layout, which drops the bottom inset. The sheet
and the safe-area editor keep a bottom inset equal to the dock height,
including after that rebuild. On the car the sheet’s save button ended at
y=574, above the dock at y=610, while the map behind the sheet still
painted through y=638.

A third opt-in, Display → Climate controls in the dock, hides the OEM climate
dock while CarPlay is open. The dock height stays a CarPlay safe area, the same
way as full screen with a dock safe area: the iPhone gets 1920×720, map and
backgrounds may paint into the reserved band, and CarPlay controls stay above
it. JePlay draws its own climate bar in that band — dual-zone temperature, fan,
and the same editable slots as the JeHome launcher bar. The bar sits on a
rounded translucent plate and follows the CarPlay picture the driver sees:
a dark picture uses light glyphs on a dark plate, a light picture uses dark
glyphs on a light plate. The requested CarPlay day/night mode is only the
fallback until a frame can be read, because the iPhone can stay dark while
the head unit is still in day mode. Long-press a slot to reassign climate
actions or apps. Leaving CarPlay restores the OEM dock.

Hiding the navigation bar is what lets a third-party window use 1920×720 on this
firmware. After the hide, the live navigation inset can drop to 0, so the safe
area keeps the last measured dock height (or `navigation_bar_height`). The
picture still uses the activity panel, because the clip can remain until the
OEM bar actually goes away.

Code: `JaecooSettings.dockOverlap20`, `JaecooSettings.dockFullscreenSafeArea`,
`JaecooSettings.dockClimateBar`, `JaecooDockOverlap`, `JaecooDockPanel`,
`JaecooClimateDockBar`, `JaecooClimateDockLook`, `JaecooClimateDockTheme`,
`JaecooOemDockPolicy`, thin `// JAECOO:` hooks in
`CarPlayHostActivity`.

The same panel host is the intended full-screen path for Wi‑Fi Manager and
Automatizator. Those apps are not CarPlay: their panel must stay focusable,
dialogs and the password or driver-name field must stay above the dock, and
the bottom inset is the live dock height. Neither app draws under the dock
yet. Notes: `wifimanager/docs/DOCK-FULLSCREEN.md` and
`automatizator/docs/DOCK-FULLSCREEN.md`.

## Android Auto

Status: **not implemented**. JePlay has no AA host (`MyCarAppService` is a Car
App Library stub only).

CarLink-style split (CarPlay + separate `:aa` process) is a reference only;
AGPL / DiAuto licensing notes live in upstream `docs/THIRD_PARTY_NOTICES.md`.

Rough reuse if AA is ever added:

| Feature | CarPlay-specific | Portable vehicle side |
|---------|------------------|------------------------|
| Cluster map | Stream 111 / alt screens | Presentation, well/full, CarLan presence |
| HUD / lanes | iAP2 0x5201/02/04 | `DesayHudOutput`, maneuver/lane tables |
| Nav vs music | `audioType`, duck | usage/focus, BUS02, DSP nav |

Suggested order: audio → HUD → cluster last. Shared phone list with
`protocol: CarPlay | AndroidAuto`, one active session; USB Apple VID → CarPlay.

Source: [Android Auto feasibility](8a0d24a1-a8ee-4149-8224-76b7fcec7daf).

## Infrastructure apps on the HU

- **Disable** stock `com.desaysv.vehicle.carplayapp` and TurboDog (installer
  does) — they steal SoftAP / port 7000 / cluster.
- **Do not disable** the DriveLabs / second-screen infrastructure package —
  see [HUD-CARLAN.md](HUD-CARLAN.md) (SMS / WelcomeMeter). That rollback was
  deliberate after a broken cluster.

## Process reminders

- Prefer `jaecoo/` + thin `// JAECOO:` hooks (see root `AGENTS.md`).
- Never put third-party HUD app names into tracked files — `agent_docs/` only.
- After research chats: update `jaecoo/docs/` in the same change.
- Long-form transcript dump (local): `agent_docs/knowledge-dump-2026-11-29.md`.
