# ClockStar

<p align="center">
  <img src="docs/hero.svg" width="100%" alt="ClockStar status bar clock preview">
</p>

## Features

- Show seconds on the status bar clock, with optional smaller seconds, smaller AM/PM, and 12-hour leading zero
- Place the date right, left, or stacked above/below the time on two lines
- Customise clock font style, text color, and background pill
- Adjust clock text size and left/right spacing
- Choose popup tap action (Clock, Calendar, or ClockStar settings)

## Setup

1. Install the latest APK from [Releases](../../releases).
2. Grant one-time permissions via [Shizuku](https://shizuku.rikka.app/) (**Settings → Apps → ClockStar → Configure in ClockStar → Grant with Shizuku**), or run the following in ADB:

   ```sh
   adb shell 'CLASSPATH=$(pm path com.clockstar | cut -d: -f2) app_process / com.clockstar.SetupCli'
   ```

3. Open settings from **Settings → Apps → ClockStar → Configure in ClockStar**.

## How it works

Instead of drawing a screen overlay or running a background service, ClockStar hands a native Android `TextClock` to Samsung's `SystemUI` as a status bar Ongoing Activity chip and hides the built-in clock so it sits in the exact same spot. The one-time permission setup keeps it hidden from your lock screen and notification shade.

Once placed, `SystemUI` ticks the clock on its own while ClockStar stays completely closed—using **0% CPU and 0 MB RAM** during normal use. Android only wakes the app for a few milliseconds on system events (like boot, phone calls, midnight, or theme changes) to keep everything in sync.

[MIT License](LICENSE)
