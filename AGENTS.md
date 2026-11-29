# AGENTS.md

Instructions for coding agents that work on DiPlay.

## Preserve research in `jaecoo/docs/`

**Do not leave reverse-engineering findings, probe results, or architecture
decisions only in chat.** When you (or a subagent) learn something that affects
JePlay behaviour — or rules a path out — update the matching note under
[`jaecoo/docs/`](jaecoo/docs/) in the **same** change set, and link it from
[`jaecoo/docs/README.md`](jaecoo/docs/README.md) if it is a new topic.

| Doc | Use for |
|-----|---------|
| [jaecoo/docs/AUDIO-MEDIA-NAV.md](jaecoo/docs/AUDIO-MEDIA-NAV.md) | Media + nav audio, streams 60/62, BUS02, DSP nav, probes |
| [jaecoo/docs/AUDIO-PHONE-CALLS.md](jaecoo/docs/AUDIO-PHONE-CALLS.md) | Calls, mic, stream 63, resume/borrow, settings vs code |
| [jaecoo/docs/CLUSTER-WELL.md](jaecoo/docs/CLUSTER-WELL.md) | Cluster «колодец», resize/shift, CarLan «карта есть» |
| [jaecoo/docs/HUD-CARLAN.md](jaecoo/docs/HUD-CARLAN.md) | HUD/lanes, home media card, SMS VR keys |
| [jaecoo/docs/ENHANCED-SIRI.md](jaecoo/docs/ENHANCED-SIRI.md) | «Hey Siri» / «Привет, Siri» continuous listen |
| [jaecoo/docs/SOFTAP-WIRELESS.md](jaecoo/docs/SOFTAP-WIRELESS.md) | Built-in SoftAP, credentials, wireless failures |
| [jaecoo/docs/OTHER-DECISIONS.md](jaecoo/docs/OTHER-DECISIONS.md) | Video decode, Android Auto, misc decisions |
| [jaecoo/README.md](jaecoo/README.md) | Overlay overview, CarLan vs Media publish rules, hooks |

Also bump the short hook list in `jaecoo/README.md` when behaviour ships.

Cite Cursor chats as `[title](uuid)` (no `.jsonl`) inside those docs when useful.
Absolute extract paths and third-party package names stay in `agent_docs/` only.

## Local-only notes (`agent_docs/`)

`agent_docs/` is gitignored and stays on this machine. Read it for reverse-engineering
provenance and where sibling reference trees live (what we copied HUD/Desay behavior
from). Do **not** put those third-party app names into committed README, UI strings,
tests, or code comments — keep them in `agent_docs/` only.

Start here: `agent_docs/desay-extracts.md` and the HUD-reference note in the
same folder (gitignored; do not rename those third-party apps into tracked files).

## Prefer `jaecoo/` — do not edit upstream by default

This tree tracks upstream DiPlay. Local Jaecoo / Chery / Desay customizations live under
`jaecoo/` and are merged into Gradle source sets (`jaecoo/src/common` → `:common`,
`jaecoo/src/shared` → `:shared`, plus matching `*Test` dirs and `jaecoo/assets`).

**Default:** put new behavior, gates, UI policy, and vehicle-specific code in `jaecoo/`.
Do **not** rewrite upstream modules (`common/`, `shared/`, `home/`, `mobile/`, …) unless
there is no other way.

When a call site in upstream is unavoidable:

1. Keep the upstream diff minimal (one `if` / one helper call).
2. Put the real logic in `jaecoo/` (same package as the caller when possible).
3. Mark the call site with a short `// JAECOO:` comment so merges are obvious.
4. Prefer restoring upstream method bodies after a merge and re-applying only the thin hook.

Upstream merges should not silently lose Jaecoo behavior; thick logic in `jaecoo/` survives
rebases better than large edits inside `DiPlayActivity` and similar files.

Examples already following this pattern: `DesaySmsKeys`, `JaecooWheelKeysUi`,
`JaecooClusterMeter`, and other types under `jaecoo/src/`.

## Checks

Run the CI command from `.github/workflows/android.yml` before you report a change as done:

```sh
./gradlew :shared:testDebugUnitTest :common:testDebugUnitTest :home:testDebugUnitTest \
  :mobile:lintDebug :home:lintDebug :maphost:lintDebug \
  :mobile:assembleDebug :home:assembleDebug :maphost:assembleDebug
```

Set `ANDROID_HOME` or `local.properties` if Gradle cannot find the SDK.

## Adding or moving a setting

