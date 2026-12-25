# Eyely wake word training preparation package

No trained Eyely model is included. This package prepares a reproducible,
licence-clean training run.

Blockers before training: licensed feature models or a verified Apache 2.0
source for melspectrogram and embedding weights, positive Eyely speech from
many speakers including Pakistani English, negative speech and noise with
commercial rights, and compute for training and evaluation. Pretrained
openWakeWord keyword weights are CC BY-NC-SA 4.0 and must not ship in a
commercial Eyely build. Feature model licence is disputed upstream, so treat
released feature files as non-commercial until exact provenance is verified.

Pipeline: collect or synthesise positives with a TTS voice whose licence
permits commercial model training, collect negatives, split by speaker into
train validation test, extract embeddings, train classifier input 1x16x96
output 1x1, export ONNX opset 13, write checksums.txt, evaluate false accepts
per hour and false rejects on held out speakers, then device battery tests.
