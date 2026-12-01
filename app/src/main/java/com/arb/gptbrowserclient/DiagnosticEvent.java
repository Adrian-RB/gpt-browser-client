package com.arb.gptbrowserclient;

import java.time.Instant;
import java.util.UUID;

/** Fixed categories only; raw Gecko values and exception messages never enter this contract. */
final class DiagnosticEvent {
    enum Kind {
        INIT_FAILED("GV-INIT", "Browser initialization failed", "The browser could not start.", "Restart the app; if the issue recurs, copy this report."),
        PAGE_FAILED("GV-LOAD", "Page load failed", "Gecko reported an unsuccessful load. The cause is unknown.", "Check the network and use Reload."),
        UNSAFE_NAVIGATION("GV-NAV", "Navigation prevented", "The requested destination did not satisfy the supported HTTPS navigation policy.", "Return to ChatGPT or use a supported secure link."),
        EXTERNAL_OPEN_FAILED("GV-EXTERNAL", "External browser unavailable", "The external browser could not be opened. The dedicated browser did not navigate.", "Open the destination separately using a regular browser."),
        POPUP_LIMIT("GV-POPUP", "Temporary window unavailable", "Another temporary window is active.", "Close that window before continuing."),
        APP_CRASH("GV-APP-CRASH", "Previous application crash", "An unhandled Java exception was observed during the previous process.", "Open ChatGPT normally; check whether the previous website action completed before retrying."),
        PROCESS_FAILED("GV-PROCESS", "Browser process stopped", "Gecko reported a crash or process kill. Saved server state is unknown.", "Reopen the browser; do not automatically resend messages."),
        PICKER_FAILED("GV-PICKER", "File selection failed", "The requested file operation could not start or complete.", "Select a file again after checking permissions."),
        DOWNLOAD_FAILED("GV-DOWNLOAD", "Download failed", "The file was not confirmed saved.", "Check storage access before retrying."),
        PERMISSION_DENIED("GV-PERMISSION", "Permission not granted", "The requested access was not granted.", "Use a supported browser action or review permissions."),
        COPY_FAILED("GV-COPY", "Copy failed", "The clipboard operation did not complete.", "Select the visible report manually."),
        EXPORT_FAILED("GV-EXPORT", "Export failed", "The report was not confirmed saved; a partial file may remain.", "Choose a new destination and retry explicitly."),
        HISTORY_FAILED("GV-HISTORY", "Diagnostic storage unavailable", "The diagnostic record could not be retained.", "Copy the visible report before closing.")
        ;
        final String code, title, actual, recovery;
        Kind(String code,String title,String actual,String recovery) {
            this.code=code; this.title=title; this.actual=actual; this.recovery=recovery;
        }
    }
    enum Operation {
        APP_OPEN, NAVIGATION_REQUEST, LOCATION_COMMITTED, PAGE_STARTED, PAGE_SUCCEEDED, PAGE_FAILED,
        POPUP_REQUESTED, POPUP_CLOSED, EXTERNAL_CONFIRMED, PERMISSION_REQUESTED, APP_DESTROYED,
        FILE_OPERATION_STARTED, FILE_OPERATION_COMPLETED
    }
    final Kind kind;
    final String id;
    final Instant time;
    final Integer engineCode,engineCategory;
    DiagnosticEvent(Kind kind) { this(kind,null,null); }
    DiagnosticEvent(Kind kind,Integer engineCode,Integer engineCategory) {
        this(kind,engineCode,engineCategory,UUID.randomUUID().toString(),Instant.now());
    }
    DiagnosticEvent(Kind kind,Integer engineCode,Integer engineCategory,String id,Instant time) {
        this.kind=kind;this.engineCode=engineCode;this.engineCategory=engineCategory;
        this.id=UUID.fromString(id).toString();this.time=java.util.Objects.requireNonNull(time);
    }
    String severity() {
        switch(kind) {
            case APP_CRASH: case PROCESS_FAILED: case INIT_FAILED: return "Critical";
            case UNSAFE_NAVIGATION: case PERMISSION_DENIED: case POPUP_LIMIT: return "Warning";
            default: return "Error";
        }
    }
    String component() {
        switch(kind) {
            case PICKER_FAILED: case DOWNLOAD_FAILED: case PERMISSION_DENIED: return "Files and permissions";
            case COPY_FAILED: case EXPORT_FAILED: case HISTORY_FAILED: return "Diagnostics";
            default: return "Browser";
        }
    }
    private static String safeVersion(String value) {
        return value!=null && value.matches("[0-9A-Za-z.\\-]{1,64}") ? value : "Unavailable";
    }
    private static String safeRevision(String value) {
        return value!=null && value.matches("[0-9a-f]{40}") ? value : "Unavailable";
    }
    String report(String version, String revision, String engine) {
        return report(version,revision,engine,"Unavailable",null,java.util.Collections.emptyList());
    }
    String report(String version,String revision,String engine,String variant,Integer api,java.util.List<Operation> trail) {
        return "GPT Browser Client diagnostic\nReport format: GBC-text-v1\nVersion: "+safeVersion(version)+"\nSource: "+safeRevision(revision)+
            "\nVariant: "+safeVersion(variant)+"\nAndroid API: "+(api==null?"Unavailable":api)+"\nGeckoView: "+safeVersion(engine)+"\nEvent: "+id+"\nUTC: "+time+"\nCode: "+kind.code+
            "\nSeverity: "+severity()+"\nComponent: "+component()+"\nOperation: "+kind.title+"\nExpected: requested operation completes safely."+
            "\nActual: "+kind.actual+"\nLocal state: Unknown\nRemote state: Unknown\nRetry: Explicit user action only; reconcile uncertain outcomes."+
            "\nEngine error code: "+(engineCode==null?"Unavailable":engineCode)+
            "\nEngine error category: "+(engineCategory==null?"Unavailable":engineCategory)+
            "\nOperation history: "+(trail.isEmpty()?"Unavailable":trail.subList(Math.max(0,trail.size()-20),trail.size()))+
            "\nRecovery: "+kind.recovery+"\nPrivacy: raw provider messages, URLs, credentials, exception messages and page contents omitted.";
    }
}
