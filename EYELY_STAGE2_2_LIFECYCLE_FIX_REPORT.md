# Eyely Stage 2.2 Report — Wake Service Lifecycle and Detector Reliability Fix

| Item | Detail |
|---|---|
| Task / stage | Stage 2.2 — Wake Service Lifecycle and Detector Reliability Fix |
| Date | 22 December 2026 |
| Project | Eyely — voice-first Android visual assistant for blind and visually impaired people |
| Build status | NOT VERIFIED — no JDK/Android SDK in this environment |
| Physical-device verification | NOT TESTED |
| Threshold | 0.72, unchanged |
| Stage 2.3 | Not started |

## 1. Files inspected

- `app/src/main/java/com/eyely/app/wake/WakeWordService.kt`
- `app/src/main/java/com/eyely/app/wake/FewShotWakeDetector.kt`
- `app/src/main/java/com/eyely/app/wake/WakeReference.kt`
- `app/src/main/java/com/eyely/app/wake/MicHandoff.kt`
- `app/src/main/java/com/eyely/app/wake/WakeEnrolmentRecorder.kt`
- `app/src/main/java/com/eyely/app/ui/EyelyApp.kt`
- `app/src/main/java/com/eyely/app/voice/VoiceConversationManager.kt`
- `app/src/main/java/com/eyely/app/voice/EyelySpeechRecognizer.kt`
- Stage 2.1 code review report findings

## 2. Files created

- `app/src/test/java/com/eyely/app/wake/EmbeddingValidatorTest.kt` — 4 new tests (74 Kotlin tests total).
- This report: `Eyely_Stage2_2_Lifecycle_Fix_Report.md`.
- Updated project package: `Eyely_Stage2_2_Lifecycle_Fix.zip`.

## 3. Files modified

- `app/src/main/java/com/eyely/app/wake/WakeWordService.kt` — rewritten lifecycle (details below).
- `app/src/main/java/com/eyely/app/wake/FewShotWakeDetector.kt` — embedding output validation.
- `app/src/main/java/com/eyely/app/wake/WakeReference.kt` — added pure `EmbeddingValidator`.
- `app/src/main/java/com/eyely/app/ui/EyelyApp.kt` — confirmed microphone release before setup; notification permission request.

No files deleted. No new dependencies. No UI redesign. Log-mel preprocessing, reference-generation mathematics, model and 0.72 threshold unchanged.

## 4. Exact changes

### 4.1 Detector loading off the main thread

- `WakeWordService.onStartCommand()` now only records the start request, shows the foreground notification ("Starting wake listening") and launches a dedicated worker thread.
- Model hashing, reference validation and ONNX session creation (`FewShotWakeDetector` construction) run on that worker.
- `isStarting` is true during initialisation; `isRunning` becomes true only after the detector reports Ready, microphone handoff succeeds, and the audio loop is about to start. Wake listening is never reported Running before initialisation succeeds.
- Initialisation failures (model missing, reference missing, invalid) produce the existing specific spoken messages via `WakeEvents.onStatus`, update the notification, clear state and stop the service.
- Cancellation during initialisation invalidates the generation; the worker checks currency after loading and exits without recording, closing only its own detector.

### 4.2 Zombie service fix

- Every worker exit path runs `finishWorker()`: clears starting/running state, clears worker/recorder references, completes a legitimate microphone handoff if one was releasing, otherwise resets handoff, and calls `stopSelf(startId)` for its own start request.
- Exceptions and unexpected loop exits therefore cannot leave a dead foreground service, and a clean restart is possible after failure.
- A legitimate handoff is preserved: if the handoff is in the Releasing state when the worker finishes, release is confirmed and `onMicReleased(true)` fires even if stop was requested during release.

### 4.3 Busy-loop fix

- Repeated `AudioRecord.read()` errors are counted consecutively.
- Recoverable errors back off with `Thread.sleep(min(50ms × errorCount, 500ms))`.
- After 20 consecutive read errors the loop stops with a spoken microphone-problem message.
- A successful full frame resets the error counter. No unlimited tight retry loop remains.
- If the detector becomes Invalid during scoring, the loop stops with a spoken message instead of silently continuing.

