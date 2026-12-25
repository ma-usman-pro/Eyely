# Eyely Stage 3.0.3 — Visual Evidence Reliability Hardening

| Item | Detail |
|---|---|
| Stage / date | Stage 3.0.3, 23 December 2026 (Asia/Karachi) |
| LLM / new models | None |
| Gradle/Kotlin tests | **NOT RUN** — no JDK/Android SDK here (`JAVA_HOME is not set`) |
| Physical-device verification | **Not performed** |
| Recommendation | **NOT READY FOR STAGE 3.1** until build + 161 tests + device checks pass (code-level hardening complete) |

## Architecture inspected (verified against source, not prior reports)
`evidence/SceneEvidence.kt`, `evidence/Evidence.kt`, `evidence/Grounding.kt`, `ui/EyelyApp.kt`, `camera/EyelyCameraController.kt`, `camera/CameraXAnalyzer.kt`, `voice/CommandRouter.kt`, evidence/camera/reasoning unit tests. Confirmed: single-thread inference executor, capture coalescing with per-waiter bitmap copies, bitmap recycle in finally blocks, bounded history (one current + one historical observation), 8×8 fingerprint (64 pixel reads — negligible).

## Bugs discovered
1. **Late inference could resurrect invalidated evidence:** pause/stop/session-change/failure during inference did not stop the in-flight result from calling `recordFresh` afterwards, restoring an observation from the old session/scene as current.
2. **Older request could overwrite newer:** two quick visual questions — the earlier result could record after the later one (coalescing made this unlikely but not impossible across capture generations).
3. No other meaningful issues found: follow-up trust (10 s) applied consistently, historical never promoted except by new successful analysis, failed analysis never restores old current, cancellation leaves waiters cleared and pending flag reset, retries bounded and generation-guarded, no raw frames retained.

## Root cause
Evidence lifecycle had identity/session/status but no ordering token tying an asynchronous result to the request/session that produced it.

## Files created / modified / deleted
Created: this report. Modified: `evidence/SceneEvidence.kt` (generation token), `ui/EyelyApp.kt` (token per visual request), `app/src/test/.../evidence/EvidenceTest.kt` (+5 tests). Deleted: none.

## Exact implementation changes
- `SceneEvidenceManager.beginRequest(): Long` issues a generation token per visual question; every invalidation (capture/inference failure, scene change, session change) increments generation.
- `recordFresh(..., token)` returns null and records nothing if the token is outdated; EyelyApp logs "outdated inference result discarded". Spoken answer for that request is unaffected; evidence state cannot be overwritten/resurrected by late callbacks.
- Manager mutation methods synchronised (inference thread vs main thread).
- Coalesced simultaneous questions: latest token records the shared frame; earlier token's duplicate record is discarded — one observation, no duplicate evidence.

## Tests added (5; total 161)
Old inference cannot overwrite newer; session change during inference rejects late result; failure invalidation cannot be undone by late callback; historical never silently becomes current (only new fresh analysis restores); cancellation leaves manager valid.

## Commands executed and results
- `python3 tools/wakeword/run_tests.py` → **TOTAL PASS 24**.
- `./gradlew :app:testDebugUnitTest` → failed to start, `JAVA_HOME is not set`; no JDK/Android SDK in this environment. Kotlin tests (161) and Gradle build not executed; nothing claimed as passed.
- Brace balance clean on modified files.

## Performance and memory findings
History bounded to 2 observations (no growth). Fingerprint = 64 pixel reads per visual question. Single-thread inference prevents parallel model memory blow-up; coalescing prevents duplicate capture, though each waiter still runs inference on its copy (acceptable; noted). Bitmaps recycled in finally; stale frames recycled in controller. No background loops; suitable for low-end devices as far as this layer is concerned.

## Remaining limitations
- Trust window (10 s) and fingerprint threshold (18/64) are starting values awaiting device data.
- No continuous scene monitoring; uncertainty disclosure remains the safeguard.
- Build, Kotlin tests, device behaviour unverified.

## Recommended device tests
Build (JDK 17) + 161 tests; bottle→chair fresh question; two rapid visual questions; pause camera mid-question then follow-up; move phone + wait >10 s + follow-up (uncertainty); OCR/colour/wake/continuous-conversation regression; `EyelyVoice` logs on any failure.

## Final recommendation
**NOT READY FOR STAGE 3.1** until Muhammad's build, 161 tests and device checks pass — then ready. Source inspection, unit tests, builds and device testing are separate levels; only the first is complete here. Waiting for explicit approval; Stage 3.1 not begun.
