# Eyely Stage 3.2 Report

Stage 4 was not started. No trained Eyely wake model exists, no human training data is bundled, and no metrics are claimed.

## Implemented
- Python standard library dataset tools in tools/wakeword/dataset.py: WAV validation for sample rate, channels, duration, peak, RMS and near silence; mono conversion and linear resampling to 16 kHz for 16-bit PCM WAV; SHA-256 duplicate detection; JSONL manifest with speaker_id, label and consent flag; speaker independent train, validation and test splits with seed; label and consent validation; dataset integrity check including checksum, missing files, duplicates and speaker leakage; training config validation.
- Evaluation calculations in tools/wakeword/evaluate.py: true positive rate, false rejection rate, false acceptance rate, false activations per hour and latency summary.
- Consent protocol in docs/wake-word-dataset-consent.md with a spoken consent script, withdrawal, privacy, ownership and redistribution rules.
- Collection guide in docs/wake-word-dataset-guide.md: positive target at least 50 consenting speakers before first serious training, ideally 100 or more, Pakistani English first, varied distance and noise; negative target at least 10 hours before reliability claims, including similar sounding words daily, really, ideally, family, lively and highly.
- Licensing position unchanged and documented: openWakeWord code Apache 2.0, pretrained keyword weights CC BY-NC-SA non-commercial and must not ship, released feature files treated as non-commercial until exact provenance is verified.

## Tested and passed
- Stdlib test runner: 8 tests passed, 0 failed. Command: python3 tools/wakeword/run_tests.py
- Tests use generated synthetic WAV fixtures in temporary folders, labelled as fixtures only. They are not human speech and not training data.
- pytest is not installed in this environment, so pytest itself was not run. The same test functions were executed through the stdlib runner.

## Failed
- Nothing run and failed.

## Not tested
- Android build and unit tests, real model training, real wake detection, false accepts, false rejects, battery and phone behaviour. Java and a trained model are unavailable here.

## Exact blocker
Training cannot start yet because three things are missing: consented Eyely recordings from many speakers, licence-clean feature extraction weights verified for commercial redistribution, and a representative negative set approaching 10 hours. Creating random weights or using non-commercial weights would be fake or legally unsafe, so neither was done.

## Exact next steps
1. Usman records first seed samples on his phone: 20 clear Eyely samples, quiet and loud, at about 0.3 m, 1 m and 2 m, plus similar words daily, really, ideally and family. WAV if possible, otherwise keep original phone files unchanged.
2. Recruit consenting speakers using the consent script, target 50 speakers, Pakistani English first. Store speaker codes only, no names in filenames.
3. Collect negative audio with rights to use it, building towards 10 hours.
4. Verify a licence-clean feature extractor source in writing before training.
5. Then train, export ONNX, validate tensor compatibility, and evaluate on held out speakers and the physical phone.

## ZIP
Created after this report and verified by clean extraction. File count, size and SHA-256 are reported in the delivery message.
