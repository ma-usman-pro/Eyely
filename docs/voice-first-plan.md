# Eyely Voice-First Plan

Inspection: Kotlin Compose app, welcome home settings, CameraX preview and analyzer, RF-DETR preprocessing decoder and checksum loader, no speech recognizer, no TTS, no wake word, no microphone permission, no foreground service, no ImageProxy to Bitmap conversion, model not placed, build outcome unrecorded.

Wake word options: openWakeWord custom trained model with ONNX or TFLite runtime, code Apache 2.0 but pretrained weights non-commercial so Eyely must train its own Eyely model and verify feature model licences. Porcupine is easier but commercial custom keyword licensing and account dependency conflict with zero spend direction. Vosk keyword spotting is possible but heavier.

Android limits: microphone foreground service type microphone requires FOREGROUND_SERVICE_MICROPHONE and RECORD_AUDIO, must start while app visible on Android 14+, persistent notification required, cannot start from boot or background, force-stop kills it, swipe behaviour is OEM dependent, battery optimisation can kill it.

Stages:
1. Minimal premium home UI plus TTS and SpeechRecognizer foreground conversation, command router, settings voice control.
2. Camera voice control plus ImageProxy to Bitmap and model placement, device detection verification.
3. Train Eyely wake-word model, foreground microphone service, screen-off testing, false activation and battery measurement.
4. Backend visual questions, OCR on demand, Urdu and Roman Urdu evaluation, TalkBack and physical device test matrix.

Safety: no distance, safe route or road crossing claims. Abstain when evidence is insufficient.

## Revised refinements approved for plan update

1. Dedicated Voice Conversation Manager: states idle, wake listening, listening, recognising, processing, speaking, interrupted, sleeping, error recovery; owns timeouts, follow-ups, interruption, no overlap, no duplicate execution.
2. Offline recognition must be verified on usman phone: check SpeechRecognizer availability, on-device recognizer, downloaded language packs, airplane mode test. Alternatives if needed: Vosk Android small English model, whisper.cpp small model evaluation, each with size, licence, latency and Urdu limits documented before selection.
3. Stage 1 acceptance: working multi-turn voice conversation while app is open, not isolated TTS and recognizer demos.
4. Stage 2 acceptance: voice commands drive real CameraX start, pause, resume, switch; ImageProxy to Bitmap with rotation and YUV handling; verified RF-DETR loading; real inference only, no simulated detection.
5. Model delivery: evaluate bundled asset, Play asset delivery style split, and secure first-run HTTPS download. Criteria: 108 MB size, storage, first-run network, checksum SHA-256, resume, corruption recovery, offline use after install, update path. Recommendation to be decided after device storage and network check.
6. Stage 3 wake word: verify training data needs, licence of code and feature models, ONNX or TFLite Android runtime, false accepts per hour, false rejects, battery per hour before final selection.
7. Wake behaviour matrix: app open, background with foreground service, screen off with foreground service, process killed, force-stopped. No guaranteed activation claim where Android blocks microphone access.
8. Every stage report separates implemented, tested, passed, failed and not tested, with physical device results where possible.
9. Minimal beautiful interface preserved. No listening panels, last-response panels, dashboards or unnecessary buttons.
10. Existing backend and Android architecture preserved. No unrelated backend development.
