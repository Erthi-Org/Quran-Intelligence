#!/usr/bin/env bash
set -euo pipefail

./gradlew --no-daemon --dependency-verification strict :app:connectedDebugAndroidTest

# External media availability is tracked separately from the deterministic emulator suite.
if [[ "$1" == 29 ]]; then
    mkdir -p build/evidence
    log=build/evidence/live-audio.txt
    adb install -r -t app/build/outputs/apk/debug/app-debug.apk
    adb install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
    if ! timeout 280 adb shell am instrument -w -r -e erthiLiveAudio 1 \
        -e class org.erthi.quran.RecitationNetworkTest \
        org.erthi.quran.test/androidx.test.runner.AndroidJUnitRunner > "$log" 2>&1 ||
        ! grep -Fq 'OK (2 tests)' "$log"; then
        echo '::warning::External live audio probe incomplete. See live-audio.txt.'
    fi
    rg 'ERTHI_HTTPS_RECITER|OK \(2 tests\)|FAILURES|INSTRUMENTATION_FAILED' "$log" || true
fi
