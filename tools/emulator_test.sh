#!/bin/bash
# Runs on the CI emulator: install, self test, collect screenshots and the log.
mkdir -p ci-out
adb logcat -c
adb install -r app/build/outputs/apk/debug/app-debug.apk || exit 1
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk || exit 1
adb shell pm grant com.rin.videomaker android.permission.POST_NOTIFICATIONS
adb shell am instrument -w com.rin.videomaker.test/androidx.test.runner.AndroidJUnitRunner | tee ci-out/test.txt
for n in 1_main 2_transitions 3_effects 4_export 5_style 6_progress 7_done; do
  adb exec-out run-as com.rin.videomaker cat files/shot_$n.png > ci-out/shot_$n.png
done
adb logcat -d | grep -E "RinVM|RinTest|AndroidRuntime" | tail -400 > ci-out/logcat.txt
# the release APK must install and start too
adb uninstall com.rin.videomaker
adb install app/build/outputs/apk/release/app-release.apk || exit 1
adb shell am start -W -n com.rin.videomaker/.MainActivity
sleep 5
adb shell pidof com.rin.videomaker || { echo "release app is not running" | tee -a ci-out/test.txt; exit 1; }
grep -q "^OK (" ci-out/test.txt
