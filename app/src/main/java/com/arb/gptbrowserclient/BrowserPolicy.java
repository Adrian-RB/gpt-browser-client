package com.arb.gptbrowserclient;

import java.net.URI;
import java.util.Locale;

final class BrowserPolicy {
    enum Decision { ALLOW, CONFIRM, DENY }
    static final String HOME = "https://chatgpt.com/";
    private BrowserPolicy() {}
    static final int MAX_ADDRESS=8192;
    private static URI webUri(String value){
        if(value==null||value.isEmpty()||value.length()>MAX_ADDRESS||value.indexOf('\\')>=0||
            value.codePoints().anyMatch(c->Character.isWhitespace(c)||Character.isSpaceChar(c)||Character.isISOControl(c)))return null;
        try{
            URI uri=new URI(value);
            if(!("https".equalsIgnoreCase(uri.getScheme())||"http".equalsIgnoreCase(uri.getScheme()))||
                uri.getHost()==null||uri.getUserInfo()!=null||uri.getRawAuthority()==null||
                uri.getRawAuthority().endsWith(":")||uri.getPort()>65535||uri.getPort()==0)return null;
            return uri;
        }catch(Exception invalid){return null;}
    }
    static String host(String value){
        URI uri=webUri(value);return uri==null?"":uri.getHost().toLowerCase(Locale.ROOT);
    }
    private static int effectivePort(URI uri){return uri.getPort()!=-1?uri.getPort():"https".equalsIgnoreCase(uri.getScheme())?443:80;}
    static boolean sameOrigin(String a,String b){
        URI x=webUri(a),y=webUri(b);
        return x!=null&&y!=null&&x.getScheme().equalsIgnoreCase(y.getScheme())&&x.getHost().equalsIgnoreCase(y.getHost())&&effectivePort(x)==effectivePort(y);
    }
    static boolean isHttp(String value){URI uri=webUri(value);return uri!=null&&"http".equalsIgnoreCase(uri.getScheme());}
    static String addressForDisplay(String value){return webUri(value)==null?"":value;}
    static String addressInput(String value){
        if(value==null||value.length()>MAX_ADDRESS||value.codePoints().anyMatch(Character::isISOControl))return null;
        String candidate=value.trim();
        if(candidate.isEmpty()||candidate.startsWith("//"))return null;
        if(!candidate.matches("(?is)^https?://.*")){
            // Bare hostname/IP or bracketed IPv6, optionally with a numeric port. Not search text.
            if(candidate.matches("(?s)^[a-zA-Z][a-zA-Z0-9+.-]*:.*")&&
                !candidate.matches("(?is)^(?:localhost|[a-z0-9-]+(?:\\.[a-z0-9-]+)+):[0-9]+(?:[/?#].*)?$"))return null;
            candidate="https://"+candidate;
        }
        return webUri(candidate)==null?null:candidate;
    }
    private static boolean under(String host, String domain) {
        return host.equals(domain) || host.endsWith("." + domain);
    }
    private static boolean secureDefault(URI uri){
        return uri!=null&&"https".equalsIgnoreCase(uri.getScheme())&&(uri.getPort()==-1||uri.getPort()==443);
    }
    private static boolean trustedSite(String value){
        URI uri=webUri(value);
        if(!secureDefault(uri))return false;
        String host=uri.getHost().toLowerCase(Locale.ROOT);
        return under(host,"chatgpt.com")||under(host,"openai.com")||
            host.equals("accounts.google.com")||host.equals("appleid.apple.com")||
            host.equals("login.microsoftonline.com")||host.equals("login.live.com");
    }
    static Decision decide(String value) {
        if ("about:blank".equals(value)) return Decision.ALLOW;
        // Retain the existing blob boundary; ordinary general browsing does not grant extra capabilities.
        if (value != null && value.startsWith("blob:")) return isServiceHost(value.substring(5)) ? Decision.ALLOW : Decision.DENY;
        URI uri=webUri(value);
        if(uri==null)return Decision.DENY;
        if(BuildConfig.DEBUG)return Decision.ALLOW;
        if(!secureDefault(uri))return Decision.DENY;
        return trustedSite(value)?Decision.ALLOW:Decision.CONFIRM;
    }
    static boolean allowedWhileDetached(String value){return decide(value)==Decision.ALLOW;}
    // Do not broaden form-containing manual history or automatic recovery to arbitrary sites.
    static boolean restoreEntry(String value,boolean current){
        if("about:blank".equals(value))return !current;
        return trustedSite(value);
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
        URI uri=webUri(value);
        if(!secureDefault(uri))return false;
        String host=uri.getHost().toLowerCase(Locale.ROOT);
        return under(host, "chatgpt.com") || under(host, "openai.com");
    }
}
