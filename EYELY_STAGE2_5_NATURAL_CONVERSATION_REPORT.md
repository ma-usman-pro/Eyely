# Eyely Stage 2.5 — Natural Conversation and Intelligent Voice Command Understanding

| Item | Detail |
|---|---|
| Task/stage | Stage 2.5: Natural Conversation and Intelligent Voice Command Understanding |
| Date | 23 December 2026 |
| Physical-device verification | **NOT TESTED** by the assistant |
| Gradle build | **NOT RUN** — no JDK/Android SDK here (`JAVA_HOME is not set`) |
| General-knowledge backend | **None exists** in the app (verified by inspection: no HTTP/API/LLM code or configuration); none invented |

## 1. Root cause of restrictive behaviour

`CommandRouter` was a fixed substring phrase list: any natural rephrasing that missed the exact phrases fell to `Unknown` and a generic "I do not know that command yet" reply. There was no intent composition (action + object/scene), no conversational context (follow-ups like "what about the one on the left?" were unanswerable), no greeting/thanks handling, colour questions were unrouted, and general questions were indistinguishable from unclear speech.

## 2. Files inspected

`CommandRouter.kt`, `VoiceConversationManager.kt`, `EyelyApp.kt`, `VisualAnswer.kt`, `CameraXAnalyzer.kt` (MobileDetection), plus a codebase search for any backend/HTTP/LLM connection (none found).

## 3. Files created / modified / deleted

Created:
- `app/src/test/java/com/eyely/app/voice/NaturalConversationTest.kt` (12 tests)
- This report (`EYELY_STAGE2_5_NATURAL_CONVERSATION_REPORT.md` in project root)

Modified:
- `app/src/main/java/com/eyely/app/voice/CommandRouter.kt`
- `app/src/main/java/com/eyely/app/camera/VisualAnswer.kt`
- `app/src/main/java/com/eyely/app/ui/EyelyApp.kt`

Deleted: none. Wake word, mic handoff, speech recognition, TTS and RF-DETR pipeline preserved; camera only activates for visual/colour questions.

## 4. Exact implementation changes

- **Compositional intent classification** (`CommandRouter.classifyIntent`): token signals are combined rather than matching whole phrases — visual verbs (see/look/describe/find/show/tell/scan…) × scene nouns (front/around/surroundings/nearby/looking at), object nouns × finding/question words, text nouns (read/sign/written/writing…) → ReadText, colour/rang → ColourQuestion, pronoun references (it/that/one + closer/left/right/more/about) → FollowUp, Roman Urdu visual words retained. New command types: Greeting, Thanks, ColourQuestion, FollowUp, Clarify, UnsupportedGeneral. Existing explicit controls (sleep, stop, settings, volume, camera commands, language) keep priority.
- **Conversational context:** EyelyApp stores the most recent detections (`lastDetections`) from every visual/colour answer. Follow-ups are answered from that evidence by `VisualAnswer.followUp`: left/right object, apparently-closest (largest box, with honest "cannot measure exact distance"), tell-me-more listing, named-object position; with no recent view it says so and invites a visual question. No camera inference for follow-ups.
- **Colour questions** use the existing verified pipeline (readiness check → fresh frame → RF-DETR), then sample the centre of the matched detection box from the fresh bitmap and name the average colour via pure, tested `ColourNaming`. Wording is evidence-bound ("appears mostly X in the centre of the detected area"); no detection → honest refusal.
- **Natural fallback:** unclear recognised speech → "I heard you, but I am not sure what you would like. Could you explain what you'd like me to look for?" General-knowledge questions → honest explanation that no knowledge service is connected, with what Eyely can do. Greetings/thanks/help/sleep handled conversationally. Speech-recognition failures keep their separate specific messages from Stage 2.4. The old generic unknown-command response is removed.
- **Unsupported visual targets** (watch/keys/wallet…) still get the honest cannot-reliably-recognise answer from VisualAnswer; OCR requests still honestly report text reading unavailable. Nothing is fabricated.

## 5. Tests

Added 12 tests: varied visual phrasings, object finding, text reading, colour routing, follow-up routing, greetings/thanks/help/sleep, unsupported general knowledge, unclear-speech clarification, Roman Urdu, existing visual regression, follow-up answers from context, colour naming. Kotlin total now **102** (was 90).

Executed here: Python wake tests **24/24 PASS**; brace/paren balance clean on modified files.
Not executed: Kotlin unit tests and Gradle build (no JDK/Android SDK in this environment). Muhammad: `gradlew.bat :app:testDebugUnitTest`, `gradlew.bat :app:assembleDebug` (JDK 17), share exact results.

## 6. Implemented but not physically tested

All of Stage 2.5 (intent routing in real recognition transcripts, follow-up context, colour sampling), plus Stage 2.4 speech fixes still awaiting device confirmation. Recognition transcripts vary by phone/service, so real phrasings may still miss; `EyelyVoice` logs show recognised command type for diagnosis.

## 7. Remaining limitations

- Intent understanding is on-device compositional rules, not a language model; truly novel phrasings can still land in Clarify (which now asks helpfully instead of failing).
- No general-knowledge answers until a real backend/LLM is configured in a future approved stage.
- Colour is an average of the box centre — mixed/background colours can mislead; wording reflects that.
- Follow-up context is the last view only and goes stale if the user moves; answers say "in my last view".
- OCR still not implemented; enrolment consistency check still outstanding.

## 8. Device testing instructions

1. Build, run 102 unit tests, install.
2. "Eyely, what am I looking at?" / "describe my surroundings" / "tell me what's around me" → visual answers.
3. "Where is my water bottle?" / "can you find my bag?" → position or honest not-detected.
4. Follow-ups without re-waking: "what about the one on the left?", "is it closer to me?", "tell me more about it", "what colour is it?", "can you repeat that?"
5. "Hello Eyely", "thank you", "what can you help me with?", "go to sleep" → conversational replies, no camera.
6. "Who wrote Hamlet?" → honest no-knowledge-service reply. Mumble an unclear sentence → clarification question, not a hearing error.
7. "Read this for me" → honest OCR-unavailable reply.
8. Roman Urdu: "mere samne kya hai", "shukriya".

## 9. Recommended next stage

Verify Stages 2.4–2.5 on device first. Then, with approval: enrolment consistency check (Stage 2.1 outstanding item) or OCR, whichever Muhammad prioritises. Waiting for approval; no further stage started.
