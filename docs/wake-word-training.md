# Eyely Wake Word Training

Status: no Eyely wake model has been trained yet. The Android runtime is ready and
honestly reports when the model is not installed. Do not ship any pretrained
openWakeWord keyword weights in Eyely.

## Licence checks before training or shipping

- openWakeWord code: Apache 2.0.
- openWakeWord pretrained keyword models: CC BY-NC-SA 4.0, non-commercial. Do not ship them.
- Shared feature models, melspectrogram and speech embedding: verify the exact licence
  of the exact files used before shipping, and record source, version and SHA-256.
  The embedding model derives from a Google speech embedding model, but Eyely must
  confirm terms for the specific artefact it distributes.
- Eyely classifier trained by us: our own artefact, trained only on data we have
  rights to use. Record dataset licences.
- Porcupine was not selected: custom commercial keywords need a paid licence and account.

## Training pipeline

1. Create a Python environment and install openWakeWord training dependencies.
   Checked 20 Dec 2026: openwakeword is not installed in the current workspace
   environment, and no wake model files exist locally.
2. Generate synthetic positive examples of the word Eyely with several text to
   speech voices, speeds and pronunciations, including Pakistani English accents
   where voices allow. Add real recordings from consenting speakers, varied
   distance, rooms and background noise. Never use recordings without consent.
3. Build negative data from speech corpora with clear licences, household noise,
   television, traffic and similar sounding words such as daily, highly, I lee,
   and names that could false trigger.
4. Train the classifier head on openWakeWord embeddings following the official
   automatic model training notebook or script, with held out speakers and rooms.
5. Export eyely.onnx. Place melspectrogram.onnx, embedding_model.onnx and
   eyely.onnx in filesDir/models/wakeword on the phone, with checksums.txt
   containing one line per file: filename, space, SHA-256 hex.
6. For the FYP device test, push with adb and run-as, same pattern as the
   RF-DETR model in the Stage 2 report. Production delivery needs a signed,
   checksum verified download or asset delivery decision.

## Evaluation protocol, on the physical phone

- False accepts per hour: leave Eyely listening in normal rooms, television,
  conversation and street noise for measured hours. Count activations with no
  Eyely spoken. Report hours, environment and count.
- False rejects: say Eyely at measured distances, volumes, accents and noise
  levels, at least 100 attempts across speakers. Report misses by condition.
- Battery per hour: record battery percent and, where available, mAh before and
  after measured listening periods, screen on and screen off separately.
- CPU and memory: Android Studio profiler during listening and during a wake.
- Threshold tuning: change WakeWordGate threshold and consecutive frames only
  from measured false accept and false reject data, and record the change.

## Android behaviour matrix

- App open: service can start after microphone permission, wake opens conversation.
- Background with foreground service: listening continues with persistent
  notification, subject to phone maker battery rules.
- Screen off with foreground service: same, must be measured on the phone.
- Process killed: no wake guarantee. Android may keep the foreground service,
  but if the process dies the user must reopen Eyely.
- Force stopped: wake word cannot work. Android blocks the app until the user
  opens Eyely again. Eyely never claims otherwise.
- Reboot: the microphone service cannot start itself from boot on Android 14
  and later. The user opens Eyely once to restart wake listening.


## Stage 3.2 update

Dataset tools, consent protocol and collection guide are in tools/wakeword,
docs/wake-word-dataset-consent.md and docs/wake-word-dataset-guide.md.
Training still cannot start: no consented Eyely recordings, no licence-clean
feature weights verified for commercial redistribution, and no 10 hour negative
set exist yet. Exact blocker remains data and feature licence, not Android code.

## Stage 3.3 recording workflow

Open tools/wakeword/record.html in Chrome. Tick consent, choose prompt,
distance and volume, record, check duration, peak, clipping and silence,
then download the WAV. Nothing is uploaded. Import each file with:
python3 tools/wakeword/import_recording.py FILE.wav --speaker speaker01 --label positive --consent
Readiness on 20 Dec 2026: NOT READY. Zero real recordings exist yet.
