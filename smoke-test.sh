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
    sleep 1
    tap content-desc '^Izaberi bordove$' && sleep 1
    tap text '^Sakrij sve$'
    tap text '^Advice$'
    tap text '^/an/$' && shot choose-boards
    tap text '^Gotovo$' && shot fewer-boards
    if python3 "$HERE/ui.py" "$OUT/current.xml" text '^/3/$' > /dev/null; then
        log "FAIL: hidden boards are in the list"
    else
        log "hidden boards are not in the list"
    fi
    type_into class 'EditText$' po
    shot search
    tap text '^/po/' && shot catalog 7
    if adb shell dumpsys input_method | grep -q 'mInputShown=true'; then log "FAIL: the keyboard stays open"; fi
    tap content-desc '^Dodaj tab$'
    tap text '^Prikaz: ' && shot view-menu
    tap text '^Mreža$' && shot catalog-grid 4
    tap text '^Prikaz: ' && tap text '^Zid slika$' && shot catalog-wall 4
    tap text '^Prikaz: ' && tap text '^Lista$' && sleep 2

    # The picture in the list opens the file, not the thread
    adb shell input tap $((WIDTH / 9)) $((HEIGHT * 46 / 100))
    shot catalog-media 5
    if python3 "$HERE/ui.py" "$OUT/current.xml" text '^Thread$' > /dev/null; then
        log "a picture in the board opens the file"
    else
        log "FAIL: a picture in the board does not open the file"
    fi
    tap text '^Thread$' && shot thread-from-media 5
    back; sleep 1; back; sleep 1

    THREAD=$(first_thread po)
    open_url "https://boards.4chan.org/po/thread/$THREAD"
    shot thread 7
    # Hold the swipe halfway for a picture, then finish it
    adb shell input motionevent DOWN $((WIDTH * 3 / 10)) $((HEIGHT / 2))
    for x in 32 36 42 48 54 60 66 72; do adb shell input motionevent MOVE $((WIDTH * x / 100)) $((HEIGHT / 2)); done
    adb exec-out screencap -p > "$OUT/$(printf %02d $step)-swipe-half.png"
    for x in 80 88 95; do adb shell input motionevent MOVE $((WIDTH * x / 100)) $((HEIGHT / 2)); done
    adb shell input motionevent UP $((WIDTH * 95 / 100)) $((HEIGHT / 2))
    shot swiped-back 3
    if python3 "$HERE/ui.py" "$OUT/current.xml" text '^Prikaz: ' > /dev/null; then
        log "swiping right goes back"
    else
        log "FAIL: swiping right does not go back"
    fi
    open_url "https://boards.4chan.org/po/thread/$THREAD"
    sleep 5
    adb shell input swipe $((WIDTH * 3 / 4)) $((HEIGHT * 7 / 10)) $((WIDTH * 3 / 4)) $((HEIGHT * 7 / 10)) 900
    tap text '^Sakrij ovakve$' && shot filter-from-post
    tap text '^Otkaži$'
    tap content-desc '^Prati$' && shot permission
    [ "$API" -ge 33 ] && tap resource-id 'permission_allow_button$'
    tap content-desc '^Galerija$' && shot gallery 5
    adb shell input tap $((WIDTH / 6)) $((HEIGHT / 5))
    shot image 6
    adb shell input swipe $((WIDTH * 9 / 10)) $((HEIGHT / 2)) $((WIDTH / 10)) $((HEIGHT / 2)) 200
    shot image-next 5
    tap content-desc '^O fajlu$' && shot file-info 2
    if python3 "$HERE/ui.py" "$OUT/current.xml" text '^Dimenzije$' > /dev/null; then
        log "the file info shows"
    else
        log "FAIL: no file info"
    fi
    back; sleep 1
    adb shell input tap $((WIDTH / 2)) $((HEIGHT / 2))
    shot tapped-image 2
    if python3 "$HERE/ui.py" "$OUT/current.xml" text '^Galerija · ' > /dev/null; then
        log "a tap on the image goes back"
    else
        log "FAIL: a tap on the image does not go back"
    fi
    adb shell input tap $((WIDTH / 6)) $((HEIGHT / 5))
    sleep 3
    adb shell input swipe $((WIDTH / 2)) $((HEIGHT / 3)) $((WIDTH / 2)) $((HEIGHT * 4 / 5)) 300
    shot swiped-down
    if python3 "$HERE/ui.py" "$OUT/current.xml" text '^Galerija · ' > /dev/null; then
        log "swiping down closes the image"
    else
        log "FAIL: swiping down does not close the image"
    fi
    back; back

    # The board for videos
    THREAD=$(python3 - <<'PY'
import json, time, urllib.request

def get(path):
    time.sleep(1)
    request = urllib.request.Request('https://a.4cdn.org/wsg/' + path, headers={'User-Agent': 'Detelina test'})
    return json.load(urllib.request.urlopen(request, timeout=20))

threads = [t['no'] for page in get('catalog.json') for t in page['threads'] if not t.get('sticky') and t.get('images', 0) > 10]
for no in threads[:15]:
    files = [p for p in get(f'thread/{no}.json')['posts'] if p.get('tim') and not p.get('filedeleted')][:10]
    # Only wide videos, so that a stretched frame can be recognized
    if all(p['ext'] in ('.webm', '.mp4') and p['w'] > 1.3 * p['h'] for p in files):
        print(no, 'wide')
        break
else:
    print(threads[0])
PY
)
    [[ "$THREAD" == *wide ]] && touch "$OUT/wide"
    THREAD=${THREAD%% *}
    open_url "https://boards.4chan.org/wsg/thread/$THREAD"
    shot video-thread 6
    # Read a bit, it has to continue there after the restart
    for _ in 1 2 3; do adb shell input swipe $((WIDTH / 2)) $((HEIGHT * 3 / 4)) $((WIDTH / 2)) $((HEIGHT / 4)) 200; done
    shot video-thread-read 3
    # Opening from the thumbnail, the controls, and closing
    adb shell settings put global animator_duration_scale 1
    adb shell screenrecord --time-limit 9 --size 540x1170 /sdcard/zoom.mp4 &
    sleep 1.5
    tap content-desc '^Video$'
    sleep 2.5
    adb shell input tap $((WIDTH / 2)) $((HEIGHT / 3))
    sleep 1
    adb shell input keyevent 4
    wait $!
    adb pull /sdcard/zoom.mp4 "$OUT/zoom.mp4" > /dev/null
    WATCHED=$THREAD
    tap content-desc '^Galerija$' && sleep 3
    adb shell input tap $((WIDTH / 6)) $((HEIGHT / 5))
    shot video 9
    if python3 "$HERE/ui.py" "$OUT/current.xml" content-desc '^O fajlu$' > /dev/null; then
        log "FAIL: the controls show when a video starts"
    else
        log "a video starts without the controls"
    fi
    for _ in 1 2 3 4; do
        adb shell input swipe $((WIDTH * 9 / 10)) $((HEIGHT / 2)) $((WIDTH / 10)) $((HEIGHT / 2)) 150
        sleep 1
    done
    shot video-after-swipes 8
    # Every frame of the start of the next videos, to see that none is stretched
    adb shell screenrecord --time-limit 12 --size 540x1170 /sdcard/start.mp4 &
    sleep 2
    for _ in 1 2 3 4; do
        adb shell input swipe $((WIDTH * 9 / 10)) $((HEIGHT / 2)) $((WIDTH / 10)) $((HEIGHT / 2)) 150
        sleep 1.8
    done
    wait $!
    adb pull /sdcard/start.mp4 "$OUT/start.mp4" > /dev/null
    # Double tap on the right, hold, then a tap for the controls
    adb shell "input tap $((WIDTH * 3 / 4)) $((HEIGHT / 2)); input tap $((WIDTH * 3 / 4)) $((HEIGHT / 2))"
    shot video-double-tap 0
    adb shell input swipe $((WIDTH / 2)) $((HEIGHT / 2)) $((WIDTH / 2)) $((HEIGHT / 2)) 2500 &
    sleep 1.5
    shot video-fast 0
    wait $!
    adb shell input tap $((WIDTH / 2)) $((HEIGHT * 2 / 5))
    shot video-controls 1
    # Everything must still be there after a restart
    adb shell am force-stop "$PKG"
    adb shell am start -W -n "$ACTIVITY" > /dev/null
    sleep 4
    shot home-again 3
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

    # The update from a zip, up to the question of Android
    (cd "$(dirname "$APK")" && zip -q /tmp/aaa-detelina.zip "$(basename "$APK")")
    adb push /tmp/aaa-detelina.zip /sdcard/Download/ > /dev/null
    adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Download/aaa-detelina.zip > /dev/null
    adb shell am force-stop "$PKG"
    adb shell am start -W -n "$ACTIVITY" > /dev/null
    tap text 'Opcije' last
    sleep 1
    adb shell input swipe $((WIDTH / 2)) $((HEIGHT * 3 / 4)) $((WIDTH / 2)) $((HEIGHT / 4)) 300
    tap text 'Ažuriraj iz fajla' && shot update-picker 4
    tap text 'aaa-detelina.zip' && shot update-question 4
    tap text '^Instaliraj$' && shot update-install 4
