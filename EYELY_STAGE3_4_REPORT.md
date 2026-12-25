# Eyely Stage 3.4 Android Few-Shot Wake Integration

Date: 21 December 2026. No Stage 4, no new recordings, no model training.
Wake word remains NOT AVAILABLE to users until physical phone testing passes.

## What was implemented

The Android wake service now uses the few-shot detector validated on desktop
in Stages 3.3.6 to 3.3.8, replacing the openWakeWord three model pipeline
(which stays in the codebase for reference but is no longer started).

- `FewShotWake.kt`: pure Kotlin log mel frontend matching the desktop
  evaluation exactly. 1.5 s window at 16 kHz (24000 samples), frame length
  0.025 s (400 samples), frame step 0.01 s (160 samples), 64 mel filters,
  FFT size 512, pre-emphasis 0.0, rectangular window, power spectrum scaled
  by 1/512, natural log with epsilon floor, output 149 by 64. Includes an
  iterative radix-2 FFT, a sample ring buffer, cosine confidence
  (cosine + 1) / 2, and reference file parsing. No Android dependencies.
- `FewShotWakeDetector.kt`: loads
  `filesDir/models/wakeword/resnet_50_arc_qint8.onnx` only after SHA-256
  verification against
  `08189e02003f00d1438c9fa05277ac1a91affeb7c58981d11bc5ac89ddbd0424`,
  plus `eyely_reference.txt` with exactly 2048 finite floats. Rolling
  1.5 s ring buffer scored every 0.5 s (8000 samples). Missing files mean
  NotInstalled, checksum or reference problems mean Invalid, and no
  detection is ever faked. Audio stays in memory, nothing is recorded,
  stored or uploaded.
- `WakeWordService.kt`: starts the few-shot detector. Threshold default
  0.72, configurable through the `wakeFewShotThreshold` preference (a new
  key, so a stale classifier threshold is never inherited), 1 consecutive
  window required, 2 s cooldown through the existing `WakeWordGate`.
  Threshold 0.72 sits between the desktop negative maximum 0.6432 and the
  0.70 to 0.75 band that separated the tiny validation set.
- `WakeModelFiles.installed` now checks the two few-shot files, so the
  Settings status text stays truthful.
- `tools/wakeword/make_reference.py`: desktop enrollment script. Verifies
  the model checksum and every recording hash, embeds the 19 positives,
  writes the mean L2 normalised 2048 dimensional reference.
- `docs/wake-word-attribution.md`: Apache 2.0 and CC BY 4.0 attribution.

## Reference enrollment result

Generated from the 19 genuine speaker01 positives:
`tools/wakeword/dataset/eyely_reference.txt`, 2048 values, norm 1.000000.
The reference is derived from the user's voice, so it is private: it is
excluded from the ZIP backup and must be deleted if consent is withdrawn.

## Putting the model and reference on the phone

The model file is 22,121,264 bytes and is not in the ZIP. With the debug
build installed and USB debugging on:

```
adb shell mkdir -p /data/data/com.eyely.app/files/models/wakeword
adb push resnet_50_arc_qint8.onnx /data/local/tmp/
adb push eyely_reference.txt /data/local/tmp/
adb shell run-as com.eyely.app cp /data/local/tmp/resnet_50_arc_qint8.onnx files/models/wakeword/
adb shell run-as com.eyely.app cp /data/local/tmp/eyely_reference.txt files/models/wakeword/
adb shell rm /data/local/tmp/resnet_50_arc_qint8.onnx /data/local/tmp/eyely_reference.txt
```

Then open Eyely, grant microphone permission, and turn on Wake word
listening in Settings. If either file is missing or the checksum fails,
Eyely says the wake word model is not installed or failed verification and
does not listen.

## Tests and verification

- New pure Kotlin unit tests in `FewShotWakeTest.kt`: frontend shape and
  finiteness, silence floor, tone energy, ring buffer wrap order, cosine
  confidence cases, reference parsing, gate cooldown. Written, not executed:
  see build note below.
- Python wake word tests: 24 passed. Node recorder logic: 16 passed.
  Synthetic fixtures only.
- Reference generation executed for real against the 19 recordings and the
  checksum verified model.
- Build attempt: Java 17 is now present in this environment, but the Gradle
  daemon fails to start (could not receive a message from the daemon) and
  no Android SDK is installed, so compilation, unit test execution, APK,
  and on-device behaviour remain unverified. Static review only for the
  Kotlin code. No build pass is claimed.

## Honest limits

- Personalised to speaker01 only. Other speakers, rooms, noise and false
  activation rate remain unmeasured, exactly as in Stage 3.3.8.
- Desktop CPU timing does not predict phone CPU or battery use. Scoring a
  22 MB quantized ResNet every 0.5 s may be heavy; measure on the phone.
- Frontend parity is by construction from the same parameters, not yet
  proven by a numerical Kotlin versus desktop comparison on device.
- Wake word stays NOT AVAILABLE until the phone test passes: install,
  push files, enable listening, say Eyely at varied distance, check daily
  and normal speech do not trigger, check sleep, background and screen off
  behaviour, and battery over an hour.

## Deliverables

- Report: EYELY_STAGE3_4_REPORT.md
- ZIP: eyely-android-stage3-3-4.zip is the previous stage. This stage:
  eyely-android-stage3-4.zip, excluding private WAV recordings, the private
  dataset manifest, the reference embedding and the model file.
