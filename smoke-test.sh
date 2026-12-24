#!/usr/bin/env bash
# Opens the main screens on an emulator, and prints small screenshots in the log as base64.
# Usage: smoke-test.sh APK OUT_DIR SCRIPTS_DIR, run in the emulator step of the workflow.
set -u
APK=$1
OUT=$2
HERE=$3
PKG=io.github.pichken.detelina
ACTIVITY=$PKG/.MainActivity
. "$HERE/lib.sh"

init_device
adb install -r "$APK" || { log "FAIL: install"; touch "$OUT/failed"; exit 0; }
adb logcat -c
# Android explains full screen the first time, that covers the pictures
adb shell settings put secure immersive_mode_confirmations confirmed

adb shell am start -W -n "$ACTIVITY"
shot start 8
if ! alive; then
    log "FAIL: the app does not start"
else
    # The network of the emulator can be late
    for _ in $(seq 12); do
        dump
        python3 "$HERE/ui.py" "$OUT/current.xml" text '^/3/$' > /dev/null && break
        sleep 3
    done
    tap text 'Filteri' last && shot filters
    tap text 'Praćeno' last && shot watched
    tap text 'Opcije' last && shot settings
    adb shell input swipe $((WIDTH * 9 / 10)) $((HEIGHT / 4)) 0 $((HEIGHT / 4)) 300
    adb shell input swipe $((WIDTH * 9 / 10)) $((HEIGHT / 4)) 0 $((HEIGHT / 4)) 300
    sleep 1
    tap text 'Kafana' && shot kafana
    tap text 'Bordovi' last
    type_into class 'EditText$' po
    shot search
    tap text '^/po/' && shot catalog 7
    tap content-desc '^Prikaz i redosled$' && shot view-menu
    tap text '^Lista$' && shot catalog-list 4
    tap content-desc '^Prikaz i redosled$' && tap text '^Zid slika$' && shot catalog-wall 4

    THREAD=$(first_thread po)
    open_url "https://boards.4chan.org/po/thread/$THREAD"
    shot thread 7
    tap content-desc '^Prati$' && shot permission
    [ "$API" -ge 33 ] && tap resource-id 'permission_allow_button$'
    tap content-desc '^Galerija$' && shot gallery 5
    adb shell input tap $((WIDTH / 6)) $((HEIGHT / 5))
    shot image 6
    adb shell input swipe $((WIDTH * 9 / 10)) $((HEIGHT / 2)) $((WIDTH / 10)) $((HEIGHT / 2)) 200
    shot image-next 5
    adb shell input swipe $((WIDTH / 2)) $((HEIGHT / 3)) $((WIDTH / 2)) $((HEIGHT * 4 / 5)) 300
    shot swiped-down
    if python3 "$HERE/ui.py" "$OUT/current.xml" text '^Galerija · ' > /dev/null; then
        log "swiping down closes the image"
    else
        log "FAIL: swiping down does not close the image"
    fi
    back; back

    # The board for videos
    THREAD=$(first_thread wsg)
    open_url "https://boards.4chan.org/wsg/thread/$THREAD"
    shot video-thread 6
    # Read a bit, it has to continue there after the restart
    for _ in 1 2 3; do adb shell input swipe $((WIDTH / 2)) $((HEIGHT * 3 / 4)) $((WIDTH / 2)) $((HEIGHT / 4)) 200; done
    shot video-thread-read 3
    WATCHED=$THREAD
    tap content-desc '^Galerija$' && sleep 3
    adb shell input tap $((WIDTH / 6)) $((HEIGHT / 5))
    shot video 9
    for _ in 1 2 3 4; do
        adb shell input swipe $((WIDTH * 9 / 10)) $((HEIGHT / 2)) $((WIDTH / 10)) $((HEIGHT / 2)) 150
        sleep 1
    done
    shot video-after-swipes 8
    # Everything must still be there after a restart
    adb shell am force-stop "$PKG"
    adb shell am start -W -n "$ACTIVITY" > /dev/null
    sleep 4
    tap text 'Praćeno' last && shot watched-thread 5
    open_url "https://boards.4chan.org/wsg/thread/$WATCHED"
    shot continue-reading 6
    back

    # A dot is in every file name, so only the picture of the first post may be left
    tap text 'Filteri' last
    tap content-desc '^Novi filter$' && sleep 1
    tap class 'EditText$' && sleep 1
    adb shell input text .
    shot filter-dialog
    tap text '^Sačuvaj$' && shot filter-saved
    THREAD=$(first_thread po)
    open_url "https://boards.4chan.org/po/thread/$THREAD"
    shot filtered-thread 6
    tap content-desc '^Galerija$' && shot filtered-gallery 3
    if python3 "$HERE/ui.py" "$OUT/current.xml" text '^Galerija · 1$' > /dev/null; then
        log "filtered pictures are not in the gallery"
    else
        log "FAIL: filtered pictures are in the gallery"
    fi
fi

check_crashes "$PKG" || touch "$OUT/failed"
grep -q '^FAIL' "$STEPS" && touch "$OUT/failed"

echo "=== CRASH LOG"
head -c 20000 "$OUT/crash.txt"
echo "=== WARNINGS"
grep -E 'ExoPlayer|MediaCodec|AndroidRuntime|coil|OkHttp' "$OUT/logcat.txt" | grep -E ' [WE] ' | tail -40
python3 -m pip install -q --break-system-packages pillow
python3 - "$OUT" <<'PY'
import base64, glob, io, sys
from PIL import Image
for path in sorted(glob.glob(sys.argv[1] + '/*.png')):
    try:
        image = Image.open(path).convert('RGB')
    except Exception as e:
        print('bad', path, e)
        continue
    image.thumbnail((400, 900))
    data = io.BytesIO()
    image.save(data, 'JPEG', quality=60)
    print('=== SHOT', path.split('/')[-1], base64.b64encode(data.getvalue()).decode())
PY
exit 0
