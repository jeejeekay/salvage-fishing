#!/usr/bin/env bash
# Runs a Gradle command. Keeps the useful part of its output in $OUT/<label>.log and, if it fails, also shows it
# as an error on the commit's checks.
# usage: gradle-run.sh <label> <gradle args...>
label="$1"; shift
log="$(mktemp)"
./gradlew "$@" --console=plain 2>&1 | tee "$log"
code=${PIPESTATUS[0]}
{
  echo "exit code $code"
  echo "===== errors"
  grep -nE -A4 "\.java:[0-9]+: error:|^e: |What went wrong|Could not |Caused by|Exception" "$log" | grep -vE "^[0-9]+[-:]> (Task|Configure)" | head -400
  echo "===== warnings (first 40)"
  grep -E "\.java:[0-9]+: warning:" "$log" | head -40
  echo "===== last 80 lines"
  tail -80 "$log"
} > "$OUT/$label.log"
if [ "$code" -ne 0 ]; then
  msg=$(grep -E "\.java:[0-9]+: error:|What went wrong|Could not |Caused by" "$log" | head -40 | sed 's/%/%25/g' | awk '{printf "%s%%0A", $0}')
  echo "::error title=${label} failed::${msg}"
fi
exit "$code"
