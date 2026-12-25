# Eyely Stage 2.7 — Android OCR Integration and Intelligent Text Reading

| Item | Detail |
|---|---|
| Task/stage | Stage 2.7: Android OCR Integration and Intelligent Text Reading |
| Date | 23 December 2026 |
| Physical-device verification | **NOT TESTED** — OCR on a phone is not claimed |
| Gradle build | **NOT RUN** — no JDK/Android SDK here (`JAVA_HOME is not set`) |
| Actual OCR inference | **Executed** in this environment with the exact model files (see §7) |

## 1. Existing OCR implementation discovered

No OCR engine, model, dependency or backend code exists in the Android project; reports state RapidOCR exists only in a separate Python backend that was not provided, and ReadText routing returned an honest not-available reply. Therefore the backend's exact model version could not be reused or verified; instead the standard RapidOCR PP-OCR ONNX models (the same family the backend uses) were sourced from the official RapidOCR model repository (SWHL/RapidOCR on Hugging Face, Apache-2.0) and pinned by size+SHA-256. This is stated openly rather than silently substituted: if Muhammad's backend pins different versions, the catalog entries are the single place to change.

## 2. OCR models: source, version, size, checksum

- Detection: `ch_PP-OCRv4_det_infer.onnx` (PP-OCRv4 DBNet, script-agnostic), 4,745,517 bytes, SHA-256 `d2a7720d45a54257208b1e13e36a8479894cb74155a5efe29462512d42f49da9`, https://huggingface.co/SWHL/RapidOCR/resolve/main/PP-OCRv4/ch_PP-OCRv4_det_infer.onnx — hash matches independently published fingerprints.
- Recognition: `en_PP-OCRv3_rec_infer.onnx` (PP-OCRv3 English/Latin), 8,967,018 bytes, SHA-256 `ef7abd8bd3629ae57ea2c28b425c1bd258a871b93fd2fe7c433946ade9b5d9ea`, https://huggingface.co/SWHL/RapidOCR/resolve/main/PP-OCRv3/en_PP-OCRv3_rec_infer.onnx
- Dictionary: PaddleOCR `en_dict.txt`, 95 entries, embedded in code; CTC classes = blank + 95 + space = 97, matching the model's output width.
- Licence: Apache-2.0 (PaddleOCR/RapidOCR). English/Latin only; Urdu OCR is NOT claimed (no verified Urdu recognition model integrated).

## 3. Android compatibility findings

Both are standard ONNX graphs (dynamic H/W detection input `x`, probability-map output; recognition input height 48, softmax output [T,97]) compatible with the project's ONNX Runtime Android 1.20.0. Verified preprocessing: detection resize to multiple of 32, max side 960, /255 + ImageNet mean/std; recognition crop resize to height 48, (x/255−0.5)/0.5, CTC greedy decode. Models total ~13 MB, installed automatically with the Stage 2.6 mechanism into `filesDir/models/ocr/`.

## 4. Files inspected

CameraX pipeline/`EyelyApp.kt`, `RfDetrMobileDetector.kt`, `VisualAnswer.kt`, `CommandRouter.kt`, `VoiceConversationManager.kt`, model catalog/installer/readiness (Stage 2.6), project OCR references in docs/reports.

## 5. Files created / modified / deleted

Created:
- `app/src/main/java/com/eyely/app/ocr/OcrEngine.kt` (det+rec sessions, preprocessing, decoding, model store)
- `app/src/main/java/com/eyely/app/ocr/OcrTextProcessing.kt` (pure ordering/dedupe/confidence/sectioning/CTC/DBNet boxes)
- `app/src/test/java/com/eyely/app/ocr/OcrTextProcessingTest.kt` (8 tests)
- This report (`EYELY_STAGE2_7_OCR_REPORT.md` in project root)

Modified:
- `app/src/main/java/com/eyely/app/models/ModelDownloader.kt` (OCR catalog entries, atomic verified-part install, plan includes OCR)
- `app/src/main/java/com/eyely/app/ui/EyelyApp.kt` (OCR auto-install, real ReadText pipeline, continue-reading sections)
- `app/src/main/java/com/eyely/app/voice/CommandRouter.kt` (ContinueReading, read-it-again → Repeat, stop reading → StopSpeaking)

Deleted: none. Existing functionality preserved; no language model integrated.

## 6. Implementation details

Voice: natural read requests route via existing compositional intent (read/sign/label/document/written…); fresh camera frame per request (never stale); OCR runs on the inference executor only on demand; sessions loaded once and reused; DBNet probability map → connected-component boxes with unclip-style padding → per-box recognition → confidence filter (≥0.5) → dedupe → reading-order rows → sections of ≤280 chars. First section spoken with "Say continue reading for the next part" when more exists; ContinueReading speaks the next section; Repeat replays the last section; Stop reading stops TTS immediately. No text / low confidence / failure each get honest spoken feedback; nothing is invented; medicine text is read verbatim only, never interpreted. Processing time logged (`OCR ok lines=… ms=…`).

## 7. Actual OCR test results (this environment)

Downloaded the exact pinned det/rec models and ran them with ONNX Runtime on a rendered test image ("EYELY VISION" / "Room 204 Exit"): detection probability map max 1.0 with clear text regions; recognition returned exactly `EYELY VISION` (mean confidence 0.921) and `Room 204 Exit` (0.995). This verifies model identity, preprocessing and decoding — not Android performance.

## 8. Regression tests

Added 8 OCR tests (reading order, low-confidence/dedupe, empty, long-text sectioning, CTC decode, DBNet boxes, dictionary size, reading command routing incl. continue/repeat/stop). Kotlin total now **119** (was 111). Executed here: Python wake tests **24/24 PASS**; brace/paren balance clean. Kotlin tests/Gradle not executed (no JDK): Muhammad to run `gradlew.bat :app:testDebugUnitTest` and `:app:assembleDebug`.

## 9. Performance measurements

Desktop prototype: full det+rec on 960×352 image completed in ~1.5 s including session creation in Python; Android per-request ms is logged at runtime (`OCR ok … ms=`) and must be measured on the phone. No continuous OCR; buffers recycled.

## 10. Not physically tested / remaining limitations

- OCR on Muhammad's phone (camera frames, lighting, blur, latency, memory) untested.
- Connected-component boxes are a simplification of RapidOCR's contour/unclip post-processing; rotated/perspective text and tight multi-column layouts may order or crop imperfectly.
- English/Latin only; Urdu script will not be recognised — Eyely must not claim otherwise.
- Angle classification (upside-down text) not integrated.
- First launch now also downloads ~13 MB OCR models (consent total includes them).

## 11. Device testing instructions

1. Build, run 119 tests, install with data cleared on Wi-Fi: models download incl. text reading models.
2. Point at a printed sign/book: "Read this for me" → spoken text; "Read it again" repeats; long page → "continue reading" sections; "stop reading" stops.
3. Blank wall: honest no-text message. Blurry/close text: honest low-confidence behaviour, no invented words.
4. Regression: visual question, follow-up, colour, wake word still work.
5. Report `EyelyVoice` OCR lines/ms and any misread examples.

## 12. Recommended next stage

Device-verify Stages 2.4–2.7, then approved next stage (language-model integration was explicitly deferred). Waiting for approval.
