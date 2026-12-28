# LockOut — Future Ideas & Backlog

## 1. Screen Time Breakdown Page (from Today ring card)
- **Trigger:** Tapping the **TodayUsageRing** card (empty area / header / "View details" action) opens a dedicated breakdown page.
- **Keep current behavior:** Tapping an individual ring slice or legend item still previews that app right inside the ring.
- **Ideas for the page:**
  - Full app list ranked by today's time, with % share and limit status.
  - Category / group breakdown (Social, Video, Games, Other).
  - Quick comparison vs yesterday & 7-day average.

## 2. Strict Uninstall & Device Admin Protection
- **Problem:** User was able to turn off Device Admin / uninstall LockOut from Samsung Settings.
- **Check first (existing guard):** Inspect exact Samsung One UI text on the **Device Admin deactivate** dialog and **LockOut App Info** screen against `TamperGuardMatcher.kt` + `LockOutAccessibilityService.kt`.
- **Possible strict upgrades (pick later):**
  1. **Tighter Samsung tamper guard:** match exact One UI class names / node IDs, not only keywords, and block `Deactivate and uninstall` flows.
  2. **Settings Day / 24h cooldown:** only allow unlocking uninstall/admin removal on Settings Day (or after a non-skippable waiting timer).
  3. **Hard lock (Device Owner via ADB):** OS-level block on uninstall, Clear data, and Force stop. *Warning:* difficult to undo (requires ADB or factory reset) and can affect Samsung features.
  4. **Friend / offline unlock code (optional):** require a separate code kept outside the app to disable protection.

## 3. Samsung Digital Wellbeing Analysis (`com.samsung.android.forest`)
*Captured live on device (read-only) before the invisible display stopped responding during scroll on Weekly report.*

### A. Home Screen (observed live — 2-column grid layout)
Top bar:
- Title: **Digital Wellbeing**
- **Chart icon** (top right) → opens **Weekly report** *(verified live)*
- **3-dots menu** (top right) → *(not tapped yet — display stalled before tap)*

Cards & interactive controls:
1. **Top insight banner** ("Take control of your digital health" + weekly change note)
   - **`Dashboard`** button → *(not tapped yet)*
2. **Screen time today** card (clickable card)
   - Big total (`8 h 55 m`), multi-color donut ring (blue / cyan / green / grey, flat caps, no gaps)
   - Top 3 app rows (clickable individually: **ShortDramas**, **AndCode**, **Settings**) with color bar, icon, name, duration → *(taps not verified yet)*
3. **Most used app categories** card (clickable card)
   - 3 category rows (clickable individually): **Productivity and finance**, **Social**, **Image** with color bar, app preview list, duration → *(taps not verified yet)*
4. **App timers** card (clickable card)
   - Suggested apps/categories (**ShortDramas**, **Social**) with `+` icon, usage text, and **`Set timer`** button → *(taps not verified yet)*
5. **Screen time goal** card (clickable card)
   - Semi-circle gauge (`None set`) + **`Set goal`** button → *(taps not verified yet)*
6. **Comfort care** → **Volume monitor** (`0 m/0 m`) → *(not tapped yet)*
7. **Looking for something else?** quick links
   - **`Focus mode`** → *(not tapped yet)*
   - **`Bedtime mode`** → *(not tapped yet)*

### B. Weekly report (verified live via Chart icon)
- **Top bar:** Back arrow, **Weekly report**, 3-dots menu
- **Week tabs:** `W49 | W50 | W51 | W52` + date range subtitle (`20 December - 26 December (Week 52)`)
- **Insight banner:** `"Protect your hearing"` + **`Volume monitor`** button
- **Screen time by week:** Daily average (`11 h 51 m`), S–S blue bars overlaid on hatched **monthly average by day of week** curve + `Avg.` line
- **Top usage category changed this week:** Category name (`Social`), weekly total (`7 h 2 m`) vs previous 3-week avg (`3 h 35 m`), top 3 apps with icons & times
- **Peak usage times:** Peak hour (`11:00`), **7×24 hourly heatmap** with intensity legend (`0-15`, `15-30`, `30-45`, `45-60` min)
- *Bottom half of Weekly report not captured yet (scroll stalled on invisible display).*

### C. Best ideas to borrow for LockOut's Breakdown Page
- **Week selector tabs** (`W49..W52`) + **monthly/avg curve behind daily bars**
- **7×24 peak usage heatmap** (shows at a glance *when* you doomscroll)
- **Category change highlight** (e.g., *"Social: 7h 2m vs 3h 35m avg"*) with top 3 apps
- **Screen time goal** semi-circle card (daily total budget) + quick **`Set limit`** suggestions inside the detail page

