# Changelog

All notable versions of **LockOut** are tracked with Git tags on `main`.

## [v3.4.2] — 2026-12-30 (Settings Deduplication & Focus Consolidation · 3.2 MB)
### Changed / Cleaned Up
- **Unified Settings & Removed Duplicate Options (`SettingsScreen.kt`, `FocusAndSchedulesScreen.kt`, `HealthScreen.kt`, `MainActivity.kt`):**
  - Removed the redundant **Review permissions** row from **Protection & health** (kept `Open setup walkthrough` inside **Protection health**).
  - Made **Settings day** read-only in **Settings → Limits** (removed the redundant **Manage** button that jumped back to the Limits tab).
  - Consolidated **Focus & extra rules**, **Pause before opening**, **Growing pause**, **Pick-your-time**, and **Ask why** into **Settings → Focus** (preserving Settings Day locking in `LockOutEngine`), removed those 2 split pause toggles from `FocusAndSchedulesScreen`, and moved **Protection check on Today** into **Protection & health**.
- **Verified:** **39/39** unit tests passing (`0` skipped, `0` failed, `0` errors), `lintDebug` (0 errors) & `lintVitalRelease` clean, zero `INTERNET` permission, live-tested on Samsung One UI (`displayId: 7`).

---

## [v3.4.1] — 2026-12-30 (Deep Scan Reliability & Anti-Bypass Hardening · 3.2 MB)
### Fixed / Hardened
- **Reboot Timer & Monotonic Accuracy (`BlockingFeaturesMath.kt`, `BootAndPackageReceiver.kt`, `LockOutEngine.kt`, `ScreenStateReceiver.kt`, `MonitorForegroundService.kt`, `LockOutAccessibilityService.kt`):**
  - Fixed pre-reboot `elapsedRealtime` overflow in `Focus Now` (removing tautological bounds check and clamping valid boot elapsed window to `125m` with wall-clock fallback) and cleared stale `focusActiveUntilElapsedMs`, `firstUnlockElapsedMs`, and `pickTimeExpiresElapsedMs` on reboot.
  - Bounded `isDebugUnlockedNow()` elapsed window and switched `firstUnlockWallMs`, `lastLockFiredEpochMs`, and `updatedAtEpochMs` to tamper-guarded `clockGuard.currentEpochMillis()`.
- **Anti-Bypass Hardening (`TamperGuardMatcher.kt`, `LockOutAccessibilityService.kt`):**
  - Added explicit launcher uninstall confirmation detection (`"Uninstall LockOut?"` / `"Do you want to uninstall..."`) on One UI Home & Pixel Launcher without interrupting normal Home browsing.
  - Extended website URL domain scanning across all visible `TYPE_APPLICATION` browser windows to close split-screen and Pop-up View browser bypasses.
- **Engine Strictness & Group Rules (`LockOutEngine.kt`, `StatsCalculator.kt`, `BackupManager.kt`, `Daos.kt`, `FocusAndSchedulesScreen.kt`, `MainActivity.kt`):**
  - Moved Settings Day loosening locks into `LockOutEngine` (`setScheduleEnabledWithPolicy`, `deleteScheduleWithPolicy`, `releaseQuarantinedWithPolicy`, and Morning Lock / Growing Pause / Pick-your-time / Quarantine / Daily Budget setters).
  - Included group-only limited apps in Pause-before-open, Total daily budget, 5m/1m warnings, Time Saved, and streak checks; tightened `withinLimits` overshoot tolerance from 35s to 5s.
  - Cleared pending queue tables on Backup restore and included extra Focus toggles in JSON export/import.
- **Deep Link & Installed App Cache (`AndroidManifest.xml`, `LimitsScreen.kt`, `BootAndPackageReceiver.kt`, `MainActivity.kt`):**
  - Handled `"new_app_pkg"` in `MainActivity.onNewIntent` so tapping a new-app notification opens its Limit sheet cleanly, and invalidated the cached installed apps list on `PACKAGE_ADDED` / `PACKAGE_REMOVED`.
- **Verified:** **39/39** unit tests passing (`0` skipped, `0` failed, `0` errors), `lintDebug` (0 errors) & `lintVitalRelease` clean, zero `INTERNET` permission, live-tested on Samsung One UI (`displayId: 7`).

---