fi

check_crashes "$PKG" || touch "$OUT/failed"
grep -q '^FAIL' "$STEPS" && touch "$OUT/failed"

echo "=== CRASH LOG"
head -c 20000 "$OUT/crash.txt"
echo "=== VIDEO TIMES"
grep -oE "Video plays after [0-9]+ ms" "$OUT/logcat.txt"
echo "=== WARNINGS"
grep -E 'ExoPlayer|MediaCodec|AndroidRuntime|coil|OkHttp' "$OUT/logcat.txt" | grep -E ' [WE] ' | tail -40
python3 -m pip install -q --break-system-packages pillow imageio-ffmpeg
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

import imageio_ffmpeg, os, subprocess
frames = sys.argv[1] + '/frames'
os.makedirs(frames, exist_ok=True)
subprocess.run([imageio_ffmpeg.get_ffmpeg_exe(), '-v', 'error', '-i', sys.argv[1] + '/start.mp4', '-fps_mode', 'passthrough', '-vf', 'scale=90:-2', frames + '/%04d.png'])
files = sorted(glob.glob(frames + '/*.png'))
print('frames', len(files))
if os.path.exists(sys.argv[1] + '/wide'):
    # A wide video never reaches the upper part of the screen
    stretched = []
    for number, path in enumerate(files):
        image = Image.open(path).convert('L')
        w, h = image.size
        part = image.crop((0, h // 10, w, h // 4)).getdata()
        if sum(part) / len(part) > 20:
            stretched.append(number)
    print('FAIL: stretched frames', stretched) if stretched else print('no stretched frames')
    if stretched:
        open(sys.argv[1] + '/failed', 'w').close()
def sheets(files, name):
    for part in range(0, min(len(files), 480), 120):
        images = [Image.open(f).convert('RGB') for f in files[part:part + 120]]
        w, h = images[0].size
        sheet = Image.new('RGB', (w * 20, h * 6))
        for i, image in enumerate(images):
            sheet.paste(image, (i % 20 * w, i // 20 * h))
        data = io.BytesIO()
        sheet.save(data, 'JPEG', quality=50)
        print('=== SHOT', f'zz-{name}{part // 120}.png', base64.b64encode(data.getvalue()).decode())

sheets(files, 'frames')
os.makedirs(sys.argv[1] + '/zoom', exist_ok=True)
subprocess.run([imageio_ffmpeg.get_ffmpeg_exe(), '-v', 'error', '-i', sys.argv[1] + '/zoom.mp4', '-fps_mode', 'passthrough', '-vf', 'scale=90:-2', sys.argv[1] + '/zoom/%04d.png'])
sheets(sorted(glob.glob(sys.argv[1] + '/zoom/*.png')), 'zoom')
PY
exit 0
