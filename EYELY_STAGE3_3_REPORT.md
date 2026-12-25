# Eyely Stage 3.3 Report: Wake Word Dataset Collection and Training Readiness

Date: 20 December 2026. Stage 4 was not started. No trained Eyely wake model
exists, and Android wake detection has not been physically verified.

## 1. Inspected
Stage 3 service, detector, gate, validator, settings, Stage 3.1 and 3.2
reports, tools/wakeword, consent and collection docs, tests and ZIP backups.

## 2. Actual dataset audit
- Audio files in project: 0.
- Unique speakers: 0.
- Positive Eyely recordings: 0.
- Negative recordings: 0.
- Consent records for recordings: 0. A consent protocol document exists.
- Valid readable recordings: 0 of 0.
- Duplicates: none, because no recordings exist.
- Speaker leakage: none, because no split exists.
- Train, validation and test split: not created. It cannot be valid yet.
- ONNX wake model files in project: 0.
- Dataset is not ready for training. Synthetic WAV fixtures in tests are not
  speech data and were not counted.

## 3. Implemented
- tools/wakeword/record.html: single-file local recorder using getUserMedia
  and WebAudio. Prompts for Eyely positives and similar negatives including
  daily, really, ideally, family and highly. Distance and volume selectors,
  consent checkbox required before recording, duration, peak, clipping and
  near-silence display, quality guidance, and download as 16 kHz mono WAV.
  No upload and no external service.
- tools/wakeword/import_recording.py: validates and converts downloaded WAV
  files to 16 kHz mono, rejects invalid, duplicate and non-consented files,
  refuses to overwrite, and appends a manifest entry with speaker, label,
  consent and SHA-256.
- Recording workflow documented in docs/wake-word-training.md.
- Three new import tests.

## 4. Licence findings
| Component | Licence | Commercial status |
|---|---|---|
| openWakeWord framework code | Apache 2.0 | Usable with attribution |
| openWakeWord pretrained keyword weights | CC BY-NC-SA 4.0 | Blocked for commercial Eyely |
| Released melspectrogram.onnx | Treated as CC BY-NC-SA 4.0 pretrained model | Blocked until exact provenance verified |
| Released embedding_model.onnx | Treated as CC BY-NC-SA 4.0, although derived from Google speech_embedding under Apache 2.0 | Blocked until exact file provenance verified |
| Custom Eyely classifier | Eyely owned if trained on consented or permissively licensed data | Not trained yet |
| Training datasets | Each dataset needs its own licence record | None selected or bundled |
Official source: https://github.com/dscripka/openWakeWord and its README
licence section, plus https://creativecommons.org/licenses/by-nc-sa/4.0/
Unresolved: whether the two released feature files can be redistributed
commercially. Eyely treats them as blocked. A licence-clean path needs
feature models rebuilt from permissively licensed sources or written
permission, recorded with source, version and SHA-256.

## 5. Training readiness decision
Classification: NOT READY.
Essential blockers: zero consented positive recordings, zero negative
recordings, zero speakers, no 10 hour negative set, and blocked feature
model licensing. Training was not attempted. No model was produced.
Pilot data from one speaker would only support a limited experiment, not a
reliability claim. The 50 speaker target remains a collection goal.

## 6. Tests
- Real audio tests: none. No real recordings exist.
- Synthetic fixture tests: 11 passed, 0 failed, through
  python3 tools/wakeword/run_tests.py. This includes 3 new import tests for
  conversion and manifest, consent rejection and duplicate rejection.
- Static checks: dataset audit counts, licence review and dash scan.
- Android tests: not run. Java is unavailable in this environment, so no
  Gradle build, unit test execution, APK or phone result is claimed.
- Recorder HTML: code reviewed, not microphone-tested in a browser here.

## 7. Exact next steps
1. Open tools/wakeword/record.html in Chrome on the phone or laptop.
2. Record 20 Eyely positives: quiet, normal and loud, at 0.3 m, 1 m, 2 m.
3. Record the similar negatives shown by the recorder.
4. Send the downloaded WAV files here for validation and manifest import as
   speaker01 pilot data.
5. Recruit consenting speakers towards 50, Pakistani English first.
6. Resolve licence-clean feature extraction before any commercial training.
7. Only then train with speaker-independent splits and held-out evaluation.
