# Eyely Stage 3.0.1 Verification — Build, Tests and Scene-Change Readiness

| Item | Detail |
|---|---|
| Verification date | 23 December 2026 (Asia/Karachi) |
| Files modified | **None** (verification only) |
| Recommendation | **NOT READY FOR STAGE 3.1** — see §5 gaps + unverified build/device |

## 1. Files inspected
`evidence/SceneEvidence.kt`, `evidence/Evidence.kt`, `evidence/Grounding.kt`, `ui/EyelyApp.kt`, `voice/CommandRouter.kt`, `camera/EyelyCameraController.kt`, `app/src/test/.../evidence/EvidenceTest.kt` (incl. SceneEvidenceTest).

## 2. Implementation assessment (10 checks)
1. ✅ Every new visual question requests fresh evidence — VisualQuestion/Colour/FindObject branch always calls `captureFreshFrame`; no historical shortcut exists.
2. ✅ Successful fresh analysis replaces current — `recordFresh` at EyelyApp.kt:420, previous demoted to HISTORICAL.
3. ⚠️ **Partial:** failed *capture* invalidates (`onCaptureFailed`, EyelyApp.kt:385), but failed *inference/load/exception* (EyelyApp.kt:394, 399, 454) does **not** invalidate current evidence. The spoken answer is honest, but a later follow-up can still use the pre-failure observation as "current" without disclosure.
4. ✅ Historical distinguished — status flag + explicit "earlier observation" wording.
5. ⚠️ Pause/stop/switch invalidate session (EyelyApp.kt:328–330); camera **start/resume does not** call `onCameraSessionChanged`, so evidence from before a resume can remain "current" in the same session ID.
6. ⚠️ `onSceneChanged()` exists but is **never called** in the app; scene change is only logged at capture time. New questions are still safe (fresh capture + replace), but a follow-up after physically turning the phone, before any new capture, still uses current evidence undisclosed. This is the residual form of the original bug.
7. ⚠️ Follow-ups check `currentForNewQuestion()` (EyelyApp.kt:353) — correct gate, but gaps 3/5/6 can leave stale evidence behind that gate.
8. ✅ Historical questions identify historical information.
9. ✅ Ambiguous "where is it?" requests clarification / confirms named object.
10. ✅ No new unsupported claims; GroundingValidator unchanged.

## 3. Scene-change logic evaluation
8×8 luminance average-hash, Hamming >18/64. Compared frames: previous current observation's fingerprint vs new fresh frame — appropriate pair. **False positives:** lighting change, auto-exposure shift, covering/uncovering lens can exceed threshold → safe direction (evidence downgraded, fresh look requested). **False negatives:** small movements, similar-coloured scenes, slow pans can stay under threshold → mitigated for new questions by mandatory fresh capture, not mitigated for follow-ups (gap 6). **Timestamps:** `frameTimestampMs` is set to packet capture time (post-inference `System.currentTimeMillis()`), not the analyzer's actual frame timestamp — identity/session logic is correct, frame-time precision is not. Threshold unchanged, per instructions (no evidence to retune yet).

## 4. Actual test commands executed
- `python3 tools/wakeword/run_tests.py` → **TOTAL PASS 24** (executed here).
- `./gradlew :app:testDebugUnitTest` → **FAILED TO START:** `ERROR: JAVA_HOME is not set and no 'java' command could be found in your PATH.`
- `./gradlew :app:assembleDebug` → same JAVA_HOME error.
Environment check: no `java`/`javac` on PATH, `JAVA_HOME` and `ANDROID_HOME` unset, no Android SDK. Kotlin test count in source: **152**. None were executed; no pass is claimed.

## 5. Remaining problems (exact locations)
1. Inference/load/exception failure does not invalidate current evidence — `EyelyApp.kt:394, 399, 454` (add `sceneEvidence.onCaptureFailed()` in those branches; not done here per verification scope).
2. `onSceneChanged()` never invoked — `SceneEvidence.kt:40`; needs a trigger between observations (e.g. motion sensor or periodic lightweight fingerprint) or follow-up disclosure when fingerprint age/movement is unknown.
3. Camera start/resume does not rotate session — `EyelyApp.kt` CameraAction.Start/Resume branch.
4. Frame timestamp is post-inference time, not analyzer frame time — `EyelyApp.kt:420` call site.
5. Build, 152 Kotlin tests, and physical-device behaviour all unverified.

## 6. Regression risks
Wake word/mic handoff: untouched. STT/continuous conversation: only new command branches added; risk low. OCR: untouched except shared context holder. RF-DETR: untouched. Colour: shares visual branch, records fresh packet — behaviour preserved. Follow-ups: wording changed (disclosure/clarification) — intended. Camera pause/resume/stop: pause/stop now also invalidate evidence — intended; resume gap noted above.

## 7. Physical-device verification status
**Not performed by assistant.** The original bug came from Muhammad's device; the fix has not been device-verified.

## 8. Recommendation
**NOT READY FOR STAGE 3.1** until: (a) gaps 1 and 3 fixed (small, targeted), (b) Muhammad's Android Studio build + 152 tests pass, (c) bottle→chair device test (Stage 3.0.1 report §10) passes. Gap 2 can be accepted explicitly or scheduled, since mandatory fresh capture protects new questions. Code inspection ≠ successful build ≠ device verification; currently only the first exists.
