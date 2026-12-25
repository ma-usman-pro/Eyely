# Eyely Part 31.2 Report

Date: 17 December 2026
Status: RF-DETR mobile inference pipeline code implemented, pending Android device validation and approval. Part 32 not started.

Backend preprocessing reproduced: direct resize to 384 by 384, RGB, pixels divided by 255, NCHW tensor shape 1,3,384,384, no letterbox and no extra normalization.

Model contract: input pixel_values, outputs pred_boxes shape 1,300,4 and logits shape 1,300,91. Decoder applies sigmoid, argmax label, backend threshold 0.35, centre-format box conversion to normalized x_min y_min x_max y_max, raw score preservation, timestamp and evidence ID generation.

Implemented: Bitmap preprocessing, COCO label map matching backend, decoder, checksum-verified ONNX session loading from Part 31.1.

Validation pending: Java and Android device execution remain unavailable here. Android versus backend parity test harness still needs execution on device with identical images and verified model file. No latency, screenshot, build or parity result is fabricated.

Remaining: wire Bitmap conversion from ImageProxy planes, run ONNX tensor creation and session execution on device, compare labels scores boxes and latency against backend, verify memory and thermal behaviour.
