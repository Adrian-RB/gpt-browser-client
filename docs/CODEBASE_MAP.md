# Codebase map — candidate branch

The default branch remains documentation-only. This candidate contains the following unverified source paths.

| Path | Responsibility |
|---|---|
| ../AGENTS.md | Authority and adopted standards entrypoint |
| ../VERSION | Documentation milestone; not promoted |
| ../settings.gradle, ../build.gradle, ../gradle.properties | Provisional build configuration |
| ../app/build.gradle | Android identity, ABI flavors, Gecko dependency, build provenance |
| ../app/src/main/AndroidManifest.xml | App identity, permission, lifecycle entrypoints |
| ../app/src/main/java/com/arb/gptbrowserclient/BrowserApplication.java | Process-scoped diagnostics and crash marker |
| ../app/src/main/java/com/arb/gptbrowserclient/BrowserActivity.java | Browser controls and Gecko delegates |
| ../app/src/main/java/com/arb/gptbrowserclient/BrowserSessions.java | Runtime and primary/temporary sessions |
| ../app/src/main/java/com/arb/gptbrowserclient/BrowserPolicy.java | Navigation decision rules |
| ../app/src/main/java/com/arb/gptbrowserclient/BrowserPrompts.java | Website prompts and explicit confirmation |
| ../app/src/main/java/com/arb/gptbrowserclient/BrowserFiles.java | User-selected files and downloads |
| ../app/src/main/java/com/arb/gptbrowserclient/DiagnosticEvent.java | Typed diagnostic event and report |
| ../app/src/main/java/com/arb/gptbrowserclient/DiagnosticHistory.java | Private bounded history |
| ../app/src/main/java/com/arb/gptbrowserclient/DiagnosticScreen.java | History UI, selection, copy and export |
| ../app/src/main/res/ | XML layout and strings |
| ../app/src/test/ | Initial unit tests (not executed) |
| ../.github/workflows/developer-preflight.yml | Draft manual host-only verification workflow (not active) |
| design/V0.0.1_GECKOVIEW_FEASIBILITY.md | Approved requirements |
| implementation/V0.0.1_CANDIDATE.md | Candidate traceability and blockers |

No completed verification or production release is implied by this inventory.
