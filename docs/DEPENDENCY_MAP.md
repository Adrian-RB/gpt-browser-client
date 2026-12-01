# Dependency map — v0.0.1 correction

No dependency version changed. Prior direct and supplemental verification: run 46713863745, inventory 46719590295, provenance/plan 46725745432 and supplement 46727048344. 245 components/432 artifacts: 200 published SHA-256 comparisons and 232 freshly retrieved canonical HTTPS byte comparisons; no failures. Durable [verification metadata](../gradle/verification-metadata.xml) exact SHA-256 154da71a9a457a630499ffe17b385ca2d5e3ab832a1a0fa68f9aadb205a7882e, Git blob b54106e96f612a1e2796ea1d90a02610de059dcb, 111883 bytes, recovered from prior verified artifact via run 46773168421. No publisher-signature or vulnerability attestation inferred.

| Dependency | Role and evidence |
|---|---|
| GeckoView 161.0.20261118180411 | Official Mozilla Maven separate ARM64/x86-64 POM/AAR; verified direct checksums/ABI metadata and exact API compilation on prior source; same pins |
| Android Gradle plugin 9.4.0 | Official Google Maven; verified inventory and prior compile/lint |
| Gradle 9.6.0 | Official binary distribution, pinned verified SHA-256 |
| Android SDK 37.2 / target 36 / min 29 | Prior approved hosted toolchain, recheck current runner |
| JUnit 4.13.2 | Prior exact variant tests; new correction tests pending |
| ChatGPT website | Normal remote UI; actual authentication and interactions not verified |
| WebExtension | Deferred to v0.0.2 |

Security and licensing disposition, 2026-12-01: Mozilla's Firefox 161 stable release is dated Nov 24 (https://developer.mozilla.org/en-US/docs/Mozilla/Firefox/Releases/161); MFSA 2026-131 lists fixes in Firefox 161 (https://www.mozilla.org/en-US/security/advisories/mfsa2026-131/). Public package listing corroborates the exact GeckoView artifact release date: https://mvnrepository.com/artifact/org.mozilla.geckoview/geckoview-arm64-v8a/161.0.20261118180411 . This is version-level corroboration, not proof that every relevant fix is in the exact AAR. Pinned POMs report MPL-2.0 and Mozilla source revision b00bde68873aedb80bea5c3ff8eba8344b50d3b4; exact source endpoint could not be read through direct external access. Official stable source archive directory exists (https://archive.mozilla.org/pub/firefox/releases/161.0/source/) but exact revision equivalence has not been established. Source availability/notice obligations: https://www.mozilla.org/en-US/MPL/2.0/ section 3.2; Mozilla's licensing/SBOM documentation https://firefox-source-docs.mozilla.org/mozbuild/vendor/licensing.html . Before delivering an executable, establish exact covered source access and required bundled/transitive notices; review current advisory applicability and available updates; do not claim compliance or distribute while unresolved. No application analytics, crash upload, or Glean initialization added; verify engine/network/privacy behavior on synthetic runtime before real account use. No dependency bump without verified material need and applicable approval.
