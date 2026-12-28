# LockOut Temporary Remove List (do after all work is done)

Nothing here has been deleted yet. Review before removing.

## 1. Dead code (old global 20% Auto limits)
- `app/src/main/java/com/lockout/app/domain/AutoLimitCalculator.kt`
- Unused `runAutoLimits(...)` method in `app/src/main/java/com/lockout/app/domain/LockOutEngine.kt` (around line 262)
- `autoLimitCutPercent` in `app/src/main/java/com/lockout/app/data/prefs/AppPrefs.kt` (line 63) and its export/import lines in `app/src/main/java/com/lockout/app/domain/BackupManager.kt` (lines 29, 141) *(keep if old backup compatibility matters)*
- `autoLimitCalculatorComputesCutAndDetectsIncrease` test in `app/src/test/java/com/lockout/app/LockOutUnitTests.kt`

## 2. Debug / test-only leftovers (optional for final release)
- **TEMP `"Remove app now (TEMP)"` button** (already gated behind `BuildConfig.DEBUG`):
  - `removePackageFromAllGroups(pkg)` in `app/src/main/java/com/lockout/app/data/db/Daos.kt` *(check if anything else uses it first)*
  - `tempForceRemoveApp(packageName)` in `app/src/main/java/com/lockout/app/domain/LockOutEngine.kt`
  - `isInGroup` / `onTempRemove` button in `app/src/main/java/com/lockout/app/ui/components/AppDetailAndLimitSheet.kt`
  - `onTempRemove` wiring in `app/src/main/java/com/lockout/app/MainActivity.kt`
- `Unlock Everything (30m)` flow (already gated behind `BuildConfig.DEBUG`):
  - `debugUnlockAllUntilElapsedMs` in `AppPrefs.kt` & `BootAndPackageReceiver.kt`
  - `isDebugUnlockedNow()` / `enableDebugUnlock()` / `disableDebugUnlock()` in `LockOutEngine.kt`
  - `debugUnlocked` flags/UI in `LimitEvaluator.kt`, `MainActivity.kt`, `TodayScreen.kt`, `SettingsScreen.kt`
- Debug APKs after final release APK is installed:
  - `/sdcard/Download/LockOut-debug.apk` (56 MB)
  - `/workspace/LockOut/app/build/outputs/apk/debug/app-debug.apk` (56 MB)

## 3. Size bloat
- `androidx.material.icons.extended` in `app/build.gradle.kts` / `gradle/libs.versions.toml` — only **17 icons** are used; replace them with vector drawables or core icons to cut most of the 52 MB debug `classes.dex`

## 4. Repo & workspace clutter
- **2,124 tracked build/cache files** under `.gradle/` and `app/build/` in git (from early commit `57aaaf8`) — untrack with `git rm -r --cached .gradle app/build`
- `/workspace/project-android/LockOut` (check contents first; looks like a stray partial folder)
- `/workspace/.andcode-attachments/` (~947 KB of old screenshots/images)
