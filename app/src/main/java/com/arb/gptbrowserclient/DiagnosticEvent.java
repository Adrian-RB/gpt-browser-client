package com.arb.gptbrowserclient;

import java.time.Instant;
import java.util.UUID;

/** Fixed categories only; raw Gecko values and exception messages never enter this contract. */
final class DiagnosticEvent {
    enum Kind {
        INIT_FAILED("GV-INIT", "Browser initialization failed", "The browser could not start.", "Restart the app; if the issue recurs, copy this report."),
        PAGE_FAILED("GV-LOAD", "Page load failed", "Gecko reported an unsuccessful load. The cause is unknown.", "Check the network and use Reload."),
        UNSAFE_NAVIGATION("GV-NAV", "Navigation prevented", "The requested destination did not satisfy the supported HTTPS navigation policy.", "Return to ChatGPT or use a supported secure link."),
        POPUP_LIMIT("GV-POPUP", "Temporary window unavailable", "Another temporary window is active.", "Close that window before continuing."),
        PROCESS_FAILED("GV-PROCESS", "Browser process stopped", "Gecko reported a crash or process kill. Saved server state is unknown.", "Reopen the browser; do not automatically resend messages."),
        PICKER_FAILED("GV-PICKER", "File selection failed", "The requested file operation could not start or complete.", "Select a file again after checking permissions."),
        DOWNLOAD_FAILED("GV-DOWNLOAD", "Download failed", "The file was not confirmed saved.", "Check storage access before retrying."),
        PERMISSION_DENIED("GV-PERMISSION", "Permission not granted", "The requested access was not granted.", "Use a supported browser action or review permissions."),
        COPY_FAILED("GV-COPY", "Copy failed", "The clipboard operation did not complete.", "Select the visible report manually."),
        HISTORY_FAILED("GV-HISTORY", "Diagnostic storage unavailable", "The diagnostic record could not be retained.", "Copy the visible report before closing.")
        ;
        final String code, title, actual, recovery;
        Kind(String code,String title,String actual,String recovery) {
            this.code=code; this.title=title; this.actual=actual; this.recovery=recovery;
        }
    }
    final Kind kind;
    final String id = UUID.randomUUID().toString();
    final Instant time = Instant.now();
    DiagnosticEvent(Kind kind) { this.kind = kind; }
    String report(String version, String revision, String engine) {
        return "GPT Browser Client diagnostic\nVersion: "+version+"\nSource: "+revision+
            "\nGeckoView: "+engine+"\nEvent: "+id+"\nUTC: "+time+"\nCode: "+kind.code+
            "\nOperation: "+kind.title+"\nExpected: requested operation completes safely."+
            "\nActual: "+kind.actual+"\nLocal/remote state: unknown unless explicitly confirmed."+
            "\nRecovery: "+kind.recovery+"\nPrivacy: raw provider messages, URLs, credentials, and page contents omitted.";
    }
}
