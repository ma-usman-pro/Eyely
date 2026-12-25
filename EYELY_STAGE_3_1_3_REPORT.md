# Eyely Stage 3.1.3 — Natural Conversation and Low-Latency Response Pipeline

| Item | Detail |
|---|---|
| Stage / date | Stage 3.1.3, 25 December 2026 (Asia/Karachi) |
| Recommendation | **NOT READY for Stage 3.1.4** until build, 173 tests and device checks pass |

## Initial architecture findings
CommandRouter already compositional but "What is this?" routed to stale FollowUp, several natural phrases fell to Clarify, visual questions never ran OCR, template wording was robotic ("I can detect"). Vision readiness already cached by path+size+mtime in EyelyModelStore (no re-hash per question) — verified, not duplicated. LLM provider already reused (single instance), inference off main thread, validator authoritative.

## Files inspected
CommandRouter, EyelyApp, VisualAnswer, Pipeline/OCR/detector holders, ReasoningArchitecture, Evidence/Grounding/SceneEvidence, tests.
## Files created
- `camera/PipelineCoordination.kt` — pure mode decision (DETECTION_ONLY / PARALLEL / SEQUENTIAL).
- `voice/NaturalPipelineTest.kt` — 7 tests.
- This report `EYELY_STAGE_3_1_3_REPORT.md`.
## Files modified
- `voice/CommandRouter.kt` — natural phrases: what is this/that, ye kya hai, tell me what you noticed → fresh VisualQuestion; tell me more / what else / beside it / other one / aur batao / dusra wala → FollowUp; same object earlier → Historical; can you read this / parh do → ReadText; short object questions ("bottle?") → VisualQuestion.
- `camera/VisualAnswer.kt` — natural wording ("I can see a bottle … in front of you"), beside/next-to spatial answer from box positions with honesty limit, other-one resolution, tell-me-more expansion.
- `ui/EyelyApp.kt` — context-aware clarification (no generic repeated phrase); OCR runs concurrently on a bitmap copy in a dedicated executor when the question needs text and device capability permits (≥4 cores, ≥900 MB available, not low-RAM), sequential fallback otherwise, detection-only questions never wait for OCR; OCR lines combined into the EvidencePacket and spoken answer; 4 s OCR join timeout, failure → detection answer only.
## Files deleted
None.

## Parallel processing status
Implemented in code (separate OCR executor + bitmap copy, own recycling, detector session untouched, coalesced capture unchanged). **Not verified** — no device/build in assistant environment; do not claim measured speedup.

## Latency changes
Detection-only questions skip OCR entirely; text questions overlap OCR with detection on capable devices; readiness hash already cached; LLM instance reused; no token streaming claimed (LiteRT-LM streaming not implemented).

## Tests
Kotlin unit tests: **173 total** (166 + 7 new), **0 executed** — no JDK/Android SDK (`JAVA_HOME is not set`). Python wake tests executed: **24/24 PASS**. Static brace/paren balance checked on changed files.
## Gradle build
Not run (no JDK). Muhammad previously confirmed main+test compilation with warnings only (pre-3.1.3).
## Physical device / performance
**NOT TESTED.** No capture/detection/OCR/LLM/TTS timings, memory, CPU or thermal measurements exist; none invented.

## Limitations / regression risks
Follow-up "other one/beside it" uses confidence order, not true referent tracking; Roman Urdu coverage limited to added phrases; parallel OCR bitmap copy costs memory on large frames; OCR confidence recorded as 1f in combined packet (line confidences not propagated in this path); clarification still possible for genuinely unknown phrases.

## Recommendation
**NOT READY for Stage 3.1.4** until: build succeeds, 173 tests pass, device checks (natural questions list, sign+object question, tell me more, beside it, other one, wake/OCR/colour regression) pass. Waiting for explicit approval.
