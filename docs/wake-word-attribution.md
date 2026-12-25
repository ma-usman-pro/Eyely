# Wake word attribution

The Eyely few-shot wake detector uses an EfficientWord-Net style embedding
model, file `resnet_50_arc_qint8.onnx`, SHA-256
`08189e02003f00d1438c9fa05277ac1a91affeb7c58981d11bc5ac89ddbd0424`.

- EfficientWord-Net code and model: Apache License 2.0.
  Source: https://github.com/Ant-Brain/EfficientWord-Net
- Training data: MLCommons Multilingual Spoken Words Corpus, licensed
  CC BY 4.0. Attribution: MLCommons Multilingual Spoken Words Corpus,
  https://mlcommons.org/datasets/multilingual-spoken-words/ ,
  licence https://creativecommons.org/licenses/by/4.0/

Changes made by Eyely: the model is used unchanged as an embedding extractor.
Eyely adds its own log mel frontend, reference enrollment from the user's own
recordings, cosine confidence scoring, threshold and cooldown gating, and the
Android foreground service integration. No endorsement by the original
authors or MLCommons is implied.

The reference embedding file `eyely_reference.txt` is derived from the user's
own voice recordings. It is private personal data, is not part of any backup
or release, and must be deleted when consent for the recordings is withdrawn.
