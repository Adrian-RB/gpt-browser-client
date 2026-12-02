# Product constraints

GeckoView selected for feasibility investigation; authentication and compatibility unproven. No private service API or authentication bypass assumed.

- PC01: Preserve normal site behavior, supported authentication and browser security. No spoofing security signals, bypassing access controls or weakening TLS/sandboxing.
- PC02: Filters organize the local client, not OpenAI account access. Investigate title/project matching, dynamic updates and direct navigation; disclose limitations, fail safely.
- PC03: No credentials, cookies, tokens, conversation text or account identifiers in diagnostics, public fixtures, repository or CI. Synthetic tests by default; real account verification owner-controlled.
- PC04: Accessible copyable sanitized errors and bounded local diagnostic history from initial design, including auth, network, extension, browser and storage failures. No automatic telemetry or external uploads.
- PC05: Verify and pin dependency provenance and version, security updates and third-party license notices. No unverified reference implementation.
- PC06: Preserve user data and isolate test and release installations. Define recovery and identity before implementation.
- PC07: Initial proof of concept limited to ordinary compatibility; no feature expansion before feasibility acceptance.

- PC08: Fast app switching and durable working-state continuity are the product's primary acceptance requirement. See [WP02 priority amendment](design/V0.0.1_FAST_APP_SWITCHING.md). Preserve authentication, privacy, drafts, position and no automatic remote-action replay; do not rely on process survival. This narrowly supersedes PC07 only for required continuity features.

- PC09: Temporary debug-only general HTTP/HTTPS browsing and URL entry are approved solely for comparative fast-switch testing. See [GB01–GB07](design/V0.0.1_GENERAL_BROWSING_TEST.md). Preserve PC01–PC06, AS01–AS12, release navigation restrictions and sensitive permissions; review before release.
