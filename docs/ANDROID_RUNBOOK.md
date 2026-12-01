# Android runbook — establishment baseline

No Gradle wrapper, modules, SDK/JDK configuration, variants, CI or tasks exist. Do not run guessed commands.

| Area | Approved design / status |
|---|---|
| Engine | GeckoView stable; candidate 161.0.20261118180411, exact stable artifacts, integrity and licenses pending |
| Device | ARM64 Android physical target; no device access authorized |
| Emulator | x86-64 candidate; no startup authorized |
| Toolchain | Java 17/XML; proposed minSdk 29, compile/target 36+ subject to verified dependencies; exact Gradle/AGP/JDK/SDK pending |
| Developer checks | Exact compile/test/lint tasks, variants, environment and trust pending |
| CI | No workflow in source; verify effective settings before separate activation approval |
| APK | Architecture-specific development artifact; no size measured |
| Runtime | Owner-controlled login at approved validation gate; no raw account evidence |
| Release | Separate identity, signing, backup and checksum requirements pending |

Follow adopted Android and execution procedures in [adoption](STANDARDS_ADOPTION.md) and [feasibility design](design/V0.0.1_GECKOVIEW_FEASIBILITY.md). Complete applicable task/variant matrix and safety prerequisites before executable operations.
