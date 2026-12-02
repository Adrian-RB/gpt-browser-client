# Codebase map — v0.0.1 correction

Application source is isolated; main has docs and authorized manual verification definitions.

| Path | Responsibility |
|---|---|
| ../AGENTS.md | Entry and exact adoption |
| ../app/build.gradle | Package/ABI/SDK/engine/build identity |
| ../gradle/verification-metadata.xml | Durable strictly verified dependency manifest |
| ../app/src/main/AndroidManifest.xml | App/launcher, permission, backup and Activity configuration |
| ../app/src/main/java/com/arb/gptbrowserclient/BrowserApplication.java | Process diagnostics, best-effort crash-time record |
| ../app/src/main/java/com/arb/gptbrowserclient/BrowserActivity.java | Native controls, engine delegates, exact occurrence presentation |
| ../app/src/main/java/com/arb/gptbrowserclient/BrowserSessions.java | Gecko runtime, Activity ownership, primary/popup sessions |
| ../app/src/main/java/com/arb/gptbrowserclient/BrowserState.java | Session-specific navigation, painting, recovery and security state |
| ../app/src/main/java/com/arb/gptbrowserclient/BrowserPermissions.java | Shared permission policy and typed sanitized denial evidence |
| ../app/src/main/java/com/arb/gptbrowserclient/ProcessExitEvidence.java | Best-effort sanitized Android previous-process reason |
| ../app/src/main/java/com/arb/gptbrowserclient/BrowserPolicy.java | Navigation decisions |
| ../app/src/main/java/com/arb/gptbrowserclient/DetachedBrowser.java | Activity-free delegates preserve navigation boundary and observed state |
| ../app/src/main/java/com/arb/gptbrowserclient/BrowserPrompts.java | Website prompts and external handoff |
| ../app/src/main/java/com/arb/gptbrowserclient/BrowserFiles.java | Owner file selection, transfer, failure capture |
| ../app/src/main/java/com/arb/gptbrowserclient/FileTransfer.java | Safe metadata and stream transfer |
| ../app/src/main/java/com/arb/gptbrowserclient/DiagnosticEvent.java | Stable categories and allowlisted evidence |
| ../app/src/main/java/com/arb/gptbrowserclient/DiagnosticReport.java | Typed fields and readable projection/validated codec |
| ../app/src/main/java/com/arb/gptbrowserclient/DiagnosticHistory.java | App-scope reporting and operation history |
| ../app/src/main/java/com/arb/gptbrowserclient/DiagnosticStore.java | Atomic bounded validated persistence |
| ../app/src/main/java/com/arb/gptbrowserclient/DiagnosticRetention.java | Age/count/byte boundaries |
| ../app/src/main/java/com/arb/gptbrowserclient/PendingOperations.java | Bounded typed interruption markers |
| ../app/src/main/java/com/arb/gptbrowserclient/DiagnosticActions.java | Exact selected report copy boundary |
| ../app/src/main/java/com/arb/gptbrowserclient/DiagnosticScreen.java | History/filter/frequency/selection/copy/export |
| ../app/src/main/res/ | Layout, native resources, icon, backup exclusions |
| ../app/src/test/ | Synthetic Java tests; exact corrected run pending |
| implementation/V0.0.1_CANDIDATE.md | Current scope/traceability |
| implementation/VERIFICATION_ROUTE.md | Prior verification and current route |
