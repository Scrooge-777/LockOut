# LockOut Device Owner Setup Guide (Optional — Samsung One UI)

> **Warning:** Device Owner is the strongest Android anti-bypass lock available. Read every step before running the ADB command. **You do NOT need a factory reset**, but you must temporarily remove accounts.

## 1. Back Up Your Signing Key FIRST (`A6`)
While LockOut is Device Owner, Android only lets you update LockOut with the **exact same release signing key**.
- Keep a safe offline backup of `lockout-release.jks` and `signing.properties` (USB drive or password manager).
- **If you lose this key, you cannot install updates to LockOut while Device Owner is active.**

## 2. What Can Be Affected on Samsung One UI (`A2`)
Before Android allows `dpm set-device-owner`, it usually requires **no active Google/Samsung/work accounts** on the phone:
- Temporarily remove accounts in **Settings → Accounts and backup → Manage accounts**.
- **Possible Samsung impacts:** **Secure Folder**, **Dual Messenger**, **Samsung Pass**, and **Find My Mobile** may pause or refuse to run while Device Owner is set (Samsung Knox treats Device Owner devices as managed).
- **How to restore accounts:** Right after `dpm set-device-owner` succeeds, sign back into your Google and Samsung accounts normally. Most app data stays intact, though Samsung Cloud/Pass/Secure Folder should be backed up before starting.

## 3. One-Time Setup Command (`A1`)
1. Export your LockOut backup first (**Settings → Backup → Export**).
2. Install the **signed release APK** (`com.lockout.app` — never `testOnly`).
3. Temporarily remove accounts from **Settings → Accounts and backup → Manage accounts**.
4. Connect to ADB (PC USB or Wireless Debugging) and run:
   ```bash
   adb shell dpm set-device-owner com.lockout.app/.service.LockOutDeviceAdminReceiver
   ```
5. Re-add your Google and Samsung accounts.
6. Open **LockOut → Settings → Protection (Device Owner)** and:
   - First **test `Remove Device Owner` on Settings Day** (confirms escape hatch works!).
   - Then tap **Enable strict locks** (`setUninstallBlocked`, `setUserControlDisabledPackages`, `DISALLOW_SAFE_BOOT`, `DISALLOW_FACTORY_RESET` in Settings, `DISALLOW_CONFIG_DATE_TIME`).
   - Leave **Block USB / Wireless Debugging** (`DISALLOW_DEBUGGING_FEATURES`) **OFF** unless you are sure you want ADB locked until Settings Day.

## 4. Safe Removal (`A5`)
Open **LockOut → Settings → Protection** on **Settings Day** (or enter your **Friend Code** if configured) and tap **Remove Device Owner**. LockOut clears every user restriction *before* calling `clearDeviceOwnerApp()`.

## 5. Remaining Bypasses (`A11`)
Even with Device Owner enabled, these cannot be stopped by any app:
- Hardware **recovery-mode factory reset** (volume + power buttons)
- **ADB commands** if `DISALLOW_DEBUGGING_FEATURES` is left OFF
- **Secure Folder / isolated Knox profiles** if already created before LockOut
- OS-level bugs or flashing firmware via Odin/PC
