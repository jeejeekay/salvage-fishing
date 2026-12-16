#!/usr/bin/env bash
# Starts a real client on a virtual screen (software rendering). src/selftest plays a scripted dive on top of
# the title screen; this takes a picture of the window every two seconds while it runs.
sudo apt-get update -qq > /dev/null 2>&1
sudo apt-get install -y -qq xvfb imagemagick x11-utils xdotool libgl1-mesa-dri libglx-mesa0 libopenal1 > /dev/null 2>&1
mkdir -p run/demo "$OUT/shots"
cat > run/demo/options.txt <<'P'
onboardAccessibility:false
skipMultiplayerWarning:true
tutorialStep:none
narrator:0
soundCategory_master:0.0
guiScale:2
fullscreen:false
pauseOnLostFocus:false
P
export LIBGL_ALWAYS_SOFTWARE=1 GALLIUM_DRIVER=llvmpipe MESA_GL_VERSION_OVERRIDE=4.5 MESA_GLSL_VERSION_OVERRIDE=450
Xvfb :99 -screen 0 854x480x24 -nolisten tcp > /dev/null 2>&1 &
export DISPLAY=:99
sleep 2
( timeout 1200 ./gradlew runDemoClient --console=plain > "$RUNNER_TEMP/demo-run.log" 2>&1; echo $? > "$RUNNER_TEMP/demo.code" ) &
n=0; waited=0
while [ ! -f "$RUNNER_TEMP/demo.code" ] && [ "$waited" -lt 1200 ]; do
  sleep 1; waited=$((waited + 1))
  # Versions where items only exist inside a world: click the title screen's "Create Test World" button (a
  # NeoForge development button) every few seconds until the scripted dive starts.
  if [ -f ../.ci/demo-world ] && [ ! -f run/demo/demo-started.txt ] && [ $((waited % 4)) -eq 0 ] && xwininfo -root -tree 2>/dev/null | grep -qi minecraft; then
    [ $((waited % 20)) -eq 0 ] && import -window root "$OUT/before-$waited.png" 2>/dev/null
    xdotool mousemove 325 347 click 1 2>/dev/null
  fi
  if [ -f run/demo/demo-started.txt ] && [ "$n" -lt 45 ]; then
    # the first picture is the whole window; the rest are cut down to the dive in the middle to keep them small
    if [ "$n" -eq 0 ]; then import -window root "$OUT/shots/00.png" 2>/dev/null
    else import -window root -crop 400x480+227+0 +repage "$OUT/shots/$(printf '%02d' $n).png" 2>/dev/null; fi
    n=$((n + 1))
  fi
done
echo "client exit code: $(cat "$RUNNER_TEMP/demo.code" 2>/dev/null || echo 'still running, stopped waiting')  pictures: $n"
tail -120 "$RUNNER_TEMP/demo-run.log" > "$OUT/demo-run.log"
grep -nE "salvagefishing|Exception|ERROR|FATAL|Caused by|OpenGL|GL_|Renderer" "$RUNNER_TEMP/demo-run.log" | head -150 > "$OUT/demo-notable.log"
for f in demo-done.txt demo-failed.txt; do [ -f "run/demo/$f" ] && cp "run/demo/$f" "$OUT/"; done
if [ -f run/demo/demo-done.txt ]; then
  echo "::notice title=screenshots::$n pictures taken (branch ci-out)"
else
  echo "::warning title=screenshots::the scripted dive did not finish (see ci-out: demo-run.log)"
  exit 1
fi
