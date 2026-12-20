#!/usr/bin/env bash
# Run on a dedicated emulator with the APK installed. Requires adb and ffmpeg.
set -euo pipefail
[[ $(adb shell getprop ro.kernel.qemu) == 1 ]] || { echo "Use a test emulator"; exit 1; }
dir=$(mktemp -d)
prefix="fengprobe-$(date +%s)-$$"
trap 'rm -f "$dir/frame.png" "$dir/video.mp4"; rmdir "$dir"' EXIT
ffmpeg -loglevel error -f lavfi -i testsrc2=size=640x360:rate=24 -t 12 -c:v libx264 -preset ultrafast "$dir/video.mp4"
for ext in bin mp4; do
    name="$prefix.$ext"
    adb push "$dir/video.mp4" "/sdcard/Download/$name"
    adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d "file:///sdcard/Download/$name"
    sleep 1
    id=$(adb shell content query --uri content://media/external/file --projection _id:_display_name |
        awk -v name="$name" '$NF == "_display_name="name {gsub(/[^0-9]/,"",$3); print $3; exit}')
    test -n "$id"
    adb shell am start -W -a android.intent.action.VIEW -d "content://media/external/file/$id" \
        -t video/mp4 --grant-read-uri-permission -n com.fengbro.player/.MainActivity
    sleep 5
    adb shell dumpsys window | grep "mCurrentFocus=.*com.fengbro.player/"
    adb exec-out screencap -p > "$dir/frame.png"
    # Only the test pattern has saturated color bars across the center of the screen.
    ffmpeg -loglevel error -i "$dir/frame.png" -vf 'crop=iw:ih/6,format=yuv420p,signalstats,metadata=print:file=-' -f null - |
        awk -F= '/SATAVG/ {print ext, $0; ok=($2+0>50)} END {exit !ok}' ext="$ext"
done
