# Eyely Stage 3 Report: Custom Wake Word

Stage 3 only. Stage 4 was not started. No trained Eyely wake model exists yet,
and none is claimed.

## Implemented

- FOREGROUND_SERVICE, FOREGROUND_SERVICE_MICROPHONE and POST_NOTIFICATIONS
  permissions, microphone foreground service declared with foregroundServiceType
  microphone, exported false.
- WakeWordService with persistent notification, Stop listening action, started
  only from the visible app after RECORD_AUDIO is granted.
- AudioRecord pipeline at 16 kHz mono, 1280 sample frames, processed in memory
  only. No audio is recorded, stored or uploaded.
- WakeWordDetector interface and ONNX Runtime implementation loading
  melspectrogram.onnx, embedding_model.onnx and eyely.onnx from
  filesDir/models/wakeword, each verified against checksums.txt SHA-256 before
  any session is created.
- openWakeWord style pipeline: mel frames, 76 frame embedding window, 16
  embedding classifier window, score out.
- WakeWordGate threshold 0.5, two consecutive frames, two second cooldown.
- Wake event starts the conversation with Yes, how can I help, marshalled to
  the main thread. Sleep keeps the service only if wake listening is enabled in
  settings. Close Eyely stops the service. Notification stop action stops it.
- Settings switch for wake word listening, persisted.
- If model files or checksums are absent or mismatched, the service reports
  wake word model not installed or failed verification and stops. No detection
  is faked.
- Training and evaluation documentation in docs/wake-word-training.md, with
  licence warnings: pretrained openWakeWord keyword weights are non-commercial
  and must not ship, feature model licences must be verified for exact files.
- Local check on 20 Dec 2026: openwakeword Python package is not installed in
  this environment and no wake model files exist locally. Nothing was
  downloaded.

## Behaviour matrix

- App open: service starts after permission, wake opens conversation.
- Background with foreground service: persistent notification, listening
  continues subject to phone maker battery rules, pending device proof.
- Screen off with foreground service: same, pending device proof.
- Process killed: no wake guarantee, reopen Eyely.
- Force stopped: wake cannot work until the user opens Eyely. Never claimed.
- Reboot: user opens Eyely once, Android 14 and later blocks boot start of a
  microphone foreground service.

## Tested

- Static review of service, detector, gate and wiring.
- Banned dash scan on this report and the training document.
- ZIP creation and clean extraction.

## Passed

- Static checks only. No build pass is claimed.

## Failed

- Nothing was run and failed. Java is unavailable here, so the Gradle build
  and unit tests could not execute. WakeWordGateTest is written but unrun.

## Not tested, pending physical device verification

- Compile, APK, permission and notification flow, service start rules on the
  phone Android version, background and screen off listening, battery use.
- Real wake detection, false accepts per hour and false rejects. These need a
  trained eyely.onnx first, then the evaluation protocol in
  docs/wake-word-training.md.
- ONNX tensor shapes against real trained artefacts. The pipeline follows the
  documented openWakeWord contract but has never run against real model files.
- TalkBack on the new settings switch.

## Phone test steps once built

1. Android Studio sync, Ctrl+F9, install on the phone.
2. Open Settings in Eyely, turn on Wake word listening with no model installed.
   Expected honest result: notification or message that the wake model is not
   installed, and no fake listening.
3. Train eyely.onnx using docs/wake-word-training.md, push the three model
   files and checksums.txt to filesDir/models/wakeword with adb and run-as,
   then repeat step 2 and say Eyely.
4. Measure false accepts, false rejects and battery per the protocol before
   claiming reliable wake activation.
