# Slate
`com.suvith.slate`


**Slate** is an offline-first Android student productivity companion built with Kotlin and Jetpack Compose. It organizes academic schedules, attendance tracking, marks analytics, hostel mess menus, personal tasks, split expenses, and faculty contact lookups in one cohesive, privacy-first app.

---

## Why Slate?

Most student trackers, task managers, and expense apps split your life across half a dozen bloated apps locked behind paywalls, subscriptions, or third-party cloud servers. **Slate** brings them together cleanly:

* **Free & Zero Subscriptions:** No paywalls, pro tiers, or feature gates—every tool (attendance margin calculator, SGPA simulator, mess menu, tasks & reminders, Expense & Split Tracker, widgets, and backups) is available out of the box.
* **On-Device & Offline-First:** Built to work seamlessly even with spotty campus Wi-Fi or mobile data. Core schedules, tasks, ledgers, and caches stay right on your device for instant load times.
* **Privacy by Design:** Your academic data, credentials, task history, and expense records aren't sent to external analytics or ad networks—everything remains local under your control, with portable slate_backup.json export and restore whenever you switch devices or reinstall.
* **All-in-One Student Workflow:** Replaces juggling separate attendance calculators, messy spreadsheets, split-bill apps, and reminder apps with one cohesive Kotlin + Jetpack Compose experience tailored to daily campus life.
* **Source Availability:** Source code is currently maintained in a private repository (All Rights Reserved under LICENSE) while v1.0 is actively refined and shipped.

---

---

---

---

---
`com.suvith.slate`

## Modes

Slate is organized around **3 core app modes** accessible from the floating mode switcher so you can focus on what matters in the moment without clutter:

<p align="center"><img src=".github/assets/modes/All%20Modes.jpg" width="140"/><br/><sub><b>All Modes Switcher</b></sub></p>

* **Academic Mode:** Your campus hub for today's Day Order, live and upcoming classes, attendance margin calculation and skip simulation, internal marks and SGPA tracking, timetable view, mess menu, and SRMIST faculty lookup.
* **Task Mode:** Your personal action space for managing assignments, deadlines, subtasks, starred items, custom reminder cadences, dual repeat rules (*Remind Until Due Date* vs. *Repeat Task*), and a collapsible **Completed** history with one-tap restore.
* **Finance Tracker Mode:** Your subtle personal finance and shared-expense space for tracking multi-wallet balances, monthly budgets, daily expenses, friend splits/IOUs, and settlement reminders.

<table>
  <tr>
    <td align="center" width="130"><img src=".github/assets/modes/Academic%20.jpg" width="72"/><br/><sub><b>Academic</b></sub></td>
    <td align="center" width="130"><img src=".github/assets/modes/Task.jpg" width="72"/><br/><sub><b>Task</b></sub></td>
    <td align="center" width="130"><img src=".github/assets/modes/finance-tracker.jpg" width="72"/><br/><sub><b>Finance Tracker</b></sub></td>
  </tr>
</table>

---
`com.suvith.slate`

## Key Features

### Academic Overview & Portal Sync
* **Unified Bento Dashboard:** View today's Day Order, live ongoing/upcoming classes, attendance health, and quick stats in one offline-first overview.
* **Attendance Margin Calculator:** Automatically calculates how many classes you can safely skip or need to attend to maintain your target percentage, paired with a multi-day skip simulator.
* **Marks & SGPA Ledger:** Breaks down internal and end-semester marks per course with live SGPA simulation.
* **Day Order–Aware Timetable:** Syncs your SRMIST schedule with full offline fallback, academic calendar awareness, and customizable schedule modes.

### SRM Faculty Finder
* **Unified Offline + Live Directory:** Combines your enrolled course professors (course code, title, slot, room) with on-demand university-wide SRMIST staff directory lookups.
* **Smart Search Pipeline:** Honorific-stripped, typo-tolerant fuzzy ranking with a debounced, non-flicker UI, local caching (aculty_directory_cache.json), lazy profile hydration, and one-tap email/profile access.

### Hostel Mess Menu
* **Weekly SRM KTR Schedule:** Displays Breakfast, Lunch, Snacks, and Dinner with automatic **"Up Next"** meal highlighting.
* **Customizable & Offline-Ready:** Edit dishes locally or point to a custom JSON endpoint for instant menu updates.

