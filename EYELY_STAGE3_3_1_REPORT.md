# Eyely Stage 3.3.1 Report: Wake Word Recorder Audit and Improvements

Stage 4 was not started. No wake word model was trained. Real microphone testing is pending on usman device.

## Audit findings in the Stage 3.3 recorder

- Negative phrases were fixed suggestions only, with no user-entered phrase.
- No playback before saving.
- No accept, reject, delete or consent withdrawal flow.
- Record button was enabled before consent, with only an alert after clicking.
- No manifest download and no duplicate check in the browser.
- Status text did not show accurate recording states.

## Implemented

- User-entered negative phrase input, with suggested phrases still available. Positive phrase stays fixed as Eyely.
- Playback player for the last recording before accepting.
- Accept, reject and per-recording delete controls. Accepted recordings list with WAV download links.
- Consent withdrawal button deletes session recordings and manifest entries for the speaker, revokes download URLs, unchecks consent and disables recording.
- Browser validation for silence, clipping, duration, converted sample rate and duplicate SHA-256 against accepted recordings. Invalid or duplicate recordings enter the rejected state and cannot be accepted.
- Record button disabled until consent is explicitly ticked.
- Accurate states: idle, recording, processing, saved, rejected and error, shown in a live region.
- Accessible labels, focus outlines, keyboard operable native controls and aria-live status and stats.
- Manifest JSON download with file, speaker_id, phrase, category, distance, volume, consent, timestamp, sha256, sample_rate, channels and duration_seconds.
- Recordings remain genuine 16 kHz mono PCM WAV from the encoder, verified by header test.
- Import tool extended with phrase, distance, volume and timestamp manifest metadata, delete_recording and withdraw_consent functions, and CLI flags for metadata, delete by SHA-256 and withdraw by speaker.
- Everything stays local. No upload code exists in the recorder.

## Tested and passed

- Python tests: 15 passed, 0 failed, through python3 tools/wakeword/run_tests.py. Includes new metadata manifest, deletion, consent withdrawal and silence rejection tests. Synthetic WAV fixtures only.
- Node logic tests: 13 passed, 0 failed, through node tools/wakeword/tests/test_recorder_logic.js. Covers valid positive, silence, clipping, duration, sample rate, WAV header, resampling, SHA-256, manifest metadata, consent required, duplicate, delete and withdraw logic. Synthetic samples only.
- Static review of recorder states, consent gating and local-only behaviour.

## Failed

- Headless Chromium fake-media test could not run: the browser binary in this environment did not start a debugging session. This is an environment failure, not a recorder pass.

## Unverified and pending

- Real microphone recording on usman phone or computer.
- Browser playback audibility and microphone permission prompt behaviour.
- Screen reader pass with TalkBack or a desktop screen reader.
- Android build and device behaviour, unchanged in this stage.

## Exact next step

Open tools/wakeword/record.html in Chrome, tick consent, record Eyely positives and user-entered negatives, listen to playback, accept only clean recordings, download WAVs plus manifest JSON, and send them for import validation as speaker01 pilot data.

## Backup

ZIP: ~/workspace/eyely-android-stage3-3-1.zip with verified extraction. File count, size and SHA-256 are in the delivery message.
