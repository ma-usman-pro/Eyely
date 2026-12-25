# Eyely Stage 3.0 — Hardware-Adaptive AI Architecture and LLM Benchmarking

| Item | Detail |
|---|---|
| Task/stage | Stage 3.0 (architecture + benchmarking foundation) |
| Date | 23 December 2026 (Asia/Karachi) |
| Actual LLM installed/integrated | **No** — architecture only, per brief |
| Gradle/Kotlin tests | **NOT RUN** — no JDK/Android SDK here (`JAVA_HOME is not set`) |
| Benchmarks on physical devices | **None performed** — all figures below are published third-party data or labelled estimates |

## 1. Existing architecture audit (verified from source)
RF-DETR Nano ONNX detection (108 MB, COCO), RapidOCR PP-OCR ONNX (det+rec ~13.7 MB), EvidencePacket/GroundingValidator/Reasoner/TemplateReasoner (Stage 2.9), compositional CommandRouter, VoiceConversationManager, CameraX fresh-frame controller with bounded retry (2.9.1), few-shot wake + MicHandoff, verified model downloader/installer (HTTPS, size+SHA-256, metered consent), app-private storage. Dependencies: Compose, CameraX, ONNX Runtime Android, JUnit — no networking client, no LLM runtime.

## 2–3. LLM/runtime comparison and licensing
Sources: published Dec 2026 third-party Android measurements/catalogues (flagship CPU llama.cpp: Qwen3-0.6B ~18.8 tok/s median, Gemma 3 1B ~18.3, Llama 3.2 1B ~19.4, Qwen3-1.7B ~14.9 on Pixel 10; older 8 GB device: 0.5B class ~20 tok/s, 1.5B ~5.4 sustained with thermal throttling). These are **not** Eyely measurements and mid/low-end phones will be slower.

| Candidate | Runtime | Download (Q4) | Peak RAM (estimate) | Licence | Notes |
|---|---|---|---|---|---|
| Qwen3-0.6B | llama.cpp GGUF | ~380 MB | ~1.6 GB | Apache-2.0 | Multilingual; Roman Urdu weak; smallest viable |
| Gemma 3 1B | LiteRT-LM / llama.cpp | ~770 MB | ~2.2 GB | Gemma Terms | Strong English; Google-optimised Android path |
| Llama 3.2 1B | llama.cpp | ~770 MB | ~2.2 GB | Llama Community | English-first, licence conditions |
| Qwen3-1.7B | llama.cpp | ~1.03 GB | ~2.8 GB | Apache-2.0 | High-end only |
| SmolLM2-360M | llama.cpp | ~260 MB | ~1 GB | Apache-2.0 | Fastest, weakest grounding — not recommended as answerer |

Runtime trade-off: llama.cpp = broad model choice, NDK/CMake native build, ABI splits, APK growth; LiteRT-LM = Google-supported Android path, narrower model catalogue. Both offline-capable; neither is added in this stage. Battery/thermal: sustained CPU generation throttles (published ~28% sustained tax on older hardware); Eyely answers are short (≤~60 tokens) and on-demand, which bounds exposure — estimate, to be measured.

## 4. Hardware-adaptive architecture (implemented)
- `reasoning/DeviceCapability` + `DeviceCapabilityProbe`: total/available RAM (ActivityManager), cores, ABIs, free storage, SDK, low-RAM flag. **Capability-based; no device names.**
- `CapabilityClassifier`: LOW / MID / HIGH tiers. Thresholds are **provisional estimates** derived from published model footprints, explicitly marked for recalibration by benchmarks — not arbitrary final values.
- `LlmCatalog.select(capability)`: smallest candidate fitting tier + available RAM + storage, or `null` → TemplateReasoner only. LOW tier (incl. 32-bit-only, low-RAM flag) never gets a local LLM.
- `LlmProvider` interface + `EvidencePrompt` (evidence + ≤3 turns, strict grounding instructions, no images).
- `ReasoningPipeline`: template first; abstention is authoritative; provider optional; 6 s timeout; failure/unavailable/blank → template; GroundingValidator must pass or answer is rejected to template. Provider replacement needs no pipeline change (tested).
- Fallback matrix: compatible → local model (future stage); insufficient resources/unavailable/offline → existing detection, OCR, templates and conversation unchanged; cloud only as future explicit-consent option, nothing uploaded by default, no keys, no paid APIs.

## 5. Files created / modified / deleted
Created: `reasoning/ReasoningArchitecture.kt`, `reasoning/DeviceCapabilityProbe.kt`, `app/src/test/.../reasoning/ReasoningArchitectureTest.kt` (8 tests), this report.
Modified: none (pipeline not yet wired into EyelyApp — wiring is the next stage, after approval, so current behaviour is untouched).
Deleted: none.

## 6. Exact implementation details
See §4. Prompt contains only structured evidence (labels, confidence, relative position, colour if present, OCR text+confidence) and bounded history. No raw image, audio or conversation leaves the device; there is no network code in this stage.

## 7. Tests added and executed
Added 8: tier classification (incl. 32-bit and low-RAM → LOW), model selection + insufficient-memory/storage fallback, grounded provider answer accepted, hallucinating provider rejected to template, timeout/failure/unavailable/no-provider fallback, abstention overrides provider, prompt evidence/context content, provider replacement. Kotlin total **147** (was 139). Executed here: Python wake tests **24/24 PASS**. Not executed: Kotlin tests/Gradle (no JDK); detection/OCR regression suites are part of the 147 awaiting Muhammad's run.

## 8. Gradle build status
Not run — `JAVA_HOME is not set` in this environment. Muhammad: `gradlew.bat :app:testDebugUnitTest` + `:app:assembleDebug` (JDK 17).

## 9. Benchmark plan (performed vs estimated)
Performed: **none on physical devices.** Estimated/published: §2 figures only.
Reproducible plan for low (2–3 GB RAM), mid (4–6 GB), high (8 GB+) representative phones, same build + pinned model file:
1. Cold model load time (3 runs, median); peak RSS during load+generation (Android Studio profiler / `dumpsys meminfo`).
2. Time-to-first-token and tok/s for fixed Eyely prompts (evidence packet + question, 60-token cap), 10 runs each, cool and after 5 min sustained conversation.
3. End-to-end latency wake→answer; battery % per 30 questions; skin/SoC thermal state (`dumpsys thermalservice`) and throttling onset.
4. Stability: 50-turn conversation, memory growth, crashes/OOM, wake-word coexistence.
5. Grounding accuracy: adversarial question set (absent objects, invented text, distance traps) — validator rejection rate must be 100% for spoken answers.
Pass criteria to set from results before any tier threshold is finalised.

## 10. Unresolved risks and limitations
- Tier thresholds and peak-RAM figures are estimates until §9 runs on real devices.
- Sub-1B grounding quality for Eyely prompts unproven; validator is COCO-label-bound.
- llama.cpp native integration complexity (NDK, ABI, APK size) vs LiteRT-LM catalogue limits — decision needed next stage.
- Roman Urdu generation weak in all candidates; English answers remain the realistic first target.
- Download size 0.38–1 GB needs Wi-Fi consent UX reuse and storage checks (selection already accounts for storage).

## 11. Recommended next stage
Stage 3.1 (after approval): runtime spike on Muhammad's phone only — one runtime, Qwen3-0.6B Q4 pinned download via existing installer, ReasoningPipeline wired behind a default-off toggle, benchmark plan §9 executed and reported before any wider rollout. Device-verify Stages 2.4–2.9.1 in parallel.

**Stopped after Stage 3.0. No LLM will be installed or integrated until this report is reviewed and approved.**
