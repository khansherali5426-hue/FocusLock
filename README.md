# Focus

A strict, timer-based focus lockdown for Android. Two modes:

1. **Full phone lockdown** — the whole phone goes dead for the chosen timer:
   touch, keys, apps, notifications, everything. Only numbers from your
   emergency whitelist (minimum 1) can call in, and there is no stop button.
   When the timer reaches zero the phone releases itself.
2. **App block** — selected apps (Instagram, YouTube, Facebook, …) and
   FocusLock itself are hidden for the timer. Opening one of them bounces
   straight back to the home screen; their notifications are silenced. On
   expiry everything comes back.

All data stays on the device. No internet permission, no analytics, no
accounts.

## Features

- Two big 3D buttons on the front page: **Phone Lock** (full lockdown) and
  **App Lock** (hide selected apps + FocusLock itself), with preset/custom
  timers (hours/minutes/seconds — any duration up to 7 days).
- Nebula dark theme; the session countdown lives in the ongoing
  notification, never as a floating overlay.
- **Polling watchdog + cover screen**: a blocked app that reaches the
  foreground (icon tap, recents, split-screen, deep link) is covered and
  bounced home within ~200 ms.
- **Own-icon hiding**: FocusLock's own drawer entry disappears during a
  session (disabled `<activity-alias>` + launcher cache nudge, verified on
  every write) and comes back on release — plus a 5-minute hide window after
  a full lockdown.
- Reboot-safe, clock-tamper-resistant timers (exact alarm + monotonic clock).
- On-device error log + diagnostics (Settings → Permissions) — no logcat needed.

## Build

```bash
./gradlew assembleDebug        # APK: app/build/outputs/apk/debug/app-debug.apk
./gradlew assembleRelease      # minified, resource-shrunk (~2.4 MB), installable
```

minSdk 31 (Android 12), targetSdk 36, Kotlin + Jetpack Compose (Material 3).

## Permission flow (first launch)

Open the app → **Permissions** card → grant in this order:

| Permission | Why it is needed |
|---|---|
| Emergency contacts (READ_CONTACTS) | pick the 5–10 whitelist numbers |
| Shield (Accessibility service) | eats every touch in full lockdown, bounces blocked apps home, swallows Back/Home/Recents keys |
| Call detection (READ_PHONE_STATE) | lets the touch overlay step aside so an allowed emergency call can be answered |
| Call screening role | the system binds `CallScreeningServiceImpl` to reject non-whitelist calls |
| Notification access | cancels notifications from blocked apps while a session runs |
| Notifications permission | shows the session countdown |
| Battery optimization exemption | keeps the timer alive in Doze |
| Device admin | locks the screen the moment a full lockdown starts |

The **Start** button stays disabled until the whitelist has at least 1 number
and the Shield is running.

## Tier 1 vs Tier 2 (honest limitations)

**Tier 1 — normal install (what you get by default).**
Without Device Owner privileges Android does not let a third-party app
physically remove another app's launcher icon or block its own uninstall.
FocusLock therefore hides apps the real ways it can:

- blocked apps are closed the instant they appear in the foreground
  (accessibility service), from any launch route — icon, search, recent, link;
- FocusLock itself does the same to itself during an app block;
- FocusLock's own launcher icon is genuinely removed during a session
  (its `<activity-alias>` drawer entry is disabled, not the activity, so the
  app stays reachable through the notification, the accessibility jump and
  the in-app uninstall gate; the launcher's icon cache is nudged so the
  drawer drops it immediately). Re-enabled when the timer ends;
- notifications from blocked apps are cancelled on arrival;
- Back / Home / Recents keys are swallowed during a full lockdown.

A determined user with physical access could uninstall the app (Settings →
Apps), which also removes the lockdown. That is a platform limit, not a
design choice.

**Tier 2 — Device Owner (true kiosk).** One ADB command (device must have no
other accounts, or be set up via a fresh provisioning flow):

```bash
adb shell dpm set-device-owner com.focuslock.app/.admin.FocusLockAdmin
```

With Device Owner held, FocusLock additionally uses
`DevicePolicyManager.setApplicationHidden()` (icons physically gone),
`setUninstallBlocked()` (cannot be uninstalled mid-session) and stronger
keyguard control. The Settings card shows whether you are in this tier.

## Call filtering details

- Incoming: blocked unless the number matches the whitelist (last-10-digit
  comparison, so +91/0 variants match). Short emergency codes (112, 100, 108 …)
  always pass. Outside a session every call passes untouched.
- Outgoing: enforced by the screening response when the "block outgoing"
  toggle is on. Stock Android ignores screening responses for *outgoing*
  calls, so on most phones the real guarantee during a full lockdown is that
  you cannot reach the dialer at all (touch + key filter).
- The app deliberately does **not** take the default-dialer role — that would
  replace your phone app's in-call UI, which FocusLock does not ship.

## Session safety

- The end time is an absolute timestamp plus an exact alarm
  (`setExactAndAllowWhileIdle`), with an inexact-alarm fallback; the
  foreground service ticker double-checks the clock every second.
- Reboot mid-session: `BootReceiver` re-arms the alarm for the original end
  time and re-engages the lockdown with only the remaining time left.
- Clock tampering: while the device has not rebooted, remaining time is
  computed from `elapsedRealtime()` (monotonic), so moving the system clock
  forward cannot end a session early; after a reboot the wall-clock end time
  is used.
- Process killed mid-session: state is in SharedPreferences and every
  component re-engages idempotently from it.
- **App Lock khatam** → icon **turant** wapas, tap par app khulti hai (App info
  page nahi). Koi 5-minute window app block par nahi khulti.
