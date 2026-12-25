# Eyely Stage 3.3.8 Streaming Evaluation Audit and Android Readiness Gate

Date: 21 December 2026. Audit only. No new recordings, no training, no model change, no Android integration, no Stage 4. Wake word status: NOT AVAILABLE.

## 93 window accounting, independently recalculated

Window 24000 samples (1.5 s), step 8000 samples (0.5 s), starts at 0, 8000, 16000 and so on while start is less than the recording length in samples. Windows per recording therefore equal ceil(samples / 8000), equivalently ceil(duration / 0.5). Summing that formula over the 24 manifest durations gives exactly 93, matching the Stage 3.3.7 total. Positive windows 70, negative windows 23.

Important caveat found in audit: a window is zero padded whenever start plus 24000 exceeds the recording length. That applies to 70 of the 93 windows, including the final window of every recording. Only 23 windows lie fully inside their recording. In a real continuous microphone stream those trailing windows would contain following audio, not zeros. Zero padding is a reasonable end of clip convention, but it means this simulation is rolling windows over isolated clips, not true continuous streaming, and scores for padded windows may differ from live behaviour in either direction.

## Per recording breakdown at threshold 0.70

Crossings are windows scoring at least 0.70. Triggers are accepted after 2.0 s cooldown gating. Suppressed are crossings inside cooldown.

| Filename | Label | Duration s | Windows | Padded windows | Crossings | Triggers | Suppressed | Max score |
|---|---|---|---|---|---|---|---|---|
| speaker01_positive_1m_normal_1797856833563.wav | positive | 1.4506 | 3 | 3 | 1 | 1 | 0 | 0.8054 |
| speaker01_positive_1m_normal_1797856846805.wav | positive | 1.2800 | 3 | 3 | 1 | 1 | 0 | 0.8650 |
| speaker01_positive_1m_normal_1797856857473.wav | positive | 2.3893 | 5 | 3 | 1 | 1 | 0 | 0.8420 |
| speaker01_positive_0.3m_normal_1797856873204.wav | positive | 2.2186 | 5 | 3 | 2 | 1 | 1 | 0.8103 |
| speaker01_positive_0.3m_normal_1797856883781.wav | positive | 2.8160 | 6 | 3 | 2 | 1 | 1 | 0.8362 |
| speaker01_positive_2m_loud_1797856896612.wav | positive | 1.2800 | 3 | 3 | 1 | 1 | 0 | 0.8071 |
| speaker01_positive_2m_loud_1797856909761.wav | positive | 1.7066 | 4 | 3 | 2 | 1 | 1 | 0.8526 |
| speaker01_positive_2m_loud_1797857724067.wav | positive | 1.1093 | 3 | 3 | 1 | 1 | 0 | 0.8221 |
| speaker01_positive_2m_loud_1797857734296.wav | positive | 1.7920 | 4 | 3 | 2 | 1 | 1 | 0.8798 |
| speaker01_positive_2m_loud_1797857741197.wav | positive | 0.9386 | 2 | 2 | 1 | 1 | 0 | 0.7735 |
| speaker01_positive_2m_loud_1797857750866.wav | positive | 0.7680 | 2 | 2 | 0 | 0 | 0 | 0.5774 |
| speaker01_positive_2m_loud_1797857758095.wav | positive | 1.8773 | 4 | 3 | 1 | 1 | 0 | 0.8407 |
| speaker01_positive_2m_loud_1797857770793.wav | positive | 1.3653 | 3 | 3 | 1 | 1 | 0 | 0.8616 |
| speaker01_positive_2m_loud_1797857778376.wav | positive | 1.1093 | 3 | 3 | 0 | 0 | 0 | 0.6420 |
| speaker01_positive_2m_loud_1797857808294.wav | positive | 1.2800 | 3 | 3 | 1 | 1 | 0 | 0.8158 |
| speaker01_positive_2m_loud_1797857819229.wav | positive | 1.5360 | 4 | 3 | 2 | 1 | 1 | 0.8756 |
| speaker01_positive_2m_loud_1797857826272.wav | positive | 1.7066 | 4 | 3 | 0 | 0 | 0 | 0.5937 |
| speaker01_positive_2m_loud_1797857834014.wav | positive | 2.2186 | 5 | 3 | 2 | 1 | 1 | 0.8177 |
| speaker01_positive_2m_loud_1797857840170.wav | positive | 1.5360 | 4 | 3 | 2 | 1 | 1 | 0.8522 |
| speaker01_negative_2m_loud_1797857855648.wav | negative | 2.0480 | 5 | 3 | 0 | 0 | 0 | 0.6328 |
| speaker01_negative_2m_loud_1797857870788.wav | negative | 2.1333 | 5 | 3 | 0 | 0 | 0 | 0.6118 |
| speaker01_negative_2m_loud_1797857881358.wav | negative | 2.2186 | 5 | 3 | 0 | 0 | 0 | 0 | 0.6432 |
| speaker01_negative_2m_loud_1797857891889.wav | negative | 1.7066 | 4 | 3 | 0 | 0 | 0 | 0.6078 |
| speaker01_negative_2m_loud_1797857898835.wav | negative | 1.6213 | 4 | 3 | 0 | 0 | 0 | 0.5904 |
| Total | 19 positive, 5 negative | 40.11 | 93 | 70 | 23 | 16 | 7 | not applicable |

