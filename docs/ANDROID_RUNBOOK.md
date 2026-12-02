# Android runbook — v0.0.1 correction

Current source: isolated feasibility branch; exact revision established by the applicable review/CI run, not the moving branch. Main holds authorized manual CI only.

| Area | Configuration |
|---|---|
| Engine | GeckoView 161.0.20261118180411, arm64-v8a/x86_64 separate artifacts |
| Toolchain | Java 17/XML, AGP 9.4.0, Gradle 9.6.0, compile SDK 37.2, target 36, min 29 |
| Identity | com.arb.gptbrowserclient release planned; com.arb.gptbrowserclient.dev debug, 0.0.1-dev, versionCode 1; no existing installed baseline |
| Developer checks | Both debug variants: Java compile, unit tests and lint; strict committed dependency verification; reviewed ordered task graph and environment |
| Physical target | ARM64; owner-controlled ordinary login and synthetic interactions only at separate approved gate |
| Emulator | x86-64; no startup under V1/V2 |
| APK/release | No APK built; separate integration, Build it, acceptance, merge, signing and distribution gates |

Repeatable Gradle bootstrap: use verified binary distribution from https://services.gradle.org/distributions/gradle-9.6.0-bin.zip SHA-256 bbaeb2fef8710818cf0e261201dab964c572f92b942812df0c3620d62a529a01. Unpack only after hash verification on approved runner. No unverified wrapper jar is required; wrapper not installed. Use exact reviewed candidate SHA for sourceRevision and committed gradle/verification-metadata.xml in strict mode. Inspect actual plan, flags and runner/toolchain before running actual tasks. Approved task set: :app:compileArm64DebugJavaWithJavac :app:testArm64DebugUnitTest :app:lintArm64Debug :app:compileX64DebugJavaWithJavac :app:testX64DebugUnitTest :app:lintX64Debug. Never substitute assemble/connected/install/sign tasks in V1. See [verification route](implementation/VERIFICATION_ROUTE.md) for evidence and [dependencies](DEPENDENCY_MAP.md) for unresolved notices/security requirements. Prior source V1 PASS, corrected candidate not yet verified at authoring.
