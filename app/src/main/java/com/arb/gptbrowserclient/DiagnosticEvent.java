package com.arb.gptbrowserclient;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/** Closed diagnostic vocabulary. Never accept website strings, raw messages, paths or tokens. */
final class DiagnosticEvent {
    enum Kind {
        INIT_FAILED("GV-INIT","Browser initialization failed","The browser could not start.","Restart the app; if the issue recurs, copy this report.","Critical","Browser","Unknown","Not applicable","Unknown"),
        PAGE_FAILED("GV-LOAD","Page load failed","Gecko reported an unsuccessful load. The cause is unknown.","Check the connection; reconcile uncertain website actions before Reload.","Error","Browser","Unknown","Unknown","Unknown"),
        UNSAFE_NAVIGATION("GV-NAV","Navigation prevented","The destination did not meet the supported HTTPS navigation policy.","Return to ChatGPT or use a supported secure link.","Warning","Browser","Preserved","Not applicable","Not applicable"),
        DETACHED_NAVIGATION("GV-DETACHED-NAV","Navigation needs an active window","An external destination was not opened while the browser window was unavailable.","Return to the browser and choose the link again if needed.","Warning","Browser","Preserved","Not applicable","Not applicable"),
        EXTERNAL_OPEN_FAILED("GV-EXTERNAL","External browser unavailable","The external browser could not be opened.","Open the destination separately in a regular browser.","Error","Browser","Preserved","Not applicable","Safe"),
        POPUP_LIMIT("GV-POPUP","Temporary window unavailable","Another temporary window is active.","Close that window before continuing.","Warning","Browser","Preserved","Unknown","Unknown"),
        APP_CRASH("GV-APP-CRASH","Previous application crash","An uncaught Java exception was observed.","Check whether the previous website action completed before retrying.","Critical","Browser","Unknown","Unknown","Unknown"),
        PROCESS_FAILED("GV-PROCESS","Browser process stopped","Gecko reported a crash or process kill.","Reopen the browser; do not automatically resend messages.","Critical","Browser","Unknown","Unknown","Unknown"),
        CONTENT_CRASH("GV-CONTENT-CRASH","Browser content crashed","Gecko reported onCrash; the reason is unavailable.","Use Recover after checking the previous action, or Home to start fresh.","Critical","Browser","Unknown","Unknown","Unknown"),
        CONTENT_KILL("GV-CONTENT-KILL","Browser content process killed","Gecko reported onKill; the reason is unavailable.","Use Recover after checking the previous action, or Home to start fresh.","Critical","Browser","Unknown","Unknown","Unknown"),
        SESSION_UNAVAILABLE("GV-SESSION","Browser session unavailable","The selected session is closed or could not be attached.","Use Recover or Home. Check uncertain website actions before retrying.","Error","Browser","Unknown","Unknown","Unknown"),
        PAINT_TIMEOUT("GV-PAINT","Browser content not rendered","No first content paint was observed during the foreground observation window; the cause is unknown.","Check the connection. Use Recover or Home if the screen remains blank.","Warning","Browser","Unknown","Unknown","Unknown"),
        RECOVERY_FAILED("GV-RECOVERY","Session recovery failed","The requested session recovery did not complete.","Use Home to start fresh; check the previous website action before retrying.","Error","Browser","Unknown","Unknown","Unknown"),
        READING_UNAVAILABLE("GV-READING-BRIDGE","Reading position adapter unavailable","The browser could not initialize the local numeric reading-position adapter.","Continue normally; exact reading position may not be restored after process loss.","Warning","Browser","Partial","Not applicable","Unknown"),
        DURABLE_ROUTE_UNAVAILABLE("GV-ROUTE-CHECKPOINT","Previous working state unavailable","An encrypted recovery route could not be restored, saved, or automatically retried safely. Draft and reading position are not restored by route recovery.","Open your conversation manually and check previous website actions. The browser profile has not been cleared.","Warning","Browser","Partial","Unknown","Unknown"),
        RECOVERY_REPOST_BLOCKED("GV-RECOVERY-POST","Recovery prevented a repeated request","Gecko requested resubmission during session recovery. The request was denied.","Check the website state before explicitly repeating the original action.","Warning","Browser","Unknown","Unknown","Not applicable"),
        APP_EXIT_LOW_MEMORY("GV-EXIT-MEMORY","Previous application process ended","Android reports low memory for a previous main process exit. Observed at this launch; the earlier build identity is unavailable.","Resume normally or restart sign-in; check uncertain website actions.","Warning","Browser","Unknown","Unknown","Unknown"),
        APP_EXIT_CRASH("GV-EXIT-CRASH","Previous application process crashed","Android reports a Java or native crash for a previous main process exit. Observed at this launch; the earlier build identity is unavailable.","Resume normally or restart sign-in; copy this report if repeated.","Critical","Browser","Unknown","Unknown","Unknown"),
        APP_EXIT_ANR("GV-EXIT-ANR","Previous application process was unresponsive","Android reports an ANR for a previous main process exit. Observed at this launch; the earlier build identity is unavailable.","Resume normally; check uncertain website actions.","Warning","Browser","Unknown","Unknown","Unknown"),
        APP_EXIT_OTHER("GV-EXIT-OTHER","Previous application process ended","Android reports another or unknown main process exit reason. Observed at this launch; the earlier build identity is unavailable.","Resume normally; the earlier authentication flow may need to be restarted.","Information","Browser","Unknown","Unknown","Unknown"),
        CHILD_EXIT_LOW_MEMORY("GV-CHILD-EXIT-MEMORY","Previous non-main process ended","Android reports low memory for a non-main package process. Its earlier build identity and association with a Gecko callback are unknown.","Inspect memory and lifecycle evidence; do not repeat an uncertain website action.","Warning","Browser","Unknown","Unknown","Unknown"),
        CHILD_EXIT_CRASH("GV-CHILD-EXIT-CRASH","Previous non-main process crashed","Android reports a Java or native crash for a non-main package process. Its earlier build identity and association with a Gecko callback are unknown.","Inspect browser recovery and diagnostics.","Warning","Browser","Unknown","Unknown","Unknown"),
        CHILD_EXIT_OTHER("GV-CHILD-EXIT-OTHER","Previous non-main process ended","Android reports another or unknown exit reason for a non-main package process. Its earlier build identity and association with a Gecko callback are unknown.","Inspect browser recovery and diagnostics.","Information","Browser","Unknown","Unknown","Unknown"),
        PERMISSION_POLICY("GV-PERMISSION-POLICY","Permission restricted by browser policy","A website permission was intentionally denied. Request category is in operation history.","Use a supported browser action; sensitive permissions are unavailable in this milestone.","Information","Files and permissions","Preserved","Not applicable","Not applicable"),
        PICKER_FAILED("GV-PICKER","File selection failed","The file operation could not start or complete.","Select a file again after checking permissions.","Error","Files and permissions","Unknown","Unknown","Unknown"),
        PENDING_UNAVAILABLE("GV-PENDING","Pending operation could not be reconciled","A safe local interruption marker could not be saved, read or settled. The previous outcome may be unknown.","Inspect the destination and Diagnostics; restart the app before explicitly retrying.","Error","Diagnostics","Unknown","Unknown","Unknown"),
        INVALID_FILE_MARKER("GV-FILE-MARKER","Invalid file interruption record","The private interruption record is invalid; the previous file operation outcome is unknown. Startup attempts to remove only that record after saving this notice.","Check the website and destination before manually retrying; if blocked, restart and inspect Diagnostics.","Warning","Files and permissions","Unknown","Unknown","Unknown"),
        INVALID_EXPORT_MARKER("GV-EXPORT-MARKER","Invalid export interruption record","The private export interruption record is invalid; the previous export outcome is unknown. Startup attempts to remove only that record after saving this notice.","Check the previous export destination before manually retrying; if blocked, restart and inspect Diagnostics.","Warning","Diagnostics","Unknown","Not applicable","Unknown"),
        FILE_INTERRUPTED("GV-FILE-INTERRUPTED","File operation interrupted","A pending selection or transfer was interrupted or not reconciled; its outcome is unknown.","Check the destination or website state before retrying.","Warning","Files and permissions","Unknown","Unknown","Unknown"),
        DOWNLOAD_FAILED("GV-DOWNLOAD","Download failed","The file was not confirmed saved; a partial destination may remain.","Check storage access and the destination before retrying.","Error","Files and permissions","Unknown","Not applicable","Unknown"),
        PERMISSION_DENIED("GV-PERMISSION","Permission not granted","The requested access was not granted.","Use a supported browser action; sensitive permissions are unavailable in this milestone.","Warning","Files and permissions","Preserved","Not applicable","Not applicable"),
        COPY_FAILED("GV-COPY","Copy failed","The clipboard operation did not complete.","Select the report manually or export it.","Error","Diagnostics","Failed","Not applicable","Safe"),
        EXPORT_FAILED("GV-EXPORT","Export failed","The report was not confirmed saved; a partial file may remain.","Choose a destination and retry explicitly.","Error","Diagnostics","Unknown","Not applicable","Unknown"),
        HISTORY_FAILED("GV-HISTORY","Diagnostic storage unavailable","The diagnostic store could not be fully read, written or cleared.","Copy the available report before closing.","Error","Diagnostics","Unknown","Not applicable","Unknown"),
        PROMPT_FAILED("GV-PROMPT","Website prompt unavailable","The prompt could not complete safely.","Return to the website and check its current state.","Error","Browser","Unknown","Unknown","Unknown");
        final String code,title,actual,recovery,severity,component,local,remote,retry;
        Kind(String code,String title,String actual,String recovery,String severity,String component,String local,String remote,String retry){
            this.code=code;this.title=title;this.actual=actual;this.recovery=recovery;this.severity=severity;this.component=component;
            this.local=local;this.remote=remote;this.retry=retry;
        }
    }
    enum Operation { APP_OPEN,NAVIGATION_REQUEST,LOCATION_COMMITTED,PAGE_STARTED,PAGE_SUCCEEDED,PAGE_FAILED,
        POPUP_REQUESTED,POPUP_CLOSED,EXTERNAL_CONFIRMED,PERMISSION_REQUESTED,APP_DESTROYED,
        FILE_OPERATION_STARTED,FILE_OPERATION_COMPLETED,FILE_CANCELLED,FILE_INTERRUPTED,PROMPT_REQUESTED,
        APP_START,APP_RESUME,APP_PAUSE,APP_STOP,APP_RECREATED,APP_STATE_SAVED,
        SESSION_ATTACHED,SESSION_DETACHED,SESSION_CHECKPOINT,SESSION_CLOSED,RECOVERY_REQUESTED,RECOVERY_RESTORE,RECOVERY_HOME,RECOVERY_AUTOMATIC,DURABLE_ROUTE_SAVED,DURABLE_ROUTE_CLEARED,DURABLE_ROUTE_CLAIMED,READING_RESTORED,READING_NOT_RESTORED,ADDRESS_NAVIGATION,
        FIRST_COMPOSITE,FIRST_PAINT,PAINT_RESET,CONTENT_CRASHED,CONTENT_KILLED,MEMORY_TRIM,
        PERMISSION_ANDROID,PERMISSION_CONTENT,PERMISSION_MEDIA,PERMISSION_CAMERA,PERMISSION_MICROPHONE,PERMISSION_LOCATION,
        PERMISSION_NOTIFICATIONS,PERMISSION_STORAGE,PERMISSION_AUTOPLAY_AUDIBLE,PERMISSION_AUTOPLAY_INAUDIBLE,
        PERMISSION_MEDIA_KEYS,PERMISSION_TRACKING,PERMISSION_XR,PERMISSION_LOCAL_NETWORK,PERMISSION_LOCAL_DEVICE,PERMISSION_OTHER }
    enum ExceptionType {
        UNAVAILABLE, SECURITY, IO, FILE_NOT_FOUND, ILLEGAL_STATE, ILLEGAL_ARGUMENT, NULL_POINTER,
        UNSUPPORTED_OPERATION, ACTIVITY_NOT_FOUND, TIMEOUT, SOCKET_TIMEOUT, INTERRUPTED, INTERRUPTED_IO, OUT_OF_MEMORY, GECKO_REQUEST, OTHER;
        String label(){
            switch(this){
                case SECURITY:return "java.lang.SecurityException";case IO:return "java.io.IOException";case FILE_NOT_FOUND:return "java.io.FileNotFoundException";
                case ILLEGAL_STATE:return "java.lang.IllegalStateException";case ILLEGAL_ARGUMENT:return "java.lang.IllegalArgumentException";
                case NULL_POINTER:return "java.lang.NullPointerException";case UNSUPPORTED_OPERATION:return "java.lang.UnsupportedOperationException";
                case ACTIVITY_NOT_FOUND:return "android.content.ActivityNotFoundException";case TIMEOUT:return "java.util.concurrent.TimeoutException";
                case SOCKET_TIMEOUT:return "java.net.SocketTimeoutException";case INTERRUPTED:return "java.lang.InterruptedException";
                case INTERRUPTED_IO:return "java.io.InterruptedIOException";case OUT_OF_MEMORY:return "java.lang.OutOfMemoryError";
                case GECKO_REQUEST:return "org.mozilla.geckoview.WebRequestError";
                default:return "Unavailable";
            }
        }
        static ExceptionType of(Throwable t){
            if(t==null)return UNAVAILABLE;
            switch(t.getClass().getName()){
                case "java.lang.SecurityException":return SECURITY;
                case "java.io.IOException":return IO;
                case "java.io.FileNotFoundException":return FILE_NOT_FOUND;
                case "java.lang.IllegalStateException":return ILLEGAL_STATE;
                case "java.lang.IllegalArgumentException":return ILLEGAL_ARGUMENT;
                case "java.lang.NullPointerException":return NULL_POINTER;
                case "java.lang.UnsupportedOperationException":return UNSUPPORTED_OPERATION;
                case "android.content.ActivityNotFoundException":return ACTIVITY_NOT_FOUND;
                case "java.net.SocketTimeoutException":return SOCKET_TIMEOUT;
                case "java.util.concurrent.TimeoutException":return TIMEOUT;
                case "java.lang.InterruptedException":return INTERRUPTED;
                case "java.io.InterruptedIOException":return INTERRUPTED_IO;
                case "org.mozilla.geckoview.WebRequestError":return GECKO_REQUEST;
                case "java.lang.OutOfMemoryError":return OUT_OF_MEMORY;
                default:return OTHER;
            }
        }
    }
    // Only known application frame identifiers may enter the report. No arbitrary stack strings.
    enum Frame {
        BROWSER_CREATE("BrowserActivity.onCreate"),BROWSER_ATTACH("BrowserActivity.attach"),
        BROWSER_RECOVER("BrowserActivity.recoverOrNavigate"),SESSION_OPEN("BrowserSessions.primary"),
        RUNTIME_OPEN("BrowserSessions.runtime"),FILE_SELECT("BrowserFiles.select"),FILE_SAVE("BrowserFiles.save"),
        FILE_RESULT("BrowserFiles.result"),FILE_TRANSFER("BrowserFiles.transfer"),
        HISTORY_RECORD("DiagnosticHistory.record"),HISTORY_READ("DiagnosticHistory.snapshot"),
        HISTORY_CLEAR("DiagnosticHistory.clear"),REPORT_COPY("DiagnosticScreen.copy"),
        REPORT_EXPORT("DiagnosticScreen.export"),REPORT_RESULT("DiagnosticScreen.result"),
        PROMPT_DIALOG("BrowserPrompts.dialog");
        final String name;Frame(String name){this.name=name;}
        static Frame of(StackTraceElement frame){
            String cls=frame.getClassName();
            String prefix="com.arb.gptbrowserclient.";
            if(!cls.startsWith(prefix))return null;
            String label=cls.substring(prefix.length())+"."+frame.getMethodName();
            for(Frame f:values())if(f.name.equals(label))return f;
            return null;
        }
    }
    enum SafeMessage {
        UNAVAILABLE("Unavailable; raw exception text omitted"),
        NO_OUTPUT("Output stream unavailable"),
        TRANSFER_INTERRUPTED("Transfer interrupted"),
        TRANSFER_CANCELLED("Transfer cancelled before opening destination"),
        LARGE_REPORT("Large report");
        final String label;SafeMessage(String label){this.label=label;}
        static SafeMessage of(Throwable failure){
            try{if(failure!=null){String raw=failure.getMessage();for(SafeMessage m:values())if(m!=UNAVAILABLE&&m.label.equals(raw))return m;}}
            catch(RuntimeException ignored){}
            return UNAVAILABLE;
        }
    }
    final Kind kind;final String id;final Instant time;
    final Integer engineCode,engineCategory,httpStatus;
    final ExceptionType exception;
    final SafeMessage safeMessage;
    final List<ExceptionType> causes;
    final List<Frame> frames;
    DiagnosticEvent(Kind kind){this(kind,null,null);}
    DiagnosticEvent(Kind kind,Integer code,Integer category){this(kind,code,category,UUID.randomUUID().toString(),Instant.now());}
    DiagnosticEvent(Kind kind,Integer code,Integer category,String id,Instant time){
        this(kind,code,category,null,id,time,ExceptionType.UNAVAILABLE,SafeMessage.UNAVAILABLE,Collections.emptyList(),Collections.emptyList());
    }
    DiagnosticEvent(Kind kind,Integer code,Integer category,Integer httpStatus,String id,Instant time,ExceptionType exception,SafeMessage safeMessage,List<ExceptionType> causes,List<Frame> frames){
        this.kind=java.util.Objects.requireNonNull(kind);engineCode=code;engineCategory=category;
        this.httpStatus=httpStatus!=null&&httpStatus>=100&&httpStatus<=599?httpStatus:null;
        this.safeMessage=java.util.Objects.requireNonNull(safeMessage);
        this.id=UUID.fromString(id).toString();this.time=java.util.Objects.requireNonNull(time);
        this.exception=java.util.Objects.requireNonNull(exception);
        this.causes=Collections.unmodifiableList(new ArrayList<>(causes.subList(0,Math.min(8,causes.size()))));
        this.frames=Collections.unmodifiableList(new ArrayList<>(frames.subList(0,Math.min(32,frames.size()))));
    }
    static DiagnosticEvent failure(Kind kind,Throwable failure){
        ExceptionType type=ExceptionType.of(failure);
        List<ExceptionType> causes=new ArrayList<>();List<Frame> frames=new ArrayList<>();
        // Throwable implementations can override methods. Best effort only; never call getMessage/toString.
        try{
            Throwable cause=failure;
            for(int i=0;cause!=null&&i<8;i++){
                Throwable next=cause.getCause();if(next==null||next==cause)break;
                causes.add(ExceptionType.of(next));cause=next;
            }
            if(failure!=null)for(StackTraceElement frame:failure.getStackTrace()){
                Frame safe=Frame.of(frame);if(safe!=null)frames.add(safe);if(frames.size()==32)break;
            }
        }catch(RuntimeException ignored){}
        return new DiagnosticEvent(kind,null,null,null,UUID.randomUUID().toString(),Instant.now(),type,SafeMessage.of(failure),causes,frames);
    }
    static DiagnosticEvent engineFailure(Kind kind,int code,int category,Throwable failure){
        DiagnosticEvent captured=failure(kind,failure);
        return new DiagnosticEvent(kind,code,category,null,captured.id,captured.time,captured.exception,captured.safeMessage,captured.causes,captured.frames);
    }
    static DiagnosticEvent httpFailure(Kind kind,int status){
        return new DiagnosticEvent(kind,null,null,status,UUID.randomUUID().toString(),Instant.now(),ExceptionType.UNAVAILABLE,SafeMessage.UNAVAILABLE,Collections.emptyList(),Collections.emptyList());
    }
    String severity(){return kind.severity;}
    String component(){return kind.component;}
    String report(String version,String revision,String engine){
        return new DiagnosticReport(this,version,revision,engine,"Unavailable",0,Collections.emptyList()).text();
    }
}
