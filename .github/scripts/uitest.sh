#!/usr/bin/env bash
# Pokreće testove na emulatoru i skuplja snimke zaslona, ispis testova i rušenja.
set -u
mkdir -p out/shots
./gradlew installDebug installDebugAndroidTest --no-daemon -q 2>&1 | tail -20
adb shell am instrument -w -r -e class com.egredzija.wemail.SmokeTest \
  com.egredzija.wemail.test/androidx.test.runner.AndroidJUnitRunner > out/instrument.txt 2>&1
cat out/instrument.txt | grep -E "INSTRUMENTATION_STATUS: (test|stack)=|INSTRUMENTATION_STATUS_CODE|OK \(|FAILURES|Tests run" | head -80
adb pull /sdcard/Android/data/com.egredzija.wemail/files/shots out/ >/dev/null 2>&1 || true
adb logcat -d > out/logcat.txt
grep -n -A25 "FATAL EXCEPTION" out/logcat.txt > out/crashes.txt || true
echo "Rušenja: $(grep -c 'FATAL EXCEPTION' out/logcat.txt)"
# Workflow ne smije javiti uspjeh ako se testovi nisu pokrenuli ili su pali.
grep -q "^OK (" out/instrument.txt || { echo "::error::Testovi na emulatoru nisu prošli (vidi granu test-results)"; exit 1; }