### Tasks & Reminders Vault
* **Structured Task Management:** Organize assignments and personal tasks with categories, subtasks, priorities, starring, notes, and calendar due dates.
* **Dual Repeat Modes:**
  * *Remind Until Due Date:* Keeps your deadline locked while firing repeating reminders (Daily, Weekly, etc.) until due or checked off.
  * *Repeat Task (Habit):* Logs a completed instance and automatically advances the active task to its next occurrence.
* **Google Tasks–Style History:** Completed tasks move into a collapsible **Completed (N)** section where you can inspect details, clear old items, or restore any task back to Active with one tap.
* **Custom Alert Cadences:** Supports milestone reminders (24h, 12h, 6h, 1h), repeating intervals (Every 1h–24h), and direct snooze/complete notification actions.

### Expense & Split Tracker Vault
* **Multi-Wallet Tracking:** Track balances across UPI, Cash, and custom wallets alongside monthly budgets and categorized daily expenses.
* **Friend Splits & IOUs:** Log shared expenses, track who owes whom, set settlement due dates, and get bill reminders.

### Smart Notifications
* **Class & Attendance Alerts:** Receive 1-hour pre-class reminders, a live ongoing class countdown timer, and attendance change diffs after portal syncs.
* **Themed & Actionable:** Unified notification styling with quick actions right from the notification shade.

### Widgets, Personalization & Backups
* **Home Screen Widgets:** Glanceable widgets for Day Order, Timetable, Mess Menu, Tasks, and Finance Tracker.
* **Adaptive Design & Haptics:** Light/Dark themes, multiple accent palettes, adaptive Light/Dark/Monochrome launcher icons, and tuned physical haptics.
* **Full JSON Backup & Restore:** Export and restore Academia data, Tasks, Expense & Split Tracker, Mess Menu, and Preferences in a single slate_backup.json file.

---

`com.suvith.slate`

## Screenshots

### Dark Mode
<table>
  <tr>
    <td align="center"><img src=".github/assets/dark/Slate-Pixel-9-Android-17-API-37-20261206-154137.png" width="200"/><br/><sub><b>Screen</b></sub></td>
    <td align="center"><img src=".github/assets/dark/Slate-Pixel-9-Android-17-API-37-20261206-154201.png" width="200"/><br/><sub><b>Screen</b></sub></td>
    <td align="center"><img src=".github/assets/dark/Slate-Pixel-9-Android-17-API-37-20261206-154209.png" width="200"/><br/><sub><b>Screen</b></sub></td>
    <td align="center"><img src=".github/assets/dark/Slate-Pixel-9-Android-17-API-37-20261206-154215.png" width="200"/><br/><sub><b>Screen</b></sub></td>
  </tr>
  <tr>
    <td align="center"><img src=".github/assets/dark/Slate-Pixel-9-Android-17-API-37-20261206-154222.png" width="200"/><br/><sub><b>Screen</b></sub></td>
    <td align="center"><img src=".github/assets/dark/Slate-Pixel-9-Android-17-API-37-20261206-154229.png" width="200"/><br/><sub><b>Screen</b></sub></td>
    <td align="center"><img src=".github/assets/dark/Slate-Pixel-9-Android-17-API-37-20261206-154235.png" width="200"/><br/><sub><b>Screen</b></sub></td>
    <td align="center"><img src=".github/assets/dark/Slate-Pixel-9-Android-17-API-37-20261206-154245.png" width="200"/><br/><sub><b>Screen</b></sub></td>
  </tr>
  <tr>
    <td align="center"><img src=".github/assets/dark/Slate-Pixel-9-Android-17-API-37-20261206-154254.png" width="200"/><br/><sub><b>Screen</b></sub></td>
    <td align="center"><img src=".github/assets/dark/Slate-Pixel-9-Android-17-API-37-20261206-154301.png" width="200"/><br/><sub><b>Screen</b></sub></td>
    <td align="center"><img src=".github/assets/dark/Slate-Pixel-9-Android-17-API-37-20261206-154310.png" width="200"/><br/><sub><b>Screen</b></sub></td>
    <td align="center"><img src=".github/assets/dark/Slate-Pixel-9-Android-17-API-37-20261206-154317.png" width="200"/><br/><sub><b>Screen</b></sub></td>
  </tr>
  <tr>
    <td align="center"><img src=".github/assets/dark/Slate-Pixel-9-Android-17-API-37-20261206-154324.png" width="200"/><br/><sub><b>Screen</b></sub></td>
  </tr>
</table>

