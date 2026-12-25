# Eyely Stage 3.4.4 Final Audit
Date: 21 December 2026. No animations, no Stage 4. Wake word not claimed fixed until phone testing.

## Audit findings and fixes
1. Missing gradle.properties: android.useAndroidX was unset. Added gradle.properties with useAndroidX, jvmargs, kotlin style. No dependency or version changes.
2. Handoff stuck in Wake on recorder failure: SecurityException and uninitialized AudioRecord paths returned without resetting owner or isRunning, blocking later wake starts. Both now reset running, isRunning and handoff.
3. Detector close race: stopListening closed the detector while the worker could be inside processFrame. Detector now closes only in the worker finally block after AudioRecord release.
4. Callback thread race: onWakeWord and onMicReleased fired on the audio thread while the release timeout ran on main, racing handoffPending. Both now post to main handler.
5. Sleep resume race: if Sleeping restarted the same service instance before destroy, owner Conversation blocked wakeStarted. A fresh start from Conversation or None is now accepted; Wake and Releasing still reject duplicates.

## Verified by inspection
AudioRecord released exactly once per path: init failure releases once, normal and wake paths release once in worker finally. Recognition starts only after confirmReleased. Timeout path never starts recognition. Duplicate wake rejected. No deadlock found: no lock held across callbacks, synchronized handoff methods are leaf operations. Disposal clears wake callbacks and cancels timeout.

## Build
Fresh ./gradlew :app:assembleDebug failed before project configuration: Gradle wrapper distribution download failed with SSL socket handshake error and broken pipe in Install.forceFetch. Exact environment network failure, not a code compile result. No APK produced, no build claimed. Wrapper scripts, jar and properties present, Gradle 8.9, AGP and Kotlin versions unchanged.

## Tests
Python wake tests: 24 passed. Kotlin MicHandoff tests passed 5 in Stage 3.4.4 run, not re-executed here because Gradle cannot start. Physical phone verification NOT TESTED in this environment.

## Next
Build in Android Studio, install, say Eyely, ask a visual question, check EyelyVoice Logcat ownership sequence.
