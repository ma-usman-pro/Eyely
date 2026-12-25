# Eyely Stage 3.4.2 Physical Android Build and Wake Verification
Date: 21 December 2026. Wake word remains NOT AVAILABLE. No Stage 4, no threshold change, no new recordings.

## Outcome gates, reported separately
- A. Android project builds: NOT VERIFIED in this environment. Build could not run, see below. No APK exists.
- B. Model loads and inference runs on physical phone: NOT TESTED. No phone and no adb in this environment.
- C. Wake detection and lifecycle on phone: NOT TESTED.

## Build environment here
JDK 17.0.21.1, Gradle 8.9 distribution in workspace cache, Android SDK at ~/android-sdk with platform android-35 and build-tools 35.0.0, no platform-tools and no adb. AGP 8.7.3, Kotlin 2.0.21, Compose BOM 2024.12.01, ONNX Runtime Android 1.20.0, applicationId com.eyely.app, compileSdk and targetSdk 35, minSdk 26. About 380 to 580 MB memory available during attempts.

## Gradle wrapper status
gradle-wrapper.properties already pointed at Gradle 8.9. The genuine gradle-wrapper.jar (43,504 bytes, SHA-256 498495120a03b9a6ab5d155f5de3c8f0d986a449153702fb80fc80e134484f17) was extracted from the local Gradle 8.9 distribution and installed at gradle/wrapper/gradle-wrapper.jar. gradlew and gradlew.bat scripts are still missing because the wrapper task itself could not complete here. Android Studio sync, or one gradle wrapper run on a normal machine, generates both scripts.

## Build attempts and exact failure
Repeated attempts, including low memory settings (Xmx384m and Xmx512m), no-daemon mode, and a fresh GRADLE_USER_HOME, failed with: Could not receive a message from the daemon. One attempt with a fresh Gradle home got further and failed resolving plugin com.android.application 8.7.3 from Google, Maven Central and the Gradle Plugin Portal. So testDebugUnitTest and assembleDebug never executed here. No compile errors were observed because compilation never started, and no code was changed in this stage. Kotlin unit tests were previously executed on JVM in Stage 3.4.1 (21 passed); they were not re-run through Gradle here.

## Tests run in this stage
Python wake word tests: 24 passed. Node recorder logic: did not complete in this run (Node error output, no pass count claimed). Synthetic fixtures only.

## Exact manual steps for usman
1. Open the project folder in Android Studio with JDK 17, let it sync. If asked, generate the wrapper: in the Studio terminal run gradle wrapper, or accept the sync prompt. Confirm gradlew, gradlew.bat and gradle/wrapper/gradle-wrapper.jar exist.
2. Run: gradlew.bat testDebugUnitTest then gradlew.bat assembleDebug. Send me the exact output if either fails.
3. Connect the phone by USB with debugging on, run: adb devices. Confirm one device listed.
4. Install: adb install -r app\build\outputs\apk\debug\app-debug.apk
5. Open Eyely once, grant microphone permission, enable wake listening in Settings, then stop it.
6. Push model and reference into private storage:
   adb push resnet_50_arc_qint8.onnx /data/local/tmp/
   adb push eyely_reference.txt /data/local/tmp/
   adb shell run-as com.eyely.app mkdir -p files/models/wakeword
   adb shell run-as com.eyely.app cp /data/local/tmp/resnet_50_arc_qint8.onnx files/models/wakeword/
   adb shell run-as com.eyely.app cp /data/local/tmp/eyely_reference.txt files/models/wakeword/
   Verify model SHA-256 before transfer: 08189e02003f00d1438c9fa05277ac1a91affeb7c58981d11bc5ac89ddbd0424. I will supply the model and reference files separately, they are not in the ZIP.
7. Reopen Eyely, enable wake listening, confirm the persistent notification and that Settings reports the model installed.
8. Phone test matrix, record each result: say Eyely at 0.3m, 1m and 2m, five tries each; normal speech without Eyely for 2 minutes; daily, really, ideally, family, highly five times each; silence 1 minute; TV or room noise 2 minutes; repeat Eyely inside 2 seconds to check cooldown; deny then restore microphone permission; notification Stop; sleep then Eyely; background and screen-off Eyely; close and reopen.
9. Note phone model, Android version, EyelyWakePerf log lines for init and inference time, heating, and battery before and after one hour if practical.
10. Send results exactly as observed. Do not change the 0.72 threshold.

## Remaining limitations
Personalised to speaker01 only, false activations unmeasured, phone CPU, battery and background behaviour unknown, build unverified until Android Studio run. Wake word stays NOT AVAILABLE until gates A, B and C pass on the physical phone.
