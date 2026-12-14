# Shared by the scenarios: finger strokes, screen captures and pixel checks (1920x1200 landscape).
pkg=org.odclcslkrpb5k.spacewars
width=1920 height=1200

# The input commands for one finger swipe from (x1,y1) to (x2,y2), for a single adb shell.
stroke() {
  local cmd="input motionevent DOWN $1 $2" i
  for i in $(seq 1 20); do
    cmd+="; input motionevent MOVE $(($1 + ($3 - $1) * i / 20)) $(($2 + ($4 - $2) * i / 20))"
  done
  printf '%s; input motionevent UP %s %s' "$cmd" "$3" "$4"
}

# Any input makes the last capture stale; pixel checks then refuse to read it until the next
# capture (a check after redo once read the screenshot taken before it, and could not fail).
stale=0
adb() {
  case "$*" in *input*) stale=1 ;; esac
  command adb "$@"
}

tap() { adb shell input tap "$1" "$2"; }

# Captures the screen as raw RGBA into $OUT_DIR/$1.raw, and as $1.png to look at.
capture() {
  adb exec-out screencap -p >"$OUT_DIR/$1.png"
  adb exec-out screencap >"$OUT_DIR/$1.raw"
  raw=$OUT_DIR/$1.raw
  stale=0
  header=$(($(stat -c %s "$raw") - width * height * 4))
  [ "$header" -ge 12 ] && [ "$header" -le 16 ] || { echo "scenario: unexpected capture size"; exit 1; }
}

# Stops the scenario when the screen has had input since the last capture. Called by every check
# (not by pixel, which runs in a subshell where exit would not stop the scenario).
fresh() { [ "$stale" -eq 0 ] || { echo "scenario: a pixel check after input, before a new capture"; exit 1; }; }

pixel() {
  dd if="$raw" bs=1 skip=$((header + ($2 * width + $1) * 4)) count=3 status=none | od -An -tu1
}

# True when the pixel at (x,y) is not near-white paper.
inked() { fresh; local r g b; read -r r g b <<<"$(pixel "$1" "$2")"; [ "$r" -lt 200 ] || [ "$g" -lt 200 ] || [ "$b" -lt 200 ]; }

# Fails the scenario on a crash (Java or native), an ANR, a StrictMode violation in the app's
# process, Ink refusing input, or any failure the app logs; each failing check prints what it found.
# The log is cleared before each scenario (see all), so only this scenario's lines count. Optional
# arguments name, each as a regex, the app failures the scenario provokes: each must be logged, and
# only lines matching one of them are let through.
no_errors() {
  local log=$OUT_DIR/logcat.txt failed=0 pid found errors allowed e
  adb logcat -d >"$log"
  # Injected input is stamped up to a few ms ahead of the clock Ink renders by, which Ink reports
  # and skips for that frame; real touches carry past timestamps. Only that, under 100 ms, is
  # allowed (the device checklist confirms it never appears with fingers): each Ink error line is
  # paired with the next line of the same thread, which must be that message.
  found=$(awk -v ok='current_elapsed_time` must be non-negative. Got -[0-9]{1,2}(\\.[0-9]+)?ms' '
    /InkInProgressShape: Error/ { waiting[$4] = $0; next }
    ($4 in waiting) { if ($0 !~ ok) print waiting[$4] "\n" $0; delete waiting[$4] }
    END { for (t in waiting) print waiting[t] " (no message line)" }' "$log")
  [ -z "$found" ] || { echo "scenario: Ink refused input:"; echo "$found"; failed=1; }
  # Any warning or worse under one of the app's own log tags, read from its source, fails.
  local tags
  tags=$(grep -rhoE 'const val TAG = "[A-Za-z]+"' "$(dirname "${BASH_SOURCE[0]}")/../../app/src/main" |
    sed -E 's/.*"(.*)"/\1/' | sort -u | paste -sd'|')
  [ -n "$tags" ] || { echo "scenario: no app log tags found in the source"; exit 1; }
  found=$(grep -E " [WEF] ($tags)( *):" "$log" || true)
  for e in "$@"; do
    grep -qE "$e" <<<"$found" || { echo "scenario: the app did not log the expected failure /$e/"; failed=1; }
    found=$(grep -vE "$e" <<<"$found" || true)
  done
  [ -z "$found" ] || { echo "scenario: the app logged a failure:"; echo "$found"; failed=1; }
  found=$(grep -E "Process: $pkg|>>> $pkg <<<|Fatal signal|ANR in $pkg" "$log" || true)
  [ -z "$found" ] || { echo "scenario: the app crashed or stopped responding:"; echo "$found"; failed=1; }
  # StrictMode lines by process id (column 3); other processes on the image log their own. In debug
  # builds a violation also kills the app, which the crash check above sees.
  pid=$(adb shell pidof $pkg | tr -d '\r' || true)
  if [ -n "$pid" ]; then
    found=$(awk -v p="$pid" '$3 == p && /StrictMode policy violation/' "$log")
    [ -z "$found" ] || { echo "scenario: StrictMode violation in the app:"; echo "$found"; failed=1; }
  fi
  [ "$failed" -eq 0 ] || exit 1
}

# True when any pixel in column x between rows y1 and y2 is inked (a thin line crosses it).
inked_column() {
  local y
  for ((y = $2; y <= $3; y += 2)); do inked "$1" "$y" && return 0; done
  return 1
}

# Waits, up to 20 s, until a check on a fresh capture passes: what = what is awaited, then the check.
# Screens fill in from the disk thread after they first draw, so a fixed sleep is too short on a
# loaded machine (load 18 on 8 cores dropped a first stroke, and a first tap hit an empty home).
# Dismisses (Back: "wait") a "not responding" dialog of the image's own apps (System UI, the
# launcher) when one has the focus: under a loaded host they froze and covered the game, and
# hide_error_dialogs did not hold on this image. The app's own freezes still fail (no_errors reads
# them from the log).
unfreeze() {
  local focus
  focus=$(command adb shell dumpsys window 2>/dev/null | grep -m1 'mCurrentFocus' || true)
  case "$focus" in
    *"Not Responding"* | *"not responding"* | *"isn't responding"*)
      echo "scenario: dismissed a system dialog: ${focus##*\{}"
      command adb shell input keyevent KEYCODE_BACK
      ;;
  esac
}

