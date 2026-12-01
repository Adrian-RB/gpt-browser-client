# Dependency map — candidate branch

| Dependency | Intended role | Status |
|---|---|---|
| GeckoView 161.0.20261118180411 | Browser runtime, separate arm64-v8a/x86_64 artifacts | Exact matching POMs and publisher checksums retrieved; actual binaries, license inventory, API compatibility and transitive graph unverified |
| Android Gradle plugin 9.4.0 | Android compilation | Provisional; documented Gradle 9.6.0/JDK 17/API 37 compatibility; actual artifacts not verified |
| Gradle 9.6.0 | Build tool | Publisher checksum located; distribution and wrapper not verified locally |
| Android SDK 37 / target 36 / min 29 | Candidate platform configuration | SDK and dependency requirements not verified |
| JUnit 4.13.2 | Unit testing | Declared; not resolved or executed |
| ChatGPT website | Remote UI/account service | Actual supported authentication and ordinary interactions unverified |
| Bundled WebExtension | Future filtering | Deferred to v0.0.2 |
| ARB standards | Private governance | [Adopted pin](STANDARDS_ADOPTION.md); no executable dependency |

See [verification route](implementation/VERIFICATION_ROUTE.md). Do not substitute publisher checksum retrieval for downloaded hash verification. No private policies, account data or access tokens in public CI.
