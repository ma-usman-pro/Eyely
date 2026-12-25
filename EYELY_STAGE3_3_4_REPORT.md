# Eyely Stage 3.3.4: Small Dataset Feasibility Audit

Date: 21 December 2026. No model was trained. No further recordings are requested from usman. Stage 4 was not started. The wake word detector remains unavailable.

## Verified dataset

- 24 genuine recordings, all speaker01, all training split, 0 held-out evaluation.
- 19 positives (Eyely), 30.38 seconds total. 5 negatives (daily only), 9.73 seconds total. Combined 40.11 seconds.
- All 24 SHA-256 hashes match the dataset manifest. 0 mismatches, 0 duplicates.
- Diversity: 19 of 24 takes are 2m loud, 3 are 1m normal, 2 are 0.3m normal. No quiet takes. One speaker, one microphone, one room, one negative phrase.

## Licensing

- openWakeWord code: Apache 2.0, usable with notices.
- Pretrained keyword weights: CC BY-NC-SA 4.0, non-commercial, blocked for commercial Eyely.
- Released melspectrogram and embedding feature files: provenance disputed, treated as non-commercial and blocked until verified in writing. This removes the usual transfer learning path, where a frozen pretrained embedding does most of the work and a small classifier head learns from few examples.

## Smallest technically valid experiment

Without licence-clean pretrained features, the smallest honest option is classical features computed by our own code (MFCC or log mel spectrogram, no pretrained weights) plus a tiny classifier such as logistic regression or a small MLP, evaluated by leave-one-out cross validation. Augmentation (gain, noise mixing, small time shifts) can stretch 24 samples but cannot create new speakers, rooms, microphones or negative phrases. Synthetic speech was not used and would not count as real data.

That experiment is runnable, but its result would not be meaningful evidence:

- Speaker memorization: with one speaker, the classifier can learn usman's voice, room and microphone instead of the word Eyely. Leave-one-out still tests the same speaker in the same conditions, so a high score would mostly prove memorization.
- False activations are unmeasurable: 5 daily negatives totalling under 10 seconds cannot estimate false activations per hour. A detector runs continuously against hours of speech, television and street noise. Even zero errors on 5 clips is compatible with many false wakes per hour in real use.
- Class imbalance and one negative phrase: the model only learns Eyely versus daily, not Eyely versus everything else. Really, ideally, family, highly and ordinary conversation are untested.
- No held-out set: carving evaluation out of 24 same-speaker clips does not fix any of the above.

## Recommendation

B. More data is essential even for a useful experiment.

Reasoning: option A would produce a number that looks like progress but measures memorization, which is worse than no number because it can mislead later decisions. Option C, a different architecture, does not solve the core problem either: every architecture needs either licence-clean pretrained features or far more labelled audio than 40 seconds. Architecture choice becomes relevant only after the data or licensing blocker moves.

What would change the answer, without asking usman for more recordings now:

1. Written provenance showing the openWakeWord feature files are licence-clean for commercial use, or another licence-clean pretrained speech embedding. Then a frozen-feature classifier on 19 positives becomes a legitimate smoke test, still not a reliability claim.
2. A licence-clean public negative corpus (hours of everyday speech and noise) so false activations can be measured at all.
3. Later, when collection resumes: multiple consenting speakers, quiet takes, several negative phrases, and a true held-out set. The standing target remains 50 plus speakers and 10 hours of negatives before reliability claims.

Resources needed for the eventual experiment are small: CPU training of a tiny classifier takes minutes. Compute is not the blocker. Data and licensing are.

## Tests

- Python wake word suite: 19 passed, 0 failed. Synthetic fixtures only.
- Node recorder logic: 16 passed, 0 failed. Synthetic fixtures only.
- Real dataset verification: 24 of 24 hashes match, counts and durations above.

## Backup

ZIP: workspace/eyely-android-stage3-3-4.zip, private WAV recordings and dataset manifest excluded. File count, size and SHA-256 are reported with delivery.

Stop here and wait for approval. Do not train, do not start Stage 4.
