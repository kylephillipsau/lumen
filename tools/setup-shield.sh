#!/bin/zsh
# Put Lumen on a Shield over the network and make it the home screen.
#   tools/setup-shield.sh <ip>            install the latest GitHub release
#   tools/setup-shield.sh <ip> <apk>      install a local APK
#   tools/setup-shield.sh <ip> --undo     go back to the stock home screen
# Turn on Network debugging on the Shield first, and accept the prompt on the TV.
set -eu

pkg=io.github.kylephillipsau.lumen
stock=com.google.android.tvlauncher
latest=https://github.com/kylephillipsau/lumen/releases/latest/download/lumen.apk
files=/sdcard/Android/data/$pkg/files
[[ $# -ge 1 ]] || { sed -n '2,6p' "$0"; exit 1 }

[[ $1 == *:* ]] && ANDROID_SERIAL=$1 || ANDROID_SERIAL=$1:5555
export ANDROID_SERIAL
adb connect $ANDROID_SERIAL
[[ $(adb get-state 2>/dev/null) == device ]] || { echo "Not connected. Accept the prompt on the TV, then run this again."; exit 1 }

if [[ ${2:-} == --undo ]]; then
  adb shell pm enable $stock
  adb shell cmd package set-home-activity $stock/.MainActivity
  adb shell input keyevent KEYCODE_HOME
  exit
fi

tmp=$(mktemp -d)
trap 'rm -rf $tmp' EXIT
apk=${2:-}
if [[ -z $apk ]]; then
  apk=$tmp/lumen.apk
  curl -fsSL $latest -o $apk
fi

if ! out=$(adb install -r $apk 2>&1); then
  # A build signed with another key, such as a debug one, has to go first. Keep its settings.
  [[ $out == *INSTALL_FAILED_UPDATE_INCOMPATIBLE* ]] || { echo $out; exit 1 }
  adb pull $files/. $tmp/files
  adb uninstall $pkg
  adb install $apk
  adb shell am start -W -n $pkg/.MainActivity >/dev/null
  adb push $tmp/files/. $files/
  adb shell am broadcast -n $pkg/.ReloadReceiver -a $pkg.RELOAD >/dev/null
fi

adb shell pm grant $pkg android.permission.READ_TV_LISTINGS
# Lets Lumen offer its own updates without a trip through Settings.
adb shell appops set $pkg REQUEST_INSTALL_PACKAGES allow
# Android ignores any other home app while the stock one is enabled.
adb shell pm disable-user --user 0 $stock >/dev/null
adb shell cmd package set-home-activity $pkg/.MainActivity
adb shell input keyevent KEYCODE_HOME
echo "Lumen $(adb shell dumpsys package $pkg | sed -n 's/.*versionName=//p' | head -1) is the home screen."
