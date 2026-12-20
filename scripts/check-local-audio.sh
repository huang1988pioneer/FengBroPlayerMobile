#!/usr/bin/env bash
# Select a test device with ANDROID_SERIAL and pass a readable local track (>60 s).
# Approve notification access before running. Does not change device volume.
set -euo pipefail
: "${ANDROID_SERIAL:?Select a test device}"
uri=${1:?Pass a content URI}
[[ $uri =~ ^content://media/[a-zA-Z0-9_]+/(audio/media|file)/[0-9]+$ ]] || exit 2
adb shell am start -W -a android.intent.action.VIEW -d "$uri" -t audio/mpeg \
    --grant-read-uri-permission -n com.fengbro.player/.MainActivity >/dev/null

read_position() {
    adb shell dumpsys media_session | awk '
        /package=/ {ours = /package=com[.]fengbro[.]player(,|[[:space:]]|$)/}
        ours && /state=PlaybackState/ {
            if (/state=PLAYING\(3\), position=[0-9]+/ && !found) {
                sub(/^.*PLAYING\(3\), position=/,"")
                print $0+0
                found=1
            }
            ours=0
        }'
}

last=-1
check_progress() {
    local position
    position=$(read_position)
    echo "$1 (ms): ${position:-not playing}"
    [[ $position =~ ^[0-9]+$ ]] && (( position >= $2 && position > last )) || exit 1
    last=$position
}

# Allow for a cold launch and the branded intro.
for ((attempt = 0; attempt < 15; attempt++)); do
    [[ -n $(read_position) ]] && break
    sleep 1
done
check_progress "Playback started" 0
for threshold in 5000 10000; do
    sleep 6
    check_progress "Full player" "$threshold"
done
adb shell input keyevent BACK
sleep 1
adb shell dumpsys window | grep 'mCurrentFocus=.*com[.]fengbro[.]player/'
adb shell -tt uiautomator dump /dev/tty | grep 'content-desc="展開播放器"' >/dev/null
sleep 3
check_progress "Mini player" 10000
adb shell input keyevent HOME
sleep 5
check_progress "Background" 10000
adb shell dumpsys notification | grep 'NotificationRecord(.*pkg=com[.]fengbro[.]player .*id=64257 ' >/dev/null
echo "Playback notification present"
adb shell dumpsys activity services com.fengbro.player | grep 'isForeground=true foregroundId=64257 ' >/dev/null
# Reuse the notification's activity action. Re-importing the URI would reset the clock.
adb shell am start -W -a com.fengbro.player.action.SHOW_PLAYER \
    -n com.fengbro.player/.MainActivity >/dev/null
sleep 2
adb shell -tt uiautomator dump /dev/tty | grep 'content-desc="收合播放器"' >/dev/null
check_progress "Reopened player" 10000
