#!/usr/bin/env bash
# Usage: tools/run.sh <label> [gradle -P args...] — cleans, runs the debug XML report and lists the methods.
set -euo pipefail
cd "$(dirname "$0")/.."
label=$1; shift
./gradlew clean :lib:koverXmlReportDebug --rerun-tasks -q "$@" >"build-$label.log" 2>&1 || { tail -30 "build-$label.log"; exit 1; }
mkdir -p results
cp lib/build/reports/kover/reportDebug.xml "results/$label.xml"
python3 -I tools/methods.py "results/$label.xml" | tee "results/$label.txt"
ls -l lib/build/test-results/testDebugUnitTest/*.xml | head -3
grep -h -o 'tests="[0-9]*" skipped="[0-9]*" failures="[0-9]*"' lib/build/test-results/testDebugUnitTest/*.xml
