# Eyely Stage 2.9 — Evidence Intelligence Foundation

| Item | Detail |
|---|---|
| Task/stage | Stage 2.9: Evidence Intelligence Foundation |
| Date | 23 December 2026 (Asia/Karachi) |
| LLM integrated | **No** — interface + guardrails only, per brief |
| Gradle build / Kotlin tests | **NOT RUN** — no JDK/Android SDK here (`JAVA_HOME is not set`) |
| Physical-device verification | **NOT TESTED** |

## Files inspected
`camera/RfDetrMobileDetector.kt`, `camera/CameraXAnalyzer.kt` (MobileDetection), `camera/VisualAnswer.kt`, `ocr/OcrEngine.kt`, `ocr/OcrTextProcessing.kt`, `voice/CommandRouter.kt`, `voice/VoiceConversationManager.kt`, `ui/EyelyApp.kt` (session state, follow-up/OCR branches).

## Files created
- `app/src/main/java/com/eyely/app/evidence/Evidence.kt` — EvidencePacket, ObjectEvidence, TextEvidence, EvidenceSource, ConversationContext, ReasonedAnswer, Reasoner interface
- `app/src/main/java/com/eyely/app/evidence/Grounding.kt` — GroundingValidator, TemplateReasoner (safe default)
- `app/src/test/java/com/eyely/app/evidence/EvidenceTest.kt` — 12 tests
- This report (`EYELY_STAGE2_9_EVIDENCE_REPORT.md` in project root)

## Files modified
- `app/src/main/java/com/eyely/app/ui/EyelyApp.kt` — bounded `evidenceContext` holder; visual answers store an RF-DETR packet (label, rawScore confidence, box); OCR stores a text packet (text, confidence, reading order) + reading state; follow-ups prefix a staleness note when the packet is older than the 30 s fresh window, so old observations are never silently presented as current.

## Files deleted
None. No new dependencies, APIs, downloads or image uploads. Wake, mic handoff, STT/TTS, detection, OCR, continue/repeat/stop, UI and auto-install untouched.

## Evidence packet schema
`EvidencePacket(objects, texts, capturedAtMs, source, unavailable)`; `ObjectEvidence(label, confidence, xMin/yMin/xMax/yMax, colour?, source)` with derived relative `position` (upper/middle/lower × left/centre/right) and `areaFraction` (explicitly not distance); `TextEvidence(text, confidence, readingOrder, source)`. Freshness: `isFresh(now, 30 s default)`, `ageMs`. `conflicts()` flags same-label confidence spread > 0.5. Confidence and source are preserved verbatim; uncertain evidence is never upgraded.

## Reasoner interface design
`Reasoner.answer(question, packet?, context, nowMs): ReasonedAnswer(text, evidenceRefs, sufficientEvidence, needsFreshCapture, uncertainty)`. `ConversationContext(lastPacket, lastAnswer, ocrSections, ocrSectionIndex, turns≤3)`. New visual questions still capture fresh frames in EyelyApp; follow-ups use recent evidence with staleness disclosure.

## Grounding and safety rules (deterministic)
`GroundingValidator.validate(answer, packet)` rejects: (1) object claims for known COCO labels absent from evidence (negations like "I don't see a dog" allowed); (2) quoted text not present verbatim in OCR evidence; (3) exact distance claims (metres/feet/cm). `TemplateReasoner` abstains + requests fresh capture on missing/stale evidence, surfaces conflicts and unavailable items, and is the fallback whenever a future LLM answer fails validation — the LLM can never override evidence.

## Tests added (12) and results
Packet confidence/source preservation, OCR preservation, relative position, freshness window, missing-evidence abstention, stale follow-up, conflicting evidence, unsupported object claim, supported/negated claims, invented OCR quote, exact-distance rejection, fake-reasoner fallback, 3-turn context bound. Kotlin total now **131** (was 119). Executed here: Python wake tests **24/24 PASS**. Not executed: Kotlin tests and Gradle build (no JDK — Muhammad to run `gradlew.bat :app:testDebugUnitTest` and `:app:assembleDebug`, JDK 17); no device testing.

## Remaining limitations
- Validator label list is COCO-bound; paraphrases/synonyms of absent objects could slip through — acceptable for foundation, revisit with LLM stage.
- Colour is in schema but not yet populated into packets (colour path still answers directly).
- Context is in-memory only; process death loses it (by design, privacy).
- Fresh window (30 s) is a starting value to tune from device use.

## Recommended next stage
Stage 3.0 on-device runtime spike (llama.cpp/LiteRT-LM + Qwen3-0.6B) only after approval and phone RAM known; device-verify Stages 2.4–2.9 first. Waiting for approval.