## [v3.4.0] — 2026-12-29 (True Digital Wellbeing Sync, 12h/24h Clock & Theme Studio · 3.2 MB)
### Fixed / Added
- **Root-Cause OS Screen-Time Sync Fix (`UsageTracker.kt`, `UsageEventReplayer.kt`):**
  - Fixed Android `UsageEvents.Event` constant mapping (`KEYGUARD_SHOWN = 17` vs `KEYGUARD_HIDDEN = 18`): unlocks no longer closed active app sessions, and past-day `Unlocks` now sync accurately.
  - Added per-activity `className` session tracking so delayed `ACTIVITY_STOPPED` from a background activity (e.g., home screen → player screen inside video/coding apps) never wipes out active multi-hour sessions.
  - Widened pre-midnight lookback to `12h`, unified `getYesterdaySameTimeOfDayMillis()` onto `UsageEventReplayer`, and bumped `usageReplaySchemaVersion = 2` to auto-repair the past 7 days once on upgrade.
- **12-hour & 24-hour Time Format (`AppPrefs.kt`, `LiveTimerMath.kt`, `SettingsScreen.kt`):**
  - Added a `12h / 24h` toggle under **Settings → Appearance** that updates Bedtime buttons & time pickers, hourly chart axes & tap readouts, Schedules, Lock Screen unlock times, and Health logs.
- **Theme Studio (`ThemeScreen.kt`, `Theme.kt`, `QuietComponents.kt`, `TodayUsageRing.kt`, `LockScreenActivity.kt`, `PauseOpenActivity.kt`):**
  - Dedicated **Settings → Appearance → Theme** screen with live preview, `System / Light / Dark` mode, **6 full Dark + Light theme presets** (**Electric Lime**, **Neon Violet**, **Solar Ember**, **Ocean Cyan**, **Rose Pulse**, **Pure OLED**), card border style (**Hairline**, **Flat**, **Accent glow**), corner radius (**Compact**, **Standard**, **Soft**), `Material You`, and custom accent swatches — styling rings, charts, cards, and lock screens together.
- **Deep-Check & Live UI Fixes:**
  - Fixed theme badge/button contrast across all 6 Dark + Light presets and custom accent swatches, plus forced readable light typography & chip styling on `PauseOpenActivity`, `LockScreenActivity`, and Onboarding's granted `"Continue"` button.
  - Fixed Back-stack leak from `Health → Review permissions`, added an active `Undo` Snackbar bar and row clicks to `Edit all limits`, synced Backup restore directly into live Compose state & engine caches, fixed `"Offm"` in Pending Changes, aligned `7×24` heatmap axis labels, matched group remaining time in `AppDetailAndLimitSheet`, added active `Focus Now` card to `TodayScreen`, and synced `InstantLockOverlay`, `CountdownOverlayController`, and Home Widget header/status colors with `ThemePreset`.
  - Live-tested on Samsung One UI (`AndroidRuntime:E` 0 crashes): spotted & fixed `StatsScreen` top-bar `Day | Week` pill stretching over the `"Stats"` title and `"1 opens"` pluralization.
- **Verified:** **36/36** unit tests passing (`0` skipped, `0` failed, `0` errors), `lintDebug` (0 errors) & `lintVitalRelease` clean, zero `INTERNET` permission.

---

## [v3.3.1] — 2026-12-29 (Polish, Clarity & Live Bug Fixes · 3.2 MB)
### Fixed / Improved
- **Switch & disabled button visibility (`QuietComponents.kt`, `Theme.kt`, `SettingsScreen.kt`):** Added `LockOutSwitch` + raised dark-mode `outline` contrast (`#5A618A`) so OFF switches and locked-ON disabled switches (`42%` lime track + solid thumb) are unmistakable instead of turning pitch black.
- **Ring center tap (`TodayUsageRing.kt`):** Tapping the center total or empty track opens Screen time breakdown cleanly (tapping center while a slice is highlighted still clears selection first).
- **Real Week apps in Stats (`StatsCalculator.kt`, `StatsScreen.kt`):** `Stats → Week` now ranks this week's actual app totals (`weeklyUsageByPkg`) instead of repeating today's list, removes the duplicate `Weekly report` summary box, and blocks tapping `Always allowed` system apps.
- **Schedules & Breakdown polish (`LockOutEngine.kt`, `FocusAndSchedulesScreen.kt`, `BreakdownScreen.kt`, `HealthScreen.kt`, `EditAllLimitsScreen.kt`, `LimitsScreen.kt`):**
  - Deduplicated identical Schedule clones automatically (`LockOutEngine`), prevented duplicate template inserts, and allowed deleting already-OFF schedules anytime.
  - Removed empty `Monthly trend` / `3-week comparison` / `Heaviest hour` placeholder cards until real data exists, removed false-red `OEM Autostart` warning on Samsung when Battery is already Unrestricted, hid `"Today 0m"` noise on untouched apps, sorted `Edit all limits` by limited apps first, nested `Ask why` under active pause modes, and trimmed robotic wording across Settings, Protection, Limit Sheet, and User Manual.
