# Eyely Stage 3.3.5 Commercially Safe Wake Word Architecture Research

Date: 21 December 2026. Research only. No training, no new recordings, no Android integration, no Stage 4.

Dataset context: 19 positive and 5 negative genuine recordings, speaker01 only, 24 total, all training split.

## Recommendation

Recommended path: few-shot embedding matching in the EfficientWord-Net style, or equivalently a small classifier head on a licence-clean frozen speech embedding, evaluated first as a personalised detector for speaker01. Reason: it is the only approach where 19 positive samples are a designed input rather than a shortfall. EfficientWord-Net states it performs best with 3 to 4 hotword samples collected directly from the user and needs 4 to 10 pronunciations to build a reference. Its code is Apache 2.0 and its ResNet50 Arc loss model was trained on the MLCommons Multilingual Spoken Words Corpus, which MLCommons licences CC BY 4.0 explicitly for commercial keyword spotting. Attribution is required. Model size is the main cost: a quantized build is about 22 MB and inference is TFLite, not ONNX, so Android integration means adding TFLite or converting and revalidating. Accuracy for Eyely is unverified and false activation rate is unknown until tested on held-out audio. This is a personalisation path, not proof of generalisation to other speakers.

Fallback path: sherpa-onnx open vocabulary keyword spotting. Code Apache 2.0, English Zipformer model about 3.3M parameters and roughly 13 MB, ONNX native, keyword added as text with no training, configurable boosting score and trigger threshold. Licence risk: the English model was trained on GigaSpeech, whose audio terms are non-commercial research and education even though metadata is Apache 2.0. Whether that restriction reaches downstream weights is unsettled, so commercial shipping needs written clarification or a model trained on licence-clean data. Do not ship it commercially on assumption.

## Comparison

| Approach | Code licence | Weights licence | Commercial | Size | ONNX | Data needs | Verdict |
|---|---|---|---|---|---|---|---|
| openWakeWord pretrained | Apache 2.0 | CC BY-NC-SA 4.0 | No | about 1 MB per phrase plus shared front end | Yes | none for shipped phrases | Blocked for commercial Eyely |
| openWakeWord own training | Apache 2.0 | yours if data and front end are clean | Conditional | small | Yes | thousands of positives and large negatives normally, synthetic heavy | Front end provenance disputed, see below |
| Google speech_embedding | Apache 2.0 | Apache 2.0 per TF Hub | Yes with notices | small embedding model, 96 dim output | Conversion exists, verify exact file | classifier head only | Cleanest embedding source, obtain from Google directly |
| Custom MFCC plus tiny classifier | ours | ours | Yes | under 100 KB | Yes | far more than 24 samples for generalisation | Runnable, not meaningful yet |
| sherpa-onnx KWS Zipformer | Apache 2.0 | declared Apache 2.0, training data risk | Conditional | about 13 MB, 3.3M params | Yes native | zero for new keyword text | Best technical fit, licence clarification needed |
| Vosk grammar KWS | Apache 2.0 | Apache 2.0 small models | Yes | about 40 to 50 MB small English | No, Kaldi native | zero, phrase grammar | Eyely may not be in vocabulary, heavier CPU and battery |
| microWakeWord | Apache 2.0 | own trained model yours, shipped v2 models Apache 2.0 | Yes for own model | tens of KB int8 | No, TFLite Micro | synthetic positives plus large negative sets | Training is hard, notebook may produce unusable model per upstream |
| ARM ML-KWS-for-MCU | Apache 2.0 | Apache 2.0 in repo | Yes | 80 to 500 KB classes | Conversion needed | full Speech Commands scale training | Old, fixed 12 classes, retraining required |
| EfficientWord-Net | Apache 2.0 | Apache 2.0 repo, trained on CC BY 4.0 MSWC | Yes with attribution | about 22 MB quantized | No, TFLite | 4 to 10 reference samples | Recommended personalised path |
| LiveKit WakeWord | Apache 2.0 | own pretrained encoders, verify per release | Likely, verify | small ONNX classifier | Yes | synthetic training pipeline | New in 2026, no Android SDK, verify encoder licence in writing |
| Porcupine | SDK Apache 2.0 | proprietary engine and models | Paid licence only | small | No | zero, console generated | Commercial plans reported from 6000 USD per year, AccessKey validation needs internet |
| Whisper or whisper.cpp | MIT | MIT | Yes | 75 MB tiny and up, about 273 MB RAM | No, ggml | zero | Not a wake word engine, far too heavy for always listening |

