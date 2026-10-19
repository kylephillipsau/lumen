# Lumen

A small Android TV launcher. Continue watching, a row of favourites, and everything else under All apps. The background is plain dark unless you give it a picture. Nothing in here is paid.

Lumen is free software under the [GNU GPL v3](LICENSE).

## What it shows

- **Continue watching**, from Android's Watch Next list. On this setup that list is filled by Jellyfin. Open a card to resume in the app that published it.
- **Favourites**, in the order you set. Long-press a card to move it, take it off the row, or open its system app info.
- **All apps**, a six-column grid. Long-press to pin or unpin, hide, open app info, or uninstall. Hidden apps sit behind "Show hidden apps".
- **Clock** in the top right, following the 12- or 24-hour setting.
- **Wallpaper** from a file or an http(s) URL. Leave it unset and Lumen draws its own dark background.

The stock remote's Back button does nothing on the home rows. Home brings you back to the first card.

## Install

The debug build is what you sideload. From this directory, with JDK 21 (Gradle 8.14 will not start on newer JDKs):

```sh
export JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home
./gradlew :app:assembleDebug
```

Point `adb` at the Shield, then install and make Lumen the home app. `set-home-activity` has to happen before you press Home, or Android shows a chooser. Projectivy can stay installed as a fallback.

```sh
export ANDROID_SERIAL=172.16.1.124:5555
adb install -r -t app/build/outputs/apk/debug/app-debug.apk
adb shell pm grant io.github.kylephillipsau.lumen android.permission.READ_TV_LISTINGS
adb shell cmd package set-home-activity io.github.kylephillipsau.lumen/.MainActivity
```

`READ_TV_LISTINGS` is what lets the Continue watching row see other apps' programmes. Without it, that row asks for the permission instead of listing titles. The first launch also requests it on screen.

A release build would need its own keystore. Switching from this debug signature to a release signature means uninstalling first.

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
  "wallpaper": { "image": null, "dim": 0.45 },
  "clock": true,
  "showNonTvApps": false
}
```

| Field | Meaning |
|---|---|
| `favorites` | Package names on the home row, left to right. |
| `hidden` | Package names left out of All apps. |
| `continueWatching.enabled` | Turn the top row off. |
| `continueWatching.apps` | Only show these packages. An empty list shows every app that published a programme. |
| `wallpaper.image` | A file name in the same folder, or an `http`/`https` URL. `null` is the built-in dark background. |
| `wallpaper.dim` | Black overlay on the picture. `0` leaves it alone, `1` is black. |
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
