# Lumen

A small Android TV launcher. Continue watching, a row of favourites, things to explore, and everything else under All apps. The background is plain dark unless you give it a picture. Nothing in here is paid.

Lumen is free software under the [GNU GPL v3](LICENSE).

## What it shows

- **Continue watching**, from Android's Watch Next list, for the app you opened last. The row is named after the app, such as "Continue watching · Jellyfin". VLC's row holds the files you haven't finished: each series appears once, at the episode watched last, with names read from the file name.
- **Favourites**, in the order you set. Long-press a card to move it, take it off the row, or open its system app info.
- **Explore**, under the favourites. Press Down for:
  - Continue watching for your other apps.
  - New videos from SmartTube's Subscriptions. It works without a Google account: see [SmartTube](#smarttube).
  - What apps suggest on the home screen, such as Jellyfin's latest films and new episodes. The apps you opened last come first, and a title shows only once. Hiding an app hides its suggestions.
- **All apps**, a six-column grid. Long-press to pin or unpin, hide, open app info, or uninstall. Hidden apps sit behind "Show hidden apps".
- **Clock** in the top right, following the 12- or 24-hour setting.
- **Wallpaper** from a file or an http(s) URL. Leave it unset and Lumen draws its own dark background.

The stock remote's Back button does nothing on the home rows. Home brings you back to the first card.

## Mouse and keyboard

A wireless keyboard with a touchpad works alongside the remote.

| Input | Does |
|---|---|
| Move the pointer | Focuses the card or menu item under it |
| Click | Opens it |
| Right-click, or click and hold | Opens the card's menu |
| Click beside a menu | Closes it |
| Wheel or two-finger scroll | Scrolls the page and the grid |
| Shift and the wheel, or two fingers sideways | Scrolls the row under the pointer |
| Arrow keys and Enter | Same as the remote. Hold Enter for the menu |
| Esc | Back |

All apps shows a back arrow beside its title while the mouse is in use.

## SmartTube

SmartTube keeps its own subscriptions on the device, so new uploads can show up here without a Google account. Hold OK on a video in SmartTube and choose "Subscribe to the channel" (it may read "Subscribe/Unsubscribe from the channel").

SmartTube updates the list about every 15 minutes, and only publishes it when it finds a launcher it knows. Lumen is not on its list, so keep Projectivy or the stock launcher installed. "Disable Channels service" in SmartTube's settings must be off.

## Install

Turn on Network debugging on the Shield (Settings, Device Preferences, Developer options), then run this from a computer with `adb`:

```sh
tools/setup-shield.sh <shield-ip>
```

It installs the latest release and makes Lumen the home screen. To do that it disables the stock launcher, because Android ignores any other home app while that one is enabled. `tools/setup-shield.sh <shield-ip> --undo` puts the stock one back.

## Updates

Lumen checks GitHub for a new release every few hours. When there is one, an Update button appears beside the clock: press Up to reach it, then choose Install on Android's confirmation. Cancel is highlighted first.

Android only installs an update signed with the same key as the app it replaces. Debug builds use another key, so they don't check.

To publish one, commit your changes and run:

```sh
./release.sh 0.2.0 "What changed"
```

The signing key lives in `~/.android/lumen`, outside this repo. Back it up. Without it, nobody who has Lumen installed can be sent another update.

## Build

With JDK 21 (Gradle 8.14 will not start on newer JDKs):

```sh
export JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home
./gradlew :app:assembleRelease
tools/setup-shield.sh <shield-ip> app/build/outputs/apk/release/app-release.apk
```

`READ_TV_LISTINGS` is what lets the Continue watching row see other apps' programmes. Without it, that row asks for the permission instead of listing titles. The first launch also requests it on screen.

## config.json

Lumen keeps its settings in

```
/sdcard/Android/data/io.github.kylephillipsau.lumen/files/config.json
```

so you can edit them with `adb push`. A bad edit is ignored and the last good file stays in effect. The file is re-read when you come back to Home. You can also reload immediately:

```sh
adb shell am broadcast -n io.github.kylephillipsau.lumen/.ReloadReceiver -a io.github.kylephillipsau.lumen.RELOAD
```

```json
{
  "favorites": ["org.jellyfin.androidtv", "org.smarttube.stable", "org.videolan.vlc"],
  "hidden": [],
  "continueWatching": { "enabled": true, "apps": [] },
  "vlc": { "enabled": true },
  "newVideos": { "enabled": true },
  "explore": { "enabled": true },
  "wallpaper": { "image": null, "dim": 0.45 },
  "dashboard": null,
  "clock": true,
  "showNonTvApps": false
}
```

| Field | Meaning |
|---|---|
| `favorites` | Package names on the home row, left to right. |
| `hidden` | Package names left out of All apps. |
| `continueWatching.enabled` | Turn Continue watching off for every app but VLC. |
| `continueWatching.apps` | Only show these packages. An empty list shows every app that published a programme. |
| `vlc.enabled` | Turn VLC's row off. |
| `newVideos.enabled` | Turn SmartTube's row off. |
| `explore.enabled` | Turn off what apps suggest. |
| `wallpaper.image` | A file name in the same folder, or an `http`/`https` URL. `null` is the built-in dark background. |
| `wallpaper.dim` | Black overlay on the picture. `0` leaves it alone, `1` is black. |
| `dashboard` | An `http` or `https` page, shown from a tile on the home row. `null` hides the tile. A Grafana public dashboard works here. |
| `clock` | Show or hide the clock. |
| `showNonTvApps` | Also list phone apps that have no TV banner. |

On the first launch, if this file does not exist yet, Lumen pins the media apps it finds from a short built-in list (Jellyfin, Plex, Kodi, Netflix, YouTube, SmartTube, Disney+, Prime Video, VLC).

Push a wallpaper like this. `dim` is optional.

```sh
DEST=/sdcard/Android/data/io.github.kylephillipsau.lumen/files
adb push wallpaper.jpg $DEST/wallpaper.jpg
adb push config.json $DEST/config.json
adb shell am broadcast -n io.github.kylephillipsau.lumen/.ReloadReceiver -a io.github.kylephillipsau.lumen.RELOAD
```

In that config, `"image": "wallpaper.jpg"`. Replacing the file and sending the broadcast again picks up the new picture.

## Licence

Copyright (C) Kyle Phillips. See [LICENSE](LICENSE). You can redistribute and modify Lumen under the terms of the GNU General Public License version 3, or any later version published by the Free Software Foundation.
