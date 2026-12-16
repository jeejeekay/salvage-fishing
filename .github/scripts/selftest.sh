#!/usr/bin/env bash
# Starts a dedicated server with the mod. src/selftest runs its checks once the server is up, writes
# run/selftest/selftest.txt and stops the server.
mkdir -p run/selftest
echo "eula=true" > run/selftest/eula.txt
cat > run/selftest/server.properties <<'P'
level-type=minecraft\:flat
generate-structures=false
online-mode=false
max-tick-time=-1
spawn-protection=0
P
timeout 900 ./gradlew runSelftestServer --console=plain > "$RUNNER_TEMP/selftest-run.log" 2>&1
echo "gradle exit code $?"
tail -150 "$RUNNER_TEMP/selftest-run.log" > "$OUT/selftest-run.log"
grep -nE "salvagefishing|Exception|ERROR|FATAL|Caused by|\[selftest\]" "$RUNNER_TEMP/selftest-run.log" | head -200 > "$OUT/selftest-notable.log"
[ -f run/selftest/logs/latest.log ] && tail -300 run/selftest/logs/latest.log > "$OUT/selftest-latest.log"
if [ ! -f run/selftest/selftest.txt ]; then
  echo "::error title=self-test::the server never got as far as the checks (see ci-out: selftest-run.log)"
  exit 1
fi
cp run/selftest/selftest.txt "$OUT/selftest.txt"
cat run/selftest/selftest.txt
if grep -q "^RESULT PASS" run/selftest/selftest.txt; then
  echo "::notice title=self-test::$(grep -c '^PASS' run/selftest/selftest.txt) checks passed"
else
  echo "::error title=self-test::$(grep '^FAIL' run/selftest/selftest.txt | head -20 | sed 's/%/%25/g' | awk '{printf "%s%%0A", $0}')"
  exit 1
fi
