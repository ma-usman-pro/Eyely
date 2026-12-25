# Eyely Wake Word Dataset Collection Guide

## Positive target
At least 50 consenting speakers before first serious training, ideally 100 or more. Male and female speakers, Pakistani English accents first, varied age where consented, natural speed, quiet and loud, phone microphones, distances about 0.3 m, 1 m and 2 m, quiet room and normal home noise. Each speaker: 20 clear Eyely samples across conditions, plus 5 similar-word negatives. Pronunciation variants are recorded as spoken, never relabelled.

## Negative target
At least 10 hours of representative negative audio before reliability claims: everyday conversation, television, music, household sounds, fan and street noise, silence, names and sentences, and similar sounding words daily, really, ideally, family, lively, I lee, highly. Negatives must not contain Eyely.

## File rules
WAV, preferably 16 kHz mono 16-bit. Keep originals separate from processed files. Name files speaker code plus number, for example sp001_pos_001.wav. No names in filenames.

## Exact commands
From tools/wakeword:
python3 -m pytest tests -q
python3 plan_dataset.py

Dataset preparation functions live in dataset.py: validate_wav, convert_wav, manifest_entry, write_manifest, assign_splits, check_integrity, validate_training_config.
