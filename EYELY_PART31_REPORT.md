# Eyely Part 31 Report

Date: 17 December 2026
Status: CameraX and live detection foundation implemented, pending approval. Part 32 not started.

Implemented: CameraX dependencies, ImageAnalysis analyzer with latest-frame backpressure, controlled sampling through LatestFrameGate, ImageProxy cleanup in finally, frame metadata callback, mobile detection evidence contract preserving label, raw score, bounding box, timestamp and evidence ID. Camera permission remains declared. Announcement deduplication from Part 30 remains available.

RF-DETR compatibility audit: existing checkpoint is ONNX, 108,074,865 bytes, input resized to 384 by 384 and rescaled 0 to 1 in backend. Android ONNX Runtime dependency added. Model file is not bundled into the Android ZIP because of size and because mobile inference was not device-verified here. No silent model replacement was made. Raw scores are not calibrated probabilities.

Not verified: Java remains unavailable, so Android build, tests, emulator, physical device screenshots and performance benchmarks were not executed. Camera preview binding, runtime permission UI flow, front and rear switching, pause resume stop UI and real on-device RF-DETR inference require local Android Studio and device verification.

Windows instructions: install Android Studio with JDK 17, open workspace/eyely-android, run gradle wrapper, then .\gradlew.bat :app:testDebugUnitTest and .\gradlew.bat :app:assembleDebug. Place the approved RF-DETR ONNX model through the chosen app asset or download mechanism only after checksum verification.
