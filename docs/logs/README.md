# Device logs

Every device test drops one file here, named `YYYY-MM-DD-<milestone>-device.log`.
The point is that a claim about runtime behaviour can be checked without asking
again: the log carries the package fingerprint, the process list, the virtual
storage layout, the resumed activity, and the engine's own tag lines.

## What a dump contains

| section | produced by |
|---|---|
| header (time, model, Android/SDK) | `date -u`, `android-device info` |
| installed package | `android-shizuku-cli package info com.cortex` |
| processes | `ps -A -o pid,ppid,user,name \| grep com.cortex` |
| virtual storage | `ls -la /data/user/0/com.cortex/files/virtual/apps/<pkg>` |
| resumed activity | `dumpsys activity activities \| grep topResumedActivity` |
| engine log | `logcat -d -v threadtime \| grep -E 'Cortex\.\|CortexNative'` |
| crashes | `logcat -d -b crash` |

## Produce one

```bash
cd docs/logs
android-shizuku-cli exec am force-stop com.cortex
android-shizuku-cli exec logcat -c

android-shizuku-cli exec am start -n com.cortex/.MainActivity
android-shizuku-cli exec am broadcast -n com.cortex/.TestReceiver -a com.cortex.TEST \
    --es op import --es package com.cortex.guest
android-shizuku-cli exec am broadcast -n com.cortex/.TestReceiver -a com.cortex.TEST \
    --es op launch --es package com.cortex.guest --ei slot 0

{ echo "# Cortex engine — device log dump"; date -u; ...; } > "$(date +%F)-b3-device.log"
```

`TestReceiver` exists because Flutter renders one surface: `uiautomator` cannot
see the buttons, so the same operations are available as root/shell broadcasts.

## Rules

- One file per test run, never appended in place — a log that mixes two runs
  cannot prove which build produced which line.
- The file records what happened, including failures. A dump with only the
  happy path is a marketing document, not evidence.