Totals cross check at 0.70: 23 crossings, 16 triggers, 7 suppressed, matching the Stage 3.3.7 table. Every detected positive produced exactly one accepted trigger.

## Cooldown, independence and reference isolation

Verified in code and by rerun. gate_triggers is called separately for each recording with fresh state, so cooldown resets between recordings and no trigger in one clip can suppress a crossing in another. Positive and negative recordings are scored in separate loops. Each positive uses a leave-one-out reference built from the other 18 positives only, so no evaluated recording is in its own reference. Negatives use the full 19 positive reference, which contains no negative audio. Enrollment embeddings use centred windows, evaluated streaming windows do not. That asymmetry matches how enrollment would work in a product, but it should be stated plainly.

## Threshold table recalculated

Rerun on 21 December 2026 reproduced Stage 3.3.7 exactly: 0.65 gives 16 of 19 detected, 9 suppressed, 0 false, mean delay 1.12 s. 0.70 gives 16 of 19, 7 suppressed, 0 false, 1.12 s. 0.75 gives 16 of 19, 5 suppressed, 0 false, 1.12 s. 0.80 gives 15 of 19, 4 suppressed, 0 false, 1.10 s. 0.90 gives 0 of 19. Detection delay is first trigger window end minus an energy onset proxy, first sample above 10 percent of peak. It is an approximation, not a measured keyword end, and it includes the 1.5 s window length by construction. False per hour is 0 divided by 9.73 seconds of negatives, descriptive only, not a real world estimate.

## Genuine bug found and corrected: CPU timing

Original Stage 3.3.7 CPU figures were labelled per window but the timing list contained 112 embedding calls: 19 enrollment calls plus 93 streaming windows. That is a methodology bug in labelling and inclusion, not in scoring. streaming_eval.py now records enrollment and streaming timings separately and prints both. Corrected rerun in this shared environment: streaming windows mean 60.29 ms, median 81.13 ms, maximum 104.45 ms over exactly 93 windows. All 112 calls mean 61.31 ms. These numbers are not comparable with the original 126.28 ms mean because machine load differed between runs. Neither figure is an Android or battery measurement. Scoring results were unchanged by the fix.

## Tests

Python wake word tests: 24 passed, 0 failed. Node recorder logic tests: 16 passed, 0 failed. Synthetic fixtures only, separate from the real recording audit above.

## Remaining limitations

One speaker, one room, one microphone, one negative phrase, 9.73 seconds of negatives, no noise, no other speakers, no long continuous audio, 70 of 93 windows zero padded, delay based on an onset proxy, CPU measured on a shared desktop. False activation rate, generalisation, Android behaviour and battery remain untested.

## Conclusion

Desktop validation is approved for Android integration planning only. The arithmetic, gating, reference isolation and threshold table are methodologically sound for isolated clips, with the CPU timing bug corrected and the padding caveat now explicit. This does not approve claiming wake word functionality. Android implementation still needs usman explicit approval, on device personalised testing, and the wake word remains NOT AVAILABLE until physical testing passes.
