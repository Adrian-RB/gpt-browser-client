package com.arb.gptbrowserclient;

import org.json.JSONObject;
import org.mozilla.geckoview.*;

/** Only accepts fixed numeric geometry from the bundled top-level content script. */
final class ReadingBridge {
    private static final String ID="gbc-reading@arb.local",NATIVE="gbcReading";
    private static WebExtension extension;
    private static boolean starting,finished;
    private static Runnable waiting;
    private static final android.os.Handler MAIN=new android.os.Handler(android.os.Looper.getMainLooper());
    private ReadingBridge(){}
    static void install(GeckoRuntime runtime,DiagnosticHistory history){
        if(extension!=null||starting||finished)return;starting=true;
        runtime.getWebExtensionController().ensureBuiltIn("resource://android/assets/reading/",ID).accept(ext->{
            starting=false;extension=ext;
            GeckoSession session=BrowserSessions.existingPrimary();if(session!=null)bind(session,history);finish();
        },error->{starting=false;history.record(DiagnosticEvent.Kind.READING_UNAVAILABLE);finish();});
    }
    private static void finish(){finished=true;Runnable action=waiting;waiting=null;if(action!=null)action.run();}
    static void beforeInitialNavigation(Runnable action){
        if(finished||!starting){action.run();return;}
        waiting=action;MAIN.postDelayed(()->{if(waiting==action){waiting=null;action.run();}},1500);
    }
    static void bind(GeckoSession session,DiagnosticHistory history){
        if(extension==null)return;
        session.getWebExtensionController().setMessageDelegate(extension,new WebExtension.MessageDelegate(){
            @Override public GeckoResult<Object> onMessage(String nativeApp,Object message,WebExtension.MessageSender sender){
                if(!NATIVE.equals(nativeApp)||!ID.equals(sender.webExtension.id)||sender.session!=session||
                    !sender.isTopLevel()||sender.environmentType!=WebExtension.MessageSender.ENV_TYPE_CONTENT_SCRIPT||
                    session!=BrowserSessions.existingPrimary()||!(message instanceof JSONObject))return GeckoResult.fromValue(null);
                try{
                    JSONObject data=(JSONObject)message;
                    String route=exactString(data,"route");
                    BrowserState state=BrowserSessions.state(session);
                    if(!route.equals(sender.url)||!route.equals(BrowserPolicy.automaticRecoveryTarget(route))||
                        !route.equals(state.settledRoute())||!route.contains("/c/"))return GeckoResult.fromValue(null);
                    String kind=exactString(data,"kind");
                    if("claim".equals(kind)&&data.length()==2){
                        ReadingPosition point=state.claimPosition(route);
                        JSONObject ready=new JSONObject().put("ready",true);
                        if(point!=null)ready.put("position",new JSONObject().put("top",point.top).put("extent",point.extent).put("viewport",point.viewport)
                            .put("count",point.count).put("anchor",point.anchor).put("offset",point.offset));
                        return GeckoResult.fromValue(ready);
                    }
                    if("sample".equals(kind)&&data.length()==8){
                        ReadingPosition point=new ReadingPosition(integer(data,"top"),integer(data,"extent"),integer(data,"viewport"),
                            integer(data,"count"),integer(data,"anchor"),integer(data,"offset"));
                        return GeckoResult.fromValue(BrowserSessions.observePosition(session,route,point));
                    }
                    if("complete".equals(kind)&&data.length()==3&&data.get("success") instanceof Boolean){
                        boolean success=data.getBoolean("success");
                        if(state.completePosition(route,success)){
                            history.note(success?DiagnosticEvent.Operation.READING_RESTORED:DiagnosticEvent.Operation.READING_NOT_RESTORED,state.diagnosticId);
                            BrowserSessions.refreshReadingStatus(session);
                        }
                    }
                }catch(org.json.JSONException|IllegalArgumentException invalid){/* Reject untrusted payload; never log it. */}
                return GeckoResult.fromValue(null);
            }
        },NATIVE);
    }
    static void unbind(GeckoSession session){if(extension!=null)session.getWebExtensionController().setMessageDelegate(extension,null,NATIVE);}
    private static String exactString(JSONObject o,String key)throws org.json.JSONException{
        Object v=o.get(key);if(!(v instanceof String)||((String)v).length()>240)throw new org.json.JSONException("Invalid string");return (String)v;
    }
    private static int integer(JSONObject o,String key)throws org.json.JSONException{
        Object v=o.get(key);if(!(v instanceof Number))throw new org.json.JSONException("Invalid number");
        double d=((Number)v).doubleValue();if(!Double.isFinite(d)||d!=Math.rint(d)||d<Integer.MIN_VALUE||d>Integer.MAX_VALUE)throw new org.json.JSONException("Invalid integer");
        return (int)d;
    }
}
