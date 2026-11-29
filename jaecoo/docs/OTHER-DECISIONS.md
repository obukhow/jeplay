# Other JePlay decisions (video, Android Auto, process)

## Jaecoo compatible video decode

Status: **implemented**, on by default. Advanced → Video and audio; reconnects.

OEM Desay looks sharp via its `ProjectionRenderer`. DiPlay’s generic path was
blocky / stalled on this HU. When the setting is on:

- Always `SurfaceView`
- Separate output thread at `URGENT_DISPLAY`
- Release frames immediately (`releaseOutputBuffer(true)`), no smooth pacing
- No mid-GOP discard / resync / backlog recovery
- On input stall: skip one frame, do not recreate the codec
- `SCALE_TO_FIT` + `KEY_FRAME_RATE`

Code: `JaecooSettings`, video path in `AndroidMediaSink` / `VideoDecodeQueue`,
UI in `DiPlayActivity`.

Source: [Video decode comparison](90b2d721-aaa2-4aef-9301-c17e5e37565d).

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
