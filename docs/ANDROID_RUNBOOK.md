# Android runbook — provisional candidate

Source is on isolated candidate branch, not main. Configuration is unverified; do not execute guessed tasks or package artifacts.

| Area | Candidate/status |
|---|---|
| Engine | GeckoView 161.0.20261118180411; matching ABI artifacts; direct POM/AAR hashes verified; transitive resolution pending |
| Device | ARM64 physical target; owner-controlled account tests only at authorized gate |
| Emulator | x86-64; no emulator startup authorized |
| Toolchain | Java 17/XML, AGP 9.4.0, Gradle 9.6.0, compile SDK 37.2, target 36, min 29; validate exact environment and dependencies |
| Developer checks | Both debug ABI variants: Java compile, unit tests and lint after graph inspection; exact tasks not yet confirmed |
| CI | Manual host preflight passed for previous exact candidate; plan/compile route pending. No automatic triggers. |
| APK | Development ABI-specific artifacts; no APK built |
| Release | Not authorized; separate qualification, identity/signing and recovery requirements |

Follow [adoption](STANDARDS_ADOPTION.md), [design](design/V0.0.1_GECKOVIEW_FEASIBILITY.md), [candidate record](implementation/V0.0.1_CANDIDATE.md) and [verification route](implementation/VERIFICATION_ROUTE.md). Complete exact dependency verification and approved task-plan inspection before executable operations. No secrets or real-account fixtures in CI.
