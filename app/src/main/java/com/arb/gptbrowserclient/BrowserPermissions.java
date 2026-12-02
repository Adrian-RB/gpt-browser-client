package com.arb.gptbrowserclient;

import org.mozilla.geckoview.GeckoSession.PermissionDelegate;
import static com.arb.gptbrowserclient.DiagnosticEvent.Operation.*;

/** Shared policy and closed diagnostic vocabulary; raw permission strings and origins never enter reports. */
final class BrowserPermissions {
    static boolean allowed(PermissionDelegate.ContentPermission p){
        return (p.permission==PermissionDelegate.PERMISSION_AUTOPLAY_INAUDIBLE||p.permission==PermissionDelegate.PERMISSION_PERSISTENT_STORAGE)
            &&BrowserPolicy.isServiceHost(p.uri)&&(p.thirdPartyOrigin==null||p.thirdPartyOrigin.isEmpty()||BrowserPolicy.isServiceHost(p.thirdPartyOrigin));
    }
    static DiagnosticEvent.Operation androidType(String value){
        if(value==null)return PERMISSION_OTHER;
        switch(value){
            case "android.permission.CAMERA":return PERMISSION_CAMERA;
            case "android.permission.RECORD_AUDIO":return PERMISSION_MICROPHONE;
            case "android.permission.ACCESS_FINE_LOCATION":case "android.permission.ACCESS_COARSE_LOCATION":return PERMISSION_LOCATION;
            case "android.permission.POST_NOTIFICATIONS":return PERMISSION_NOTIFICATIONS;
            case "android.permission.READ_EXTERNAL_STORAGE":case "android.permission.WRITE_EXTERNAL_STORAGE":
            case "android.permission.READ_MEDIA_IMAGES":case "android.permission.READ_MEDIA_VIDEO":case "android.permission.READ_MEDIA_AUDIO":return PERMISSION_STORAGE;
            default:return PERMISSION_OTHER;
        }
    }
    static DiagnosticEvent.Operation contentType(int permission){
        switch(permission){
            case PermissionDelegate.PERMISSION_GEOLOCATION:return PERMISSION_LOCATION;
            case PermissionDelegate.PERMISSION_DESKTOP_NOTIFICATION:return PERMISSION_NOTIFICATIONS;
            case PermissionDelegate.PERMISSION_PERSISTENT_STORAGE:case PermissionDelegate.PERMISSION_STORAGE_ACCESS:return PERMISSION_STORAGE;
            case PermissionDelegate.PERMISSION_AUTOPLAY_AUDIBLE:return PERMISSION_AUTOPLAY_AUDIBLE;
            case PermissionDelegate.PERMISSION_AUTOPLAY_INAUDIBLE:return PERMISSION_AUTOPLAY_INAUDIBLE;
            case PermissionDelegate.PERMISSION_MEDIA_KEY_SYSTEM_ACCESS:return PERMISSION_MEDIA_KEYS;
            case PermissionDelegate.PERMISSION_TRACKING:return PERMISSION_TRACKING;
            case PermissionDelegate.PERMISSION_XR:return PERMISSION_XR;
            case PermissionDelegate.PERMISSION_LOCAL_NETWORK_ACCESS:return PERMISSION_LOCAL_NETWORK;
            case PermissionDelegate.PERMISSION_LOCAL_DEVICE_ACCESS:return PERMISSION_LOCAL_DEVICE;
            default:return PERMISSION_OTHER;
        }
    }
    static void androidDenied(DiagnosticHistory h,String[] requested){
        h.note(PERMISSION_REQUESTED);h.note(PERMISSION_ANDROID);
        if(requested==null||requested.length==0)h.note(PERMISSION_OTHER);
        else for(int i=0;i<Math.min(4,requested.length);i++)h.note(androidType(requested[i]));
        h.record(DiagnosticEvent.Kind.PERMISSION_POLICY);
    }
    static void contentDenied(DiagnosticHistory h,int permission){
        h.note(PERMISSION_REQUESTED);h.note(PERMISSION_CONTENT);h.note(contentType(permission));h.record(DiagnosticEvent.Kind.PERMISSION_POLICY);
    }
    static void mediaDenied(DiagnosticHistory h,boolean video,boolean audio){
        h.note(PERMISSION_REQUESTED);h.note(PERMISSION_MEDIA);
        if(video)h.note(PERMISSION_CAMERA);if(audio)h.note(PERMISSION_MICROPHONE);if(!video&&!audio)h.note(PERMISSION_OTHER);
        h.record(DiagnosticEvent.Kind.PERMISSION_POLICY);
    }
    private BrowserPermissions(){}
}