The Settings screen is grouped by driver goal, not by implementation.
`SettingsCategory`, `SettingsSection` and `SettingsInformationArchitecture` at the top of
`common/src/main/java/com/shilapi/xcertplay/DiPlayActivity.kt` define the groups.
`SettingsLayoutPolicyTest` fails when a section has no category or has more than one.

### Choose the category

Ask which goal the driver has when they look for the setting. Use the first row that fits.

| Category | Put a setting here when it controls… | Examples |
| --- | --- | --- |
| Connection | how the iPhone connects and how DiPlay starts | connection setup, connect on open, start with the car, USB permissions, car hotspot automation, iPhone choice, Android permissions |
| Display | how CarPlay looks on the head-unit screen | day/night mode, picture, size, resolution, frame rate, dock, system bars, multi-window resolution |
| Audio | what the driver hears | media and navigation streams, music buffer |
| Navigation | location and turn-by-turn guidance | location to iPhone, BYD HUD and cluster guidance |
| Vehicle | how CarPlay fits this car and its driver | driving side, wheel keys (Siri, BYD joystick and map zoom), car button, gestures that conflict with the head unit |
| Diagnostics | troubleshooting evidence | diagnostic reports |
| Advanced | experimental, firmware-specific or risky behavior | dashboard map, split screen, screen rotation, side panel, HEVC video, audio focus, audio channel mapping, buffered music, vehicle data |
| Overview | nothing new | see "Overview" below |

A setting goes to Advanced when it is experimental, depends on specific firmware, or is an opt-in that can break sound, video or the connection on some head units.
A control that fixes a common problem and is safe at its default (for example the audio stream choice) stays in its category.
Exception: a gated control that only its own audience sees, and that completes an everyday goal, stays in that goal's category.
Example: auto car hotspot needs ADB but appears only for car-hotspot users, so it is in Connection.

Mark an experimental setting or card with the title suffix ` (experimental)`, never `· experimental`, a dash, or an `Experimental …` prefix.
Each locale MUST use its existing form: `(تجريبي)`, `(experimental)`, `(sperimentale)`, `(экспериментально)`, `(експериментально)`, `（实验性）`, `（實驗性）`, `（実験的機能）`.

### Add the code

1. To extend an existing card, add the control inside the `filteredSection(...)` block of a card in the correct category.
2. For a new card, add a `SettingsSection` entry and map it to exactly one category in `SettingsInformationArchitecture.sectionsByCategory`.
3. Build the new card with `filteredSection(content, SettingsSection.X, …)` inside `allSettingsSections()`.
   A plain `section(...)` call there MUST NOT be used: it renders on every category page.
4. A setting MUST NOT appear in two categories.
   Overview quick settings are the only duplicates. They MUST use the same persistence as the full control. Overview SHOULD NOT have more than four quick settings.
   A header shortcut MAY duplicate a Display setting when it uses the same persistence.
5. If the change reconnects CarPlay or applies at the next connection, the description MUST say so.
   A setting that only takes effect at the next connection MUST call `markReconnectNeeded()` after it saves.
   This shows the "Reconnect now" bar. It MUST NOT drop a running session without the driver's consent.
   Reconnect at once (`reconnectIfRunning()`) only after a dialog button that says "Apply and reconnect", or when the description says that the change reconnects CarPlay.
6. Add each new string to `common/src/main/res/values/` and to every `values-xx` locale folder.
   New Settings copy SHOULD use the `settings_` prefix. `SettingsTranslationsTest` fails when a `settings_*` string has no translation.
7. A control that opens a choice uses `button()` with the text `"Title · Value"`.
   That form renders as a setting row with the value and a chevron, and Search indexes the title.
8. When you move a control between categories, update `AdaptiveSettingsUiTest.settingsLiveWhereDriversLookForThem`.

### Overview

Overview holds the connection status, links to the categories, quick settings, About and Language.
Do not add a new setting to Overview. Add it to its category. Then promote it to quick settings only if drivers change it often.

## Settings layout

Spacing, size and shape in the Settings screen MUST come from one place.

1. A gap between blocks MUST use a named dp constant, such as `SETTINGS_BLOCK_GAP_DP`.
   A new literal gap value MUST NOT be added.
2. A size MUST NOT be a pixel constant (`*_PX`). Use dp, and clamp to the available window width.
   Test a menu or panel on a narrow window and on a high-density screen.
3. Controls in one row MUST have the same height.
   Corner radius MUST follow the control height. A new button MUST NOT set its own radius.
4. Every `SettingsCategory` except Overview MUST have a link on Overview.
   `AdaptiveSettingsUiTest.overviewLinksToEveryOtherCategory` checks this.
5. A layout change MUST include compact and full screenshots with a large font scale.
   Add an Arabic (right-to-left) screenshot when the change touches row alignment.
