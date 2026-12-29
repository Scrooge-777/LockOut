# LockOut Cleanup Status (completed for v1.0.0)

## Temporary Testing Helpers (to remove before final lock-down)
- [ ] `tempDevMenuUnlocked` (`KEY_TEMP_DEV_MENU`) in `AppPrefs.kt`
- [ ] 7-tap version unlock & temporary Developer card path in `SettingsScreen.kt`
- [ ] `prefs.tempDevMenuUnlocked` allowance inside `LockOutEngine.kt`, `ClockTamperGuard.kt`, and `MainActivity.kt` (restore strict `BuildConfig.DEBUG`-only gate for rule `A7`)

## Done in v1.0.0
- [x] Deleted `app/src/main/java/com/lockout/app/domain/AutoLimitCalculator.kt`
- [x] Removed unused `runAutoLimits(...)` in `LockOutEngine.kt`
- [x] Removed obsolete `autoLimitCalculatorComputesCutAndDetectsIncrease` test
- [x] Removed temporary `Remove app now (TEMP)` button & helpers (`tempForceRemoveApp`, `removePackageFromAllGroups`, `onTempRemove`)
- [x] Replaced `material-icons-extended` with `material-icons-core` + 11 inline vectors (`LockOutIcons.kt`) — debug APK dropped from **56 MB → 24 MB**, release APK is **2.9 MB**
- [x] Enabled R8 + `isShrinkResources = true` in release build

## Intentionally Kept
- `autoLimitCutPercent` in `AppPrefs.kt` / `BackupManager.kt` (backward compatibility for old JSON backups)
- `Unlock Everything (30m)` flow (strictly gated behind `BuildConfig.DEBUG`, compiled out of release builds)
- `/workspace/project-android/` and `/workspace/.andcode-attachments/` (outside this repo, untouched)
