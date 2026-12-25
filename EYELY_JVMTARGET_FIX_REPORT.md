# Eyely — jvmTarget compilerOptions Migration Fix

| Item | Detail |
|---|---|
| Date | 23 December 2026 (Asia/Karachi) |
| Error reported | `Using 'jvmTarget: String' is an error. Please migrate to the compilerOptions DSL.` |
| Cause | Kotlin 2.3.0 (Stage 3.1 upgrade) removed the deprecated `kotlinOptions { jvmTarget = "17" }` String DSL |
| File modified | `app/build.gradle.kts` only |
| Build executed | No — no JDK/Android SDK in assistant environment; Muhammad to rebuild |

## Exact change
Removed from `android { ... }`:
```kotlin
kotlinOptions { jvmTarget = "17" }
```
Added at top level:
```kotlin
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
```
JVM target remains 17, matching Java 17 compileOptions. No other build settings, dependencies or code changed.

## Next step
Re-run in Android Studio: `gradlew.bat :app:testDebugUnitTest` then `gradlew.bat :app:assembleDebug`. Send the next error verbatim if one appears.
