# Eyely Stage 3.0.1 — Stale Visual Evidence and Scene Change Detection

| Item | Detail |
|---|---|
| Task/stage | Stage 3.0.1 |
| Date | 23 December 2026 (Asia/Karachi) |
| LLM integrated | **No** |
| Gradle/Kotlin tests | **NOT RUN** — no JDK/Android SDK here (`JAVA_HOME is not set`) |
| Physical-device verification | **NOT TESTED** by assistant; bug was reported from Muhammad's device testing |

## 1. Exact root cause discovered (traced in source)
New visual questions DO capture a fresh frame (`EyelyApp` VisualQuestion branch → `captureFreshFrame` → RF-DETR on that bitmap). The stale-answer paths were around it:
1. **No current/historical separation:** one `lastDetections` + one `lastPacket` served every purpose. Follow-up phrasing after turning the phone answered from previous detections with only a 30-second freshness note — inside 30 s, old objects were presented as current with no disclosure.
2. **No scene-change or session invalidation:** camera pause/stop/switch, backgrounding, or physically turning the phone never invalidated evidence; time was the only test.
3. **Coalesced captures (2.9.1):** a question asked while a capture was pending shared that frame even if the phone had since moved.
4. **No observation identity:** packets had no observation ID, frame timestamp or camera-session ID, so "current" could not be proven.
5. Ambiguous/historical phrasing ("where is it?", "what did you see earlier?") had no dedicated handling.

## 2. Files inspected
`camera/CameraXAnalyzer.kt`, `camera/EyelyCameraController.kt`, `camera/RfDetrMobileDetector.kt`, `camera/VisualAnswer.kt`, `evidence/Evidence.kt`, `evidence/Grounding.kt`, `reasoning/ReasoningArchitecture.kt`, `voice/VoiceConversationManager.kt`, `voice/CommandRouter.kt`, `ui/EyelyApp.kt`.

## 3. Files created / modified / deleted
Created: `evidence/SceneEvidence.kt` (Observation, SceneEvidenceManager, SceneChangeDetector), this report.
Modified: `ui/EyelyApp.kt` (scene evidence wiring, historical/ambiguous handling, session invalidation on pause/stop/switch, capture-failure invalidation, frame fingerprint), `voice/CommandRouter.kt` (HistoricalQuestion, AmbiguousReference), `app/src/test/.../evidence/EvidenceTest.kt` (+5 tests).
Deleted: none. No LLM, model/checksum changes, UI redesign, uploads or new dependencies.

## 4. Exact changes
- **Separation:** `SceneEvidenceManager` holds `current` (only from successful fresh analysis) and `historical` (explicitly marked). New visual questions always capture fresh and replace current only after successful inference; failed capture/inference clears current — never silently falls back to old detections.
- **Lifecycle:** each Observation has UUID, frame timestamp, capture timestamp, camera-session ID, source (in packet), freshness status (CURRENT/HISTORICAL/INVALIDATED). Session change (pause/stop/switch) and scene change invalidate current immediately; the 30 s window is no longer the only test.
- **Scene change:** lightweight 8×8 luminance fingerprint (average-hash) of each fresh frame, Hamming distance >18/64 = scene changed (logged; previous evidence becomes historical). No heavy CV model, no raw frames stored. Motion sensors not required; absence changes nothing.
- **Conversation:** "What did you see earlier?" answers from historical with explicit disclosure; "Where is it?" asks clarification / names current object for confirmation; follow-ups use current evidence, or historical only with disclosure + fresh-look offer; camera failure says it cannot see now, never repeats the old answer.

## 5. Tests added and results
Added 5: new frame replaces old (historical preserved+marked), scene change invalidates immediately, session change + capture failure invalidate, fingerprint scene-change detection incl. no-baseline safety, historical/ambiguous/new-question routing. Kotlin total **152** (was 147). Executed here: Python wake tests **24/24 PASS**. Not executed: Kotlin/Gradle (no JDK).

## 6–8. Existing tests / build / device status
Existing suites (detection, OCR, voice, grounding, reasoning) are within the 152 awaiting Muhammad's run. Gradle not run (`JAVA_HOME is not set`). No physical-device verification by assistant.

## 9. Remaining limitations
- Fingerprint threshold (18/64) is a starting value; lighting changes may trigger false scene-change (safe direction: evidence downgraded, fresh capture requested) and small movements may miss (mitigated: new questions always capture fresh regardless).
- Coalesced simultaneous questions still share one frame instant.
- Motion-sensor invalidation not implemented; frame fingerprint + session invalidation cover the reported bug without sensor dependency.
- Follow-up object matching is label-based, not visual re-identification.

## 10. Phone-testing instructions
1. Build (JDK 17), run 152 tests, install Stage 3.0.1 package.
2. Example A: point at bottle → "What is in front of me?" → turn to chair → "What is in front of me now?" Must describe chair/current scene, never bottle from history.
3. Example B: "What did you see earlier?" → earlier objects, explicitly called earlier.
4. Example C: turn phone, ask "Where is it?" → clarification, not confident old location.
5. Example D: cover camera / revoke permission mid-test → honest cannot-see, no old answer.
6. Regression: OCR read/continue/stop, colour, wake word, follow-ups without moving, `EyelyVoice` logs for "scene change detected".
7. Send build/test results + PASS/FAIL per example with log lines on failure.

Stopped after Stage 3.0.1. Waiting for approval; Stage 3.1 not started.
