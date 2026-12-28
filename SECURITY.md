# Security & Anti-Bypass Model

LockOut is designed as a **strict, fully offline personal app locker** for a sideloaded Samsung device.

## Defense Layers

| Layer | Component | What It Protects |
| --- | --- | --- |
| **Tamper Guard** | `LockOutAccessibilityService` + `TamperGuardMatcher` | Synchronously fires `BACK` + `HOME` on Force Stop, Clear Data/Storage, Uninstall, Device Admin deactivate, Accessibility turn-off, Usage/Overlay/Notification revoke, Archive, and Samsung Device Care deep-sleep screens targeting LockOut |
| **Uninstall Guard** | `LockOutDeviceAdminReceiver` | Blocks direct uninstall until Device Admin is deactivated |
| **Lock Screen** | `LockScreenActivity` | `FLAG_SECURE` (no screenshot/Recents preview), Back button blocked, clears cached foreground package on lock so Recents/Edge Panel reopen triggers instant relock |
| **Clock Resistance** | `ClockTamperGuard` | Uses monotonic `SystemClock.elapsedRealtime()` + pinned timezone so moving the clock forward/backward or changing time zone cannot reset limits or passes |
| **Settings Day** | `SettingsDayPolicy` | Loosening/removing limits, lowering cooldowns, removing domains, deleting groups, or restoring backups is only allowed on the chosen Settings Day and takes effect the next day |
| **Multi-Window & Browser** | `LockOutAccessibilityService` | Scans interactive windows for split-screen, Samsung Pop-up View, and PiP; reads URL bars in Chrome, Brave, Samsung Internet, Firefox, Edge, Opera, and DuckDuckGo |
| **Notification Hiding** | `LockOutNotificationListenerService` | Cancels existing and incoming notifications from locked apps until unlock |
| **Safety Allowlist** | `NeverLockAllowlist` | Never blocks Phone, Messages, WhatsApp, payment apps, emergency calls, default launcher, or general Settings pages |
| **Debug Isolation** | `BuildConfig.DEBUG` | `Unlock Everything (30m)` and `Remove app now (TEMP)` are compiled out of release builds |

## Honest OS-Level Limits (Sideloaded, Non-Root)

Without **Device Owner (DPC)** provisioning via ADB or root access, Android itself prevents third-party apps from blocking:

- **Safe Mode** boot (disables third-party Accessibility services)
- **ADB** `force-stop` / `uninstall` / `pm disable-user`
- **Factory reset**
- **Samsung Secure Folder** (Knox user `150+`) and **Dual Messenger** (secondary user `95`) — isolated from main-profile Accessibility, UsageStats, and NotificationListener APIs

## Safe Testing Note
Because the tamper guard actively blocks LockOut's disable/revoke screens once onboarding is completed, **debug builds** include **Unlock Everything (30m)** (with ticking countdown and Stop button) so you can safely adjust permissions while testing.
