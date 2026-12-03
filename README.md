# ClockStar

Customise your Samsung One UI 7+ status bar clock without root or background usage.

<p align="center">
  <img src="docs/hero.svg" width="100%" alt="ClockStar status bar clock preview">
</p>

Currently supports **live seconds**, **date & AM/PM format controls** (synced with Good Lock QuickStar), and **left/right spacing adjustments**—with more customisations planned based on [feature requests](../../issues).

## Setup

1. Install the latest APK from [Releases](../../releases).
2. Grant one-time permissions via [Shizuku](https://shizuku.rikka.app/) (**Settings → Apps → ClockStar → Configure in ClockStar → Grant with Shizuku**), or run via ADB:

```sh
adb shell 'CLASSPATH=$(pm path com.clockstar | cut -d: -f2) app_process / com.clockstar.SetupCli'
```

Open settings anytime from **Settings → Apps → ClockStar → Configure in ClockStar** (or enable the Home screen icon inside settings). To remove ClockStar, use the in-app **Uninstall** button so your stock clock is restored cleanly.

## How it works

- **Native `SystemUI` rendering:** ClockStar posts a promoted `OngoingActivity` status bar chip containing a native `TextClock` (`RemoteViews`) and hides Samsung's stock left clock via `icon_blacklist` so the chip sits flush in its place. Because `SystemUI` ticks the clock itself, ClockStar runs no foreground service or overlay and stays exited with **0 MB background RAM**.
- **Hidden from lock screen & shade:** One-time setup locks the notification channel to `VISIBILITY_SECRET` and syncs QuickStar's ongoing-chip indicator setting, keeping the lock screen Now Bar and notification shade clean.
- **Event-driven sync:** `JobScheduler` content triggers and system broadcasts briefly wake the app only when state changes—updating 12/24-hour format, Dark Mode contrast, midnight date rollovers, and temporarily restoring the stock clock during phone calls.

## License

[MIT License](LICENSE)
