#!/usr/bin/env bash
# No assets, network use by the APK, public logs with user data, or publishing.
set -euo pipefail
export PATH="$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$ANDROID_HOME/cmdline-tools/latest/bin:$PATH"
BASE=${RUNNER_TEMP:-/tmp}
export ANDROID_AVD_HOME="$BASE/pool-ci-avds"
mkdir -p "$ANDROID_AVD_HOME"
printf 'no\n' | avdmanager create avd --force --name pool-ci --package 'system-images;android-34;default;x86_64'
adb start-server
emulator -avd pool-ci -port 5556 -accel on -gpu swiftshader_indirect -no-window -no-audio -no-snapshot -no-boot-anim -no-metrics > "$BASE/pool-emulator.log" 2>&1 &
emu=$!
run(){ timeout 75 adb -s emulator-5556 "$@"; }
finish(){
  result=$?
  if [ "$result" -ne 0 ]; then
    tail -45 "$BASE/pool-emulator.log" || true
    run logcat -d -t 300 -s AndroidRuntime:E ActivityManager:W PoolOverlay:W || true
  fi
  kill "$emu" 2>/dev/null || true
}
trap finish EXIT
timeout 240 adb -s emulator-5556 wait-for-device
ready=0
for attempt in {1..60}; do
  kill -0 "$emu" || break
  boot=$(timeout 8 adb -s emulator-5556 shell getprop sys.boot_completed | tr -d '\r' || true)
  if [[ "$boot" == 1 ]]; then ready=1;break;fi
  sleep 3
done
[[ "$ready" == 1 ]]
run shell wm size 432x960
run shell wm density 240
run shell input keyevent 82
apk=PoolOverlay/app/build/outputs/apk/debug/app-debug.apk
pkg=$("$ANDROID_HOME/build-tools/35.0.0/aapt2" dump packagename "$apk")
[[ "$pkg" =~ ^io\.pooloverlay\.app([.]preview)?$ ]]
run install --no-streaming -r "$apk"
run shell appops set "$pkg" SYSTEM_ALERT_WINDOW allow
main=$(run shell cmd package resolve-activity --brief "$pkg" | tr -d '\r' | tail -1)
[[ "$main" == "$pkg/"* ]]
run logcat -c
run shell am start -W -n "$main"
run shell pidof "$pkg"
run shell uiautomator dump /data/local/tmp/pool-smoke.xml
run pull /data/local/tmp/pool-smoke.xml "$BASE/pool-smoke.xml"
python3 - "$BASE/pool-smoke.xml" <<'PY'
import re,sys,xml.etree.ElementTree as ET
root=ET.parse(sys.argv[1])
for node in root.iter('node'):
    text=node.get('text','').casefold()
    if 'запустить' in text and 'захват' in text and 'без захвата' not in text:
        x0,y0,x1,y1=map(int,re.findall(r'\d+',node.get('bounds','')))
        open(sys.argv[1]+'.coords','w').write(f'{(x0+x1)//2} {(y0+y1)//2}')
        break
else:
    raise SystemExit('Missing Android capture launch control')
PY
read -r x y < <(cat "$BASE/pool-smoke.xml.coords"; echo)
run shell input tap "$x" "$y"
seen=0
for attempt in {1..8}; do
  sleep 2
  run shell uiautomator dump /data/local/tmp/pool-smoke.xml || continue
  run pull /data/local/tmp/pool-smoke.xml "$BASE/pool-smoke.xml" || continue
  if grep -q 'com.android.systemui' "$BASE/pool-smoke.xml" &&
     grep -Eiq 'record|share|cast|запис|трансляц' "$BASE/pool-smoke.xml"; then
    seen=1; break
  fi
done
[[ "$seen" == 1 ]]
run shell input keyevent 4
echo "Android 14: APK installed, app launched, OS consent dialog opened and cancelled."
echo "This smoke test does not validate capture output, picture recognition or live game."