### 4.4 Stop/start race fix

- Each start receives a generation id from an `AtomicInteger`; only the current generation may touch shared state, the handoff, or service stop.
- Each worker owns its own detector and recorder instances and closes only its own.
- Duplicate starts while starting or running return without creating a second detector, recorder or ONNX session.
- `stopListening()` invalidates the generation under a lock, stops the active recorder to unblock `read()`, and interrupts the worker.
- `WakeWordService.start()` catches foreground-service start failures (including background-start restrictions) and reports them through the spoken status channel instead of crashing.

### 4.5 Live embedding validation

- `FewShotWakeDetector.embedWindow()` now reads the ONNX output tensor shape and validates it with the new pure `EmbeddingValidator`.
- Only documented shapes `[1,2048]` or `[2048]` are accepted.
- Wrong dimension, NaN, infinite values and zero-norm embeddings are rejected; the detector enters the Invalid state with a specific reason and returns no score.
- Invalid model output can no longer silently produce confidence 0.5.
- Model, preprocessing, threshold 0.72 and cosine scoring are unchanged.

### 4.6 Microphone ownership

- New `awaitMicrophoneFree()` in `EyelyApp` runs on the wake executor before model import, reference import and enrolment: it stops the conversation manager/recognizer on the main thread and waits for that to complete, then polls `WakeWordService.isActive` (starting or running) for up to 3 seconds.
- Enrolment refuses to start, with a spoken explanation, if the microphone is still owned after the timeout. It no longer relies only on the spoken prompt delay.
- Existing wake-to-conversation MicHandoff behaviour is preserved.
- Notification permission (`POST_NOTIFICATIONS`) is now requested when wake listening is first enabled on Android 13+, so the listening notification can be visible. No UI redesign.

## 5. Tests executed and actual results

- Python wake tests: **24 passed, 0 failed.**
- Node recorder logic tests: **16 passed, 0 failed.**
- Brace/parenthesis balance check on modified Kotlin files: clean (smoke check only, not compilation).

## 6. Tests not executed and reasons

- Kotlin unit tests (74 `@Test` methods, including 4 new `EmbeddingValidatorTest` tests): **NOT RUN** — no JDK/Android SDK in this environment.
- Gradle build (`:app:assembleDebug`, `:app:testDebugUnitTest`): **NOT RUN** — `JAVA_HOME` is not set and no `java` command is available here. No claim is made that the build or Kotlin tests pass.

## 7. Build status

**NOT VERIFIED.** Build in Android Studio with JDK 17 (`gradlew.bat :app:testDebugUnitTest` and `gradlew.bat :app:assembleDebug`) and report exact results before proceeding.

## 8. Known limitations and unresolved issues

- Enrolment can still silently accept unrelated loud speech; the consistency/outlier check from Stage 2.1 was not in Stage 2.2 scope and remains for a later approved stage.
- SpeechRecognizer release is confirmed by synchronous destroy on the main thread plus the wake-service inactivity wait; Android provides no explicit recognizer microphone-released callback, so this is the strongest confirmation available without architecture change.
- Orphan `.tmp` files after process death and possibly stale cached Ready state (Low, Stage 2.1) were not in Stage 2.2 scope.
- Models are not bundled; OCR is not implemented on Android.
- Wake reliability, false activations and battery use on a real phone remain unknown.

## 9. Physical-device verification status

**NOT TESTED.** No Stage 2.2 change has run on a physical Android phone. Classification: lifecycle and validation fixes are implemented but not tested on Android; pure embedding validation logic is covered by new unit tests that have not yet been executed.

## 10. Next recommended steps

1. Build and run unit tests in Android Studio with JDK 17; paste any compile error exactly.
2. Device-verify: enable wake listening (UI stays responsive during load), stop/start repeatedly, import model and enrol, cancel enrolment, say "Eyely" to wake, and confirm conversation starts only after microphone release. Capture Logcat tag `EyelyVoice`.
3. Only after verification, approve the next stage (enrolment consistency check) separately.

## 11. Approval gate

Stage 2.3 has not been started. Waiting for project-owner approval before proceeding.
