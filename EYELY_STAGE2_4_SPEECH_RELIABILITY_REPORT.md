# Eyely Stage 2.4 — Speech Recognition Reliability Investigation and Fix

| Item | Detail |
|---|---|
| Task/stage | Stage 2.4: Speech Recognition Reliability Investigation and Fix |
| Date | 23 December 2026 |
| Device context | Muhammad reports the vision model now works on his physical phone; commands after waking frequently get "I can't hear you" style failure |
| Physical-device verification | **NOT TESTED** by the assistant; speech recognition is not claimed working |
| Gradle build | **NOT RUN** — no JDK/Android SDK here (`JAVA_HOME is not set`) |

## 1. Investigation findings

Inspected: `MicHandoff.kt`, `WakeWordService.kt`, `EyelySpeechRecognizer.kt`, `VoiceConversationManager.kt`, `EyelyApp.kt`, `CommandRouter.kt`, `EyelyTts.kt`, `RecognitionRetryPolicy.kt`, `RecognizerFallbackPolicy.kt`.

1. **Microphone release (OK):** WakeWordService stops and `release()`s its AudioRecord in the worker `finally` block before `finishWorker()` confirms release through MicHandoff and fires `onMicReleased`; EyelyApp starts the conversation only after that confirmation, with a 3 s timeout. No ownership conflict found in this path; MicHandoff state machine untouched.
2. **Root cause — greeting swallowed the command:** `startConversation()` always spoke "Yes, how can I help?" before listening, and `speak()` stops the recognizer. A user who naturally said "Eyely, what is in front of me?" in one breath spoke during the greeting while nothing was listening; when listening finally started they were silent, producing SPEECH_TIMEOUT/NO_MATCH. Only 3 retries (0.8/1.6/2.4 s) followed, each with short silence windows, then a generic failure message and sleep. This matches the reported frequent failure.
3. **Timeouts too short:** no minimum utterance length; complete-silence 1800 ms / possibly-complete 1200 ms cut off slow starters.
4. **On-device recognizer trap:** on-device recognition is preferred whenever reported available; if its language model is missing, every retry re-tried on-device first (errors 5/12/13), wasting attempts. Fallback existed but was not remembered per language.
5. **No ready watchdog / audio evidence:** if the recognition service never became ready, the session hung with no error; `onBeginningOfSpeech` was ignored, so logs could not prove audio was received.
6. **TTS not-ready error:** speaking before the TTS engine finished initialising immediately errored instead of queueing.
7. **Routing gaps:** a leading "Eyely" was not stripped; Roman Urdu visual phrases did not route; Urdu script normalised to blank → Unknown.
8. **Retry feedback:** errors set state Error and the final message was generic for timeout/no-match; nothing distinguished "still retrying" from genuine failure.

## 2. Files created / modified / deleted

Created:
- `app/src/main/java/com/eyely/app/voice/RecognitionSessionPolicy.kt`
- `app/src/test/java/com/eyely/app/voice/RecognitionSessionPolicyTest.kt` (7 tests)
- This report (`EYELY_STAGE2_3...` naming pattern: `EYELY_STAGE2_4_SPEECH_RELIABILITY_REPORT.md` in project root)

Modified:
- `app/src/main/java/com/eyely/app/voice/VoiceConversationManager.kt`
- `app/src/main/java/com/eyely/app/voice/EyelySpeechRecognizer.kt`
- `app/src/main/java/com/eyely/app/voice/CommandRouter.kt`
- `app/src/main/java/com/eyely/app/voice/EyelyTts.kt`

Deleted: none. RF-DETR model/detection, wake mathematics/threshold (0.72), MicHandoff, and the custom wake word are untouched. No paid APIs.

## 3. Exact changes

