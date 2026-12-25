# Eyely Stage 3.4.2 Verification Report

Date: 21 December 2026. Verification only. No Stage 4. Wake word remains NOT AVAILABLE.

## Gates

- Gate A, Android build successful: NOT TESTED. Gradle could not resolve the Android Gradle Plugin in this environment, so testDebugUnitTest and assembleDebug never executed and no APK was generated here.
- Gate B, application installs and launches: NOT TESTED. No adb and no physical phone in this environment.
- Gate C, speech recognition crash fixed: NOT TESTED on device. Code audit and JVM tests pass, physical proof is still required.
- Gate D, retry, TTS, permission and lifecycle behaviour verified: NOT TESTED on device.

## Ten point audit

1. onError cannot recurse: verified in code. Callbacks are named resultCallback, errorCallback and listeningCallback, so the listener onError cannot shadow a callback.
2. Callbacks once per event: verified in code. destroyCurrent increments the session before the manager callback runs, so a second callback from the same session is stale and ignored.
3. Old callbacks cannot affect a new session: verified in code by the session generation guard in EyelySpeechRecognizer. This stage also fixed manager level gaps below.
4. One recognition session at a time: verified in code. start stops and destroys the previous recognizer first.
5. No restart while TTS speaks: verified in code after fix. listen and onRecognitionError guard on speaking, and speak now stops the recognizer and cancels any pending retry.
6. Retry limited to three: verified by executed JVM tests. Delays 800, 1600 and 2400 ms, then exhausted.
7. Retry cancelled on sleep, close, tap and dispose: verified in code. Tap and dispose cancel directly, the retry runnable rechecks pendingSleep, pendingClose, speaking and disposed before listening.
8. Fresh tap recovers from exhausted retries: verified in code. Exhaustion speaks an honest message and sleeps, tap from Sleeping or Error starts a fresh conversation and resets the policy.
9. Permission and unavailable errors do not retry endlessly: verified by executed JVM tests for code 9, and code review for code 5. Both are non-retryable and produce an honest spoken message.
10. No callback restarts after dispose: verified in code after fix. Result, error, listening, TTS done, TTS error and retry paths all check disposed.

## Bugs found and fixed in this stage

File changed: app/src/main/java/com/eyely/app/voice/VoiceConversationManager.kt only.

- A recognition result posted to the main thread before sleep, close, tap-stop or dispose could still be processed afterwards. onRecognised now returns early in those states.
- The listening callback could set state Listening after dispose or during speech. It now checks disposed, speaking and current state.
- speak did not stop an active recognizer, so Eyely could hear itself if speak was called while listening. speak now cancels any pending retry and stops the recognizer first.
- A stale TTS completion after tap interruption could restart listening a second time. afterSpeaking and recoverFromSpeechError now ignore calls when not speaking.
- A tap during the sleep or close announcement left pendingSleep or pendingClose set, so listen refused and the state stranded at Interrupted. Tap during Speaking now clears both pending flags.

No threshold, wake model, dataset or UI change.

## Build attempt, exact result

Environment: OpenJDK 17.0.21.1, Gradle 8.9 from local cache, Android SDK at ~/android-sdk with platform 35, about 597 MB memory available at start. No adb installed, no platform-tools in the SDK, no phone connected.

Attempt 1 with explicit daemon JVM args failed with: Could not receive a message from the daemon.

Attempt 2 without daemon JVM args got further and failed resolving the plugin: Plugin id com.android.application version 8.7.3 was not found, could not resolve plugin artifact from Google, MavenRepo or Gradle Central Plugin Repository. Gradle also warned the Java trust store file does not exist, because the JDK cacerts symlink points to a missing /etc/ssl/certs/java/cacerts.

A trust store was generated from the system CA bundle and passed to Gradle. Plugin resolution still failed with the same error, even though curl through the same proxy fetched the plugin POM from dl.google.com successfully. Root cause inside this sandbox is not proven. No dependency versions were changed to force a build.

Result: Gradle sync not completed here, unit tests via Gradle not executed, APK not generated, nothing installed. This is an environment failure, not a proven code failure, and not a pass.

## Tests actually executed

- Kotlin RecognitionRetryPolicyTest: 5 tests, OK, compiled with Kotlin 2.0.21 embeddable compiler and run on JVM with JUnit 4.13.2. This is not the Gradle Android unit test task.
- Python wake word tests: 24 passed.
- Node recorder logic tests: 16 passed.
- Android Gradle tests, instrumentation tests and physical tests A to G: not executed.

## Physical tests and Logcat

Not performed. No device, no adb, no Logcat evidence. Normal recognition, repeated errors, recovery tap, permission denial, offline behaviour, TTS interruption, sleep and close all remain to be verified on the phone. No StackOverflowError claim is made either way from this environment.

## Exact next steps for usman

1. Open the project in Android Studio, let Gradle sync, run gradlew.bat testDebugUnitTest then gradlew.bat assembleDebug. Send the first error exactly if either fails.
2. Install the debug APK on the phone, open Eyely, tap the circle, hear the welcome, speak a normal sentence.
3. Stay silent through repeated recognition errors and confirm at most three retries, then the honest spoken message, then tap to recover.
4. Deny microphone permission once and confirm a clear message with no crash.
5. Test sleep, close, and interruption during speech.
6. If anything crashes, send the Logcat lines around AndroidRuntime and SpeechRecognizer.

## Limitations

Wake word remains NOT AVAILABLE. Speaker01 personalisation, false activations, battery, background and screen-off behaviour all remain unverified on a physical phone.