wait_for() {
  local what=$1 i
  shift
  for i in $(seq 1 40); do
    capture waiting
    "$@" && return 0
    # Every few looks, a system dialog in the way is dismissed.
    [ $((i % 4)) -eq 0 ] && unfreeze
    sleep 0.5
  done
  echo "scenario: $what did not appear within 20 s"
  cp "$OUT_DIR/waiting.png" "$OUT_DIR/timeout.png"
  # The scenario's own log, for the reason: a timeout would otherwise leave the previous one's.
  command adb logcat -d >"$OUT_DIR/logcat.txt"
  grep -E "AndroidRuntime|Process: $pkg|Fatal signal|ANR in $pkg|StrictMode|Displayed $pkg|START u0" "$OUT_DIR/logcat.txt" | tail -15
  exit 1
}

# True when the pixel at (x, y) is within 16 of the color r g b in every channel.
colored() {
  fresh
  local r g b
  read -r r g b <<<"$(pixel "$1" "$2")"
  [ $((r > $3 ? r - $3 : $3 - r)) -le 16 ] && [ $((g > $4 ? g - $4 : $4 - g)) -le 16 ] &&
    [ $((b > $5 ? b - $5 : $5 - b)) -le 16 ]
}


# Holds one finger still at (x, y) for $3 milliseconds: she walks towards it all that time.
hold() { adb shell input swipe "$1" "$2" "$1" "$2" "$3"; }


# True when any pixel in the box (x1,y1)-(x2,y2), every 3 px, is bright (red + green + blue > 400):
# steel, cyan or white drawn there, which neither the black floor nor the blue wall (187) is. For
# things that bob or shake.
lit_area() {
  fresh
  local x y r g b
  for ((y = $2; y <= $4; y += 3)); do
    for ((x = $1; x <= $3; x += 3)); do
      read -r r g b <<<"$(pixel "$x" "$y")"
      [ $((r + g + b)) -gt 400 ] && return 0
    done
  done
  return 1
}

# True when any pixel on row y between x1 and x2 is within 40 of the color r g b.
in_row() {
  fresh
  near "$1" "$2" "$3" 40 "$4" "$5" "$6"
}

# True when a pixel on row y between x1 and x2 is within $4 of the color r g b ($5 $6 $7). Reads
# the row at once: a process per pixel took minutes on a loaded machine.
near() {
  # Without pipefail here: tail and od are cut off (SIGPIPE) when head or awk stop early, which
  # pipefail would report as a miss even when the color was found.
  (
    set +o pipefail
    tail -c +$((header + ($1 * width + $2) * 4 + 1)) "$raw" | head -c $((($3 - $2 + 1) * 4)) |
      od -An -v -tu1 -w4 |
      awk -v t="$4" -v r="$5" -v g="$6" -v b="$7" 'function d(a, c) { return a > c ? a - c : c - a }
        d($1, r) <= t && d($2, g) <= t && d($3, b) <= t { found = 1; exit } END { exit !found }'
  )
}

# Tilts the emulated tablet: gravity as the sensor reads it, x y z in metres a second squared.
tilt() { adb emu sensor set acceleration "$1:$2:$3" >/dev/null; }

