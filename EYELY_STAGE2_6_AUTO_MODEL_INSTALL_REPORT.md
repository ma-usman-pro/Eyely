# Eyely Stage 2.6 — Automatic AI Model Installation and Verification at First Launch

| Item | Detail |
|---|---|
| Task/stage | Stage 2.6: Automatic AI Model Installation and Verification at First Launch |
| Date | 23 December 2026 |
| Physical-device verification | **NOT TESTED** — automatic installation is not claimed working |
| Gradle build | **NOT RUN** — no JDK/Android SDK here (`JAVA_HOME is not set`) |

## 1. Download sources and verification

Both exact models have legitimate, stable HTTPS sources, verified before implementation. No URLs invented, no substitutes.

**Vision — RF-DETR Nano** (108,074,865 bytes, SHA-256 `9cbac6b11ce34a03034e4d5a24cfac5f18632fd6761d1311dd640232088d7fee`)
- Source: Hugging Face `onnx-community/rfdetr_nano-ONNX`, file `onnx/model.onnx`, Apache-2.0.
- URL: https://huggingface.co/onnx-community/rfdetr_nano-ONNX/resolve/main/onnx/model.onnx
- Verified 2026-12-23 on the repository file page: exact size and SHA-256 match the importer contract.

**Wake — EfficientWord-Net ResNet50 Arc qint8** (22,121,264 bytes, SHA-256 `08189e02003f00d1438c9fa05277ac1a91affeb7c58981d11bc5ac89ddbd0424`)
- Source: official GitHub repository `Ant-Brain/EfficientWord-Net` (Apache-2.0, per project `docs/wake-word-attribution.md`), file `eff_word_net/models/resnet_50_arc/slim_93%_accuracy_72.7390%_qint8.onnx`. The Eyely filename `resnet_50_arc_qint8.onnx` is the installed name; the upstream filename differs.
- URL: https://raw.githubusercontent.com/Ant-Brain/EfficientWord-Net/main/eff_word_net/models/resnet_50_arc/slim_93%25_accuracy_72.7390%25_qint8.onnx
- Verified 2026-12-23 by downloading the file and hashing it: 22,121,264 bytes, SHA-256 exactly matches. (Verification copy deleted afterwards.)

## 2. Files inspected

`docs/model-delivery.md`, `docs/wake-word-attribution.md`, `ModelInstaller.kt`, `EyelyModelStore`/`VisionModelReadiness`, `WakeModelInstaller.kt` (incl. `inspectFiles`), `FewShotWakeDetector.kt`, `WakeSetupState.kt`, `EyelyApp.kt`, `AndroidManifest.xml`.

## 3. Files created / modified / deleted

Created:
- `app/src/main/java/com/eyely/app/models/ModelDownloader.kt` (catalog, downloader, first-launch plan)
- `app/src/test/java/com/eyely/app/models/ModelDownloaderTest.kt` (9 tests)
- This report (`EYELY_STAGE2_6_AUTO_MODEL_INSTALL_REPORT.md` in project root)

Modified:
- `app/src/main/java/com/eyely/app/ui/EyelyApp.kt` (first-launch orchestration + installation UI)
- `app/src/main/AndroidManifest.xml` (INTERNET, ACCESS_NETWORK_STATE only)

Deleted: none. Wake/handoff/recognition/conversation/CameraX/RF-DETR inference, preprocessing, thresholds and checksums untouched.

## 4. Installation architecture

On every launch (background executor, never main thread): verify vision via `EyelyModelStore.verify()` (exists+size+SHA-256+ONNX session) and wake model via `WakeModelInstaller.inspectFiles()` (size+SHA-256; reference state distinguished). `FirstLaunchPlan` decides downloads; valid models are skipped and never re-downloaded. Missing/invalid models download to `filesDir/downloads/*.part`, are SHA-256 verified, then installed through the existing atomic `ModelInstaller` / `WakeModelInstaller` into the existing app-private locations, then re-verified (vision incl. ONNX session; wake incl. file inspection) before Ready. Voice enrolment reference is separate: wake model installation does not complete enrolment, and `WakeWordService` still requires the verified reference via existing readiness.

## 5. Download and retry behaviour

HTTPS only (redirects followed manually, HTTPS-only, max 5); HTTP Range resume from the `.part` file; up to 4 attempts with 1 s/2 s/4 s backoff; progress callbacks per model; storage check before download; oversized/checksum-failed downloads discarded; interrupted downloads keep the `.part` for resume; partial files are never installed or reported Ready; a failed download never touches an already-valid installed model (atomic installers preserve it). Offline first launch: spoken + on-screen explanation with Retry. Metered connection: explicit consent showing total MB, with "Download now on mobile data" / "Wait for Wi-Fi" choices — no silent mobile-data use.

## 6. Installation interface

Home screen card in the existing palette (Deep Navy/Slate Blue/Muted Teal/Soft Mint): phase message (Initialising / Downloading vision model / Downloading wake-word model / Verifying / Ready to use / offline / consent / failure), per-model progress bars, overall percentage, accessible text with screen-reader descriptions, and spoken feedback for offline, consent, failure and ready. Technical errors are logged (`EyelyVoice`) but not shown to users.

## 7. Security and integrity

Pinned size+SHA-256 per model in `EyelyModelCatalog`; HTTPS-only enforced in spec and opener; checksum verified before installation and again by the installers during copy; atomic replace; app-private storage; no executable downloads; only INTERNET + ACCESS_NETWORK_STATE added.

## 8. Tests

Added 9 tests: successful verified download; invalid checksum discarded; incorrect size never Ready; interrupted download resumes via Range; retry after network recovery; offline failure retryable; first-launch plan combinations (both/one/none missing, total bytes); wake model invalid/missing vs reference states; catalog pins exact sizes/hashes/HTTPS. Existing installer tests already cover atomic installation and valid-model preservation. Kotlin total now **111** (was 102).

Executed here: Python wake tests **24/24 PASS**; wake model source download+hash verification (exact match); brace/paren balance clean.
Not executed: Kotlin unit tests and Gradle build (no JDK/Android SDK). Muhammad: `gradlew.bat :app:testDebugUnitTest`, `gradlew.bat :app:assembleDebug` (JDK 17).

## 9. Not physically tested / remaining limitations

- Automatic installation on a real phone (first launch, progress UI, resume after killing the app mid-download, metered consent, offline retry) is untested.
- Downloads run in-process on a background executor, not WorkManager/foreground service; if Android kills the process mid-download, the `.part` file resumes on next launch but download does not continue while the app is closed. WorkManager would need a new dependency — deferred for approval.
- Hugging Face/GitHub availability and redirect behaviour on the phone's network are assumed from verification; checksum pinning protects integrity regardless of source changes (a changed file fails verification rather than installing).
- Wake enrolment still required after model installation, by design.

## 10. Device testing instructions

1. Build, run 111 unit tests, install on a phone with app data cleared, on Wi-Fi: expect Initialising → Downloading vision → Verifying → Downloading wake-word → Verifying → Ready, with progress; then enrol voice in Settings; visual question works.
2. Relaunch: no re-download, straight to Ready.
3. Airplane mode first launch: offline explanation + Retry; disable airplane mode, tap Retry, installation completes.
4. Mobile data first launch: consent prompt with MB total; test both choices.
5. Kill the app mid-download, relaunch: download resumes and completes; model never reported Ready while partial.
6. Capture `EyelyVoice` logs: model install plan, readiness statuses.

Waiting for approval. No further stage started.