- **Verified:** **34/34** unit tests passing, `lintVitalRelease` clean, live-verified on Samsung One UI.

---

## [v3.3.0] — 2026-12-29 (Digital Wellbeing Day Breakdown & 1:1 Usage Sync · 3.2 MB)
### Fixed / Added
- **1:1 OS Screen Time & History Sync (`UsageEventReplayer.kt`, `UsageTracker.kt`, `Daos.kt`, `AppPrefs.kt`):**
  - Replaced sticky normal-day `maxOf` DB accumulation with exact Android `UsageEvents` replay (`DailyUsageDao.deleteForDay` + `upsertAll`), keeping `maxOf` fallback strictly for clock-tampered days (`clockTamperedEpochDay`).
  - Added `6h` pre-midnight lookback + strict `[00:00, now]` clipping so sessions spanning midnight (e.g. `23:50 → 00:25`) count only today's minutes without miscounting opens.
  - Closed foreground sessions on `KEYGUARD_SHOWN` (`18`) alongside `SCREEN_NON_INTERACTIVE` / `DEVICE_SHUTDOWN`, and filtered non-app Samsung/One UI overlays (`aodservice`, `cocktailbarservice`, `appsedge`, `biometrics`, `intentresolver`, `permissioncontroller`).
  - Replaced skip-if-exists past backfill with `syncPastDaysWithOsEvents` + `syncPastDaysNow()`, syncing **both** `daily_usage` and `hourly_usage` for the past 7 days so yesterday & the `7×24` heatmap match OS UsageStats.
- **Digital-Wellbeing-style Selected Day Details (`BreakdownScreen.kt`, `MainActivity.kt`):**
  - Tapping any day bar in **Screen time breakdown** opens an inline card with the day's formatted date, total screen time, `"All week"` reset, **Unlocks / Opens / Saved** metric tiles, interactive **24-hour (`0h–23h`) bar chart** with tap readout, day category pills, and the full ranked app list with proportion bars and tap-to-inspect.
- **Verified:** **34/34** unit tests passing, `lintVitalRelease` clean, zero `INTERNET` permission.

---

## [v3.2.0] — 2026-12-29 (Electric Home Screen Widget · 3.2 MB)
### Added / Changed
- **Upgraded Home Screen Widget (`LockOutWidgetProvider.kt`, `WidgetFormatter.kt`, `widget_lockout.xml`, `xml-v31/lockout_widget_info.xml`):**
  - Styled to match LockOut v3 (`#0B0D18` `24dp` rounded card, `1dp` `#23263E` hairline border, `#C6FF3D` accents).
  - Shows **today's total screen time** (tap → opens **Screen time breakdown**), **`● Xd streak`** pill, **`↻` Refresh** button (`goAsync()`), dynamic **Focus Now / Protection alert** line, and up to **3 limited apps** with color-coded **Lime / Amber (<5m) / Red (Locked)** progress bars (`4dp` rounded) + time left.
  - Resizable `4×2`–`3×2` (`minResize 140×90dp`), Android 12+ `previewLayout`, refreshes on boot/time change/rule save/app resume.
- **Verified:** **32/32** unit tests passing (added `WidgetFormatter` test suite), `lintVitalRelease` clean, **`3.2 MB`** APK.

---