- **Full phone lock khatam** → icon **turant hide** ho jata hai aur poore
  **5 minute** chhupa rehta hai (frustration window, taaki gusse me app delete
  na ho), phir khud wapas aa jata hai. Window reboot ke paar bhi chalti hai aur
  teen independent triggers se khatam hoti hai.

### Own-icon hiding across brands (v1.28)

The drawer entry is an `<activity-alias>` (`com.focuslock.app.ui.LauncherAlias`)
instead of the activity itself, and hiding means disabling that alias:

- disabling the *activity* was what several launchers silently ignored — the
  package manager does send PACKAGE_CHANGED, but the process stays alive
  (DONT_KILL_APP) and the launcher keeps serving its cached icon, so the icon
  sat in the drawer for the whole session;
- the alias is a component with no running instance behind it, and the write
  is verified (DISABLED, then DISABLED_USER, then read back); on a package
  manager that refuses an alias, hiding falls back to the activity itself;
- the *resolved* launcher list (`queryIntentActivities`) is the source of
  truth, not the component state we wrote, so the app never believes it is
  hidden when the launcher still sees an entry;
- after a real change the launcher's background process is nudged
  (`KILL_BACKGROUND_PROCESSES`, normal permission) so MIUI/HyperOS, One UI,
  ColorOS/realme UI, OxygenOS, Funtouch and Pixel Launcher rebuild the drawer
  at once — every brand's current HOME app is enumerated, none is hard-coded;
- pinned home-screen shortcuts are disabled through `ShortcutManager` (the one
  home icon an app is allowed to touch itself) and re-enabled on release;
- the state converges within 5 s while something must stay hidden, and is
  force-written once a minute (accessibility heartbeat + foreground ticker),
  for OEMs that reset component state when the process is reshuffled;
- release re-enables *both* components and re-nudges the launcher even when
  the state already looks right — a stale workspace icon pointing at a dead
  component is what opened App info instead of the app after a timer;
- the 5-minute window ends via **three independent triggers** — the exact
  alarm, a persisted `JobScheduler` backstop (survives process death and needs
  no exact-alarm permission) and the accessibility heartbeat (every 5 s) — so
  a dropped MIUI/HyperOS or ColorOS alarm, or a frozen shield service, cannot
  leave the icon hidden forever. Every trigger runs the same idempotent
  handler and re-arms itself if it fires early;
- the window deadline is clamped to 5 minutes on write and on read, so a
  corrupt preference or a wall-clock jump cannot keep the app invisible for
  hours;
- Settings → Permissions → Diagnostics shows the icon state, the remaining
  window, a "hide for 4 s" test button and a **"restore icon now"** escape
  hatch for an OEM that misbehaves.

### APK size (v1.27)

The debug build is large by design (Compose tooling, no shrinking). The
shipping variant is R8-minified with resource shrinking:

```bash
./gradlew assembleRelease   # APK: app/build/outputs/apk/release/app-release.apk
```

| Variant | Size |
|---|---|
| `debug` | ~30 MB |
| `release` (R8 + shrink) | **~2.4 MB** |


## Brand compatibility

Focus is built only on standard Android APIs (no OEM SDKs), so core
behavior — lockdown screens, accessibility shield, alarms, call
screening, shortcuts/tile — is identical on every brand. The places
where brands differ are handled per-brand with safe fallbacks:

- **Autostart / background managers** (Settings → Permissions → Autostart
  row): Xiaomi/Redmi/POCO, OPPO/Realme/OnePlus, Vivo/iQOO, Huawei, Honor
  and Samsung screens are deep-linked when present; anything missing
  falls back to App info. Samsung sideload installs also need
  "Allow restricted settings" (noted in-app) before Accessibility /
  notification access can be granted.
- **Launcher icon cache** (some launchers keep showing a disabled app's
  icon until restart): the app hides an `<activity-alias>` instead of the
  activity, verifies the resolved launcher list, and restarts the current
  HOME app's background process so the drawer rebuilds. Settings →
  Permissions → Diagnostics shows the real state plus a 4-second hide test,
  so the behavior can be checked on any brand without starting a lock.
- **Exact alarms / battery killers**: exact-timing row + battery
  exemption guidance; every timer is triple-backed (exact alarm,
  foreground-service ticker, boot re-engagement).
- **Device Owner tier** (true icon hiding + uninstall block) is
  brand-independent where provisioning is allowed.

Physically verified on Xiaomi; other brands use the fallback paths
above, and the in-app Diagnostics + error log exist so any
brand-specific failure is diagnosable from a screenshot.

## Continue on another device

This repo is the shared workspace — any phone/computer with GitHub
access can pick up the work:

```bash
git clone https://github.com/kingkhan115/FocusLock.git
cd FocusLock
```

Build needs JDK 17 + Android SDK Platform 37 (see `app/build.gradle.kts`:
compileSdk 37, AGP 9.5.1, Gradle wrapper included):

```bash
./gradlew assembleDebug
```

Or skip local SDK entirely: on GitHub open the repo → **Code → Codespaces
→ Create codespace** — a full VS Code + JDK environment in the browser,
works from a phone.

After changes: `git add -A && git commit -m "..." && git push` — the
other device syncs with a plain `git pull`.

## Project layout

```
app/src/main/java/com/focuslock/app/
  ui/          MainActivity, HomeScreen (timer + 3D buttons), AppBlockScreen,
               SettingsScreen, TimerPicker, LockActivity (lockdown screen)
  lockdown/    Store (all persisted state), SessionManager (state machine)
  service/     ShieldAccessibilityService, LockdownService (foreground ticker),
               CallScreeningServiceImpl, NotificationListenerImpl
  receiver/    ReleaseReceiver (exact alarm), BootReceiver
  admin/       FocusLockAdmin (device admin)
```
