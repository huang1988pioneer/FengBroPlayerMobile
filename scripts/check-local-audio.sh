#!/usr/bin/env bash
# Supply a readable local content URI for a track longer than 20 seconds.
# Requires a device selected via ANDROID_SERIAL. Does not change volume.
set -euo pipefail
: "${ANDROID_SERIAL:?Select a test device}"
uri=${1:?Pass a content URI}
[[ $uri =~ ^content://media/[a-zA-Z0-9_]+/(audio/media|file)/[0-9]+$ ]] || exit 2
adb shell am start -W -a android.intent.action.VIEW -d "$uri" -t audio/mpeg \
    --grant-read-uri-permission -n com.fengbro.player/.MainActivity >/dev/null
last=-1
for threshold in 0 5000 10000; do
    sleep 5
    position=$(adb shell dumpsys media_session | awk '
        /package=com[.]fengbro[.]player(,|[[:space:]]|$)/ {ours=1}
        ours && /state=PlaybackState/ {
            if (/state=PLAYING\(3\)/ && !found) {
                sub(/^.*PLAYING\(3\), position=/,"")
                print $0+0
                found=1
            }
            ours=0
        }')
    echo "MediaSession position (ms): ${position:-not playing}"
    [[ $position =~ ^[0-9]+$ ]] && (( position >= threshold && position > last )) || exit 1
    last=$position
done
adb shell input keyevent BACK
sleep 1
adb shell dumpsys window | grep 'mCurrentFocus=.*com.fengbro.player/'
adb shell dumpsys media_session | awk '
    /package=com[.]fengbro[.]player(,|[[:space:]]|$)/ {ours=1}
    ours && /state=PlaybackState/ {if (/state=PLAYING/) exit 1; ours=0}'
