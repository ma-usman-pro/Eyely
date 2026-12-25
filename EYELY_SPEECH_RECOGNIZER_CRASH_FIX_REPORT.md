# Eyely Speech Recognizer Crash Fix
Date: 21 December 2026. No Stage 4, no threshold or UI change.

## Root cause
In EyelySpeechRecognizer.kt the RecognitionListener method `onError(error: Int)` shadowed the constructor callback property also named `onError`. Its body `onError(error)` therefore called itself recursively, not the manager callback, producing the StackOverflowError at line 30. The original Android error code is not recoverable from the supplied log excerpt because recursion destroyed it before any handling.

## Fix
- Callbacks renamed to resultCallback, errorCallback, listeningCallback. The listener can no longer shadow them.
- Listener never restarts recognition. On error or result it destroys the session, then invokes the manager callback once.
- Session generation guard: stale callbacks from an old recognizer are ignored.
- Main thread enforced for start and stop.
- startListening failure caught and reported as ERROR_CLIENT, no crash.
- VoiceConversationManager: single scheduled retry via Handler, delays 800, 1600, 2400 ms, maximum 3 retries, reset on successful recognition and on new conversation.
- Retry cancelled on tap, sleep, close and dispose. No listening restart while TTS is speaking, speaking flag tracked and cleared on completion, error and interruption.
- Explicit error messages: network, audio, permission, unavailable, no match. Permission and client errors are not retried. Exhausted retries speak an honest message and go to sleep state, tap to recover.

## Changed files
- app/src/main/java/com/eyely/app/voice/EyelySpeechRecognizer.kt
- app/src/main/java/com/eyely/app/voice/VoiceConversationManager.kt
- app/src/main/java/com/eyely/app/voice/RecognitionRetryPolicy.kt (new, pure Kotlin)
- app/src/test/java/com/eyely/app/voice/RecognitionRetryPolicyTest.kt (new, 5 tests: delays and exhaustion, non-retryable permission, reset on success, stale session rejection, explicit messages)

## Tests
- Python wake word tests: 24 passed, 0 failed.
- Kotlin tests written but not executed in this environment: no Java runtime present now, Gradle build blocked as in Stage 3.4.2. No pass claimed.
- Node recorder logic tests: 16 passed, 0 failed.
- Physical device verification pending: build in Android Studio, install, tap circle, hear welcome, speak, test permission denial, offline, repeated errors, sleep and close.

## Remaining
Wake word remains NOT AVAILABLE until physical tests pass. Threshold unchanged at 0.72.
