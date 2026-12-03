# ClockStar

<p align="center">
  <img src="docs/hero.svg" width="100%" alt="ClockStar status bar clock preview">
</p>

Status bar clock customisation for Samsung One UI 7+.

- Seconds, inline or two-line date, and 12/24-hour formatting
- Font, size, color, pill background, and spacing
- Popup tap shortcut (Clock, Calendar, or settings)

## Setup

1. Install the APK from [Releases](../../releases).
2. Grant one-time permissions with [Shizuku](https://shizuku.rikka.app/) (**Settings > Apps > ClockStar > Configure in ClockStar > Grant with Shizuku**), or over ADB:

   ```sh
   adb shell 'CLASSPATH=$(pm path com.clockstar | cut -d: -f2) app_process / com.clockstar.SetupCli'
   ```

3. Open settings from **Settings > Apps > ClockStar > Configure in ClockStar**.

## How it works

ClockStar posts an Android `TextClock` inside a status bar Ongoing Activity chip and hides the built-in clock through QuickStar's `icon_blacklist` setting. Notification channel visibility is set to secret so nothing shows up on the lock screen or in the notification shade.

`SystemUI` renders and updates the clock directly, so the ClockStar process does not run in the background. `JobScheduler` and broadcast receivers wake it briefly on boot, phone calls, date changes, or setting updates.

[MIT License](LICENSE)
