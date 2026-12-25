# Eyely RF-DETR First-Run Model Installer

Date: 22 December 2026. Physical verification NOT TESTED.

## Implemented
- Settings shows vision model state: missing, importing, verifying, ready, failed, with TalkBack description.
- Import vision model button opens Android Storage Access Framework document picker (OpenDocument). Cancellation returns to prior state with a note.
- Selected file streams in 64 KB chunks on the inference executor, never loaded fully into memory.
- Copy goes to files/models/rfdetr-nano.onnx.tmp first. Size and SHA-256 are verified during copy: exact 108074865 bytes and 9cbac6b11ce34a03034e4d5a24cfac5f18632fd6761d1311dd640232088d7fee.
- Only after verification is the temp file moved to files/models/rfdetr-nano.onnx. Invalid, oversized, incomplete or failed imports delete the temp file and never touch the final path, so ONNX Runtime cannot load a partial model.
- Duplicate imports blocked while one is running. Insufficient storage, unreadable file and copy errors produce a failed state with a plain message.
- After success the cached detector is closed and cleared, so availability refreshes immediately and the next visual question reloads with existing checksum verification in RfDetrMobileDetector.load.
- No HTTPS download, no Play Asset Delivery, no threshold, preprocessing or inference change.

## Files changed
- New: app/src/main/java/com/eyely/app/camera/ModelInstaller.kt
- New: app/src/test/java/com/eyely/app/camera/ModelInstallerTest.kt
- Modified: app/src/main/java/com/eyely/app/ui/EyelyApp.kt (picker launcher, state, settings UI)

## Tests executed
- Kotlin ModelInstallerTest: 4 tests OK on JVM (success install and move, wrong size rejected with temp deleted, wrong checksum rejected, oversized rejected), compiled with Kotlin 2.0.21 embeddable compiler and JUnit 4.13.2. The Android contract object was stubbed with identical constants for JVM compilation; installer logic itself is the real file.
- Python wake tests: 24 passed.
- Brace balance clean across Kotlin files.
- Gradle Android build not executed in this environment, no APK claim.

## Remaining physical device tests
1. Fresh install, open Settings, confirm Vision model missing and Import button.
2. Cancel picker, confirm cancelled note and no state corruption.
3. Pick a wrong file, confirm failed state and no model installed.
4. Copy rfdetr-nano.onnx to phone storage, import it, confirm importing, verifying, ready.
5. Ask a visual question and confirm detection runs, or capture EyelyVoice Logcat.
6. Replace model with the same file and confirm repeat import works.