## [v3.1.0] — 2026-12-29 (Universal Multi-OEM Android Compatibility · 3.2 MB)
### Added / Changed
- **Cross-OEM background survival & setup (`OemCompatibilityHelper.kt`, `OnboardingScreen.kt`, `HealthScreen.kt`):**
  - Adapted GitHub open-source OEM patterns (`AutoStarter`, *Don't Kill My App*, *Mindful*, *TimeLimit*) for **Samsung, Xiaomi/Redmi/POCO (MIUI/HyperOS), Oppo/Realme (ColorOS), OnePlus (OxygenOS), Vivo/iQOO (FuntouchOS), Huawei/Honor, Asus, Nokia/HMD, and Pixel/AOSP**.
  - Added verified component intents + safe battery fallbacks for OEM Autostart, Battery Saver ("No restrictions"), and MIUI Background Pop-up permission screens, plus Android 13+ `POST_NOTIFICATIONS` onboarding prompt and Health status.
- **Universal allowlist & tamper guard (`NeverLockAllowlist.kt`, `TamperGuardMatcher.kt`, `UsageTracker.kt`):**
  - Dynamically resolves and never locks every phone's default Dialer (`TelecomManager`), Emergency Call, Default Launcher, Default SMS, and Settings app, and excludes active keyboards (`DEFAULT_INPUT_METHOD`) as transient overlays across all brands.
  - Expanded tamper guard to Xiaomi Security Center/Package Installer, ColorOS/Oppo/OnePlus Safecenter/AppDetail, Vivo iQOO Secure/PermissionManager, and Huawei/Honor System Manager.
- **Expanded browsers & MIUI background pop-up lock fallback (`LockOutAccessibilityService.kt`):**
  - Added Xiaomi Mi Browser, Vivo Browser, Oppo/HeyTap Browser, Huawei Browser, Vivaldi, Kiwi, Via, Tor + heuristic URL field detection for newly installed browsers + automatic `GLOBAL_ACTION_HOME` fallback alongside `InstantLockOverlay` (`TYPE_ACCESSIBILITY_OVERLAY`) if an OEM blocks background Activity launch.
- **Verified:** **31/31** unit tests passing, `lintVitalRelease` clean, universal pure-DEX APK (`minSdk 29`, `targetSdk 35`, zero `INTERNET` permission, **`3.2 MB`**).

---

## [v3.0.2] — 2026-12-29 (Instant Lock Overlay, Upgraded Lock Timer & TEMP Dev Mode · 3.1 MB)
### Fixed / Added
- **Zero-flash instant locking (`InstantLockOverlay.kt`, `LockOutEngine.kt`, `LockOutAccessibilityService.kt`, `MonitorForegroundService.kt`, `accessibility_service_config.xml`):**
  - Added synchronous O(1) memory `fastLockCache` (`peekFastLocked`) + pre-warmed `TYPE_ACCESSIBILITY_OVERLAY` shield (`InstantLockOverlay`, zero SQLite query on open), `notificationTimeout="0"`, `FLAG_ACTIVITY_NO_ANIMATION` launch, and `300ms` sub-5s pre-cutoff polling.
- **Upgraded Lock Screen countdown (`LockScreenActivity.kt`, `TimerAnimations.kt`, `LimitEvaluator.kt`):**
  - Initializes exact `HH:MM:SS` on frame 0 (no text flash), ticks Focus Now / Morning Lock / Session Cooldown live every second via `unlockTargetElapsedMs`, adds `"Unlocks at 12:00 AM"` / lock reason caption, smoothly animates the ring arc, and rolls only changed digits in `RollingTimeText`.
- **Temporary 7-tap Developer mode (`SettingsScreen.kt`, `AppPrefs.kt`, `MainActivity.kt`, `TodayScreen.kt`):** tap the `v3.0.2` footer in Settings **7 times** to reveal **Developer (TEMP)** (`Unlock Everything 30m`, `+1 Test Day`, `Reset Clock`, `Hide`) — tracked in `CLEANUP_LIST.md` to strip before final lock-down.
- **Verified:** **30/30** unit tests passing, `lintVitalRelease` clean, **`3.1 MB`** APK.

---

## [v3.0.1] — 2026-12-29 (Clock & Timezone Hardening + Debug Test Tools · 3.1 MB)
### Fixed / Added
- **Air-tight Date & Time protection (`ClockTamperGuard.kt`, `UsageTracker.kt`, `BlockingFeaturesMath.kt`, `MonitorForegroundService.kt`, `LockScreenActivity.kt`, `TodayScreen.kt`, `AppDetailAndLimitSheet.kt`, `HealthScreen.kt`, `MainActivity.kt`):**
  - Replaced raw `System.currentTimeMillis()` / `ZoneId.systemDefault()` in every unlock countdown, `Focus Now`, `Morning Lock`, `UsageTracker`, and `LockScreenActivity` with monotonic **`ClockTamperGuard.currentEpochMillis()`** and **`pinnedZoneId()`**.
  - Added high-water `maxOf` merge + monotonic `elapsedRealtime` delta tracking (`accrueMonotonicDelta`) so setting the phone clock forward/backward or changing timezone **never** shrinks usage to `0m`, freezes counting, or cancels active blocks.
  - Persists detected `spoofOffsetMs` across reboots so changing date forward + rebooting cannot skip to Settings Day.
  - Displays an honest **`Clock or timezone changed`** protected-timer banner on Today and Health.
- **Ring card polish (`TodayUsageRing.kt`):** removed extra `"Tap card for breakdown ›"` clutter line while keeping whole-card tap to Breakdown, and tightened 2-column legend spacing so names fit cleanly.
- **Debug-only test controls (`BuildConfig.DEBUG` only, verified absent in release):** expanded **Settings → Developer** with **`+1 Test Day`**, **`Reset Clock`**, and Settings Day bypass during `Unlock Everything (30m)` for safe testing without changing device clock.
- **Verified:** **29/29** unit tests passing, `lintVitalRelease` clean, **`NO_DEBUG_BYPASS_IN_RELEASE_OK`** on release `classes.dex`, **`3.1 MB`** APK.

---

## [v3.0.0] — 2026-12-28 (Full v3 Upgrade · Real Release Signing · 3.1 MB)
### Added / Changed
- **Phase 1 (`R1–R4`):** Pure `UsageEventReplayer.kt` (midnight clipping, multi-activity merging, stale-app closing); **Room DB v4 → v5 (`MIGRATION_4_5`)** adding `hourly_usage`, `schedules`, `quarantined_apps`, `replacement_tasks`; **13-month (395-day)** daily retention & **30-day** hourly detail retention; safe fallback when Usage Access is off or `queryEvents` returns null (never resets limits); **`HealthScreen.kt`** with live heartbeat, last lock fired, Samsung battery status, and Fix buttons.
- **Phase 2 (`A1–A11`):** Optional **Device Owner** (`DeviceOwnerManager.kt`, `DEVICE_OWNER_GUIDE.md`, `ProtectionScreen.kt`) with pre-setup Samsung warning (accounts, Secure Folder, Dual Messenger, Samsung Pass, Find My Mobile), `setUninstallBlocked`, `setUserControlDisabledPackages` (API 30+), `DISALLOW_SAFE_BOOT`, `DISALLOW_FACTORY_RESET`, `DISALLOW_CONFIG_DATE_TIME`, separate **OFF-by-default** `DISALLOW_DEBUGGING_FEATURES`, safe `Remove Device Owner` button (Settings Day or **Friend Code** hashed with salted SHA-256), real **release signing keystore** (kept outside repo!), strengthened One UI tamper guard, dynamic browser discovery, and honest `Remaining bypasses` section.
- **Phase 3 (`F1–F9`):** **Focus Now** (15–120m, no cancel), **Schedules** (`Class`, `Study`, **`Exam week`** templates), **Morning lock** (45m after first unlock), **Total daily budget**, **Growing pause** (`10s → 20s → 40s → 60s`, **`Close app`** primary button), **Pick-your-time** (`2/5/10m`), **New app quarantine** until Settings Day, **"Do this instead"** tasks on Lock & Pause screens, and optional **Grayscale near limit** (`WRITE_SECURE_SETTINGS` via ADB, crash/exit/reboot colour restore). *`F10` (Reels/Shorts-only blocking) intentionally skipped as fragile/opt-in.*
- **Phase 4 (`D1–D7`):** **`BreakdownScreen.kt`** (tap the Today ring card while slices/legend stay inline): week tabs + daily bars, daily goal half-circle gauge, **7×24 hourly heatmap** (`0 / 1–15 / 15–30 / 30–45 / 45–60m`), top 3 apps + biggest category shift vs 3-week avg (`ApplicationInfo.category` / `"Other"`), monthly trend line (shown only once ≥14 real days exist), weakest hour insight with **`Create schedule`** shortcut, honest empty states.
- **Phase 5 (`U1–U8`):** Offline User manual expanded to **13 guides**, strict layered Back order, zero `INTERNET` permission & NOT `testOnly` verified in merged release manifest.
- **Verified:** **29/29** unit tests passing, `lintVitalRelease` clean, **`3.1 MB`** signed R8 release APK.

---

## [v2.2.0] — 2026-12-28 (Upgraded Today Usage Ring + Optional Auto Reduce · 3.0 MB)
### Changed / Added
- **Upgraded `TodayUsageRing` (`TodayUsageRing.kt` + `TodayUsageRingMath.kt`):**
  - Top 4 apps (`>= 3%`) + **Other** (`#565A7A`), colors `#C6FF3D`, `#3DD6F5`, `#FFB84D`, `#7B6CFF`.
  - Round stroke caps with **cap-compensated `4°` visible gaps** (zero overlap even when thickened on tap), `6°` minimum segment, single app renders full `360°` ring with no gap, zero usage renders empty grey ring.
  - Tap any segment or 2-column legend item to show `[app time, name · XX%]`; tap again (or tap center) to return to total; selected segment thickens (`20dp` vs `14dp`) while others dim.
  - `700ms` sweep-in on open, smooth update transitions, respects system **Reduce motion**.
  - Same-time-of-day comparison chip (`↓` lime / `↑` orange, hidden when no yesterday data).
- **Optional Auto Reduce (`AppPrefs.kt`, `SettingsScreen.kt`, `AppDetailAndLimitSheet.kt`, `MainActivity.kt`):** hidden by default behind **Settings → Limits → Show Auto reduce** (still shown if an app already has Auto Reduce enabled).
- **Clearer midnight unlock message (`AppDetailAndLimitSheet.kt`):** locked ring now reads **`until 12:00 AM`** with a plain-English explanation below it (`"Used X today (over Ym limit) — unlocks at midnight."`).
- **Verified:** **25/25** unit tests passing (added `TodayUsageRingMath` suite), `lintVitalRelease` passed, **`3.0 MB`** R8 release APK.

---

## [v2.1.0] — 2026-12-28 (Full Fix Spec P0 + P1 + P2 Complete · 3.0 MB)
### Fixed / Added
- **P0 (`B01–B03`):** `EffectiveLimitResolver` single source of truth incl. group limits across all screens & widget; early 30s warning starting 30s *before* limit with 1s checks and zero extra grace; full engine + UI loosening enforcement across daily/open/session/cooldown/bedtime/domains/Auto Reduce/group member removal.
- **P1 (`B04–B07`, `L01–L02`, `L04–L05`, Limit Sheet, Animations):** Exact bar-aligned hourly labels; stale 7-day graph race cleared; `OpenCountTracker` (3s merge + ignores transient overlays/in-app activity switches); layered Back navigation; stacked `Step per reduction` chips; `"paused"`/`"not in use"` inside `172dp` ring; generous nav padding; pinned header + footer Save bar; `CompactLimitEditor` with long-press repeat; single-row presets; collapsible Auto Reduce summary; Save dirty-check + discard confirm; 1s ticker paused on `ON_STOP`.
- **P2 (`L03`, `L06`, Home/Stats/Edit All/Manual):** Centered weekday letters; pinned app sheet header; app names/durations/`Other` in ring legend; same-time-of-day yesterday comparison; progress bars vs `Set limit` on Today; **Phone unlocks** rename + **Saved** info dialog + tap-a-bar duration readout; search/sort/usage/`Set limit` in Edit all limits; **Settings > User manual** with all 9 required topics always readable.
- **Verified:** **24/24** unit tests passing, `lintVitalRelease` passed, **`3.0 MB`** R8 release APK.

---

## [v2.0.0] — 2026-12-28 (Pixel-Exact v2.0 Design Overhaul · 2.9 MB!)
### Changed
- **Unified v2.0 palette & surfaces (`Theme.kt`, `QuietComponents.kt`):** deep AMOLED obsidian (`#07080F`), slate cards (`#121423`) with `1dp` hairline borders (`#23263E`), electric lime (`#C6FF3D`), indigo (`#7A6BFF`), amber (`#FFB84D`), coral (`#FF5C72`), cyan (`#3DD6F5`).
- **Floating rounded-pill bottom bar (`MainActivity.kt`):** bordered pill container with soft active lime glow across **Today**, **Limits**, and **Stats**.
- **Today (`TodayScreen.kt`):** streak badge pill (`● Xd streak`), hero Bento card with rounded-gap segmented ring, centered dot legend, delta pill (`↓ ... vs yesterday`), uppercase `LIMITED APPS` cards with live tabular `HH:MM:SS left` + slim glowing bars, `MOST USED` bordered rows.
- **Limits (`LimitsScreen.kt`, `EditAllLimitsScreen.kt`):** `Locked · Sun` pill + `Edit all` indigo link, rounded search pill, `Apps | Groups` segmented pill, bordered app & group cards with right-side `15m` / `30m` / `Off` pill badges.
- **Stats (`StatsScreen.kt`):** `Day | Week` segmented pill in header, hero Bento card with **vertical indigo-to-lime gradient bars** (`0–23h` & 7-day), 3 equal bordered metric tiles, ranked app cards with **horizontal lime-to-indigo gradient bars**.
- **Lock & Pause screens (`LockScreenActivity.kt`, `PauseOpenActivity.kt`):** obsidian-to-indigo vertical gradient (`#0A0B18 → #181448 → #2C2178`), white-framed rounded app icon, glowing lime draining ring wrapping outlined geometric padlock, bold tabular `HH:MM:SS` countdown, lime **Close app** pill.
- **Settings, Help & Onboarding (`SettingsScreen.kt`, `HelpScreen.kt`, `OnboardingScreen.kt`):** hairline-bordered `v2Card` surfaces, rounded icon halo card, refreshed lime swatch (`#C6FF3D`).
- **Verified:** **20/20** unit tests, `lintVitalRelease` passed, **`2.9 MB`** R8 release APK installed & launched live on Samsung (`Step 1 of 7`, zero `AndroidRuntime` crashes).

---

## [v1.0.1] — 2026-12-28 (Live-Test Bug Fixes)
### Fixed (found during live Samsung on-device testing)
- **Today `"Most used"`:** never-lock apps like `Call` no longer show a **Set limit** button — they display **Always allowed** instead (`TodayScreen.kt`).
- **Today ring spacing:** bumped ring to `152dp` / `16dp` stroke and hero time to `23sp` single-line so `3h 34m` breathes cleanly inside the ring.
- **Theme accent consistency:** `secondary`, `secondaryContainer`, and `onSecondaryContainer` now follow the selected accent swatch in dark mode instead of hardcoding Violet + Lime (`Theme.kt`).
- **Limits instant load:** cached installed apps across tab switches with a first-load spinner — eliminates the blank-screen flash when switching to **Limits** (`LimitsScreen.kt`).
- **Compact top bars:** switched **Limits** and **Stats** from `LargeTopAppBar` to compact `TopAppBar` to match **Today** and cut wasted header height.

---

## [v1.0.0] — 2026-12-28 (Clean Release · 2.9 MB!)
### Changed / Removed
- **Replaced `material-icons-extended`** with `material-icons-core` + 11 tiny inline vectors (`LockOutIcons.kt`).
- **Enabled R8 + resource shrinking (`isShrinkResources = true`)** and baseline profile compilation:
  - Debug APK: `56 MB` → **`24 MB`** (-57%)
  - Release APK: **`2.9 MB`** (**-95%**)
- **Removed dead code:** deleted `AutoLimitCalculator.kt`, unused `runAutoLimits()`, and its obsolete test.
- **Removed temporary helper:** deleted `Remove app now (TEMP)` button and `tempForceRemoveApp()` / `removePackageFromAllGroups()`.
- **Unit tests:** **20/20** passing (`0` failed); `lintVitalRelease` passed.
- **Kept debug-only:** `Unlock Everything (30m)` remains gated behind `BuildConfig.DEBUG` (compiled out of release).

---

## [v0.5.0] — 2026-12-28 (Phase 3: Settings Redesign & Offline Help Manual)
### Added / Changed
- **Categorized Settings redesign (`SettingsScreen.kt`):** grouped into clean Electric rounded cards (**Look**, **Limits**, **Focus**, **Bedtime**, **Backup**, **Permissions**, **Help**, plus debug-only **Developer**), tighter spacing, `≥48dp` touch targets, and one short line explaining every option.
- **Offline Help Manual (`HelpManual.kt` + `HelpScreen.kt`):** covers every screen, setting, rule, and security limit with category filter chips and multi-word instant search.
- **Quick jump & Back support:** **Limits** card jumps straight to the Limits tab; phone Back closes Help → Settings → Today → exit.
- **Unit tests:** **21/21** passing in `LockOutUnitTests` (added `HelpManual` category & search suite).

---

## [v0.4.0] — 2026-12-28 (Phase 2: Live Timers + Security Hardening)
### Added
- **Live timers** (`LiveTimerMath.kt`): ticking `HH:MM:SS` remaining/unlock countdowns across Today cards, App Sheet, and Lock Screen. Timers advance **only while the target app is active** and pause when not in use.
- **Draining countdown ring** on App Detail Sheet and Lock Screen (wrapping the snapping padlock animation).
- **Debug unlock timer** (debug builds only): live `MM:SS` countdown with **Stop** button on Today and Settings.
- **Temporary testing option** (debug builds only): **Remove app now (TEMP)** button in the app sheet (deletes rule, pending change, and group memberships while preserving usage history). Logged in `CLEANUP_LIST.md`.
- **Unit tests:** 20/20 passing in `LockOutUnitTests` (added `TamperGuardMatcher` and `LiveTimerMath` suites).
- **Repository & CI:** GitHub Actions workflow (`android-ci.yml`), `SECURITY.md`, `CHANGELOG.md`, hero banner, UI design preview, and exact vector icon (`docs/assets/lockout-icon.svg`).

### Security
- **Back-proof & `FLAG_SECURE` lock screen:** Back press keeps the lock screen visible; screenshots and Recents previews are blocked.
- **Instant Recents/Edge Panel relock:** clears cached foreground package on lock so reopening a locked app skips any accidental 30s countdown loophole.
- **Synchronous tamper guard (`TamperGuardMatcher.kt`):** immediately fires Back + Home on dangerous Settings, Package Installer, Permission Controller, and Samsung Device Care screens (force stop, clear data/storage, uninstall, deactivate/disable, archive, sleep, permission revoke). Checks `event.text` + visible nodes; `notificationTimeout` lowered to `50ms`.
- **Fixed `"Unrestricted"` false positive:** switched `"restricted"` match to word-boundary regex so opening LockOut's battery screen to allow Unrestricted isn't blocked.
- **Expanded browser domain blocking:** added Edge, Opera, and DuckDuckGo alongside Chrome, Brave, Samsung Internet, and Firefox.

---

## [v0.3.0] — 2026-12-27 (Local commit `cad5f70` · Phase 1 Fixes & Upgrades)
### Added / Fixed
- Phone Back button navigation (`BackHandler`) — closes sheet/subscreen, returns to Today, exits only from Today.
- Removed global 20% Auto limits UI/rollover; kept per-app/group **Auto Reduce** with `1m`/`5m`/`10m` step picker, Daily/Weekly schedule, minimum floor, single-step midnight apply, day-before alert, and limit history graph.
- **Delete group** (Settings Day only, queued for tomorrow) and **Pending changes** viewer dialog.
- Real **Time Saved** calculation vs 7-day baseline and automatic `withinLimits` streak tracking.
- Room database v4 with non-destructive migrations (`MIGRATION_1_2`, `MIGRATION_2_3`, `MIGRATION_3_4`).
- `ClockTamperGuard` pinned timezone, post-reboot `DailyPassEntity` guard, `AppIconCache` (80-item LRU), throttled `MonitorForegroundService`, and full JSON backup validation.

---

## [v0.2.0] — 2026-12-27 (Local commit `e2728a3` · Electric UI & Icon)
### Added / Changed
- **Electric theme** (`#0A0B14` / `#15172A` / `#C8FF4D` / `#4B3BD1`) with bundled offline **Space Grotesk** font.
- Circular drag dial with haptic ticks, `-5`/`+5` buttons, tap-to-type input, and quick presets.
- Adaptive + monochrome launcher icon from `ic_launcher_foreground.xml`.
- Pause before opening, Ask why tracker, and Protection check warning banner.
- Draining ring, 30s pulsing countdown overlay, and violet snapping-padlock lock screen.

---

## [v0.1.0] — 2026-12-27 (Local commit `57aaaf8` · Core Foundation)
### Added
- Initial Android project (Kotlin + Jetpack Compose + Material 3 + Room).
- Usage tracking (`UsageStatsManager`), Accessibility monitoring, Notification hiding, Device Admin receiver, Boot/Package receiver, Home screen widget.
- Guided onboarding, Settings Day weekly lock, per-app & group limits, bedtime block, 15-minute pass, stats, and JSON backup/restore.

---

## Notes
- `autoLimitCutPercent` remains in `AppPrefs.kt` / `BackupManager.kt` solely for backward compatibility with older JSON backups.