### Light Mode
<table>
  <tr>
    <td align="center"><img src=".github/assets/light/Slate-Pixel-9-Android-17-API-37-20261206-153749.png" width="200"/><br/><sub><b>Screen</b></sub></td>
    <td align="center"><img src=".github/assets/light/Slate-Pixel-9-Android-17-API-37-20261206-153827.png" width="200"/><br/><sub><b>Screen</b></sub></td>
    <td align="center"><img src=".github/assets/light/Slate-Pixel-9-Android-17-API-37-20261206-153845.png" width="200"/><br/><sub><b>Screen</b></sub></td>
    <td align="center"><img src=".github/assets/light/Slate-Pixel-9-Android-17-API-37-20261206-153928.png" width="200"/><br/><sub><b>Screen</b></sub></td>
  </tr>
  <tr>
    <td align="center"><img src=".github/assets/light/Slate-Pixel-9-Android-17-API-37-20261206-153935.png" width="200"/><br/><sub><b>Screen</b></sub></td>
    <td align="center"><img src=".github/assets/light/Slate-Pixel-9-Android-17-API-37-20261206-153945.png" width="200"/><br/><sub><b>Screen</b></sub></td>
    <td align="center"><img src=".github/assets/light/Slate-Pixel-9-Android-17-API-37-20261206-153952.png" width="200"/><br/><sub><b>Screen</b></sub></td>
    <td align="center"><img src=".github/assets/light/Slate-Pixel-9-Android-17-API-37-20261206-154000.png" width="200"/><br/><sub><b>Screen</b></sub></td>
  </tr>
  <tr>
    <td align="center"><img src=".github/assets/light/Slate-Pixel-9-Android-17-API-37-20261206-154006.png" width="200"/><br/><sub><b>Screen</b></sub></td>
    <td align="center"><img src=".github/assets/light/Slate-Pixel-9-Android-17-API-37-20261206-154012.png" width="200"/><br/><sub><b>Screen</b></sub></td>
    <td align="center"><img src=".github/assets/light/Slate-Pixel-9-Android-17-API-37-20261206-154021.png" width="200"/><br/><sub><b>Screen</b></sub></td>
    <td align="center"><img src=".github/assets/light/Slate-Pixel-9-Android-17-API-37-20261206-154028.png" width="200"/><br/><sub><b>Screen</b></sub></td>
  </tr>
  <tr>
    <td align="center"><img src=".github/assets/light/Slate-Pixel-9-Android-17-API-37-20261206-154036.png" width="200"/><br/><sub><b>Screen</b></sub></td>
    <td align="center"><img src=".github/assets/light/Slate-Pixel-9-Android-17-API-37-20261206-154053.png" width="200"/><br/><sub><b>Screen</b></sub></td>
    <td align="center"><img src=".github/assets/light/Slate-Pixel-9-Android-17-API-37-20261206-154117.png" width="200"/><br/><sub><b>Screen</b></sub></td>
  </tr>
</table>

---

`com.suvith.slate`

## Build Setup

### Prerequisites
- **JDK 17** (`JAVA_HOME` configured)
- **Android SDK** (`compileSdk = 35`, `minSdk = 26`, `targetSdk = 34`)
- Gradle Wrapper (`./gradlew` / `.\gradlew.bat`)

### Debug Build & Unit Tests
```bash
./gradlew testDebugUnitTest
./gradlew assembleDebug
```

### Release APK & Play Store App Bundle (`.aab`)
Place your signing configuration in a root `keystore.properties` file (ignored by Git via `.gitignore`):
```properties
storeFile=slate-release.jks
storePassword=<YOUR_STORE_PASSWORD>
keyAlias=<YOUR_KEY_ALIAS>
keyPassword=<YOUR_KEY_PASSWORD>
```
Then run:
```bash
./gradlew lintRelease
./gradlew assembleRelease
./gradlew bundleRelease
```

---

`com.suvith.slate`

## Non-Affiliation Disclaimer

**Slate** (`com.suvith.slate`) is an **independent student productivity project** developed by Suvith Sajeev Nair. It is **not affiliated with, endorsed by, sponsored by, or officially connected with SRM Institute of Science and Technology (SRMIST)** or any of its constituent institutions or portals. All portal credentials and academic data remain strictly on the user's device.

---

`com.suvith.slate`

## License

Copyright (c) 2026 Suvith Sajeev Nair. All rights reserved. See [LICENSE](LICENSE) for full terms.

















