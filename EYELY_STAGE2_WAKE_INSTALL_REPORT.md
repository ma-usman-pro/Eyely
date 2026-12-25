# Eyely Stage 2 — Wake Word Model Installation and Enrolment

Date: 22 December 2026. Physical verification NOT TESTED. Gradle build and
Kotlin unit tests NOT RUN in this environment (no JDK/Android SDK); they must
pass in Android Studio with JDK 17 before any device claim.

## Implemented

- Wake model import through Android's document picker into app-private
  `filesDir/models/wakeword/resnet_50_arc_qint8.onnx`, exact size
  22,121,264 bytes and SHA-256 verified before an atomic replace. Failed
  imports preserve any existing model.
- Guided voice enrolment: 12 accepted "Eyely" samples with spoken prompts,
  silence/clipping rejection, energy-centroid 1.5 s windows matching
  `tools/wakeword/make_reference.py`, existing log-mel preprocessing and
  model embedding, mean of L2-normalised embeddings renormalised.
- Reference validation: exactly 2048 values, all finite, norm approximately
  1, not all-zero; atomic write with re-parse; cancel/failure preserves the
  previous reference. Optional import of an existing reference file with the
  same validation.
- Explicit setup states with spoken feedback for model missing/invalid,
  reference missing/invalid, importing, enrolling, verifying and ready.
  Wake listening is only reported available from the verified Ready state
  (model hash + reference validation + successful detector load), and the
  wake switch is blocked with a spoken reason until then.
- Voice-derived reference excluded from cloud backup and device transfer.
- Threshold unchanged at 0.72. Detector preprocessing, WakeWordGate and
  MicHandoff unchanged. No new dependencies.

## Files

New: `wake/WakeModelInstaller.kt`, `wake/WakeReference.kt`,
`wake/WakeEnrolmentRecorder.kt`, `wake/WakeSetupState.kt`,
`ui/WakeSetupSection.kt`, `res/xml/data_extraction_rules.xml`,
`res/xml/backup_rules.xml`, and four wake test files (18 new tests, 70 total).

Modified: `wake/FewShotWakeDetector.kt` (embedWindow, enrolment mode,
distinct missing states, verified setup state), `wake/WakeWordDetector.kt`
(status types), `wake/WakeWordService.kt` (specific spoken reasons),
`voice/VoiceConversationManager.kt` (setup announcements without starting
recognition), `ui/EyelyApp.kt` (pickers, enrolment flow, spoken feedback,
service stop/restart), `AndroidManifest.xml` (backup rules).

## Tests executed here

- Python wake tests: 24 passed.
- Node recorder tests: 16 passed.
- Kotlin brace/paren balance: clean.
- Gradle `:app:testDebugUnitTest :app:assembleDebug`: could not run,
  `JAVA_HOME is not set and no 'java' command could be found`.

## Device verification still required

1. Build and run unit tests in Android Studio (JDK 17); fix any compile
   errors before proceeding.
2. Fresh install: enabling wake listening speaks model-missing and does not
   claim availability.
3. Import a wrong file: rejected, spoken, existing model preserved.
4. Import `resnet_50_arc_qint8.onnx`: verified, then enrolment prompted.
5. Enrol 12 samples; cancel mid-enrolment preserves the old reference.
6. After Ready, enable wake listening and say "Eyely"; capture Logcat tag
   `EyelyVoice`. Re-enrol and repeat.
