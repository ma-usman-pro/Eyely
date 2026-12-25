# Eyely Stage 3.1.1 — LiteRT-LM Compatibility, Model Installation and Runtime Verification Preparation

| Item | Detail |
|---|---|
| Stage / date | Stage 3.1.1, 23 December 2026 (Asia/Karachi) |
| Build executed | **No** — no JDK/Android SDK here (`JAVA_HOME is not set`) |
| Actual inference | **Not executed** |
| Recommendation | **NOT READY FOR STAGE 3.1.2** until build + tests + device inference verified |

## Compatibility findings
- Gradle wrapper 8.9; AGP 8.7.3 (requires Gradle ≥8.9, JDK 17); Kotlin 2.3.0 officially supports Gradle 7.6.3–9.0.0 and AGP 8.2.2–8.13.0 (Kotlin docs compatibility table) → **current combination is within supported ranges**. No dependency changes made this stage.
- LiteRT-LM 0.19.1: Kotlin metadata requires Kotlin ≥2.3 (satisfied); model CPU path requires ≥0.18 (satisfied); AAR minSdk 24 ≤ app minSdk 26. Transitive deps resolve from Google Maven (google() repository present).
- Remaining unverified: actual resolution/compile/dex with Compose BOM 2024.12.01 + ONNX Runtime 1.20.0 alongside LiteRT-LM native libs.

## LiteRT-LM API verification (against official docs, not runtime)
Engine/EngineConfig(modelPath, Backend.CPU(), cacheDir), engine.initialize() on background thread, createConversation(), synchronous sendMessage(String): Message, AutoCloseable close-once semantics — all match official Android guide. `Message.toString()` is what official samples print for generated text; documented structured contents exist but toString is the sample-verified extraction. Still **not runtime-verified**. Cancellation: pipeline timeout + single-inference guard; native generation itself is not interruptible via documented API — timeout abandons result, template spoken. Thread safety: provider busy-guard + inference executor; engine created lazily once, stored only after initialize returns.

## Files inspected
Root/settings/app Gradle files, wrapper properties, LiteRtLlmProvider, ModelDownloader, EyelyApp Settings, reasoning tests.
## Files created / modified / deleted
Created: `reasoning/LlmInstall.kt`, this report. Modified: `ui/EyelyApp.kt` (Settings install workflow), `models/ModelDownloader.kt` (cancellation exception passthrough), reasoning tests (+3). Deleted: none.

## Model installation workflow
Settings → "Install optional language model" → explicit consent card naming Qwen3, ~343 MB, local operation, works-without-it → Download (existing verified downloader: HTTPS, resume from .part, storage check, exact size + SHA-256 verify, atomic install) with progress % and Cancel (CancellationException stops retries; partial never installed/used) → INSTALLED. Remove button closes provider and deletes only the LLM file; RF-DETR/OCR untouched. No first-launch auto-download. Existing valid model detected by exact size and not re-downloaded; damaged/incomplete file → ERROR state, never used, template answers continue, app startup unaffected.

## Consent, privacy, states, hardware
States: NOT_INSTALLED/WAITING_FOR_CONSENT/DOWNLOADING/VERIFYING/INSTALLED/LOADING/READY/UNAVAILABLE/ERROR; template reasoning available in every state. No images/audio to LLM, structured evidence only, historical labelled, validator authoritative. Eligibility unchanged conservative capability policy (arm64, SDK≥26, ≥4 GB total / ≥1.4 GB available RAM, ≥4 cores, ≥700 MB storage, not low-RAM); eligibility does not guarantee performance.

## Tests added (3; total 166)
Consent required/declined/granted, progress/cancel/verify/install/remove transitions, existing-model classification (missing/damaged/valid) + storage sufficiency. Existing suites cover provider failure/timeout/empty/hallucination fallback. Executed: Python wake **24/24 PASS**. Not executed: Kotlin tests/Gradle/inference (no JDK/SDK/device).

## Remaining limitations
Build/API runtime unverified; Message extraction sample-based; native cancellation not interruptible; metered-network warning is in consent text size disclosure but no separate metered detection in this flow; eligibility thresholds provisional.

## Physical-device instructions
Build JDK 17 → 166 tests → assembleDebug → install → Settings install flow on Wi-Fi (consent, progress, cancel+resume, checksum) → visual questions with loadMs/genMs logs → remove model → template answers → regression wake/OCR/colour. Send results + phone model/RAM.

## Recommendation
**NOT READY FOR STAGE 3.1.2** until build, tests and one real device inference pass. Waiting for explicit approval.
