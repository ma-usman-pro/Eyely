# Eyely Stage 3.1.2 — Real Device LLM Inference and Performance Validation

| Item | Detail |
|---|---|
| Stage / date | Stage 3.1.2, 23 December 2026 (Asia/Karachi) |
| Recommendation | **NOT READY FOR STAGE 3.2** — device validation not yet performed |

## Status by level (never conflated)
| Level | Status |
|---|---|
| Code inspection | ✅ Done this stage |
| Unit testing | ⚠️ 166 Kotlin tests exist, **not executed** (no JDK); Python wake 24/24 executed |
| Successful build | ❌ **Not run** — no JDK/Android SDK in assistant environment |
| Model installation | ⚠️ Workflow implemented; model file size/SHA-256 verified by assistant download in Stage 3.1; on-device install **not tested** |
| Actual model inference | ❌ **NOT TESTED** — no physical device/emulator available to assistant |
| Physical-device verification | ❌ **Not performed** |

## Environment
Assistant environment: Linux VM, no `java`/`javac`/`adb` on PATH, `JAVA_HOME`/`ANDROID_HOME` unset, no Android SDK, no attached device. Project: Gradle 8.9, AGP 8.7.3, Kotlin 2.3.0, LiteRT-LM Android 0.19.1, Compose BOM 2024.12.01, ONNX Runtime 1.20.0, minSdk 26. Compatibility ranges verified in Stage 3.1.1 against official tables; resolution/compile still unproven.

## Files inspected
LiteRtLlmProvider, ReasoningArchitecture, DeviceCapabilityProbe, LlmInstall, ModelDownloader, Evidence/Grounding/SceneEvidence, EyelyApp, Gradle files, tests.
## Files created / modified / deleted
Created: this report. Modified: `ui/EyelyApp.kt` — metered-network warning added to LLM consent text (ConnectivityManager.isActiveNetworkMetered; consent policy unchanged, warning only). Deleted: none.

## Actual build / test commands and results
- `./gradlew :app:testDebugUnitTest` → failed to start: `JAVA_HOME is not set`.
- `./gradlew :app:assembleDebug` → same.
- `python3 tools/wakeword/run_tests.py` → **TOTAL PASS 24**.
No build errors were resolved because no build could run; no dependencies changed.

## Model installation / inference / performance
Expected file `Qwen3-0.6B_dynamic_wi4b32_afp32.litertlm`, 343,490,560 bytes, SHA-256 `bf1aba9c…ce83e0` (verified Stage 3.1). Consent/progress/cancel/resume/checksum/atomic/existing/damaged/removal implemented in 3.1.1; none device-tested. Loading time, first-token latency, generation time, RAM, CPU, timeout frequency: **no measurements exist**; runtime logs `loadMs/genMs` for collection. Eligibility thresholds remain provisional and unvalidated by measurement.

## Grounding/fallback and regression
Code-inspected: validator authoritative, template fallback on missing/loading/timeout/empty/invalid, historical labelled, uncertain follow-up disclosure, wake/mic/STT/TTS/detection/OCR/colour paths untouched by LLM wiring except visual-answer enhancement. None device-verified this stage.

## Exact device validation script for Muhammad
1. Android Studio (JDK 17): `gradlew.bat :app:testDebugUnitTest` → record result; `gradlew.bat :app:assembleDebug` → record result/errors verbatim.
2. Install on phone; note phone model, RAM, Android version.
3. Settings → Install optional language model → confirm consent text (check metered warning on mobile data vs Wi-Fi) → download on Wi-Fi, observe progress; cancel once, resume; verify installed state.
4. Scenario A bottle: "What is in front of me?" B chair + "Is there a television in front of me?" (must not invent). C "What is next to the bottle?" D "What did you see earlier?" E move phone, wait >10 s, follow-up (uncertainty). F airplane mode visual question (offline inference).
5. Remove model → visual question still answers via templates; OCR/colour/wake regression.
6. Collect `EyelyVoice` log lines (LLM loadMs/genMs, validator rejections, fallbacks), answer texts, timings, any crash/heat/battery notes; send with build/test results.

## Remaining bugs/limitations
Build/API/inference unproven; Message extraction sample-based; native cancellation not interruptible; thresholds provisional; follow-up/general LLM enhancement not wired.

## Recommendation
**NOT READY FOR STAGE 3.2** until the device script above passes. Waiting for explicit approval and Muhammad's results.
