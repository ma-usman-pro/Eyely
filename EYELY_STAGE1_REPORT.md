# Eyely Stage 1 Report: Voice-First Conversation

Date: 19 December 2026. Stage 1 only. Stage 2 camera voice control and Stage 3 wake word were not started. Camera and AI source files were preserved untouched.

## Implemented

- Minimal premium home: small Eyely logo and wordmark, central eye and sound wave visual drawn with Compose Canvas, tagline "Your world, through sound.", short welcome line, and a single Settings access. No listening panel, last response panel, dashboard, camera preview, detection log, or extra action buttons on home.
- Brand palette preserved: Deep Navy #131B2B, Slate Blue #2F4A63, Muted Teal #5B91A3, Soft Mint #CFEAE0. Dark, light, and high contrast themes.
- RECORD_AUDIO permission declared, microphone feature marked not required, recognition service query added for Android package visibility. Permission is requested only when the user taps the central eye.
- TextToSpeech wrapper with speech rate and English or Urdu locale request, utterance completion callback, stop, and shutdown.
- SpeechRecognizer wrapper that prefers the on-device recognizer on Android 12 and above when the phone reports it available, requests offline preference, sets recognition language, and cleans up the recognizer on every stop.
- Dedicated VoiceConversationManager with states Idle, Listening, Recognising, Processing, Speaking, Interrupted, Sleeping, and Error. After Eyely finishes speaking it listens again, giving a multi-turn conversation while the app is open. Tapping the central eye interrupts speech and starts listening, stops listening, or wakes from sleep. Recognition errors are spoken with recovery, and after two failures in a row Eyely stops looping and asks the user to tap when ready.
- Natural command router in pure Kotlin: help and what can you do, repeat, explain simply, stop, slower, faster, louder, quieter through AudioManager, dark mode, light mode, high contrast on and off, larger and smaller text, reduce animations on and off, open settings, go home, sleep, wake up, close Eyely through an activity finish callback, Urdu and English language preference, camera commands, visual questions, and unknown commands.
- Honest Stage 2 boundary: camera and visual questions receive a spoken reply that camera vision connects in Stage 2 and Eyely will not guess. No detection is simulated.
- Voice controlled settings persisted in SharedPreferences: dark mode, high contrast, text scale, reduce animations, speech rate, and language tag.
- Accessibility: central visual is a 240dp button target with a state aware content description, settings access is at least 56dp, settings controls are at least 56dp with labels, sliders have content descriptions.
- Unit tests for the command router covering help, repeat, stop, settings, lifecycle, visual, camera, and unknown commands.

## Tested

- Static review of the new Kotlin files and manifest in this environment.
- Banned dash scan on new code and this report.
- ZIP creation and clean extraction verification, recorded below after packaging.

## Passed

- Static checks listed above only. No build pass is claimed.

## Failed

- Nothing was run and failed. Build and tests could not run here, so they are not counted as passed or failed.

## Not tested

- Gradle build, unit test execution, and APK install: Java, javac, Kotlin compiler, Gradle wrapper script, Android Studio, and emulator are unavailable in this environment, and the first compile outcome on usman machine is still unrecorded.
- Physical phone behaviour: launch, permission grant and denial, TTS voice and rate, recognition accuracy, multi-turn loop, interruption, sleep, wake by tap, close by voice, volume change, settings persistence across restart, TalkBack focus and labels, and screenshots.
- Offline recognition: whether usman phone has an on-device recognizer and downloaded English or Urdu packs is unknown until the airplane mode check below. Android SpeechRecognizer does not always work offline.
- Urdu recognition and Urdu TTS voice quality on the phone.
- Background, screen off, process killed, and force stopped behaviour. There is no wake word in Stage 1, so Eyely does not listen when closed, sleeping, or in the background. Wake up by voice only works while Eyely is already listening. Sleeping Eyely wakes by tapping the eye.

## Physical testing instructions for usman phone

1. Open the eyely-android folder in Android Studio, let Gradle sync finish, then press Ctrl+F9 and send a screenshot of the Build panel if anything is red.
2. Connect the phone with USB debugging, run the app, and allow microphone permission when asked after tapping the eye.
3. Tap the eye. Eyely should say "Yes, how can I help?" Then say "What can you do?" without tapping again. Eyely should answer and listen again.
4. Test in order: "Repeat that", "Speak slower", "Speak louder", "Open settings", "Use dark mode", "Make text bigger", "Go home", "What is in front of me?" The last one must honestly say camera vision arrives in Stage 2.
5. While Eyely is speaking, tap the eye. Speech should stop and listening should start.
6. Say "Go to sleep". Eyely should stop listening. Tap the eye to wake it. Then say "Close Eyely". The app should close.
7. Offline check: turn on airplane mode, reopen Eyely, tap the eye, and say "What can you do?" Note exactly what happens. If recognition fails offline, send the exact spoken error and phone model and Android version, and Stage 1 follow-up will evaluate an offline alternative such as Vosk before any selection.
8. TalkBack check: turn TalkBack on, swipe through home, confirm the eye announces how to talk to Eyely and Settings is reachable, then double tap the eye and hold a short conversation.
9. Restart the app after changing dark mode, text size, and speech rate, and confirm the settings survived.

## Known limitations

- No wake word yet. That is Stage 3, with training, licence, false activation, and battery verification.
- No camera voice control, ImageProxy conversion, model delivery, or real inference in Stage 1. That is Stage 2.
- Speech interruption by voice while Eyely is speaking is not guaranteed, because the recognizer is not running during speech in Stage 1. Tap interruption is implemented. Saying stop works when Eyely is listening.
- Recognition language follows the saved preference, but actual Urdu support depends on the phone voice packs.

## Packaging

ZIP backup: eyely-android-stage1.zip, excluding build and .gradle folders, extraction verified. Final file count, byte size, and SHA-256 are given in the delivery message because adding them here would change the ZIP.

## Gap closure update, 20 December 2026

Implemented in this update:
- Central animated circle driven by actual VoiceConversationManager state through a CircleVisualState mapping.
- Idle: gentle pulse and ambient glow. Listening: expanding concentric rings. Recognising and Processing: rotating arcs. Speaking: stronger pulse with sound arcs. Sleeping: dimmed with no animation. Error: calm and dimmed with no animation. Interrupted returns to the calm idle visual.
- Reduce animations setting stops the animated phase, leaving a static circle in every state.
- CameraActive exists only as an architectural visual state for Stage 2. No Stage 1 caller passes cameraActuallyActive as true, so the circle never claims the camera is active before real CameraX activation is wired and verified.
- Minimal home preserved. No panels, dashboards, camera preview, or extra buttons were added.

Tested in this update:
- Static review of the mapping and animation code, banned dash scan, ZIP creation, and clean extraction verification.

Passed in this update:
- Static checks only. No build pass is claimed.

Failed in this update:
- Nothing was run and failed.

Not tested in this update:
- Gradle build, unit test execution, APK install, animation smoothness, battery use, and every physical phone behaviour remain untested here because Java and a device are unavailable in this environment.
- Screenshots of the updated interface are pending physical device verification. They require Android Studio or the phone, so none are fabricated here.

Pending physical device verification:
- Build in Android Studio, run on usman phone, and confirm each circle state matches the real conversation state, reduced motion stops animation, sleeping stays dim and still, and screenshots are captured from the actual device.
