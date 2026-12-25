# Eyely Stage 2.9.1 — Camera Fresh-Frame Reliability and Natural Conversation

| Item | Detail |
|---|---|
| Task/stage | Stage 2.9.1 |
| Date | 23 December 2026 (Asia/Karachi) |
| LLM integrated | **No** |
| Gradle/Kotlin tests | **NOT RUN** — no JDK/Android SDK here (`JAVA_HOME is not set`) |
| Physical-device verification | **NOT TESTED** |

## 1. Root causes discovered (from source)
1. **Single-slot capture:** `capturePending` AtomicBoolean rejected any concurrent visual question outright ("already looking"), and a second request could race the single callback slot.
2. **No retry:** one 6 s timeout; if camera bind/analyzer startup was slow (cold start, resume from background where lifecycle pauses analysis while `isActive` stayed true), the request simply failed with the fresh-frame message.
3. **Conversion failure killed the request:** one bad `ImageProxyConverter` frame ended capture immediately instead of waiting for the next frame.
4. **No staleness check:** analyzer timestamp was discarded (`onBitmap = { bitmap, _ -> }`), so frame age was never verified.
5. **No cancellation:** pause/stop unbound the camera but left the pending capture to time out.
6. **Conversation:** "help me find…" matched generic Help before intent classification; "how are you", "what did you just say", "I didn't understand", "goodbye/Eyely sleep", "what is that thing", "anything next to it", "I am looking for my phone" and general-knowledge "what is X" were not distinguished; unclear speech got a look-for-something prompt.

## 2. Files inspected
`camera/EyelyCameraController.kt`, `camera/CameraXAnalyzer.kt`, `camera/RfDetrMobileDetector.kt`, `camera/VisualAnswer.kt`, `voice/CommandRouter.kt`, `voice/VoiceConversationManager.kt`, `evidence/Evidence.kt`, `ui/EyelyApp.kt`.

## 3. Files created / modified / deleted
Created: `camera/FreshFramePolicy.kt` (pure bounded-retry/staleness policy), `app/src/test/.../camera/FreshFramePolicyTest.kt` (8 tests), this report.
Modified: `camera/EyelyCameraController.kt`, `voice/CommandRouter.kt`, `ui/EyelyApp.kt`.
Deleted: none. No dependencies, model/checksum changes, UI redesign or uploads.

## 4–5. Camera reliability changes
- Concurrent requests **coalesce** onto one capture; each waiter receives its own bitmap copy.
- **Bounded retry:** 4 s attempt → one camera rebind retry → clear spoken error. No infinite retries, nothing blocks the main thread (handler-posted timeouts, analysis executor unchanged).
- Frame-conversion failure now waits for the next frame instead of failing.
- **Staleness:** analyzer timestamp checked against `FreshFramePolicy.MAX_FRAME_AGE_MS` (1.5 s); stale frames are recycled and never delivered as fresh; no cached image is ever reused.
- **Cancellation:** pause/stop/background unbind cancels pending captures via generation counter; outdated requests cannot deliver.
- Start failure during retry reports camera-in-use honestly. All paths log under `EyelyVoice`.

## 6. Natural conversation changes
Intent layer now distinguishes: visual questions, follow-ups ("what is that thing?", "anything next to it?"), find-object statements/requests ("I am looking for my phone", "help me find something" — routed to the real fresh-frame detection pipeline), colour, OCR, greetings, thanks, "how are you", repeat/clarification ("what did you just say?", "I didn't understand" → repeats), general knowledge ("what is artificial intelligence?" → honest no-knowledge-provider reply, not treated as visual), unclear speech → "Sorry, I didn't quite understand. Could you tell me a little more?" Verified: no "give a command" wording exists anywhere.

## 7. Continuous conversation and microphone handoff
Existing verified flow preserved: wake → MicHandoff releases wake AudioRecord → recognizer listens → answer spoken → manager listens again without re-wake (Stage 2.4/2.5), context bounded (Stage 2.9 packet + 3 turns), follow-ups use recent evidence with staleness disclosure, fresh questions capture fresh frames. Exit now also via "Eyely sleep"/"goodbye"/"that's all" → Sleep state; wake service resumes only if user enabled it; recognizer and wake service never hold the mic simultaneously (unchanged ownership rules).

## 8–9. Tests
Added 8: fresh/stale/future frame rejection, bounded retry, natural visual, follow-ups, statements/requests, general conversation/knowledge, natural exit, unclear→clarify. Kotlin total **139** (was 131). Executed here: Python wake tests **24/24 PASS**; brace balance clean. Not executed: Kotlin tests/Gradle (no JDK).

## 10–11. Build / device status
Gradle not run (no JDK/Android SDK in this environment). Nothing in this stage is physically verified.

## 12. Remaining limitations
- Coalesced waiters share one scene instant (correct for simultaneous questions; sequential questions still capture fresh).
- Rebind retry adds up to ~4 s worst-case latency before success/error.
- Rule-based intent still not an LLM; unusual phrasings may clarify instead of answering.
- Background/foreground camera behaviour depends on Activity lifecycle on the actual phone.

## 13. Phone testing instructions
1. Build (JDK 17), run 139 tests, install.
2. Cold start → "Eyely" → immediately "What is in front of me?" (repeat 5×, incl. after backgrounding the app and returning): expect answers, no fresh-frame error; check `EyelyVoice` logs for coalesce/rebind lines.
3. Ask two visual questions back-to-back quickly; then "What is that thing?", "Anything next to it?", "I am looking for my phone", "How are you?", "What is artificial intelligence?", gibberish, "What did you just say?", "Goodbye" → wake word works again after.
4. Regression: OCR read/continue/repeat/stop, colour, wake enrolment state, model install state.
5. Send build/test result + any failure with `EyelyVoice` log lines.

Waiting for approval. Stage 3.0 not started.
