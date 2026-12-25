# Eyely Continuous Camera Architecture

Data flow: CameraX Preview and ImageAnalysis -> latest-frame gate -> asynchronous analyzer -> detector evidence -> temporal tracking -> evidence fusion and abstention -> deduplicated spoken announcement -> conversational follow-up through shared backend when needed.

Camera preview stays independent of inference. ImageAnalysis uses latest-frame-only backpressure, controlled sampling, explicit image close, lifecycle start pause resume stop, and no upload of every frame. OCR and scene understanding run on demand, not every frame.

Safety: image-relative positions only. No physical distance, reachability or safe navigation claim from bounding boxes. Unchanged objects are not repeatedly announced. Uncertain inference is labelled or abstained.

Benchmarks to execute on real hardware: frame latency, detection latency, spoken response latency, processed frames per second, CPU, memory, battery and thermal behaviour. No benchmark result is claimed in Part 30.

iOS mapping: AVFoundation capture session, latest sample buffer, Core ML detector where evaluated, VoiceOver announcements, shared FastAPI contracts.
