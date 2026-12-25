# Eyely Voice Loop Fix Report

Date: 21 December 2026. Physical verification NOT TESTED in this environment.

## Observed loop

Wake accepted, greeting spoken, recognition fails with the generic did not catch message, Eyely sleeps, wake listening restarts immediately, greeting repeats.

## Root cause evidence from code

1. Recognition failure path: EyelySpeechRecognizer preferred the on-device recognizer on Android 12 and above and always set EXTRA_PREFER_OFFLINE true. On-device recognition can be reported available while its language model is not downloaded. That surfaces as ERROR_CLIENT (5), ERROR_LANGUAGE_NOT_SUPPORTED (12) or ERROR_LANGUAGE_UNAVAILABLE (13). RecognitionRetryPolicy treated none of 12 or 13 as retryable and describe() had no branch for them, so they fell through to the generic did not catch message and immediate sleep, with no fallback to the standard recognizer. The exact device error code was not captured, so this remains the leading hypothesis, now logged under EyelyVoice.
2. Immediate rearm: on Sleeping, EyelyApp restarted WakeWordService instantly, right after Eyely own TTS finished. There was no warmup suppression, so TTS tail, echo or ambient audio in the first scored windows could retrigger wake and repeat the greeting.
3. Service lifetime: after wake release the service stayed alive as a foreground service until EyelyApp stopped it, leaving instance reuse ambiguity on rapid sleep restart.

## Fixes, smallest safe set

- RecognizerFallbackPolicy: on error 5, 12 or 13 from the on-device recognizer, one posted fallback attempt with the standard recognizer and offline preference off. Session generation guard preserved, no recursion, manager retry policy unchanged after fallback.
- RecognitionRetryPolicy.describe now gives an honest language pack message for 12 and 13.
- WakeRearmGuard: wake scores suppressed for 2500 ms after listening starts, every start. Threshold 0.72 unchanged, model unchanged.
- WakeWordService stopSelf(startId) after confirmed mic release, so conversation owns the microphone and rapid restart creates a clean instance unless a newer start already arrived.

## Files changed

- app/src/main/java/com/eyely/app/voice/EyelySpeechRecognizer.kt
- app/src/main/java/com/eyely/app/voice/RecognizerFallbackPolicy.kt (new)
- app/src/main/java/com/eyely/app/voice/RecognitionRetryPolicy.kt
- app/src/main/java/com/eyely/app/wake/WakeRearmGuard.kt (new)
- app/src/main/java/com/eyely/app/wake/WakeWordService.kt
- app/src/test/java/com/eyely/app/voice/RecognizerFallbackPolicyTest.kt (new)
- app/src/test/java/com/eyely/app/wake/WakeRearmGuardTest.kt (new)

## Tests executed

- Python wake tests: 24 passed, 0 failed.
- Brace balance: all Kotlin files balanced.
- Kotlin unit tests written but not executed here, no Java runtime in this environment. Node recorder test file is absent from this project copy, so no Node pass claimed.
- Gradle build not executed here. No build or device claim.

## Remaining physical testing

Build in Android Studio, install, say Eyely, ask a question, and capture Logcat tag EyelyVoice. Confirm the recognition error code if it still fails, whether fallback engages, that greeting does not repeat without a fresh wake word, and repeated wake cycles. If error 12 or 13 persists after fallback, download the English speech recognition language pack in Android settings.
