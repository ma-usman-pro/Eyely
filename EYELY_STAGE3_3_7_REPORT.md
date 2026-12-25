# Eyely Stage 3.3.7 Desktop Streaming Wake Word Validation

Date: 21 December 2026. No Android integration, no Stage 4, no new recordings, no training. Wake word status: NOT AVAILABLE.

## Method

Model verified before scoring: resnet_50_arc_qint8.onnx, SHA-256 08189e02003f00d1438c9fa05277ac1a91affeb7c58981d11bc5ac89ddbd0424, matching Stage 3.3.6. All 24 recording hashes verified against the private manifest. Dataset: 19 positives, 5 daily negatives, speaker01 only.

Streaming simulation in tools/wakeword/streaming_eval.py with pure helpers in tools/wakeword/streaming.py. Rolling 1.5 second windows at 16 kHz mono, advancing every 0.5 seconds from the start of each recording, zero padded past the end, no energy centroid centring of evaluated audio, no per recording cropping. 93 windows total. Cooldown gating: after a trigger, crossings within 2.0 seconds are suppressed repeats. Reference embeddings use Stage 3.3.6 centred enrollment windows. Positives use leave-one-out references built from the other 18 positives, so no evaluated recording is in its own reference. Negatives use the full 19 positive reference. Confidence equals (cosine + 1) / 2. Detection delay is first trigger window end minus an energy onset proxy (first sample above 10 percent of peak), so it is an approximation, not a measured keyword end.

## Threshold results

| Threshold | Positives detected | Missed | Suppressed repeats | False triggers | False per hour, tiny sample | Mean delay |
|---|---|---|---|---|---|---|
| 0.65 | 16 of 19 | 3 | 9 | 0 of 5 | 0.0 descriptive only | 1.12 s |
| 0.70 | 16 of 19 | 3 | 7 | 0 of 5 | 0.0 descriptive only | 1.12 s |
| 0.75 | 16 of 19 | 3 | 5 | 0 of 5 | 0.0 descriptive only | 1.12 s |
| 0.80 | 15 of 19 | 4 | 4 | 0 of 5 | 0.0 descriptive only | 1.10 s |
| 0.90 upstream default | 0 of 19 | 19 | 0 | 0 of 5 | 0.0 descriptive only | none |

CPU on this shared desktop environment: mean 126.28 ms, median 109.93 ms, maximum 196.37 ms per window including frontend and inference. At a 0.5 second step that is roughly a quarter of one core in this environment. It is not an Android or battery measurement.

Missed at 0.65 to 0.75, with maximum streaming scores: speaker01_positive_2m_loud_1797857750866.wav 0.5774, speaker01_positive_2m_loud_1797857778376.wav 0.6420, speaker01_positive_2m_loud_1797857826272.wav 0.5937. At 0.80 one more misses: speaker01_positive_2m_loud_1797857741197.wav 0.7735.

Negative maximum streaming scores: 0.6328, 0.6118, 0.6432, 0.6078, 0.5904. Note the highest negative, 0.6432, sits just below the 0.65 threshold, and streaming raised negative scores versus the centred Stage 3.3.6 maximum of 0.6110 because some rolling window aligns better with the phrase. The margin at 0.65 is thin. Threshold 0.70 to 0.75 separates this tiny set with more margin and the same detection count.

## Comparison with Stage 3.3.6

Centred offline: 16 of 19 positives at 0.70, negatives maximum 0.6110. Streaming: also 16 of 19 at 0.65 to 0.75, negatives maximum 0.6432. Detection count held up without centring for this speaker and these recordings. That is a personalised speaker01 result only.

## Preprocessing parity

Implemented frontend matches the upstream parameters recorded in Stage 3.3.6: 16 kHz, 1.5 second window, log mel filterbank, winlen 0.025, winstep 0.01, 64 filters, nfft 512, preemphasis 0.0, rectangular window, feature shape 149 by 64, L2 normalised 2048 embedding, cosine mapped to confidence. One known approximation: the filterbank is a local reimplementation of python_speech_features behaviour, not the library itself, and upstream streaming hop and buffering in a live microphone were not reproduced because no continuous long audio exists in the dataset. Recordings are short isolated clips, so window alignment options are limited to 2 to 6 windows each.

## Honest conclusions

Streaming did not collapse the prototype for speaker01. It also did not prove reliability. One speaker, one room, one microphone, one negative phrase, 9.73 seconds of negatives, no noise, no other speakers, no long continuous audio. False activation rate, generalisation, Android behaviour and battery remain untested. Wake word remains NOT AVAILABLE. No threshold here is called reliable.

## Tests

Python wake word tests: 24 passed, 0 failed, including 5 new streaming tests covering rolling starts, overlap and padding, cooldown gating, threshold boundary and model checksum. Node recorder logic tests: 16 passed, 0 failed. Synthetic fixtures only, separate from the real recording scores above.

## Next step

Wait for usman approval. Android integration only if he approves it, with threshold around 0.70 to 0.75 as a starting point for on-device personalised testing, not as a proven value.
