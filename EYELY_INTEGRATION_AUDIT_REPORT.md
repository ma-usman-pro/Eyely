# Eyely Integration Audit Report
Date: 22 December 2026. Physical verification NOT TESTED in this environment.

## First broken connection
Object detection cannot run unless rfdetr-nano.onnx (108074865 bytes, SHA-256 9cbac6b11ce34a03034e4d5a24cfac5f18632fd6761d1311dd640232088d7fee) exists in files/models on the phone. The APK does not bundle it, there is no in-app download, and Settings previously showed wake model status but not vision model status, so this was invisible to the user. EyelyApp checks EyelyModelStore.isInstalled before camera permission and honestly replies the vision model is not installed. Whether the file is on the phone is unverified here; the new Settings vision status line and EyelyVoice logs now prove it in one check.
OCR is the second hard break: no Android OCR engine, model, or dependency exists. ReadText routing is connected to an honest not-available reply. RapidOCR exists only in the Python backend, not wired to Android. No text reading is claimed.

## Stage classification
| Stage | Status | Evidence |
|---|---|---|
| Wake detection | Implemented, connected, phone-verified by user report | WakeWordService, FewShotWakeDetector threshold 0.72 |
| Mic handoff | Implemented, connected, not fully verified | MicHandoff, release callback before startConversation, 3s timeout |
| SpeechRecognizer | Implemented, connected, failing intermittently on phone | EyelySpeechRecognizer, fallback policy, retry max 3, error codes logged |
| Command routing | Implemented, connected | CommandRouter VisualQuestion and ReadText phrases, tests |
| Camera permission | Implemented, connected, not verified on phone | EyelyApp withCameraPermission, launcher, pending action and reply |
| CameraX init | Implemented, connected, not verified | EyelyCameraController bind, analysis only |
| Fresh frame | Implemented, connected, not verified | captureFreshFrame, 6s timeout, analyzer conversion, pending guard added |
| RF-DETR load | Implemented, connected, blocked by model delivery | size and SHA-256 verify, ONNX session, files/models path only |
| Inference | Implemented, connected, not verified on phone | pixel_values 1x3x384x384, pred_boxes and logits, decode threshold 0.35 |
| Detection processing | Implemented, connected | VisualAnswer evidence-grounded, abstains on unsupported or empty |
| OCR | Not implemented on Android | ReadText honest reply only, no engine or model |
| Conversation return | Implemented, connected, silent drop possible | async reply spoken only in Processing state, now logged when dropped |
| TTS | Implemented, connected, phone-verified greeting | EyelyTts utterance listener, afterSpeaking resumes listening |

## Fixes made
- EyelyVoice diagnostics: recognised length and command type (never transcript), async handled and reply spoken or dropped with state, camera permission, model installed and bytes, frame requested, captured size, timeout, camera bound or start failure, RF-DETR load or inference failure class, inference detection count and ms, OCR requested not implemented.
- Settings now shows vision model installed status and byte size, with TalkBack description.
- captureFreshFrame rejects a second pending capture instead of overwriting the first callback and stranding the conversation in Processing.
- Router accepts detect objects, scan my surroundings, what objects, identify phrases as VisualQuestion, with regression tests.

## Files changed
VoiceConversationManager.kt, CommandRouter.kt, EyelyCameraController.kt, EyelyApp.kt, CommandRouterTest.kt, this report.

## Build and tests
Python wake tests 24 passed. All Kotlin files brace-balanced. Gradle testDebugUnitTest failed before configuration: wrapper distribution download SSL handshake broken pipe in this environment. No APK, no Kotlin test execution, no build claim.

## Remaining physical tests
1. Build and install, open Settings, read vision model status. If not installed, push rfdetr-nano.onnx via adb run-as into files/models and verify size.
2. Say Eyely, ask what is in front of me, capture Logcat EyelyVoice sequence: recognised, command VisualQuestion, modelInstalled, camera permission, frame captured, inference ok detections count, async reply spoken.
3. Ask read this text: expect honest not-available reply until OCR is implemented in a later approved stage.
4. Repeated visual questions, camera permission denial and grant, sleep and wake cycles.
