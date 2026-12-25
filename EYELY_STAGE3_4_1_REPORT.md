# Eyely Stage 3.4.1: Android Build, Numerical Parity and Integration Verification

Date: 21 December 2026. No new recordings, no training, no threshold change, no Stage 4. Wake word remains NOT AVAILABLE until physical phone testing passes.

## Files inspected

FewShotWake.kt, FewShotWakeDetector.kt, WakeWordService.kt, WakeWordGate.kt, WakeModelValidator.kt, FewShotWakeTest.kt, tools/wakeword/fewshot_eval.py, streaming_eval.py, app/build.gradle.kts, root build.gradle.kts, settings.gradle.kts, gradle wrapper properties, AndroidManifest.xml.

## Files changed

- FewShotWake.kt: silence epsilon floor corrected (see parity bug below).
- FewShotWakeTest.kt: silence floor assertion corrected to match desktop.
- FewShotWakeDetector.kt: lightweight performance instrumentation added. Log tag EyelyWakePerf records model init milliseconds, and every 20 inferences the count, last window milliseconds and heap used KB. No audio and no scores are logged.

## Android build result: still blocked here, exact reason

Environment facts verified today: OpenJDK 17.0.21, Gradle 8.9 distribution cached, Android SDK present at ~/android-sdk with platform android-35 and build-tools 35.0.0, AGP 8.7.3, Kotlin 2.0.21, ONNX Runtime Android 1.20.0 declared. Gradle wrapper jar and scripts are still missing from the project, only gradle-wrapper.properties exists.

Running Gradle 8.9 testDebugUnitTest fails with: Could not receive a message from the daemon. The daemon process itself starts and listens on loopback according to its log, but the client never receives its greeting. This reproduced with the daemon, with no-daemon single-use fork, offline mode, reduced heap (640 MB) and one worker. Available system memory during attempts was about 235 MB of 8 GB, so resource pressure in this sandbox is a plausible contributor, but the exact root cause inside the sandbox IPC or memory limits is not proven. No project architecture or dependency was changed to force a build.

Required on usman machine: Android Studio with JDK 17, Android SDK platform 35, build-tools 35.0.0, then gradle wrapper generation, sync, testDebugUnitTest and assembleDebug. Application ID verified from app/build.gradle.kts: com.eyely.app.

## Kotlin tests: executed on JVM

Gradle could not run them, so the pure Kotlin sources and tests were compiled directly with the Kotlin 2.0.21 compiler embeddable jar and run under JUnit 4.13.2 on JDK 17. FewShotWakeTest, WakeWordGateTest and WakeModelValidatorTest: **21 tests, OK, 0 failures**. This verifies the pure Kotlin frontend, ring buffer, scoring, reference parsing, gate cooldown and model validator logic. It does not verify Android framework code, Compose UI, CameraX or the ONNX Runtime Android AAR.

Python wake word tests: 24 passed. Node recorder logic tests: 16 passed. Synthetic fixtures only.

## Numerical parity Python versus Kotlin: verified, one bug found and fixed

Method: all 24 genuine speaker01 recordings, identical input window for both sides (first 24000 samples, zero padded), Kotlin log mel output produced by the actual FewShotWake.kt compiled and run on JVM, Python log mel from fewshot_eval.py, both fed to the same checksum verified ONNX model, embeddings L2 normalised, confidence against the enrolled reference.

Bug found: Kotlin silence floor used ln(Double.MIN_VALUE), about -744.44, while desktop Python uses ln(np.finfo(float).eps), about -36.04. Any silent or near silent frame would have produced wildly different features on Android. Fixed in FewShotWake.kt to the desktop epsilon value, test updated. Silence output now -36.04365, matching Python.

Results after fix, 24 recordings:
- Log mel 149 by 64: maximum absolute error 1.808e-06, mean of per recording mean errors 3.413e-07, worst per recording mean 1.003e-06.
- Embedding cosine between Python and Kotlin feature paths: minimum 1.00000000.
- Final confidence absolute difference: maximum 0.0 at float32 precision.

Parity is effectively exact. Reference and threshold were not modified.

## Model and reference loading verification

- Model SHA-256 verified: 08189e02003f00d1438c9fa05277ac1a91affeb7c58981d11bc5ac89ddbd0424, matching the constant in FewShotWakeDetector.
- ONNX contract verified: input named input, shape 1x1x149x64 tensor(float); output feature_output, shape 1x2048.
- Reference file verified: exactly 2048 values, all finite, norm 0.99999994.
- Code review: missing model or reference returns NotInstalled, checksum mismatch returns Invalid, unreadable or wrong dimension reference returns Invalid, session creation failure returns Invalid, inference failure marks failed and returns null. No fake detection path found. These Android branches are static review only, not device executed.

## Corrected installation commands

Stage 3.4 report had one wrong line: adb shell mkdir under /data/data cannot work without run-as. Corrected sequence, application ID com.eyely.app, debug build required for run-as:

adb push resnet_50_arc_qint8.onnx /data/local/tmp/
adb push eyely_reference.txt /data/local/tmp/
adb shell run-as com.eyely.app mkdir -p files/models/wakeword
adb shell run-as com.eyely.app cp /data/local/tmp/resnet_50_arc_qint8.onnx files/models/wakeword/
adb shell run-as com.eyely.app cp /data/local/tmp/eyely_reference.txt files/models/wakeword/
adb shell rm /data/local/tmp/resnet_50_arc_qint8.onnx /data/local/tmp/eyely_reference.txt

## Service and lifecycle audit (static review)

Manifest declares RECORD_AUDIO, FOREGROUND_SERVICE and FOREGROUND_SERVICE_MICROPHONE. Service starts only from visible app after permission, uses microphone foreground service type on Android 14 plus, notification stop action and onDestroy cleanup exist, cooldown gate is 2 seconds with threshold 0.72 unchanged. Background, screen-off, process-killed and force-stopped behaviour remain unverified without a device. No background wake claim is made.

## Remaining device tests

Gradle sync and build in Android Studio, unit tests under Gradle, debug APK install, model and reference push with corrected commands, microphone permission flow, saying Eyely at 0.3m, 1m and 2m, daily false trigger check, sleep and wake behaviour, notification stop, TalkBack, battery and thermal observation using EyelyWakePerf logs, screenshots.

## Known limitations

Personalised to speaker01 only. False activations unmeasured beyond 5 daily clips. Full Android compile, ONNX Runtime Android AAR linking, Compose and CameraX code, and all device behaviour remain unverified. Desktop and JVM parity do not prove phone performance.

## Deliverable

ZIP eyely-android-stage3-4-1.zip excludes private WAV recordings, dataset manifest, reference embedding and model. Stop and wait for approval.
