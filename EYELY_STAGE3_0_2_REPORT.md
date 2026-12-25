# Eyely Stage 3.0.2 — Critical Visual Evidence Invalidation Fixes

| Item | Detail |
|---|---|
| Stage / date | Stage 3.0.2, 23 December 2026 (Asia/Karachi) |
| LLM / new models | None |
| Gradle/Kotlin tests | **NOT RUN** — no JDK/Android SDK here (`JAVA_HOME is not set`) |
| Physical-device testing | **Not performed** by assistant |
| Recommendation | **READY FOR STAGE 3.0.3** (code-level), conditional on Muhammad's build + 156 tests + device checks below |

## Root causes fixed (from 3.0.1 verification)
1. Inference/load/exception failures left old observation silently current.
2. Camera start/resume did not rotate session.
3. `onSceneChanged()` never called; follow-ups could confidently reuse potentially stale evidence.
4. `frameTimestampMs` was post-inference time, not frame time.

## Files inspected
`ui/EyelyApp.kt`, `camera/EyelyCameraController.kt`, `camera/CameraXAnalyzer.kt`, `evidence/SceneEvidence.kt`, related tests.

## Files created / modified / deleted
Created: this report. Modified: `ui/EyelyApp.kt`, `camera/EyelyCameraController.kt`, `evidence/SceneEvidence.kt`, `app/src/test/.../evidence/EvidenceTest.kt` (+4 tests). Deleted: none. No UI redesign, dependency, model or checksum changes.

## Exact implementation changes
1. **Failure invalidation:** `sceneEvidence.onCaptureFailed()` now called on capture failure, RF-DETR load failure, inference failure and pipeline exception in EyelyApp. Historical remains only via historical pathway with disclosure.
2. **Session lifecycle:** Start/Resume rotate session + invalidate previous evidence **only when camera was not already active** (no unnecessary rotation during normal operation); pause/stop/switch already rotated (3.0.1). Verified transitions in code.
3. **Follow-up scene uncertainty:** new `SceneEvidenceManager.followUpTrust(now)` — TRUSTED_CURRENT (≤10 s since frame), UNCERTAIN (>10 s: follow-up discloses "I am not sure the scene is still the same…" and offers fresh look, never claims a measured scene change), NONE (historical-with-disclosure or no-view reply). No raw images retained, no background loop, no dependency; fingerprint comparison at capture remains as measured scene-change evidence.
4. **Timestamps:** `captureFreshFrame` callback now delivers the analyzer's actual frame timestamp `(Bitmap?, frameTimestampMs, error?)`; observation stores frame time distinct from capture/analysis time. Both call sites (visual, OCR) updated.

## Tests added (4; total 156)
Failed-analysis invalidation (shared mechanism for inference/load/exception) with historical-only access; pause→resume session rejection; follow-up trust window (trusted/uncertain/none, scene-change → none); fresh replacement with frame-time preservation.

## Test commands executed and results
- `python3 tools/wakeword/run_tests.py` → **TOTAL PASS 24**.
- `./gradlew :app:testDebugUnitTest` → failed to start: `JAVA_HOME is not set`, no java/Android SDK in this environment. Kotlin tests (156) and Gradle build **not executed**; no pass claimed.
- Brace/paren balance clean on all modified files.

## Remaining limitations
- 10 s trust window is a starting value; tune from device use. It trades some follow-up convenience for honesty.
- No continuous scene monitoring (by design); uncertainty disclosure is the safeguard.
- Coalesced simultaneous captures share one frame instant.
- Build/tests/device unverified.

## Recommended phone testing
1. Build JDK 17, run 156 tests, install.
2. Bottle → turn to chair → "What is in front of me now?" (fresh chair/current scene).
3. Ask visual question, wait >10 s, move phone, follow-up "where is it / tell me more" → uncertainty + fresh-look offer, not confident old answer.
4. Pause camera → resume → follow-up must not use pre-pause evidence as current.
5. Cover camera / trigger failure → honest cannot-see; follow-up must not resurrect old objects as current.
6. Regression: wake word, OCR read/continue/stop, colour, continuous conversation, historical question disclosure.
7. Send build/test results + PASS/FAIL with `EyelyVoice` logs on failure.

## Recommendation
**READY FOR STAGE 3.0.3** at code level; final readiness requires Muhammad's successful build, 156 tests, and the device checks above. Waiting for approval.
