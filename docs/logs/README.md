# Device logs

Every device test drops one file here, named `YYYY-MM-DD-<milestone>-device.log`.
The point is that a claim about runtime behaviour can be checked without asking
again: the log carries the package fingerprint, the process list, the shell
storage layout, the resumed activity, and the engine's own tag lines.

## What a dump contains

| section | produced by |
|---|---|
| header (time, model, Android/SDK) | `date -u`, `adb shell getprop ro.build.version.sdk` |
| installed package | `adb shell pm path com.cortex` |
| processes | `adb shell ps -A -o PID,PPID,USER,NAME \| grep com.cortex` |
| shell storage | `adb shell ls -la /data/data/com.cortex/cache/root` |
| resumed activity | `adb shell dumpsys activity activities \| grep topResumedActivity` |
| engine log | `adb logcat -d -v threadtime \| grep -E 'Cortex\.'` |
| crashes | `adb logcat -d -b crash` |

## Produce one

```bash
adb shell am force-stop com.cortex
adb logcat -c

adb shell am start -n com.cortex/.MainActivity
adb shell am broadcast -n com.cortex/.TestReceiver -a com.cortex.TEST \
    --es op import --es package com.cortex.guest
adb shell am broadcast -n com.cortex/.TestReceiver -a com.cortex.TEST \
    --es op launch --es package com.cortex.guest --ei slot 0

{ echo "# Cortex engine — device log dump"; date -u; ...; } > "$(date +%F)-b3-device.log"
```

`TestReceiver` exists because Flutter renders one surface: `uiautomator` cannot
see the buttons, so the same operations are available as shell broadcasts.

## Rules

- One file per test run, never appended in place — a log that mixes two runs
  cannot prove which build produced which line.
- The file records what happened, including failures. A dump with only the
  happy path is a marketing document, not evidence.
