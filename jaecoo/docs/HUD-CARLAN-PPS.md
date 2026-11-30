# CarLan event IDs ↔ QNX PPS (AR-HUD)

Status: **inventory from T26 OTA** (`system.img` CarLan DEX + `qz_arhud` `hud_app` +
QNX CPPS bridge strings). JePlay today publishes only the **navi** subset
(721697–721708); ADAS / settings / OTA / phone→HUD paths below are OEM surface
not yet used by JePlay.

Local extract paths stay in gitignored `agent_docs/` — this doc is the committed
map.

## Pipeline

```
Android app
  → com.desaysv.ivi.vds.carlan  (VDB event id + Parcelable in Bundle key "data")
  → QNX CPPS bridge
  → /tmp/pps/ivi_service/<obj>   JSON attr "data" (field names = bean fields)
  → hud_app Parse0xxx → MessageCenter / UI
```

Feedback / hardware side also uses `/tmp/pps/spi_service/a***` and
`/tmp/pps/ar_hud/upgrade_*`.

PPS object IDs are hex filenames (`0400`, `040a`, `0901`, …). Attribute names in
the JSON match CarLan bean field names 1:1 (`DistNaviContent`, `LaneList`, …).

## Event ID ranges (`VDEventCarLan`)

| Range | Constants | Role |
|-------|-----------|------|
| 721596–721695 | `MIN/MAX_BLUETOOTH_PHONE_MESSAGE` | BT phone → HUD |
| 721696–721795 | `MIN/MAX_NAVIGATION_MESSAGE` | Navi / cluster (JePlay) |
| 721796–721895 | `MIN/MAX_ADAS_DISPLAY_MESSAGE` | ADAS lanes/objects/path + AR-HUD settings/OTA/version |

Source: decompiled `com.desaysv.ivi.vdb.event.id.carlan.VDEventCarLan` from
`system.img` DEX (`dex\n039`).

## Navi (JePlay publishes these)

| ID | CarLan constant | Bean | PPS object | JSON attrs (in `data`) |
|---:|-----------------|------|------------|------------------------|
| 721697 | `NAVIGATION_LANE_INFO` | `VDNaviLaneInfo` | `0400` | `LaneInfo`, `LaneId`, `LaneIconId`, `RoadInfo` |
| 721698 | `NAVIGATION_ROAD_INFO` | `VDNaviRoadInfo` | `0401` | `RoadType`, `RoadIcon`, `RoadName`, `NextRoadName`, `NextNaviActiion`, `NextNaviActionProgbar`, `SegRemainDis` |
| 721700 | `NAVIGATION_TOTAL_INFO` | `VDNaviTotalInfo` | `0403` | `TotalDistance`, `DistanceUint`, `RemDistance`, `RemDistanceUint`, `TimeLeft`, `ArrivalTime` |
| 721701 | `NAVIGATION_DIGITAL_INFO` | `VDNaviDigitalInfo` | `0404` | `NaviStatus`, `SpeedingInfo`, `CameraType`, `WarningMessage` |
| 721708 | `DIST_NAVI_CONTENT` | `VDDistNaviContent` | `040a` | `DistNaviContent` |
| 721699 / 721702 / 721705 | cluster display | `VDNaviDisplay*` | cluster path, not AR-HUD `ivi_service` turn glyphs | see [CLUSTER-WELL.md](CLUSTER-WELL.md) |

`hud_app` parsers: `Parse0400` … `Parse040a` (also `0407` / `0408` present;
exact attr split for those two not fully named in CPPS log strings beyond the
«no json attr: data» pattern).

`RoadIcon` indexes `qz_arhud/resource/images/turn/<n>.png`. Roundabout glyphs
and the JePlay gap: [HUD-CARLAN.md](HUD-CARLAN.md) → *Roundabout icons*.

## ADAS / AR-HUD (OEM; JePlay gap)

