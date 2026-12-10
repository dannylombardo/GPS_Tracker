#!/usr/bin/env bash
# Installs the app, seeds demo data into its database and takes the screenshots.
set -x
PKG=com.dannylombardo.gpstracker
# Give the emulator time to settle so the launcher doesn't throw "isn't responding" dialogs.
adb wait-for-device
sleep 30
adb shell settings put global hide_error_dialogs 1 || true
adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS || true
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell settings put system time_12_24 12 || true
# The welcome steps only show before location is allowed.
adb shell cmd uimode night no
python3 .github/screenshots/shoot.py welcome
for p in ACCESS_FINE_LOCATION ACCESS_COARSE_LOCATION ACCESS_BACKGROUND_LOCATION ACTIVITY_RECOGNITION POST_NOTIFICATIONS BLUETOOTH_CONNECT; do
  adb shell pm grant $PKG android.permission.$p || true
done
adb shell settings put system time_12_24 12 || true
# First launch creates the database.
adb shell am start -n $PKG/.ui.MainActivity
sleep 12
adb shell am force-stop $PKG
sleep 2
mkdir -p seed
for f in gps_tracker.db gps_tracker.db-wal gps_tracker.db-shm; do
  adb exec-out run-as $PKG cat databases/$f > seed/$f || rm -f seed/$f
  [ -s seed/$f ] || rm -f seed/$f
done
ls -la seed
python3 .github/screenshots/seed.py seed/gps_tracker.db
adb push seed/gps_tracker.db /data/local/tmp/gps_tracker.db
adb shell chmod 644 /data/local/tmp/gps_tracker.db
adb shell run-as $PKG rm -f databases/gps_tracker.db-wal databases/gps_tracker.db-shm
adb shell run-as $PKG cp /data/local/tmp/gps_tracker.db databases/gps_tracker.db
adb shell cmd uimode night no
python3 .github/screenshots/shoot.py light
adb shell cmd uimode night yes
python3 .github/screenshots/shoot.py dark
python3 .github/screenshots/looks.py
true
