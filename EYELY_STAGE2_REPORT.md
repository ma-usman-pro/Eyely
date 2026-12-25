# Eyely Stage 2 Report: Voice-Triggered Camera and Real AI

Stage 1 was approved with device testing pending. Stage 3 wake word was not started.

## Implemented

- Voice camera commands: start, pause, resume, switch and stop camera, with natural variations, routed as typed CameraAction values.
- Visual questions automatically activate or resume the camera, capture one fresh frame, run real RF-DETR inference, and speak a concise evidence-grounded answer with image-relative position, for example left side, centre or right side of the image.
- Abstention by voice when the model is missing, fails size or SHA-256 verification, inference fails, no fresh frame arrives, camera permission is denied, or nothing is detected. Missing detection is never presented as proof of absence. Unsupported targets such as watch, keys, wallet and glasses abstain because the COCO detector has no such class.
- ImageProxy to Bitmap conversion for YUV_420_888: Y, U and V planes with row stride and pixel stride handling, NV21 interleaving, JPEG decode, rotation correction, and ImageProxy closure in a finally block on every path.
- EyelyCameraController: CameraX ImageAnalysis with latest-frame backpressure, lifecycle binding, pause unbinds, stop unbinds, switch toggles front or rear and rebinds when active. No preview panel, minimal home preserved.
- Circle CameraActive state shows only when the controller reports an actually bound camera, and never overrides speaking, sleeping, error or processing states.
- RF-DETR detector: reflection removed, detect is a class method, model loading verifies exact size 108074865 bytes and SHA-256 9cbac6b11ce34a03034e4d5a24cfac5f18632fd6761d1311dd640232088d7fee before session creation. Existing preprocessing and decoder preserved: direct 384 by 384 resize, RGB, divide by 255, NCHW, threshold 0.35, centre box conversion.
- Model store checks filesDir/models/rfdetr-nano.onnx first, then filesDir/rfdetr-nano.onnx. Delivery evaluation and recommendation in docs/model-delivery.md. No download URL was invented.
- Sleep and close stop the camera before the lifecycle action.
- Read-text questions honestly say OCR is not available on the phone yet and connects with the backend in Stage 4. No text is invented.
- Unit tests added for camera actions, read-text routing, and VisualAnswer formatting, target found, target missing, unsupported target and empty detections.

## Tested

- Static review of new and changed Kotlin, router and formatter logic review, banned dash scan on this report, ZIP creation and clean extraction.
- Model file on this machine verified by size and SHA-256 against the contract.

## Passed

- Static checks and extraction only. No build pass is claimed.

## Failed

- Nothing was run and failed. Java is unavailable in this environment, so Gradle build and unit test execution could not run.

## Not tested

- Gradle sync, Kotlin compile, unit test execution, APK build, camera permission flow, front and rear switching, ImageProxy conversion on real frames, model loading on the phone, real inference latency, spoken answers, TalkBack, battery and thermal behaviour, screenshots.
- Android versus backend parity on identical images.

## Pending physical device verification: exact phone test steps

1. Open the project in Android Studio, let Gradle sync finish, build with Ctrl+F9. Send the Build panel screenshot if anything is red.
2. Connect the phone with USB debugging on, run the debug build on the phone once so the app data directory exists, then close Eyely.
3. Push the exact model from the computer that holds it:
   adb push rfdetr-nano.onnx /data/local/tmp/rfdetr-nano.onnx
   adb shell "run-as com.eyely.app sh -c 'mkdir -p files/models && cat /data/local/tmp/rfdetr-nano.onnx > files/models/rfdetr-nano.onnx && ls -l files/models'"
   The listed size must be 108074865. run-as works because the debug build is debuggable. If run-as is refused, tell me the exact error instead of using another model.
4. Open Eyely, tap the eye, allow microphone, then say: start camera. Allow camera permission. The circle should show the camera-active rings only after the camera binds.
5. Say: what is in front of me, with a chair, bottle or person in view. Eyely should speak only detected objects with image-relative positions.
6. Say: where is my bottle, then where is my watch. The bottle answer must come from detection, the watch answer must abstain.
7. Say: switch camera, pause camera, resume camera, stop camera. Confirm each spoken confirmation matches reality, for example by covering the lens.
8. Say: read this text. Eyely must say reading is not available yet, not invent words.
9. Say: go to sleep. Camera must stop. Tap the eye to wake.
10. Record phone model, Android version, each pass or fail, and any exact error text.

## Known limitations

- No on-device OCR in Stage 2. No wake word. No backend visual questions. Those are Stage 3 and Stage 4.
- Detection vocabulary is COCO only. Raw scores are not calibrated probabilities and are not spoken as percentages.
- Positions are image-relative only. No distance, reachability or safe route claims.
- First inference includes model load and checksum of 108 MB, so the first visual answer will be slower. No latency number is claimed before device measurement.
