<p align="center">
  <img src="docs/hero.svg" width="100%" alt="ClockStar status bar seconds preview">
</p>

Adds live seconds to the Samsung One UI 7+ status bar clock with zero background RAM or root. `SystemUI` renders the clock natively while the app stays exited and hidden from your launcher, lock screen, and notification shade.

## Setup

1. Install `clockstar-v1.0.0.apk` from [Releases](../../releases).
2. Grant one-time permissions via [Shizuku](https://shizuku.rikka.app/) (**Settings → Apps → ClockStar → Configure in ClockStar → Grant with Shizuku**), or run via ADB:

```sh
adb shell 'CLASSPATH=$(pm path com.clockstar | cut -d: -f2) app_process / com.clockstar.SetupCli'
```

Open settings anytime from **Settings → Apps → ClockStar → Configure in ClockStar**.

[MIT License](LICENSE)
