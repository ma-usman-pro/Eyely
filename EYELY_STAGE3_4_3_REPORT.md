# Eyely Stage 3.4.3 Voice to Vision Failure Investigation
Date: 21 December 2026. Physical verification NOT TESTED in this environment.

## Root cause
The spoken reply matches RecognitionRetryPolicy.describe else branch: "I did not catch that. Tap the eye when you are ready." That means speech recognition errors exhausted retries before any command routing, camera capture or RF-DETR inference ran. The visual question never reached the visual pipeline.

Why recognition fails after wake: WakeWordService keeps an AudioRecord open continuously for wake listening and nothing stopped it when conversation started. SpeechRecognizer then competes for the microphone and typically returns ERROR_AUDIO (3) or ERROR_RECOGNIZER_BUSY (8), retryable codes that exhaust after 3 retries and speak the message above. Exact code was not logged before this fix, so the specific code is inferred, not proven.

## Fix
- EyelyApp: wake service is stopped on wake event before startConversation, and whenever conversation enters Speaking or Listening. TTS duration gives the microphone time to release before listening starts. Wake listening resumes on Sleeping only if the user enabled it, as before.
- VoiceConversationManager: recognition error code now logged under tag EyelyVoice for Logcat verification. No audio or private data logged.

## Visual path audit
CommandRouter routes visual questions to VisualQuestion. EyelyApp checks EyelyModelStore.isInstalled, requests camera permission, captureFreshFrame auto-starts camera, then RF-DETR load with size 108074865 bytes and SHA-256 9cbac6b11ce34a03034e4d5a24cfac5f18632fd6761d1311dd640232088d7fee, inference, VisualAnswer, TTS. If the RF-DETR model is not on the phone, Eyely honestly says the vision model is not installed. That is a separate possible blocker after recognition is fixed. Model push: adb push rfdetr-nano.onnx to /data/local/tmp, then adb shell run-as com.eyely.app mkdir -p files/models and cp from /data/local/tmp into files/models/rfdetr-nano.onnx via run-as shell where permitted, or use Android Studio Device File Explorer into data/data/com.eyely.app/files/models.

## Tests
Python wake tests 24 passed. Node recorder test did not complete in this run, no pass claimed. Gradle build and physical test NOT TESTED here.

## Remaining
Rebuild, install, say Eyely, ask what is in front of you. Check Logcat EyelyVoice for error codes if it still fails. Confirm RF-DETR model present on phone. Camera capture and inference on device remain unverified until that test.
