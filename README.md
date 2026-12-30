<div align="center">

<img src="docs/assets/banner.svg" alt="LockOut Hero Banner" width="100%" />

<br />

<img src="docs/assets/lockout-icon.svg" alt="LockOut Icon" width="76" />

# LockOut

**Strict, offline Android app locker with live timers, Auto Reduce, and anti-bypass protection.**  
Built with Kotlin, Jetpack Compose & Material 3 for personal sideloaded use on Samsung phones — no Play Store, no backend, no accounts, zero telemetry.

[![Version](https://img.shields.io/badge/version-v3.4.2-C6FF3D?style=for-the-badge&labelColor=121423)](CHANGELOG.md)
[![APK Size](https://img.shields.io/badge/release%20APK-3.2%20MB-7CE7B2?style=for-the-badge&labelColor=121423)](../../releases/tag/v3.4.2)
[![Tests](https://img.shields.io/badge/unit%20tests-39%2F39%20passing-7CE7B2?style=for-the-badge&labelColor=121423)](#testing--ci)
[![Android](https://img.shields.io/badge/Android-10%2B%20(API%2029%E2%80%9335)-4DD8FF?style=for-the-badge&labelColor=15172A)](#tech-stack)
[![Offline](https://img.shields.io/badge/privacy-100%25%20offline-8B7CFF?style=for-the-badge&labelColor=15172A)](SECURITY.md)

[Features](#features) · [Preview](#design-preview) · [Versions](#version-history) · [Security](#anti-bypass--security) · [Architecture](#architecture) · [Build](#build--install)

</div>

---

## Design Preview

<p align="center">
  <img src="docs/assets/v2-design.jpg" alt="LockOut v2.0 Design Sheet" width="100%" />
  <br />
  <sub><em>Approved LockOut v2.0 Design Sheet implemented across Today, Limits, Stats, Locked, Settings, Help, Pause, and Onboarding.</em></sub>
</p>

---

## Features

| Category | What LockOut Does |
| --- | --- |
| **Daily & Group Limits** | Per-app daily time limits, shared group limits (Social, Video, Games), daily open limits, per-sitting limits + cooldowns, and overnight bedtime blocks |
| **Live Timers (Phase 2)** | Ticking `HH:MM:SS` remaining & unlock countdowns on Today cards, smooth draining ring on App Sheet & Lock Screen, pauses automatically when an app isn't active |
| **Auto Reduce** | Per-app/group gradual step-down (`1m`/`5m`/`10m` step, Daily or Weekly, configurable minimum floor, midnight single-step apply, day-before reminder, limit history graph) |
| **Locking & Blocking** | 30s countdown overlay, full-screen `FLAG_SECURE` Back-proof lock screen, 1×15-min pass (disabled during bedtime), notification hiding, split-screen / Pop-up View / PiP detection |
| **Website Blocking** | Reads browser address bars for Chrome, Brave, Samsung Internet, Firefox, Edge, Opera, and DuckDuckGo with editable per-app domain lists |
| **Anti-Bypass** | Weekly **Settings Day** (looser limits queue for tomorrow), Device Admin uninstall guard, synchronous Accessibility tamper guard, clock & timezone tamper resistance |
| **Focus & Insights** | Pause before opening (breathing screen), Ask why tracker, 7-day charts, hourly day chart, **Time Saved** vs 7-day baseline, automatic streaks, home widget, JSON backup/restore |
| **Settings & Help (Phase 3)** | Categorized cards (**Look, Limits, Focus, Bedtime, Backup, Permissions, Help**) with one-line explanations + searchable offline Help manual |
| **Offline Electric Theme** | Bundled **Space Grotesk** font, `#0A0B14` / `#15172A` / `#C8FF4D` / `#4B3BD1` palette, haptic drag dial, Material You & light/dark/system modes |

> **Never blocked:** Phone, Messages, WhatsApp, payment apps, emergency calls, default launcher, and general Settings screens.

---

## Version History

Every milestone is preserved as a clean **Git tag** and documented in [CHANGELOG.md](CHANGELOG.md).

| Tag | Phase | Highlights |
| --- | --- | --- |
| [`v3.4.2`](../../releases/tag/v3.4.2) | **Settings Deduplication & Focus Consolidation (3.2 MB)** | Removed redundant `Review permissions` row & `Settings day -> Manage` button, unified **Focus & extra rules**, **Pause before opening**, **Growing pause**, **Pick-your-time**, and **Ask why** in **Settings → Focus**, moved **Protection check on Today** into **Protection & health**, added setup walkthrough link inside Health, **39/39** tests |
| [`v3.4.1`](../../releases/tag/v3.4.1) | **Deep Scan Reliability & Anti-Bypass (3.2 MB)** | Fixed post-reboot `elapsedRealtime` overflow in Focus Now / Morning Lock / Debug Unlock, blocked One UI & Pixel Launcher `"Uninstall LockOut?"` confirmation dialogs, scanned split-screen/Pop-up View browser windows, enforced Settings Day across Focus/Schedules/Budget/Quarantine in `LockOutEngine`, unified group-only rules, Backup pending-queue cleanup & new-app deep links, **39/39** tests |
| [`v3.4.0`](../../releases/tag/v3.4.0) | **Digital Wellbeing Sync, 12h/24h & Theme Studio (3.2 MB)** | Fixed `KEYGUARD_SHOWN (17)` vs `KEYGUARD_HIDDEN (18)` + multi-activity `className` tracking to match Digital Wellbeing, added `12h / 24h` clock option across all screens, built **Theme Studio** with 6 full Dark+Light presets, card border/corner styles & live preview, **36/36** tests |
| [`v3.3.1`](../../releases/tag/v3.3.1) | **Polish, Clarity & UI Fixes (3.2 MB)** | `LockOutSwitch` contrast fix (clear ON/OFF/locked states), ring center tap opens Breakdown, real Week apps in Stats, auto-deduped Schedules, hidden empty placeholders & false Samsung Autostart alert, concise plain-English copy, **34/34** tests |
| [`v3.3.0`](../../releases/tag/v3.3.0) | **Day Breakdown & 1:1 Usage Sync (3.2 MB)** | Exact OS `UsageEvents` sync (6h cross-midnight lookback, `KEYGUARD_SHOWN` stop, Samsung overlay filter, past-7d daily+hourly sync), clickable day bar details in Breakdown (Unlocks/Opens/Saved, 24h chart, categories, full app list), **34/34** tests |
| [`v3.2.0`](../../releases/tag/v3.2.0) | **Electric Home Widget (3.2 MB)** | Resizable v3 widget (`#0B0D18`, `#23263E` border), today total (tap → Breakdown), `Xd streak` pill, `↻` refresh, Focus/alert line, 3 color-coded Lime/Amber/Red app progress bars, **32/32** tests |
| [`v3.1.0`](../../releases/tag/v3.1.0) | **All-Phone OEM Edition (3.2 MB)** | Xiaomi/MIUI/HyperOS, Oppo/Realme, OnePlus, Vivo, Huawei, Samsung & AOSP Autostart/Pop-up/Battery guides, cross-OEM Tamper Guard & dynamic Dialer/Launcher/IME allowlists, 18+ browsers + heuristic URL bar, **31/31** tests |
| [`v3.0.2`](../../releases/tag/v3.0.2) | **Instant Lock & Countdown (3.1 MB)** | Zero-flash `TYPE_ACCESSIBILITY_OVERLAY` shield + O(1) lock cache, frame-0 `HH:MM:SS` Lock Screen timer + Focus/Cooldown countdowns, TEMP 7-tap Developer tester (in `CLEANUP_LIST.md`), **30/30** tests |
| [`v3.0.1`](../../releases/tag/v3.0.1) | **Clock & Timezone Fix (3.1 MB)** | Air-tight monotonic timers & usage tracking across manual Date/Time/timezone changes & reboots, cleaner `TodayUsageRing` legend, debug-only `+1 Test Day`/`Reset Clock`, **29/29** tests |
| [`v3.0.0`](../../releases/tag/v3.0.0) | **Full v3 Upgrade (3.1 MB)** | Room v5 (`hourly_usage`, 13-mo totals), Health screen, optional **Device Owner** + Friend Code + real release key, Focus Now, Schedules (`Exam week`), Morning lock, Budget, Growing Pause, Pick-your-time, Quarantine, Tasks, Grayscale, **Breakdown page** (7×24 heatmap), **29/29** tests |
| [`v2.2.0`](../../releases/tag/v2.2.0) | **Today Ring & Clarity (3.0 MB)** | Interactive `TodayUsageRing` (cap-safe `4°` round gaps, 2-col legend, tap inspect, 700ms sweep), Auto Reduce hidden behind Settings toggle, clear `"until 12:00 AM"` text, **25/25** tests |
| [`v2.1.0`](../../releases/tag/v2.1.0) | **Full Fix Spec (P0–P2 · 3.0 MB)** | `EffectiveLimitResolver`, early 30s warning, full engine/UI loosening lock, `OpenCountTracker`, bar-aligned labels + tap readout, same-time yesterday diff, compact limit editor w/ repeat, 9-topic User manual, **24/24** tests |
| [`v2.0.0`](../../releases/tag/v2.0.0) | **v2.0 Design Overhaul (2.9 MB)** | Exact v2.0 AMOLED obsidian/hairline UI across all screens, floating pill nav, gradient Stats bars, obsidian-to-indigo Lock/Pause screens, **20/20** tests |
| [`v1.0.1`](../../releases/tag/v1.0.1) | **Live-Test Bug Fixes** | Always-allowed Phone row on Today, ring breathing room, consistent accent roles, cached Limits list + spinner, compact top bars, **20/20** tests |
| [`v1.0.0`](../../releases/tag/v1.0.0) | **Clean R8 Release (2.9 MB!)** | Removed dead code & TEMP button, replaced `material-icons-extended` with 11 inline vectors, R8 + `isShrinkResources`, **95% smaller APK**, **20/20** tests |
| [`v0.5.0`](../../releases/tag/v0.5.0) | **Phase 3: Settings & Help Manual** | Categorized Settings cards (7 sections), one-line descriptions, searchable offline Help manual, **21/21** tests |
| [`v0.4.0`](../../releases/tag/v0.4.0) | **Phase 2: Live Timers + Security** | Ticking `HH:MM:SS` timers, draining ring, debug timer + Stop, `FLAG_SECURE` + Back-proof lock screen, hardened `TamperGuardMatcher`, TEMP remove option, CI & docs, **20/20** tests |
| [`v0.3.0`](../../releases/tag/v0.3.0) | **Phase 1: Fixes & Upgrades** | Back navigation, per-app Auto Reduce, delete group + pending viewer, Time Saved & streaks, Room v4 non-destructive migrations, LRU icon cache |
| [`v0.2.0`](../../releases/tag/v0.2.0) | **Electric UI & Icon** | Electric theme + bundled Space Grotesk, circular drag dial, padlock snap animation, Pause before opening, Ask why, adaptive/monochrome icon |
| [`v0.1.0`](../../releases/tag/v0.1.0) | **Core Foundation** | Initial Compose app, UsageStats, Accessibility, Notification hiding, Device Admin, onboarding, Settings Day, limits, stats, widget, backup |

---

## Architecture

```mermaid
flowchart TD
    UI["Jetpack Compose UI (Today · Limits · Stats · Settings)"] --> Engine["LockOutEngine"]
    UI --> LiveMath["LiveTimerMath (HH:MM:SS · pause when idle)"]
    Engine --> DB[("Room DB v5 (lockout.db)")]
    Engine --> Clock["ClockTamperGuard (elapsedRealtime)"]
    Engine --> Policy["SettingsDayPolicy & AutoReduceEngine"]
    Monitor["MonitorForegroundService (1s loop, throttled)"] --> Engine
    Monitor --> Overlay["CountdownOverlayController (30s)"]
    A11y["LockOutAccessibilityService (50ms)"] --> Tamper["TamperGuardMatcher (sync BACK+HOME)"]
    A11y --> Engine
    A11y --> Browser["Browser URL Bar Blocking (7 browsers)"]
    Notif["LockOutNotificationListenerService"] --> Engine
    Monitor --> Lock["LockScreenActivity (FLAG_SECURE · Back blocked)"]
    A11y --> Lock
```

---

## Anti-Bypass & Security

See [SECURITY.md](SECURITY.md) for the full threat model and honest Android/Samsung OS limits.

- **Blocked tamper screens:** Force stop, Clear data/storage, Uninstall (Samsung/Google/AOSP Package Installer), Device Admin deactivate, Accessibility turn-off, Usage/Overlay/Notification revoke, Archive app, and Samsung Device Care deep-sleep.
- **Word-boundary fix:** `"unrestricted"` battery mode is allowed while standalone `"restricted"` is blocked.
- **Unclosable without Device Owner / root:** Safe Mode, ADB `force-stop`/`uninstall`, factory reset, Samsung Secure Folder (Knox user `150+`), and Dual Messenger (user `95`).
- **Debug isolation:** `Unlock Everything (30m)` is strictly gated behind `BuildConfig.DEBUG` (compiled out of release builds).

---

## Tech Stack

- **Language & UI:** Kotlin, Jetpack Compose, Material 3, Space Grotesk (offline `.ttf`)
- **Persistence:** Room v4 (non-destructive migrations `1→2→3→4`), SharedPreferences (`AppPrefs`)
- **Android APIs:** `UsageStatsManager`, `AccessibilityService`, `NotificationListenerService`, `DeviceAdminReceiver`, `WorkManager`, `AppWidgetProvider`, `SYSTEM_ALERT_WINDOW`
- **Targets:** `minSdk = 29` (Android 10) · `compileSdk = 35` · `targetSdk = 35`

---

## Build & Install

Requires **JDK 17**, **Android SDK 35**, and **Gradle 8.9** (or Android Studio). Create a `local.properties` file pointing to your SDK:

```properties
sdk.dir=/path/to/android-sdk
```

Run tests and build the debug APK:

```bash
gradle testDebugUnitTest assembleDebug --no-daemon
```

APK output: `app/build/outputs/apk/debug/app-debug.apk` (also attached on [GitHub Releases](../../releases)).

---

## Testing & CI

- **Unit tests:** `24/24` passing in [LockOutUnitTests.kt](app/src/test/java/com/lockout/app/LockOutUnitTests.kt) (limits, bedtime, passes, reboot elapsed guard, Settings Day, clock tamper, domains, Auto Reduce, Time Saved/streaks, `TamperGuardMatcher`, `LiveTimerMath`, `HelpManual`, `EffectiveLimitResolver`, `OpenCountTracker`).
- **CI:** [.github/workflows/android-ci.yml](.github/workflows/android-ci.yml) runs tests and builds the debug APK on every push and `v*` tag.
- **On-device testing:** Sideloaded manually via Samsung My Files (not auto-tested via ADB).

---

## Roadmap & Cleanup

- **Final Release (`v1.0.0`):** Execute [CLEANUP_LIST.md](CLEANUP_LIST.md) (remove dead global Auto limits code, TEMP button, replace `material-icons-extended` where only **17 icons** are used), enable R8 resource shrinking, add real phone screenshots.
