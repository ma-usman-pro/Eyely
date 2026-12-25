# Eyely Stage 3.4.4 Deterministic Microphone Handoff
Date: 21 December 2026. No Stage 4, no eye animations, threshold unchanged.

## Handoff sequence
1. Wake gate passes on the service worker thread. MicHandoff.tryAcceptWake moves owner Wake to Releasing. Duplicate wake events are rejected from then on.
2. running is set false, WakeEvents.onWakeWord fires so the app starts a 3 second release timeout, and recorder.stop() is called to unblock a worker waiting in read().
3. The worker loop exits and its finally block stops and releases AudioRecord on the worker thread. Only after release does confirmReleased move owner to Conversation and WakeEvents.onMicReleased(true) fire.
4. EyelyApp cancels the timeout and only then calls manager.startConversation, so greeting, TTS and SpeechRecognizer all start after confirmed release.
5. If release does not confirm within 3 seconds, recognition is never started. Eyely speaks an honest microphone error and goes to sleep. Wake listening resumes only on Sleeping when the user enabled it, through the existing state handler.
6. External stop also calls recorder.stop() to unblock read, instead of relying on interrupt alone.
7. Ownership transitions log under EyelyVoice. No audio or speech content is logged.

## Files changed
- New wake/MicHandoff.kt: synchronized ownership state machine Wake, Releasing, Conversation, None.
- wake/WakeWordService.kt: deterministic release, duplicate guard, onMicReleased callback.
- ui/EyelyApp.kt: conversation starts only on confirmed release, 3 second timeout with honest spoken error.
- voice/VoiceConversationManager.kt: announceErrorAndSleep, speaks without starting recognition.
- New MicHandoffTest with 5 tests.

## Tests executed
- Kotlin MicHandoffTest: 5 tests OK on JVM, Kotlin 2.0.21 compiler plus JUnit. Covers recognition only after release, duplicate wake, timeout blocking, repeated cycles, stop during wake.
- Python wake word tests: 24 passed.
- Gradle assembleDebug attempt failed in this environment with an SSL socket error during dependency resolution. No APK, no build claim.

## Unverified on physical phone
Whether recorder.stop unblocks read promptly on the device, actual release timing, recognition success after handoff, repeated wake cycles, sleep resume, and Logcat EyelyVoice sequence. The fix is not claimed working until device testing confirms it.
