# Eyely

Eyely is a voice-first Android visual assistant for blind and visually impaired people. The user wakes it by saying **"Eyely"**, asks natural spoken questions, and hears answers grounded only in what the phone's camera models actually detected — never invented.

## Features

- **Wake word** — few-shot "Eyely" wake detection (EfficientWord-Net), with full microphone release before speech recognition starts.
- **Object detection** — on-device RF-DETR Nano via ONNX Runtime, with fresh-frame capture per question and stale-evidence invalidation.
- **OCR** — on-device English/Latin text reading (RapidOCR PP-OCR ONNX models).
- **Natural conversation** — context-aware follow-ups, clarification questions, English and Roman Urdu question handling.
- **Evidence grounding** — answers are built from a structured evidence packet and validated; unsupported claims are rejected and Eyely abstains honestly.
- **Optional local LLM** — Qwen3-0.6B via LiteRT-LM, installed only with explicit user consent in Settings; deterministic template answers always work without it.
- **Offline and private** — no cloud LLM, no backend, no paid APIs. Camera frames stay on the device. Models are downloaded once, checksum-verified, and installed atomically.

## Tech stack

- Kotlin + Jetpack Compose, single-module Android app (`com.eyely.app`)
- minSdk 26, targetSdk 35, JVM 17
- CameraX, ONNX Runtime Android, LiteRT-LM
- Python wake-word tooling and tests under `tools/wakeword/`

## Building

Requires JDK 17 and the Android SDK. Open the project in Android Studio, or build from the command line:

```bash
./gradlew assembleDebug
./gradlew testDebugUnitTest
```

> Note: `gradle/wrapper/gradle-wrapper.jar` is not committed to this repository. Android Studio regenerates it on import, or run `gradle wrapper` once with a local Gradle install.

AI model files are not committed either — Eyely downloads and verifies them on first launch (the optional LLM only after consent in Settings).

## Status

Final-year project, actively developed in stages. Stage reports in this repository document what is implemented, tested, and still awaiting physical-device verification — implemented is not claimed as device-verified until it has been run on a real phone.

## Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md) for how to propose changes via branches and pull requests.
