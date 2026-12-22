# Game Space for Nubia / ZTE global ROMs

On Nubia phones (seen on a **Nubia Z50S Pro, NX713J, Android 13 global ROM**) the system decides who is a game by asking
Nubia's own *Game Space* app (`cn.nubia.gamelauncher`) for its list. Global ROMs ship without that app, so the list is
always empty: only games in ZTE's cloud database count as games, and every other game - an emulator, a port, a new
or niche title - runs with an ordinary app's profile. On the Z50S Pro that profile holds the Adreno 740 at **295 of
719 MHz** (kgsl `max_pwrlevel 7`) while recognised games get 550 MHz and more.

This app answers at Nubia's address instead (`content://cn.nubia.gamelauncher.db.AppAddProvider`) with the games you
tick. No root needed.

**Result on the Z50S Pro:** with RA3 Native ticked, its GPU limit went from 295 MHz (`max_pwrlevel 7`) to the full
**719 MHz** (`max_pwrlevel 0`) from the first second of the game, after one restart of the phone.

The repository also holds **Nubia Themes** (`themes/`, `nubia-themes.apk` in the release): makes themes for MyOS 13.5 on the
phone - accent colour, app icons, status bar icons, switches, icon shape, wallpapers, always-on display; it also imports
icons, wallpapers and colours from Xiaomi (.mtz), Huawei (.hwt) and Oppo (.theme) themes - and hands them to the Chinese ZTE Themes app (14.5), without root.

## How the ROM reads the list

Found in the ROM's `services.jar` and SystemUI (Z50S Pro, build `PQ82A02 … 20240929`):

| Reader | What it asks |
|---|---|
| `com.android.server.scene.GameDetector` (`ZteSceneDecisionService`, the performance scene) | `query(…/appadd?notify=false)`, column `component` = `package,Activity`; `call("getAllWhiteList")` → `Bundle` with `ArrayList<String> whiteList` |
| `GameModeController`, `GameStrengthenModeCtrl`, `AutoFpsController`, `GameAssistController`, `NBArkBaseHandler`, SystemUI `GameSpaceController` | the same query |

| `com.android.server.am.ScreenRefreshRateController.setTpReportRate` (on every app coming to the front, `noteAppForeground` → msg 19) | `Settings.Global` `NubiaperformanceTouchSampleRate`: listed app → writes `/proc/touchscreen/tp_report_rate` = `3` for `480`, `4` for any other value; unlisted game `3`, other apps `2` |
| `com.android.server.fps.LcdTouchController.setGameInfos` (game mode on/off) | the per-game touch params from the same settings, only when the feature `ZTE_FEATURE_ANTI_MISOPERATE_NUBIA` is on |

`GameDetector.isGameApp(pkg)` is true when the package is in ZTE's strategy database (category 22), in the white
list, or in the Game Space list. Nobody checks which app answers at the address.

## Use

1. Install `game-space.apk` from the [latest build](../../releases/tag/latest).
2. Tick your games (RA3 Native is ticked when installed).
3. Close the game fully and start it again (after the first install, restart the phone once).
4. The app shows the GPU clock limit live, so you can see whether it rose while a game runs.

## Performance modes

Each game gets **ECO / BALANCE / MAX**: Nubia's own per-game setting (`Settings.Global` `NubiaperformanceMode`,
`pkg+100/200/300`), read by the ROM's `ZPerfGameModeObserver` for the app in front - ZPerf profiles 1025 (Eco), 1026
(Balance, the default for unlisted apps) and 1027 (Rise). Measured on the Z50S Pro with RA3 Native in battle: **ECO** kept the GPU at 348 MHz at most, **MAX** lifted the limit to
719 MHz (the game, capped at 30 fps, pulled up to 550 MHz when it needed it).

Changing it needs `WRITE_SECURE_SETTINGS`, which only the shell
can grant: the app does it itself through [Shizuku](https://shizuku.rikka.app/), or run once

```
adb shell pm grant io.github.blackorange.gamespace android.permission.WRITE_SECURE_SETTINGS
```

## Touch sampling rate

Each game also gets **TOUCH AUTO / MAX** (MAX writes `960`; on the Z50S Pro the panel then reports ~700 Hz in games instead of ~240, and 480 measured the same): Nubia's per-game touch rate (`Settings.Global`
`NubiaperformanceTouchSampleRate`, `pkg+960`), the same kind of list as the performance mode; the Z50S Pro's ROM keeps
it too (with `NubiaperformanceTouchSen`, `…TouchFollow`, `…TouchMicroSensitive`). The ROM puts the rate on the touch
driver (`/proc/touchscreen/tp_report_rate`, `play_game`) while that game is in front. Those nodes are closed to apps
and the shell (SELinux `syna_proc`), so **TEST TOUCH** measures the rate instead: while it runs, Game Space counts as a
game with the rate you pick there (the pad itself stays near 240 Hz: Android hands apps events at most that often), and the pad shows how many touch reports a second arrive. The same game mode takes the game's **SENS** (`NubiaperformanceTouchSen`, −2…+2 → driver `sensibility` 0…4),
**FOLLOW** (`NubiaperformanceTouchFollow`, −2…+2 → `follow_hand_level`) and **EDGE** protection against stray edge
touches (`PerformanceTouchProtectLev`, `switch&level`: OFF `0&0`, LOW `1&-1`, MID `1&0`, HIGH `1&1` →
`rotation_limit_level`); AUTO leaves the game out of the list (the ROM's default). Any of them turns the game scene on.

**BARS LOCK**: in the game scene a swipe no longer pulls the status bar or the navigation bar
(`nubia_game_ban_statusbar`, `nubia_game_ban_naviges` with `cc_game_mis_operate` = 1, read by
`DisplayPolicy.requestTransientBars`; global keys, on only while that game is in front).

What raises the rate is Nubia's **game scene**: while a game with TOUCH MAX is in front, Game Space sets
`Settings.Global nubia_game_scene = 1` (Nubia's own Game Space does this; the global ROM has nobody to), and the ROM's
`GameModeController` → `LcdTouchController` puts the game's touch params on the driver. **MEASURE IN A GAME** reads the panel's own kernel events (`getevent`, through Shizuku) for 20 s while you play, so it shows the real report rate inside any game. Long press on it: a scan of
the touch setup, copied for a report.

## FPS on the overlay

With Shizuku the overlay shows **FPS**: SurfaceFlinger's page-flip count (`service call SurfaceFlinger 1013`) per
second, so every frame the screen composes - the game's own rate, plus anything else that changes on screen.

## What else turns on for a listed game

Nubia's game features: protection against accidental navigation gestures, notifications shown as bubbles, calls held
back during play, and for "huge" games background apps may be closed. Uninstall the app and everything is as before.

Only tested on the Z50S Pro so far; other Nubia / Red Magic / ZTE phones with a global ROM may work the same way.
Phones with Nubia's own Game Space installed do not need this (the app says so).
