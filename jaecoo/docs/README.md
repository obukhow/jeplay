# JePlay research notes (`jaecoo/docs/`)

Durable findings from reverse-engineering Desay / Jaecoo behaviour and from
in-car probes. These notes are **committed** with the JePlay overlay so agents
and humans do not re-discover the same facts from chat history.

Local-only provenance (third-party reference APKs, absolute extract paths) lives
in gitignored [`agent_docs/`](../../agent_docs/) — see root [`AGENTS.md`](../../AGENTS.md).

## Index

| Doc | Topic |
|-----|--------|
| [AUDIO-MEDIA-NAV.md](AUDIO-MEDIA-NAV.md) | Media + navigation audio (streams 60/62, BUS02 headrest, DSP nav/VR, probes T3/T7, nav-in-media) |
| [AUDIO-PHONE-CALLS.md](AUDIO-PHONE-CALLS.md) | CarPlay phone calls — confirmed recipe (MIC + HFP hold-off; `cp_phone`/BUS03; SMS hangup/answer) |
| [CLUSTER-WELL.md](CLUSTER-WELL.md) | Instrument-cluster «колодец» (well geometry, resize/shift fits, CarLan «карта есть») |
| [CLIMATE-SIDE-PANEL.md](CLIMATE-SIDE-PANEL.md) | Climate / seat heat in the right ~⅓ beside CarPlay (OEM embed → carinfo HVAC) |
| [HUD-CARLAN.md](HUD-CARLAN.md) | HUD arrows/lanes, roundabout icon gap, Media VDB home card (open), SMS VR keys |
| [HUD-CARLAN-PPS.md](HUD-CARLAN-PPS.md) | CarLan event IDs ↔ QNX `/tmp/pps/ivi_service/*` (navi + ADAS/OTA/phone + responses) |
| [ENHANCED-SIRI.md](ENHANCED-SIRI.md) | Continuous «привет сири» / hey siri (Vosk + Desay fallback) |
| [SOFTAP-WIRELESS.md](SOFTAP-WIRELESS.md) | Built-in Jaecoo SoftAP, credentials, field failures, reconnect |
| [OTHER-DECISIONS.md](OTHER-DECISIONS.md) | Compatible video decode, J8 dock safe area, Android Auto, which apps to disable. Wi‑Fi Manager and Automatizator dock notes live in those repos |

Overview of what the overlay ships today: [`../README.md`](../README.md).

## How to maintain

When a chat or subagent learns something that changes JePlay behaviour (or rules
out a path), **update the matching doc in the same change** — do not leave the
finding only in the conversation. See `AGENTS.md` → *Preserve research in
`jaecoo/docs/`*.
