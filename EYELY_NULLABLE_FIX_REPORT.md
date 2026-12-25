# Eyely — Nullable Observation Test Compile Fix

| Item | Detail |
|---|---|
| Date | 23 December 2026 (Asia/Karachi) |
| Error reported | `EvidenceTest.kt:193,194 — Only safe (?.) or non-null asserted (!!.) calls are allowed on a nullable receiver of type 'Observation?'` |
| Cause | Stage 3.0.3 made `recordFresh(...)` return `Observation?` (null when outdated); one Stage 3.0.2 test still accessed `obs.frameTimestampMs` directly |
| File modified | `app/src/test/java/com/eyely/app/evidence/EvidenceTest.kt` (2 lines) |
| Build executed | By Muhammad: `:app:compileDebugUnitTestKotlin` reached test compilation with only these 2 errors — main source compiled. Assistant environment has no JDK. |

## Exact change
```kotlin
assertEquals(4800L, obs!!.frameTimestampMs)
assertEquals(5000L, obs!!.captureTimestampMs)
```
No production code changed.

## Next step
Rebuild: `gradlew.bat :app:testDebugUnitTest` then `gradlew.bat :app:assembleDebug`. Send next error verbatim if any.
