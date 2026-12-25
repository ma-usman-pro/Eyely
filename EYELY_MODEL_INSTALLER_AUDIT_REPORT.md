# Eyely RF-DETR Model Installer Audit

Date: 22 December 2026. Physical verification NOT TESTED. Real object detection is not claimed.

## Audit findings

1. Document picker registration: correct. `rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument())` is registered at the top level of `EyelyApp()` in `ui/EyelyApp.kt`, launched from Settings with `modelPicker.launch(arrayOf("*/*"))`. Cancellation returns to the prior state with a note.
2. Storage Access Framework: correct. The selected URI is opened through `contentResolver.openInputStream(uri)`, so no storage permission is needed and no broad file access is requested.
3. Private app directory: correct. The target is `filesDir/models/rfdetr-nano.onnx`, matching the preferred path in `EyelyModelStore.modelFile`. The fallback `filesDir/rfdetr-nano.onnx` is only read, never written by the installer.
4. Atomic replacement: defect found and fixed. The installer previously deleted the existing model before `renameTo`, with a non-atomic `copyTo` fallback, so a failed move could lose a working model and leave a partial file at the final path. It now syncs the temp file to disk, then uses `Files.move` with `ATOMIC_MOVE` and `REPLACE_EXISTING`, falling back to a plain replace move only when atomic move is unsupported. The previous model stays in place until the verified temp file replaces it.
5. Failure recovery: correct after the fix. Wrong size, wrong checksum, oversized, unreadable and storage failures delete the temp file and never touch the final path. A failed import now provably preserves an existing model, covered by a new regression test.
6. Detector cache invalidation: correct. Import runs on the single-thread inference executor, serialised with detection work. On success the main-thread callback closes `detectorHolder[0]` and clears it, so the next visual question constructs a fresh detector.
7. Detector reload: correct in code, not phone-verified. The fresh `RfDetrMobileDetector.load()` re-verifies exact size 108074865 bytes and SHA-256 `9cbac6b11ce34a03034e4d5a24cfac5f18632fd6761d1311dd640232088d7fee` before creating the ONNX session. The Settings ready state is based on file size only, so a same-size wrong file placed by other means would show ready in Settings but still be rejected at load with an honest spoken failure. The installer path itself always verifies the hash before the file reaches the final path.

## Files changed in this audit

- `app/src/main/java/com/eyely/app/camera/ModelInstaller.kt`: atomic move, temp file sync before move.
- `app/src/test/java/com/eyely/app/camera/ModelInstallerTest.kt`: two new tests, atomic replace of an existing model and failed import preserving an existing model.

No model, preprocessing, threshold or detection logic change.

## Build result

Gradle debug build attempted, not successful in this environment, no APK produced.

- `./gradlew :app:assembleDebug`: failed downloading the Gradle 8.9 distribution, `javax.net.ssl.SSLException: Unsupported or unrecognized SSL message` in `Install.forceFetch`, before project configuration.
- Local Gradle 8.9 binary with `--offline`: failed with "Could not receive a message from the daemon" before project configuration.
- Environment has JDK 17 and Android SDK platform 35 with build-tools 35.0.0, so the failure is network and daemon related here, not a proven code or configuration error. Compilation remains unverified until Android Studio builds it.

## Tests executed

- Kotlin `ModelInstallerTest`: 6 tests OK on JVM with the Kotlin 2.0.21 embeddable compiler and JUnit 4.13.2. The Android contract object was stubbed with identical constants for JVM compilation, installer logic itself is the real file. Covers success install, wrong size, wrong checksum, oversized, atomic replace, failed import preserving the existing model.
- Python wake tests: 24 passed.
- Brace balance clean across Kotlin files.

## Physical device testing instructions

1. Copy `rfdetr-nano.onnx` (108074865 bytes) to the phone Downloads folder.
2. Build in Android Studio with JDK 17, run `gradlew.bat :app:assembleDebug`, install the APK from `app/build/outputs/apk/debug/app-debug.apk`, or run directly on the phone.
3. Open Eyely, go to Settings, confirm "Vision model missing" and the Import vision model button.
4. Tap Import, cancel the picker, confirm the cancelled note and unchanged state.
5. Tap Import again, pick a wrong small file, confirm the failed state with a plain message and no model installed.
6. Tap Import, pick `rfdetr-nano.onnx`, confirm importing, verifying, then "Vision model ready and verified".
7. Return home, say "Eyely", ask "What is in front of me?", and observe whether objects are spoken. Capture Logcat tag `EyelyVoice` if anything fails.
8. Repeat the import with the same file to confirm replace works, then ask again.
9. Deny camera permission once and confirm the spoken explanation, then grant it and retry.

Detection, camera capture and spoken answers remain unverified until these steps pass on the phone.