## Verified facts and assumptions

Verified from sources below: openWakeWord code Apache 2.0 and pretrained models CC BY-NC-SA 4.0 because of training data with unknown or restrictive licensing. Google speech_embedding is Apache 2.0, and openWakeWord embedding is a re-implementation of it, but openWakeWord applies CC BY-NC-SA to its released model files as a whole, so the safe route is obtaining the embedding from Google or rebuilding the front end, not redistributing openWakeWord release files. sherpa-onnx code Apache 2.0, open vocabulary keywords need no retraining, boosting score and trigger threshold control the tradeoff. GigaSpeech audio is non-commercial research and education despite Apache 2.0 metadata. EfficientWord-Net Apache 2.0, few-shot, 4 to 10 samples, TFLite, MSWC CC BY 4.0 for commercial keyword spotting. microWakeWord Apache 2.0, synthetic training, upstream warns training is difficult. Vosk Apache 2.0 with grammar phrase lists and small models around 50 MB. Porcupine needs AccessKey and paid commercial licence. Whisper weights and whisper.cpp MIT, tiny about 75 MB.

Assumptions, not verified: Android battery impact of each option on usman phone, Eyely detection accuracy for any option, whether Eyely tokenises acceptably in sherpa BPE or Vosk vocabulary, and whether GigaSpeech terms legally reach sherpa weights. No accuracy claim is made.

## Android integration plan

Keep the existing Kotlin foreground service, AudioRecord 16 kHz mono pipeline, threshold, consecutive frame gate and cooldown. Replace only the detector behind the existing interface. For EfficientWord-Net style matching, embed a 1.5 second sliding window, compare cosine distance to reference embeddings built from the 19 positives, trigger on threshold plus cooldown. For sherpa, feed 100 ms chunks to the spotter with keyword boosting and threshold from settings. Either way audio stays on device, nothing is uploaded, and the detector stays marked unavailable until a real model passes held-out evaluation and physical phone tests including battery measurement.

## Minimum realistic data

Personalised few-shot: existing 19 positives are enough to build a reference and run a first honest evaluation, but the 5 daily negatives cannot measure false activations per hour. General speaker independent detector: still 50 plus consenting speakers and 10 hours of negatives as recorded earlier. No new recordings are requested in this stage.

## Blockers

1. EfficientWord-Net model file provenance and exact licence notice must be pinned by hash before shipping.
2. TFLite runtime addition or ONNX conversion needs validation.
3. sherpa English weights carry GigaSpeech training data risk for commercial use.
4. openWakeWord released front end files remain blocked until provenance is clarified in writing.
5. False activation measurement needs held-out negative audio, which does not exist yet.
6. Battery and CPU on a physical phone are unmeasured for every option.

## Tests

Python wake word tests: 19 passed, 0 failed. Node recorder logic tests: 16 passed, 0 failed. Synthetic fixtures only, separate from genuine recording validation.

## Sources

- https://github.com/dscripka/openWakeWord
- https://creativecommons.org/licenses/by-nc-sa/4.0/
- https://huggingface.co/androiddrew/google-speech-embedding-onnx
- https://github.com/k2-fsa/sherpa-onnx
- https://k2-fsa.github.io/sherpa/onnx/kws/index.html
- https://github.com/SpeechColab/GigaSpeech
- https://github.com/Ant-Brain/EfficientWord-Net
- https://mlcommons.org/datasets/multilingual-spoken-words/
- https://github.com/alphacep/vosk-api/blob/HEAD/ruby/README.md
- https://github.com/livekit/livekit-wakeword
- https://pypi.org/project/ovos-ww-plugin-efficientword-net/
