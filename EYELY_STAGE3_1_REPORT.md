# Eyely Stage 3.1 — Hardware-Adaptive Local LLM Runtime Integration

| Item | Detail |
|---|---|
| Stage / date | Stage 3.1, 23 December 2026 (Asia/Karachi) |
| Runtime | LiteRT-LM Android 0.19.1 (Google AI Edge), CPU backend |
| Model | Qwen3-0.6B dynamic INT4 `.litertlm`, Apache-2.0 |
| Gradle/Kotlin tests | **NOT RUN** — no JDK/Android SDK here (`JAVA_HOME is not set`) |
| Actual inference executed | **No** — no Android device/emulator or JDK in this environment |
| Physical-device verification | **Not performed** |
| Recommendation | **NOT READY FOR STAGE 3.2** until build + tests + device inference verified |

## Existing architecture inspected
Stage 3.0 `ReasoningArchitecture.kt` (DeviceCapability, classifier, catalog, LlmProvider, EvidencePrompt, ReasoningPipeline), `DeviceCapabilityProbe.kt`, Evidence/Grounding/SceneEvidence, CommandRouter, EyelyApp, ModelDownloader catalog, Gradle config (Kotlin 2.0.21, AGP 8.7.3). No interfaces duplicated.

## Runtime selected and justification
LiteRT-LM over llama.cpp: official Google Android Maven AAR (no NDK/CMake native build in-project), Kotlin API, CPU/GPU/NPU backends, maintained. llama.cpp would require vendoring native code + JNI, unverifiable here. **Compatibility blocker found and addressed in config:** litertlm-android ≥0.17 carries Kotlin 2.4 metadata requiring Kotlin ≥2.3 compiler; project Kotlin upgraded 2.0.21 → **2.3.0** (root `build.gradle.kts`). AGP 8.7.3 + Kotlin 2.3 combination is **unverified** — first thing Muhammad's build must confirm. Model CPU path needs LiteRT-LM ≥0.18; pinned 0.19.1.

## Exact model
- Repository: `litert-community/Qwen3-0.6B` (Hugging Face), base `Qwen/Qwen3-0.6B`
- File: `Qwen3-0.6B_dynamic_wi4b32_afp32.litertlm` (dynamic INT4 block-32, 4096 context)
- Size: **343,490,560 bytes**; SHA-256 **`bf1aba9ce8d963124407353c6aa4cbf72eba78db21ae133de983eac672ce83e0`** — verified by full download + hash in this environment 2026-12-23 (verification copy not retained in project).
- Licence: Apache-2.0 (Qwen3). Expected RAM: ~1–1.6 GB peak (published third-party RSS ~0.73–1.04 GB on flagship for similar INT4 builds; Eyely performance unmeasured).

## Files created / modified / deleted
Created: `reasoning/LiteRtLlmProvider.kt` (provider + LlmModelStore + LlmEligibility), this report.
Modified: `models/ModelDownloader.kt` (LLM catalog entry pinned size/SHA-256/HTTPS URL), `ui/EyelyApp.kt` (LLM enhancement wiring), `build.gradle.kts` (Kotlin 2.3.0), `app/build.gradle.kts` (litertlm-android 0.19.1), reasoning tests (+2).
Deleted: none.

## Exact integration changes
- `LiteRtLlmProvider : LlmProvider`: real LiteRT-LM `Engine`/`EngineConfig(Backend.CPU)`/`createConversation().sendMessage()`, lazy single engine (no repeated loading), single-inference guard, bounded prompt (4000 chars) / output (600 chars), `<think>` stripping, empty-response rejection, states NOT_INSTALLED/LOADING/READY/UNAVAILABLE/ERROR, load/generate timing fields, safe close.
- EyelyApp visual branch: template answer computed first; LLM used only if model installed (exact size) **and** device eligible; prompt = EvidencePrompt (structured evidence + ≤3 turns, no images); answer must pass GroundingValidator or template is spoken; any exception → template. Runs on inference executor (background), never main thread.
- Download: catalog entry reuses existing verified downloader spec (HTTPS, SHA-256, atomic install helper, storage check in downloader). **Not yet wired into first-launch UI flow** — 343 MB needs its own explicit consent step; until installed, Eyely behaves exactly as Stage 3.0.3. Offline after install; no uploads, keys or cloud.

## Device-adaptive selection policy
Eligible only if: not low-RAM device, arm64-v8a, SDK ≥26, total RAM ≥4 GB, available RAM ≥1.4 GB, ≥4 cores, ≥700 MB free storage. Otherwise TemplateReasoner. No device-name hardcoding. Loading/inference failure, timeout (pipeline), empty/invalid output → template fallback; insufficient evidence abstains before provider is consulted.

## Tests added (2; total 163)
Eligibility matrix (compatible vs low-RAM/32-bit/storage/SDK), empty provider output fallback. Existing pipeline tests cover timeout/failure/hallucination/historical/abstention/concurrent-replacement. Executed here: Python wake **24/24 PASS**; model download+hash verification. Not executed: Kotlin tests, Gradle build, any inference — no JDK/Android SDK/device.

## Performance measurements
None actual. Load/generate ms are logged at runtime (`LLM answer used loadMs= genMs=`) for device measurement. Published benchmarks are not Eyely performance and are not claimed.

## Known limitations
- Kotlin 2.3.0 + AGP 8.7.3 + litertlm 0.19.1 build unverified; possible metadata/AGP incompatibility.
- `Message.toString()` text extraction per official docs sample; verify on device.
- LLM download consent UI not wired; model must be installed via future flow/manual placement for first device test.
- Follow-up/general questions not yet LLM-enhanced (visual answers only); object re-identification not claimed.
- Roman Urdu generation quality unknown.

## Recommended phone testing
1. Build in Android Studio (JDK 17): confirm Kotlin/AGP/LiteRT-LM resolve; run 163 tests; assembleDebug.
2. Place verified model file at app-private `files/models/llm/Qwen3-0.6B_dynamic_wi4b32_afp32.litertlm` (or wait for download-flow stage), check eligibility logs.
3. Visual questions: answer naturalness, grounding (absent-object traps), latency loadMs/genMs, fallback when model removed, offline airplane-mode run, thermal/battery over 20 questions.
4. Regression: wake, OCR, colour, follow-ups, historical disclosure.
5. Send build result, test result, log lines, phone model/RAM.

## Recommendation
**NOT READY FOR STAGE 3.2.** Architecture, provider code, pinned model and grounding wiring are implemented; a working runtime, actual inference, successful build and device testing are **not yet demonstrated**. Waiting for approval.
