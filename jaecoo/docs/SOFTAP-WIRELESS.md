# Built-in Jaecoo SoftAP / wireless CarPlay

Status: **implemented** as `WirelessHotspotMode.JAECOO_BUILTIN`. Credential
read from a normal app UID is the hard part; ADB import at install is the
reliable path.

Code: `JaecooSoftApStarter`, `JaecooSoftApCredentials`, `JaecooBuiltinHotspot`,
`SoftApAdbInstallImport`, hooks in `CarPlayController` / connection setup.

## Stock Desay wireless

- System app SoftAP (not Wi‑Fi Direct): read/rewrite SoftAP config, tether,
  hand SSID/pass to native → iAP2 **`0x5703`** so the iPhone joins alone.
- Typical Jaecoo: interface **`wlan1`**, 5 GHz, channel **149**/153, SSID often
  `HS00…`, `autoShutdown=false`.
- OEM listens to AP state; it never joins Wi‑Fi as a client. No broadcast
  carries the password to third-party apps.

## JePlay start path

SoftAP is **off** until a wireless CarPlay session needs it (same as OEM).

Enable without being a system app (wifihelper-style):

1. Broadcast `com.desay.systemui.set_ap_status` (`ap_status=true/false`).
2. Reflective `WifiManager.setWifiApEnabled(config, true)` with the saved config.
3. Stop: broadcast false + `stopTethering(0)` + `setWifiApEnabled(null, false)`.

Defaults: prefer `wlan1`, 5 GHz / 149. Factory credentials stay on the AP.

## Credentials (decisions / dead ends)

`getSoftApConfiguration()` / `getWifiApConfiguration()` throw `SecurityException`
without signature privileges. **Dead ends** (do not retry):

- `pm grant` / runtime for `NETWORK_SETTINGS`
- Reflection / DexClassLoader on OEM code (binder still carries JePlay UID)
- Bind to `CarplayService` (media browser only)
- Read OEM private data dirs
- Pull platform signing key from the HU
- Ask the iPhone for the car SoftAP password over BT (`0x5700→0x5701` is the
  phone’s network; `0x5702→0x5703` is accessory → phone)

**Working UX:**

1. Detect SoftAP **SSID** first (legacy AP / settings / props / scan).
2. Ask the driver for that network’s password from the iPhone
   (Wi‑Fi → ⓘ → Password). Never invent a password — that overwrote the
   iPhone’s saved keys for `HS00…` via `0x5703`.
3. If live SSID ≠ saved SSID, drop the saved password.
4. Installer: ADB `app_process … apconfig-read` (shell UID) →
   `/data/local/tmp/ru.jeplay.app-softap-import` → JePlay imports on first launch.
5. Require a non-empty passphrase for `JAECOO_BUILTIN` (empty used to look like
   OPEN and fake a ready hotspot).

Connection-mode UI hides duplicate «Built-in hotspot» and non-working
Wi‑Fi Direct on Jaecoo.

## Field failures

| Log pattern | Meaning |
|-------------|---------|
| `bonjourAdded=0`, `tcpAccepted=0`, then iAP2 ack timeout | iPhone never joined SoftAP (credentials / WPA3). |
| RFCOMM iAP2 fails ~130 ms, `cachedIap2Service=false` | Phone paired as plain BT, not CarPlay — forget + re-pair; decline car CarPlay prompt, accept on phone. |
| AirPlay on **7001** not 7000 | OEM CarPlay still holds 7000 — disable stock app (+ TurboDog), reboot. |
| «no longer paired» | Stale pairing. |

Built-in Jaecoo **always** advertises **WPA2** on iAP2 (`0x5703` / StartSession),
even when SoftApConfiguration or the installer import reports WPA3-transition.
A mismatched `securityType` left phones on the SoftAP with `tcpAccepted=0`.
Site «Диагностика подключения» analyses `diplay.log` over ADB.

## Reconnect ~30 s (open)

Suspects: first-TCP watchdog 30 s; SoftAP re-assert when reflective
`getWifiApState` fails (can kick the iPhone); full controller rebuild + MFi
pulse. Proposed (not done): use `CarHotspotStatus` fallbacks, shorter first-TCP
wait for known phones, skip IPv6 wait after IPv4, skip BT probe when address
known.

## Source chats

- [DesaySVCarPlay wireless](661ae201-7752-4b97-926f-b53d68b57ce1)
- [Site / SoftAP password](93c6e475-0a04-4421-b561-47209c33bbfe)
- [Connection error report](2c5a3076-63cb-4d59-b468-ff9604c30dd6)
- [Remote debug](5fe6f05b-6b3c-47a4-be30-6e0d596850e0)
- [Siri / reconnect](87baae58-a064-433e-baee-808150576ddd)
- [VPN for USB](ed3cccdb-1fcf-4311-9686-9a96c99e98ec)
