# Eyely Stage 3.4.2 Merge Report

Date: 21 December 2026. Base: the single project at workspace/eyely-android, which received both modification sets sequentially, crash fix first, verification audit fixes second. No second copy was overwritten. No conflicts found. Wake threshold remains 0.72. No Stage 4, no UI change, no model or dataset change.

## Set 1 verified present

- Callbacks renamed resultCallback, errorCallback, listeningCallback in EyelySpeechRecognizer.kt. Listener onError destroys the session and calls errorCallback once, never restarts, cannot recurse.
- Session generation guard: mySession compared with session in onReadyForSpeech, onError, onResults and start failure.
- Main thread enforced in start and stop. Start failure caught as ERROR_CLIENT.
- RecognitionRetryPolicy: max 3 retries, delays 800, 1600, 2400 ms, reset on success, explicit error messages, permission and client errors non-retryable.
- Retry cancelled on tap, sleep, close and dispose. No restart while TTS speaking.

## Set 2 verified present

- Queued results ignored after sleep, close, tap-stop or dispose in onRecognised.
- Listening callback guarded by disposed, speaking and Listening state.
- speak() cancels pending retry and stops active recognition before TTS.
- Stale TTS completion and speech error ignored when not speaking.
- pendingSleep and pendingClose cleared on tap interruption of an announcement.
- Fresh tap recovers after retry exhaustion through startConversation with retry reset.

## Tests actually executed this run

- Python wake word tests: 24 passed, 0 failed.
- Node recorder logic: 16 passed, 0 failed.
- Kotlin RecognitionRetryPolicyTest: not executed this run, embeddable compiler classpath failed in this environment. It was executed with 5 tests OK in the Stage 3.4.2 verification run recorded in EYELY_STAGE3_4_2_VERIFICATION_REPORT.md.
- Gradle Android build: not executed, no gradlew scripts and plugin resolution blocked here previously. No build or physical device claim.

## ZIP

Eyely_Stage_3.4.2_Merged_Final.zip contains the complete project including gradle wrapper jar and properties, source, tests, resources, docs and reports. Excluded: private WAV recordings, dataset manifest, reference embedding, model files, .gradle caches, pycache, credentials and secrets. Gradle wrapper scripts gradlew and gradlew.bat are still absent and generate on first Android Studio sync or gradle wrapper run.
