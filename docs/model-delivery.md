# Eyely RF-DETR model delivery

Model: rfdetr-nano.onnx, 108074865 bytes, SHA-256 9cbac6b11ce34a03034e4d5a24cfac5f18632fd6761d1311dd640232088d7fee. The app verifies exact size and SHA-256 before creating an ONNX session. A missing or corrupted model makes Eyely abstain by voice. It never substitutes another model.

## Options compared

Bundled asset: works offline at first launch and needs no download code, but adds about 108 MB to every install and update, and the model is copied out of assets to internal storage before ONNX Runtime can open it by path, so storage is used twice unless memory mapping is added later.

Android asset delivery or split install: keeps the base install smaller and is store managed, but needs Play distribution setup and testing that does not exist yet, so it cannot be verified for the FYP device test now.

Secure first-run HTTPS download: smallest install, model updates without an app update, resume and checksum verification are straightforward, and offline use works after the one download. Costs: first run needs internet and about 108 MB of data, a trustworthy HTTPS host must exist, and interrupted downloads need retry handling. No download URL exists yet, so none is invented in code.

## Recommendation

Production: secure first-run HTTPS download into internal storage at files/models/rfdetr-nano.onnx, with size and SHA-256 verification, resume, and deletion plus retry on checksum failure. Revisit asset delivery if Play distribution is adopted.

FYP device test now: push the exact verified model with adb into app internal storage, steps in EYELY_STAGE2_REPORT.md. A future first-run import using the Android file picker is the documented fallback for offline sideloading, not implemented in Stage 2.

## Runtime locations checked

1. filesDir/models/rfdetr-nano.onnx (preferred)
2. filesDir/rfdetr-nano.onnx (fallback)
