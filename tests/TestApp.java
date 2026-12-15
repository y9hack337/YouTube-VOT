package ru.vot;

import android.app.*;
import android.net.Uri;
import android.os.*;
import java.io.*;
import java.lang.reflect.*;

/** Emulates the last redirect with an inert token. Compiled only in the demo app. */
public class TestApp extends Application implements Application.ActivityLifecycleCallbacks {
    @Override public void onCreate(){super.onCreate();registerActivityLifecycleCallbacks(this);}
    public void onActivityResumed(Activity a){
        if(!(a instanceof LoginActivity))return;
        File marker=new File(getFilesDir(),"simulate-login");
        if(!marker.delete())return;
        try{
            Field state=LoginActivity.class.getDeclaredField("state");state.setAccessible(true);
            String nonce=(String)state.get(a);
            if(nonce==null || nonce.length()!=43)throw new AssertionError();
            Method method=LoginActivity.class.getDeclaredMethod("route",Uri.class);method.setAccessible(true);
            Uri callback=Uri.parse(OAuth.SITE+"/auth/callback#access_token=vot-test-123456789&token_type=bearer&expires_in=900&state="+nonce);
            if(!(Boolean)method.invoke(a,callback) || !a.isFinishing())throw new AssertionError();
        }catch(Exception e){throw new AssertionError(e);}
    }
    public void onActivityPaused(Activity a){}
    public void onActivityCreated(Activity a,Bundle b){}
    public void onActivityStarted(Activity a){}
    public void onActivityStopped(Activity a){}
    public void onActivitySaveInstanceState(Activity a,Bundle b){}
    public void onActivityDestroyed(Activity a){}
}
