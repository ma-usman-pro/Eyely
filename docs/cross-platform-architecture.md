# Eyely Cross-Platform Architecture

Android: Kotlin and Jetpack Compose. iOS future: Swift and SwiftUI. Shared backend: Eyely FastAPI Visual Intelligence System.

Shared contracts: POST /api/v1/sessions, GET /api/v1/sessions/{session_id}, DELETE /api/v1/sessions/{session_id}, POST /api/v1/analyze with image, question and optional session_id. Response fields include request_id, session_id, status, answer, spoken_response, intent, evidence_ids, historical, clarification_required, abstained, abstention_reason, warnings and processing_ms.

Evidence records preserve detector and OCR provenance. Object results use labels, bounding boxes and evidence IDs. OCR results preserve text and evidence IDs. Abstention and safety responses must never be converted into confident answers.

Platform interfaces: CameraInput, FrameAnalyzer, SpeechInput, SpeechOutput and VisualEvidenceRepository. Android implementations stay separate from future iOS implementations.

Continuous camera design: controlled frame sampling, latest-frame processing, asynchronous analysis, separate preview and AI processing, battery and thermal awareness, and no upload of every frame. No performance claim without benchmarks.
