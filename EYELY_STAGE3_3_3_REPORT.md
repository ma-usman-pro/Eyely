# Eyely Stage 3.3.3 Report: Negative Sample Collection and Dataset Expansion

Date: 21 December 2026. No model trained. Stage 4 not started. Wake word detector remains unavailable.

## Honest current counts

- Accepted positives: 19, all speaker01, phrase Eyely, consent true.
- Accepted negatives: 5, all speaker01, phrase daily, consent true.
- Speakers: 1.
- Training split: 24. Held-out evaluation split: 0.
- Rejected in batch 2: 0. Needs review in batch 2: 0.
- Existing recordings preserved unchanged in the private local dataset, excluded from ZIP backups.

## Batch 2 import, 21 December 2026

Manifest eyely-wakeword-manifest__1.json plus 17 WAV files were validated with batch_import.py: 17 accepted, 0 rejected, 0 needs review, 12 positives and 5 negatives, all speaker01, consent true, 16-bit PCM, 16000 Hz, mono, durations 0.768 to 2.219 seconds, peaks 2786 to 12918, RMS 289.41 to 1733.58, no silence, clipping, duplicates, missing or extra files. Every SHA-256 matched the manifest. The manifest carried no split field, so all 17 default to training, recorded explicitly in the dataset manifest.

Originals were copied byte for byte into tools/wakeword/dataset/speaker01 and appended to tools/wakeword/dataset/manifest.jsonl without duplicating the existing 7. Integrity check after import: 24 manifest entries, 24 files, 0 duplicate hashes, 0 hash mismatches, positives 19, negatives 5, speakers 1, training 24, evaluation 0.

Honest diversity gap: all 17 batch 2 recordings are 2m loud. Distance and volume diversity is still missing for the new material, and negatives cover only the phrase daily. Quiet, normal, 0.3m and 1m takes, plus really, ideally, family and highly negatives, are still needed. No evaluation recordings exist yet, so nothing is held out.

## Changes made earlier in this stage

1. Recorder: Dataset split selector, Training or Held-out evaluation, chosen before recording. Manifest entries carry a split field, defaulting to training, with invalid values rejected.
2. Batch importer: validates split, counts training and evaluation separately, shows split in the table, and rejects the same SHA-256 appearing in both splits.
3. Custom negative phrases: suggested daily, really, ideally, family, highly, plus free text entry. Silence cannot pass validation, so silence cannot become a spoken negative.
4. Consent, playback, accept, reject, delete and withdrawal behaviour preserved.

## Remaining exact recording list for usman

Use speaker01, tick consent, play back before accepting, download WAVs plus manifest, send both here. Set the split selector before each group.

### Positives, evaluation split, 3 recordings to pass 20 total

1. Eyely, normal, 1m, evaluation. This is the 20th positive.
2. Eyely, quiet, 2m, evaluation.
3. Eyely, loud, 1m, evaluation.

Also still useful for training diversity, since batch 2 was all 2m loud: Eyely quiet 0.3m, quiet 1m, normal 0.3m and normal 2m, training split.

### Negatives

Training split, for each of really, ideally, family, highly: normal 1m, quiet 0.3m, loud 2m, normal 2m. That is 16 recordings. Daily already has 5 training takes at 2m loud, add daily normal 1m and quiet 0.3m for diversity.

Evaluation split, for each of daily, really, ideally, family, highly: normal 1m and quiet 1m. That is 10 recordings. Never train on these.

Add custom phrases you naturally say that sound close, same pattern, noted in the phrase box exactly as spoken. Ordinary conversation negatives and background noise come later at larger scale.

## Tests

- Python: 19 passed, 0 failed. Synthetic fixtures only.
- Node recorder logic: 16 passed, 0 failed. Synthetic samples only.
- Real recording validation: batch 2 above, 17 genuine speaker01 recordings accepted, plus the earlier 7 positives. Synthetic results are not counted as human recordings.

## Readiness

Not training ready. Nineteen positives and 5 daily negatives from one speaker, all training split, is a pilot milestone only. Still required before serious training: evaluation recordings, distance and volume diversity, more negative phrases, 50 plus consenting speakers with unique IDs, at least 10 hours of representative negatives, licence-clean feature models, and speaker-independent splits. Consent withdrawal deletes that speaker recordings and manifest entries under project control. Recordings stay local and out of ZIPs.

## Backup

ZIP: workspace/eyely-android-stage3-3-3.zip, private WAV recordings and dataset manifest excluded. Hash and size are in the delivery message.
