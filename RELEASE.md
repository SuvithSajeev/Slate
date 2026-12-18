# Slate v1.1

> **Release:** `v1.1` (`versionCode = 2`, `versionName = "1.1"`, `Slate-v1.1-release.apk`) — includes everything in commit `2907b07`.

## Highlights in v1.1
- **Google Workspace (`@srmist.edu.in`) Sign-In & Session Stability:** Preserves the GIS `/slogin` popup flow, adds the regional Google ccTLD allowlist (including `accounts.google.com.om/accounts/SetSID`), redacts query tokens (`?sidt=`) from error banners, aligns silent OkHttp headers with WebView's User-Agent, guards the cookie jar against login/401/403 overwrites, and flushes `CookieManager` on popup close and `MainActivity.onStop()`.
- **Cache-First Retention & Smart 15-Min Keep-Alive:** Displays cached academic data immediately with a subtle `Synced Xm/Xh ago` label and saved `@srmist.edu.in` hint, skips doomed silent checks when already expired, pauses daytime 15-minute `WorkManager` pings immediately on `youLogin.jsp` redirect, and exposes a `Background Session Keep-Alive` toggle plus sanitized diagnostics (`Session age`, `Last ping`, `Outcome`, `Net`) in Settings.
- **Data Integrity & R2026 Grading Math:** Preserves cached Attendance, Marks, Timetable, and Profile data on partial/empty portal syncs (clearing strictly on explicit Sign Out), enforces R2026 `BigDecimal` (`HALF_UP`) SGPA/CGPA calculations with 0-credit audit exclusion, and deduplicates internal mark components.
- **Phase 2 Bento UI Overhaul:** Flat, borderless color-blocked bento redesign across Dashboard, Marks (with inline End-Sem target drawer), Planner, Attendance, Mess Menu, Tasks, Money, Profile, Settings, and modals with dynamic dock clearance, fade scrim, `Light`/`Dark`/`MONOCHROME` theme preset support, and Compose/Android deprecation cleanups.

## Known Notes
- **Background Keep-Alive & Battery Savers:** Android Doze, One UI, and OEM battery savers may delay 15-minute background pings unless Slate is set to Unrestricted battery; SRM server idle/absolute session timeouts may still require 1-tap Google re-sync.
- **Hostel Mess Menu:** Menu entries and meal timings may vary by hostel mess; manual in-app meal editing remains available offline.

---

# Slate v1.0 (Beta)

> **Beta Notice:** Initial beta release (`versionCode = 1`, `versionName = "1.0"`).
