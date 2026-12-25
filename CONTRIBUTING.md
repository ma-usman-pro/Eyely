# Contributing to Eyely

Thanks for helping make Eyely better for blind and visually impaired users.

## Ground rules

These are non-negotiable — they protect the people who rely on Eyely:

1. **Never fabricate visual information.** Answers must come from structured detection/OCR evidence. If the evidence is missing, stale, or uncertain, Eyely must say so honestly.
2. **Wake by voice only.** Eyely wakes through the spoken phrase "Eyely" — not a tap, not Google Assistant. The microphone must be fully released before speech recognition starts.
3. **Preserve working functionality.** Audit the actual source before editing, make small logically separated changes, and never delete working code to make a build pass.
4. **No paid APIs or cloud LLMs.** Eyely works offline after model installation. No new unnecessary dependencies.
5. **Do not change model checksums, wake thresholds, preprocessing, or inference logic** without evidence and maintainer approval.
6. **Be honest about verification.** Distinguish implemented, tested, and physically device-verified in every PR description. Never claim a build, test, or device result that was not actually run.

## Workflow

1. Create a branch from `main`: `feature/<short-name>` or `fix/<short-name>`.
2. Make one logical change per pull request.
3. Run the tests before opening the PR:
   - `./gradlew testDebugUnitTest`
   - `python3 tools/wakeword/run_tests.py`
4. Add or update tests for changed behaviour, including failure and cancellation paths.
5. In the PR description, state: what changed, which files, tests executed with actual results, tests not executed and why, and physical-device verification status.
6. Wait for maintainer review and approval before merging.

## Reporting issues

Use the issue templates. For device bugs, include the phone model, Android version, exact spoken question, what Eyely answered, and relevant `EyelyVoice` Logcat lines if available.