# A star-map sector's centre on the screen (sectors 222 px, the grid 294 px in, 144 px down).
sector_x() { echo $((294 + $1 * 222 + 111)); }
sector_y() { echo $((144 + $1 * 222 + 111)); }

# True when the pixel at (x, y) is reddened: red over 60, 20 above the blue and twice the green.
# The night sky (11 16 51) never is, nor orange; the alarm's red is, for most of its pulse (a
# stricter test passed only near its peaks, which polling under load missed).
reddish() {
  fresh
  local r g b
  read -r r g b <<<"$(pixel "$1" "$2")"
  [ "$r" -gt 60 ] && [ "$r" -gt $((b + 20)) ] && [ "$r" -gt $((g * 2)) ]
}

# A quick capture, the raw pixels only (no picture to look at): for polling short moments.
glance() {
  adb exec-out screencap >"$OUT_DIR/glance.raw"
  raw=$OUT_DIR/glance.raw
  stale=0
}

# Polls quick captures for up to $1 seconds until the check after it passes: for moments whose
# timing shifts with the machine's load (the game runs on its own ticks, not the wall clock).
# Counted in seconds, not tries: once checks got fast, 80 tries ended before a jump did.
watch_for() {
  local until=$((SECONDS + $1))
  shift
  local looks=0
  while [ "$SECONDS" -lt "$until" ]; do
    glance
    "$@" && return 0
    looks=$((looks + 1))
    [ $((looks % 20)) -eq 0 ] && unfreeze
    sleep 0.1
  done
  # The last look kept, to see why (raw RGBA after the header; tools/emulator users convert it).
  cp "$raw" "$OUT_DIR/missed-$1.raw"
  return 1
}

# True when any pixel in the box (x1,y1)-(x2,y2) (rows every 4 px) is within 30 of the color r g b.
in_box() {
  fresh
  local y
  for ((y = $2; y <= $4; y += 4)); do near "$y" "$1" "$3" 30 "$5" "$6" "$7" && return 0; done
  return 1
}

# True when any pixel in the box (x1,y1)-(x2,y2) (rows every 4 px) is her ship's belly blue at any
# shade: strongly blue, red under a quarter of the blue, green under 0.6 of it (her top's lighter
# blue has more red, so it never counts).
belly_in_box() {
  fresh
  local y
  for ((y = $2; y <= $4; y += 4)); do
    (
      set +o pipefail
      tail -c +$((header + (y * width + $1) * 4 + 1)) "$raw" | head -c $((($3 - $1 + 1) * 4)) |
        od -An -v -tu1 -w4 |
        awk '$3 > 110 && $1 * 4 < $3 && $2 * 10 < $3 * 6 { found = 1; exit } END { exit !found }'
    ) && return 0
  done
  return 1
}

# True when any pixel in the box (x1,y1)-(x2,y2) (rows every 4 px) is bug green at any shade: green
# over 100 and well above red and blue (the map's teal sectors and the starfield never are).
green_in_box() {
  fresh
  local y
  for ((y = $2; y <= $4; y += 4)); do
    (
      set +o pipefail
      tail -c +$((header + (y * width + $1) * 4 + 1)) "$raw" | head -c $((($3 - $1 + 1) * 4)) |
        od -An -v -tu1 -w4 |
        awk '$2 > 100 && $2 * 10 > $1 * 14 && $2 * 10 > $3 * 14 { found = 1; exit } END { exit !found }'
    ) && return 0
  done
  return 1
}

# True when any pixel in the box (x1,y1)-(x2,y2) (rows every 4 px) is the tow truck's orange at any
# shade: red over 170, green between 90 and 150, little blue.
orange_in_box() {
  fresh
  local y
  for ((y = $2; y <= $4; y += 4)); do
    (
      set +o pipefail
      tail -c +$((header + (y * width + $1) * 4 + 1)) "$raw" | head -c $((($3 - $1 + 1) * 4)) |
        od -An -v -tu1 -w4 |
        awk '$1 > 170 && $2 > 90 && $2 < 150 && $3 < 40 { found = 1; exit } END { exit !found }'
    ) && return 0
  done
  return 1
}

# True when at least $5 pixels in the box (x1,y1)-(x2,y2) (rows every 2 px, every pixel along) are
# bright (all of red, green and blue over 190): a patch of white, not a lone star.
bright_in_box() {
  fresh
  local y n=0 found
  for ((y = $2; y <= $4; y += 2)); do
    found=$(
      set +o pipefail
      tail -c +$((header + (y * width + $1) * 4 + 1)) "$raw" | head -c $((($3 - $1 + 1) * 4)) |
        od -An -v -tu1 -w4 | awk '$1 > 190 && $2 > 190 && $3 > 190 { n++ } END { print n + 0 }'
    )
    n=$((n + found))
  done
  [ "$n" -ge "$5" ]
}
