# Eyely Stage 3.3.2 Report: Pilot Recording Import and Dataset Validation

## Actual imported count

Imported recordings: 7. Usman supplied the 7 WAV files named in the recorder manifest. All 7 were validated against the real audio and copied unchanged into the private local dataset at tools/wakeword/dataset/speaker01/, with consent preserved in tools/wakeword/dataset/manifest.jsonl. SHA-256 of every original and every copy matches the manifest value, so originals were not modified. Private recordings are excluded from the ZIP backup.

## Recording by recording validation

| ID | Filename | Speaker | Phrase | Category | Duration s | Rate | Channels | Quality | Duplicate | Result | Reasons |
|---|---|---|---|---|---|---|---|---|---|---|---|
| 1 | speaker01_positive_1m_normal_1797856833563.wav | speaker01 | Eyely | positive | 1.450625 | 16000 | 1 | peak 8653 rms 1137.31 | no | Accepted | none |
| 2 | speaker01_positive_1m_normal_1797856846805.wav | speaker01 | Eyely | positive | 1.28 | 16000 | 1 | peak 9787 rms 1069.18 | no | Accepted | none |
| 3 | speaker01_positive_1m_normal_1797856857473.wav | speaker01 | Eyely | positive | 2.3893125 | 16000 | 1 | peak 12294 rms 1268.31 | no | Accepted | none |
| 4 | speaker01_positive_0.3m_normal_1797856873204.wav | speaker01 | Eyely | positive | 2.218625 | 16000 | 1 | peak 13110 rms 1984.89 | no | Accepted | none |
| 5 | speaker01_positive_0.3m_normal_1797856883781.wav | speaker01 | Eyely | positive | 2.816 | 16000 | 1 | peak 12314 rms 1587.59 | no | Accepted | none |
| 6 | speaker01_positive_2m_loud_1797856896612.wav | speaker01 | Eyely | positive | 1.28 | 16000 | 1 | peak 13186 rms 3254.19 | no | Accepted | none |
| 7 | speaker01_positive_2m_loud_1797856909761.wav | speaker01 | Eyely | positive | 1.706625 | 16000 | 1 | peak 13135 rms 2366.49 | no | Accepted | none |

All 7 are genuine 16-bit PCM WAV, 16000 Hz, mono, valid duration, no near-silence, no clipping peak, healthy RMS levels, correct positive label and phrase, consent true, and manifest metadata consistent with the audio including checksum.

## Dataset integrity

Manifest entries: 7. Files present: 7. Missing files: 0. Extra WAVs not in manifest: 0. Duplicate hashes: 0. Speakers: speaker01 only. Positives: 7. Negatives: 0. Accepted: 7. Rejected: 0. Needs review: 0. Integrity check on the dataset manifest returned no problems. Consent withdrawal remains supported and removes the speaker recordings and manifest entries under project control.

## The 8 versus 7 question

Usman first said 8 samples, then corrected it to 7, which matches the manifest and the 7 supplied WAVs. There is no evidence of an eighth recording in the manifest or uploaded files. One possible explanation, stated as a possibility and not a fact, is that an eighth take was recorded but rejected, deleted, or never accepted in the recorder, because the recorder manifest only contains accepted recordings. A rejected or unaccepted take would not appear in the manifest.

## Implemented

Batch import tool at tools/wakeword/batch_import.py. It accepts a recorder manifest JSON plus a WAV directory and validates every entry: genuine PCM WAV, 16-bit samples, 16000 Hz, mono, duration, silence, clipping peak, RMS, duplicate SHA-256, positive phrase check, category, consent, and manifest consistency for sample rate, channels, duration and checksum. It emits a recording by recording table and summary, flags extra WAVs not in the manifest, and supports consent withdrawal. Originals are never modified.

Usage: python3 tools/wakeword/batch_import.py path/to/eyely-wakeword-manifest.json --wav-dir path/to/wavs

## Tests executed

Python suite: 17 passed, 0 failed, including batch tests using synthetic fixtures only. Node recorder logic: 13 passed, 0 failed. Synthetic fixtures are not real microphone validation. The batch tool was also run against the real manifest and real WAVs, producing the table above with 7 accepted.

## Training readiness

Pilot validated, not training ready. Seven positives from 1 speaker with 0 negatives prove the recorder, manifest, import and validation chain works with real microphone audio. They are not sufficient to train a reliable wake-word detector. Remaining: add negative similar-word recordings, reach 20 positives across quiet, normal and loud, then recruit consenting speakers toward 50 plus 10 hours of negatives before reliability claims. No model was trained. Stage 4 was not started.
