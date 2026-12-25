# Eyely Stage 2.3 — Vision Model Installation and Readiness Consistency Fix

| Item | Detail |
|---|---|
| Task/stage | Stage 2.3: Vision Model Installation and Readiness Consistency Fix |
| Date | 23 December 2026 |
| Basis | Eyely Vision Model Import Investigation Report (23 Dec 2026) |
| Physical-device verification | **NOT TESTED** — no claim of device verification |
| Gradle build | **NOT RUN** — no JDK/Android SDK in this environment (`JAVA_HOME is not set`) |

## 1. Root cause addressed

Settings showed "Vision model ready and verified" from a one-time remembered, size-only state (`ModelInstaller.stateFor()`), import success set Ready without post-move verification, and the cancellation note was appended to the Ready line — while the visual question live-checked file existence and found no file. Readiness now has one authoritative check, refreshed from disk, and Ready requires existence + exact size + SHA-256 + a real ONNX Runtime session.

## 2. Files created / modified / deleted

Created:
- `app/src/test/java/com/eyely/app/camera/VisionModelReadinessTest.kt` (9 tests)
- This report (`EYELY_STAGE2_3_VISION_READINESS_REPORT.md` in the project root)

Modified:
- `app/src/main/java/com/eyely/app/camera/RfDetrMobileDetector.kt`
- `app/src/main/java/com/eyely/app/camera/ModelInstaller.kt`
- `app/src/main/java/com/eyely/app/ui/EyelyApp.kt`

Deleted: none. Wake word, microphone handoff, RF-DETR preprocessing/thresholds/detection logic, and the model itself are untouched. No automatic downloading. No existing model files deleted.

## 3. Exact implementation changes

**`RfDetrMobileDetector.kt`**
- New `VisionModelStatus` (Missing, InvalidSize, ChecksumMismatch, OnnxInitFailed, Ready) and `VisionModelReadiness` (status, file, bytes, detail, `isReady`).
- `EyelyModelStore.preferredFile()` / `fallbackFile()` define the single model path (`filesDir/models/rfdetr-nano.onnx`, fallback `filesDir/rfdetr-nano.onnx`); `modelFile()` uses them.
- `EyelyModelStore.verify(context)` / `verifyFile(...)`: the one authoritative readiness check — existence, exact size (108,074,865), exact SHA-256 (`9cbac6b1…d7fee`), then ONNX session creation via an injectable `sessionLoader` (default: create + close a throwaway detector session). Each failure mode returns its distinct status.
- Verification cache keyed by path + length + last-modified; empty after process restart, so first check after relaunch is always full. `invalidateCache()` drops it.
- `RfDetrMobileDetector.loadVerifiedSession()`: session creation only, for callers that already verified size/hash (avoids hashing 108 MB twice). Existing `load()` unchanged.

**`ModelInstaller.kt`**
- Removed size-only `stateFor()` (the source of the false "ready and verified").
- New `install(context, input, onState)` installs into `EyelyModelStore.preferredFile(context)` — the same path the detector reads; the hard-coded duplicate path in the UI is gone.
- After the atomic move, confirms the target exists with exact size before reporting success; invalidates the readiness cache on success and on failure. Failed replacement still preserves the previous model file (temp-file + atomic move unchanged).

**`EyelyApp.kt`**
- Removed the one-time remembered `modelState`/`modelNote`. State is now `modelReadiness` (null = not checked yet), `modelChecking`, plus separate `modelImportState`/`modelImportNote` so import progress/cancellation never masquerades as readiness.
- `refreshVisionModel(reason)` runs `EyelyModelStore.verify()` on the inference executor (off main thread), logs status/path/bytes/detail under `EyelyVoice`, and posts the result to the UI. Triggered on app start, Settings open, app resume (`ON_RESUME` lifecycle observer), picker cancellation, import success/failure, and before every visual question.
- Picker cancellation: sets only the separate note "Model import cancelled. Existing vision model unchanged.", logs it, and refreshes readiness from disk — an existing valid model keeps its Ready status.
- Import success: runs post-install verification including real ONNX session initialisation, keeping the loaded detector in `detectorHolder` for immediate use; Ready/note shown only if verification passes, otherwise the specific failure detail. Import failure: note shown separately, previous model re-verified from disk.
- Visual question: authoritative verify off the main thread first; distinct spoken replies for missing vs invalid size/checksum vs ONNX initialisation failure; camera/detection flow unchanged after Ready.
- Settings text: Checking / Ready and verified / Missing / wrong size / checksum failure / ONNX start failure, with the import note as its own line; button label Replace only when verified Ready.

## 4. Tests

Added `VisionModelReadinessTest` (9 tests): missing model; incorrect size; correct size but incorrect SHA-256; correct checksum + session = Ready; ONNX initialisation failure distinct; successful post-install verification; import cancellation preserving existing model; failed replacement preserving existing valid model; readiness refresh after restart (cache reuse in-process, full re-verify after cache clear, Missing after file removal). Kotlin test total is now **83** (was 74).

Executed here:
- Python wake tests: **24/24 PASS** (`tools/wakeword/run_tests.py`) — confirms no wake regression in the shared tree.
- Brace/paren balance smoke check on the three modified Kotlin files: clean.
- Grep confirmation: no remaining references to removed `stateFor`/`modelState`/`modelNote`.

Not executed, with reasons:
- Kotlin unit tests (83) and Gradle build: no JDK/Android SDK in this environment; `./gradlew :app:testDebugUnitTest` fails immediately with `JAVA_HOME is not set`. Muhammad must run in Android Studio (JDK 17): `gradlew.bat :app:testDebugUnitTest` and `gradlew.bat :app:assembleDebug`.
- Physical-device verification: not performed by the assistant.

## 5. Remaining issues / limitations

- Build and all Kotlin tests remain unverified until the Android Studio run; compile errors, if any, must be reported back exactly.
- ONNX session creation and inference on Muhammad's phone are still unverified; Ready now genuinely requires session initialisation, so the first device import will prove or refute it honestly.
- Preprocessing parity (no ImageNet normalisation) remains an open question from the earlier audit; unchanged in this stage per restrictions.
- Verification hashes 108 MB on first check after restart/import (cached afterwards by path+size+mtime); this runs off the main thread but Settings may show "Checking vision model." briefly.
- Enrolment consistency check from Stage 2.1 remains outstanding; not part of this stage.

## 6. Exact physical-device verification steps

1. Build and install from Android Studio (JDK 17); confirm `testDebugUnitTest` (83 tests) and `assembleDebug` pass, and share any exact error.
2. Fresh state (clear app data): open Settings — expect "Checking vision model." then "Vision model missing…", button "Import vision model".
3. Import the verified `rfdetr-nano.onnx` (108,074,865 bytes) — expect Importing → Verifying → "Vision model ready and verified." plus separate note "Vision model installed and verified."
4. Ask "What is in front of me?" with camera permission granted — expect a detection answer, not "not installed". Capture Logcat tag `EyelyVoice`: `vision post-install verification status=Ready`, `visual question readiness status=Ready`, `RF-DETR inference ok`.
5. Tap "Replace vision model", back out of the picker — expect readiness line unchanged ("ready and verified") and a separate line "Model import cancelled. Existing vision model unchanged."
6. Force-stop and relaunch, open Settings — expect Checking → Ready (full re-verification after restart).
7. Ask a visual question again after relaunch — expect detection, proving persistence.
8. Optional negative test: import a wrong file — expect failure note, previous model still Ready, visual question still works.

## 7. Next recommended steps

Await Muhammad's Android Studio build/test results and the device checklist above. Do not start another stage until Stage 2.3 is verified on device.
