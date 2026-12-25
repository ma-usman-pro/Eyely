# Eyely Stage 3.3.6 Few-Shot Prototype

Date: 21 December 2026. No Android integration, no Stage 4, no new recordings.

## Approval and extraction

Usman approved processing the package, extract model only. The wheel ovos-ww-plugin-efficientword-net 0.0.1a2 was downloaded from PyPI, size 18,368,475 bytes, SHA-256 c211a8292743fc45fda91c345eed16be402e33be15f2ff3f998e240b8321d574, matching the published hash. Only the single ONNX file was extracted from the wheel archive. No package code was installed, imported or run. Extracted model resnet_50_arc_qint8.onnx, 22,121,264 bytes, SHA-256 08189e02003f00d1438c9fa05277ac1a91affeb7c58981d11bc5ac89ddbd0424. The model is not included in the ZIP backup.

Licence: EfficientWord-Net Apache License 2.0, trained on MLCommons Multilingual Spoken Words Corpus CC BY 4.0 with attribution, as recorded in Stage 3.3.5. Sources: https://github.com/Ant-Brain/EfficientWord-Net and https://mlcommons.org/datasets/multilingual-spoken-words/

## Model contract

ONNX input named input, shape 1x1x149x64 float, output feature_output shape 1x2048. Frontend follows upstream parameters read from its public source: 1.5 second window at 16 kHz, log mel filterbank, winlen 0.025, winstep 0.01, 64 filters, nfft 512, preemphasis 0.0, rectangular window. Each recording was deterministically centred on its energy centroid and cropped or padded to 1.5 seconds. Embeddings were L2 normalised. Confidence equals (cosine similarity + 1) / 2, matching upstream scoring. Evaluation script: tools/wakeword/fewshot_eval.py, run with an ONNX Runtime python.

## Results, speaker01 personalised only

Dataset: 19 positives, 5 daily negatives, speaker01 only. All 24 SHA-256 hashes verified against the manifest before scoring.

Leave-one-out positives, reference built from the other 18 positives each time: scores from 0.5404 to 0.8798, mean 0.7918. Sixteen of 19 scored at least 0.70, fifteen at least 0.80, five at least 0.85, none at least 0.90. Three positives scored low: 0.5404, 0.5774 and 0.6420.

Daily negatives against the full 19 positive reference: scores 0.5479, 0.5696, 0.5659, 0.6110 and 0.5481, mean 0.5685, maximum 0.6110. Zero of 5 reached 0.70.

Honest reading: at a 0.70 threshold this tiny set separates 16 of 19 positives from 5 of 5 daily negatives. That is encouraging for a personalised prototype and nothing more. One speaker, one room, one microphone, one negative phrase and under 10 seconds of negatives cannot measure false activations per hour, other speakers, noise robustness or reliability. The upstream default threshold of 0.9 would reject every positive here, so threshold choice needs real streaming evaluation before any Android use. No reliability or production claim is made.

## Tests

Python wake word tests: 19 passed, 0 failed. Node recorder logic tests: 16 passed, 0 failed. Synthetic fixtures only, separate from the real recording scores above.

## Next step

Wait for usman approval. Possible next step is a desktop streaming test over recorded audio at threshold around 0.70, still no Android integration until he approves it.
