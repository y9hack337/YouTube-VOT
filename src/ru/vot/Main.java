package ru.vot;

import android.app.*;
import android.content.*;
import android.os.*;
import android.view.*;
import android.widget.Toast;
import java.lang.ref.WeakReference;
import java.util.concurrent.*;
import java.util.*;

public final class Main implements Application.ActivityLifecycleCallbacks {
    static Application app;
    static SharedPreferences prefs;
    static Handler ui;
    static final ExecutorService pool=Executors.newFixedThreadPool(3);
    static WeakReference<Activity> current=new WeakReference<>(null);
    static Activity activity(){return current.get();}
    static String str(String key,String def){return prefs.getString(key,def);}
    static boolean yes(String key){
        return prefs.getBoolean(key,Arrays.asList("enabledAutoVolume","enabledSmartDucking",
            "enabledDontTranslateLanguages","showVideoSlider","downloadWithName","subtitlesSmartLayout",
            "translateAPIErrors","translateProxyEnabledDefault","newAudioPlayer","quickButton","sbTimeline").contains(key));
    }
    static int num(String key,int def){return prefs.getInt(key,def);}
    static void log(String s){android.util.Log.i("VOT-YouTube",s);}
    static void toast(String s){ui.post(()->Toast.makeText(app,s,Toast.LENGTH_SHORT).show());}
    static void init(Application application) {
        app=application;
        ui=new Handler(Looper.getMainLooper());
        prefs=app.getSharedPreferences("ru.vot.settings.v1",Context.MODE_PRIVATE);
        UiLanguage.init();
        app.registerActivityLifecycleCallbacks(new Main());
        ui.post(Main::tick);
        log("VOT 1.5.0 initialized");
    }
    static void tick(){
        try {SponsorBlock.tick();Timeline.refresh();}catch(Throwable t){log("SponsorBlock: "+t.getClass().getSimpleName());}
        try {Engine.tick(); Overlay.tick();}catch(Throwable t){log("tick "+t.getClass().getSimpleName());}
        QuickButton.tick();
        ui.postDelayed(Main::tick,Engine.ready && Player.playing()?50:
            SponsorBlock.tracking()?90:Engine.active()||Overlay.visible()?160:650);
    }
    static String label(){
        String title=UiLanguage.t("Закадровый перевод","Voice-over translation");
        return Engine.active()?title+" · "+(Engine.ready?UiLanguage.t("Вкл.","On"):"…"):title;
    }
    static void open(Activity a,boolean settings) {
        if(a==null || a.isFinishing() || a.isDestroyed())return;
        ui.post(()->{try {new Panel(a,settings).show();}catch(Throwable e){log("open "+e);}});
    }
    static boolean shortcut(KeyEvent key){
        if(key.getAction()!=KeyEvent.ACTION_DOWN || key.getRepeatCount()!=0 || key.getDeviceId()<0
            || activity()==null || activity().getCurrentFocus() instanceof android.widget.EditText) return false;
        int code=key.getKeyCode();
        if(code!=0 && code==num("translationHotkey",0)){Engine.toggle();return true;}
        if(code!=0 && code==num("subtitlesHotkey",0)){Engine.toggleSub();return true;}
        return false;
    }
    public void onActivityResumed(Activity a){current=new WeakReference<>(a);}
    public void onActivityDestroyed(Activity a){if(activity()==a){current.clear();Overlay.detach();}}
    public void onActivityCreated(Activity a,Bundle b){}
    public void onActivityStarted(Activity a){}
    public void onActivityPaused(Activity a){}
    public void onActivityStopped(Activity a){}
    public void onActivitySaveInstanceState(Activity a,Bundle b){}
}
