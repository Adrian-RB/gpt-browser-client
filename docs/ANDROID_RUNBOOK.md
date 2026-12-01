# Android runbook — establishment baseline

No Gradle wrapper, modules, SDK/JDK configuration, variants, CI or tasks exist. Do not run guessed commands.

| Area | Candidate / status |
|---|---|
| Engine | Official precompiled GeckoView stable; exact version, Maven provenance and licenses pending |
| Device | ARM64 Android physical target; no device access authorized |
| Emulator | x86-64 candidate; no startup authorized |
| Toolchain | SDK/JDK/Gradle, language and min/target SDK pending |
| Developer checks | Exact compile/test/lint tasks, variants, environment and trust pending |
| CI | No workflow in source; verify effective settings before separate activation approval |
| APK | Architecture-specific development artifact considered; no size measured |
| Runtime | Owner-controlled login at approved validation gate; no raw account evidence |
| Release | Separate identity, signing, backup and checksum requirements pending |

Follow adopted Android and execution procedures in [adoption](STANDARDS_ADOPTION.md). Complete applicable task/variant matrix and safety prerequisites before executable operations.