| ID | CarLan constant | Bean | PPS | JSON attrs |
|---:|-----------------|------|-----|------------|
| 721800 | `ADAS_HUD_SETTINGS` | `VDARSettingsInfo` | `0900` | `DisplaySwitch`, `NaviDisplaySwitch`, `AdasDisplaySwitch`, `PhoneDisplaySwitch`, height / brightness / language / theme / `UserID` / `ProjectID` |
| 721798 | `ADAS_DISPLAY_LANE_INFO` | `VDAdasLaneInfo[]` | `0901` | `LaneList` |
| 721797 | `ADAS_DISPLAY_OBJECT_INFO` | `VDAdasObjectInfo[]` | `0902` | `ObjectList` |
| 721799 | `ADAS_PLANNING_PATH` | `VDAdasPlanningPath` | `0903` | `PlanPathConfidence`, `PlanPathDisplayLength`, `PlanPathDelayTime`, `PlanPathCurvatureParam1..4` |
| 721801 | `ADAS_AR_HUD_OTA_INFO` | OTA / update req | `0904` (+ `/tmp/pps/ar_hud/upgrade_control`) | `UpdateHudReq`, `OtaDisplaySwitch`, `HudRecoveryDefault`, `QuickKeySts` |
| 721802 | `ADAS_AR_HUD_VERSION_INFO` | `VDARHudVersionInfo` | `0905` | `GetArHudVersionInfo` |
| 721811 | `ADAS_AR_HUD_SETTINGS_INFO` | `VDARHudSettingsInfo` | get via settings/version path | `GetArHudSettingInfo` |

`hud_app`: `Parse0900` … `Parse0906`, `ParseUpgradeControl`.

Useful `VDValueCarLan` enums: `DisplaySwitch` / `NaviDisplaySwitch` /
`AdasDisplaySwitch` / `PhoneDisplaySwitch` (0 invalid, 1 close, 2 open);
`UpdateHudReq` (0 none, 1 request, 2 cancel); `HudSysSts`; `QuickKeySts`;
`ARHUDCalibrationSts`; `WriteCalibrationToDmcReq`.

## Phone → HUD

| IDs | Role | PPS |
|-----|------|-----|
| 721596–721604 | BT call status / duration / recent / control | `0302` … `0305` (`PhoneType`, …) |

`hud_app`: `Parse0302` / `Parse0303` (+ `0304` / `0305`).

## Responses (HUD → Android)

Written on the SPI / feedback side (`spi_service/a***` and related); CarLan
response event ids:

| ID | CarLan constant | Bean | Notable attrs |
|---:|-----------------|------|---------------|
| 721803 | `AR_HUD_DISPLAY_INFO_RESPONSE` | `VDARDisplayInfoResponse` | `*DisplaySwitchFeedback`, brightness / height / language / theme / `ARHUD_Calibration_Sts` |
| 721804 | `AR_HUD_VERSION_INFO_RESPONSE` | `VDARHudVersionResponse` | `ARHUD_BL_Ver`, `ARHUD_Hw_Ver`, `ARHUD_Sw_Ver`, `ARHUD_ALG_Ver` |
| 721805 | `AR_HUD_UPDATE_REQUEST_RESPONSE` | `VDARHudUpdateResponse` | `UpdateHudReq_fb` |
| 721806 | `AR_HUD_SETTINGS_ENABLE_RESPONSE` | `VDARHudSettingResponse` | `Hud_EnPinFeedback` |
| 721807 | `AR_HUD_USER_ID_RESPONSE` | `VDARHudIdResponse` | `CheckHudUserID` |
| 721808 | `AR_HUD_WRITE_CALIBRATION_RESPONSE` | `VDARWriteCalibrationResponse` | `WriteCalibrationToDmcReq` |
| 721809 | `AR_HUD_SYSTEM_STATUS_RESPONSE` | `VDHudSystemStatusResponse` | `HudSysSts`, `Errordata` |
| 721810 | `AR_HUD_QUICK_KEY_RESPONSE` | `VDQuickKeyStsResponse` | `QuickKeySts` |

## `hud_app` PPS subscriptions (read)

From `qz_arhud` `hud_app` strings:

- `/tmp/pps/ivi_service/0302|0303|0400|0401|0403|0404|0407|0408|040a|0900|0901|0902|0903|0904|0905|0906?delta`
- `/tmp/pps/ar_hud/upgrade_control?delta`
- SPI side: `/tmp/pps/spi_service/a000|a001|a004|…|a016?delta`

CPPS (QNX GUI / bridge) also watches `0900`–`0905`, `0997`, `tx`, and the same
`040*` / `030*` set with `?wait,delta`.

## Sources

- CarLan IDs / beans: `system.img` → DEX `dex\n039` → jadx
  `VDEventCarLan` / `VDValueCarLan` / `bean/VDARHud*` / `VDNavi*` / `VDAdas*`
- PPS object ↔ attr pairing: QNX `system_qnx.img` CPPS strings
  (`0400 no json attr: data`, `DistNaviContent` / `040A`, `LaneList` / `0901`, …)
- Parsers / paths: `qz_arhud/t26/bin/hud_app` (`Parse0302`…`Parse0906`,
  `ParseUpgradeControl`)
- JePlay publisher path: [HUD-CARLAN.md](HUD-CARLAN.md), [`../README.md`](../README.md)