- **Listen immediately after wake:** `startConversation()` no longer speaks a greeting first; it resets the session policy and calls `listen()` (logged under `EyelyVoice`). Follow-up questions already worked this way: after each spoken answer, `afterSpeaking()` returns to listening without another wake word.
- **New `RecognitionSessionPolicy`** (pure, unit-tested): SPEECH_TIMEOUT/NO_MATCH retry silently 4 times (500 ms apart, state stays Listening, nothing spoken), then one spoken prompt ("I did not hear a command. Please say, for example, what is in front of me?") and another silent round, then give up with a specific message. Network/audio/busy/server errors retry silently 1 s/2 s/3 s, then a specific failure message (network vs microphone vs unavailable vs language pack, via existing `RecognitionRetryPolicy.describe`). Permission/language errors surface immediately and specifically. No "can't hear you" while starting or retrying.
- **Recognizer:** minimum utterance length 8000 ms, complete-silence 2500 ms, possibly-complete 1800 ms; partial results enabled; language preference extra set from the configured tag (en-US / ur-PK). On-device unavailability is remembered per language so retries go straight to the standard recognizer. 5 s ready watchdog: no `onReadyForSpeech` → treated as RECOGNIZER_BUSY (silent retry). Logs: recognizer ready (on-device vs standard, language), speech began (audio received), errors, fallback.
- **CommandRouter:** leading "eyely" stripped; Roman Urdu visual phrases ("mere samne kya hai", "kya nazar aa raha hai", "camera kholo", …) and Urdu-script visual phrases route to VisualQuestion, which flows into the existing verified vision pipeline and spoken answer.
- **EyelyTts:** an utterance requested before engine init completes is queued and spoken when ready, instead of erroring; `stop()` clears the queue.

## 4. Tests

Added 7 tests: silent no-speech retries → prompt → give up; network backoff retries → give up; permission/language immediate give-up; result resets session; wake-word prefix stripping; Roman Urdu routing; Urdu-script routing. Existing MicHandoff, retry-policy and fallback-policy tests remain. Kotlin total now **90** (was 83).

Executed here: Python wake tests **24/24 PASS**; brace/paren balance clean on all voice files.
Not executed: Kotlin unit tests and Gradle build — no JDK/Android SDK in this environment. Muhammad: `gradlew.bat :app:testDebugUnitTest` and `gradlew.bat :app:assembleDebug` in Android Studio (JDK 17), share exact errors.
Physical-device testing: not performed by the assistant.

## 5. Remaining limitations

- Whether the phone's recognition service (on-device model presence, network dependence, Urdu pack) actually returns results can only be proven on the device; logs now distinguish ready/speech-began/error code so the next run is conclusive.
- `EXTRA_SPEECH_INPUT_*` extras are hints; some OEM recognizers ignore them. The silent-retry policy compensates.
- Urdu recognition quality depends on the phone's ur-PK language pack; if absent, Eyely now says so specifically and Roman Urdu phrases still route when recognised under English.
- Enrolment consistency check (Stage 2.1) remains outstanding; not in this stage.

## 6. Physical-device testing instructions

1. Build/install; run unit tests first (90) and report results.
2. Say "Eyely" then immediately, in one breath, "what is in front of me?" — expect listening to start at once (no greeting) and a spoken visual answer. Logcat `EyelyVoice`: `conversation started, listening immediately`, `recognizer ready`, `recognizer speech began`, `recognised chars=… command=VisualQuestion`, `RF-DETR inference ok`.
3. Say "Eyely", wait 3–4 seconds in silence, then ask — expect no failure message during the wait; command still recognised.
4. After the answer, ask a follow-up ("how many people are there?") without saying Eyely — expect it to be heard.
5. Say "Eyely, mere samne kya hai" — expect a visual answer.
6. Stay silent after "Eyely" — expect several silent retries, one spoken prompt, another listening round, then a specific message and sleep; never an instant "can't hear you".
7. Airplane mode + ask a question — expect either on-device recognition or, after silent retries, the specific connection message.
8. Report the exact `EyelyVoice` log lines for any failure, especially recognizer ready onDevice/lang, speech began, and error codes.

## 7. Next steps

Await build/test results and the device checklist. Do not start another stage until Stage 2.4 is verified on the phone.
