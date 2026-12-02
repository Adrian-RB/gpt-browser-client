package com.arb.gptbrowserclient;

import java.net.URI;
import java.util.Locale;

final class BrowserPolicy {
    enum Decision { ALLOW, CONFIRM, DENY }
    static final String HOME = "https://chatgpt.com/";
    private BrowserPolicy() {}
    static String host(String value) {
        try {
            URI uri = new URI(value);
            if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getUserInfo() != null
                || uri.getHost() == null || (uri.getPort() != -1 && uri.getPort() != 443)) return "";
            return uri.getHost().toLowerCase(Locale.ROOT);
        } catch (Exception ignored) { return ""; }
    }
    private static boolean under(String host, String domain) {
        return host.equals(domain) || host.endsWith("." + domain);
    }
    static Decision decide(String value) {
        if ("about:blank".equals(value)) return Decision.ALLOW;
        // Gecko retains origin enforcement; only service-origin blob URLs stay in the browser.
        if (value != null && value.startsWith("blob:")) return isServiceHost(value.substring(5)) ? Decision.ALLOW : Decision.DENY;
        String host = host(value);
        if (host.isEmpty()) return Decision.DENY;
        if (under(host, "chatgpt.com") || under(host, "openai.com")
            || host.equals("accounts.google.com") || host.equals("appleid.apple.com")
            || host.equals("login.microsoftonline.com") || host.equals("login.live.com")) return Decision.ALLOW;
        return Decision.CONFIRM;
    }
    static boolean allowedWhileDetached(String value){return decide(value)==Decision.ALLOW;}
    // Restore only engine history entries within the existing secure navigation boundary.
    // about:blank is harmless history, but cannot be the current recovery destination.
    static boolean restoreEntry(String value,boolean current){
        if("about:blank".equals(value))return !current;
        return !host(value).isEmpty()&&decide(value)==Decision.ALLOW;
    }
    // Only known ordinary GET destinations; no query, fragment, auth or other route replay.
    // A validated route is sensitive working state, never a diagnostic field.
    private static final String CHAT_ID="[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}";
    private static final String PROJECT_ID="g-p-[0-9a-fA-F]{32}(?:-[a-zA-Z0-9-]{1,100})?";
    static String automaticRecoveryTarget(String value) {
        if(HOME.equals(value))return HOME;
        if(value!=null&&value.length()<=240&&(value.matches("https://chatgpt\\.com/c/"+CHAT_ID)
            ||value.matches("https://chatgpt\\.com/g/"+PROJECT_ID+"/(?:project|c/"+CHAT_ID+")")))return value;
        return null;
    }
    // Diagnostics never receive the URL, hostname, query, or page contents.
    static boolean isServiceHost(String value) {
        String host = host(value);
        return under(host, "chatgpt.com") || under(host, "openai.com");
    }
}
