# Eyely Part 31.1 Report

Date: 17 December 2026
Status: CameraX runtime integration code implemented, pending device verification and approval. Part 32 not started.

Implemented code: Compose CameraX PreviewView binding, runtime camera permission request, permission denied status, lifecycle binding through LocalLifecycleOwner, front and rear selector state, ImageAnalysis latest-frame backpressure, controlled sampling, ImageProxy closure in finally, accessible camera status and switch labels.

Model: RF-DETR ONNX contract recorded with SHA256 9cbac6b11ce34a03034e4d5a24cfac5f18632fd6761d1311dd640232088d7fee and 384 input size. Android ONNX Runtime session loading code added with checksum verification before load. Model file is not bundled due to 108 MB size. Full preprocessing, output decoding and backend parity validation still require device or emulator execution with the verified model file.

Verification: Java remains unavailable here. Build, tests, screenshots, TalkBack, camera runtime and performance were not executed. No fabricated result is claimed.

Windows instructions: install Android Studio with JDK 17, open workspace/eyely-android, run gradle wrapper, then .\gradlew.bat :app:testDebugUnitTest and .\gradlew.bat :app:assembleDebug. Run on a physical device, grant camera permission, verify preview, switch camera, and place the checksum-verified RF-DETR model through the approved delivery path before inference testing.
