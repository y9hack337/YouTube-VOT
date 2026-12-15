package ru.vot;

import android.app.*;
import android.os.*;
import android.widget.*;
import android.view.*;
import android.graphics.*;

public class Demo extends Activity {
    protected void onCreate(Bundle b){
        super.onCreate(b);
        if(Main.app==null)Main.init(getApplication());
        Main.current=new java.lang.ref.WeakReference<>(this);
        FrameLayout root=new FrameLayout(this);
        root.setBackgroundColor(0xff101010);
        TextView t=new TextView(this); t.setText("VOT   /   Проверка плеера"); t.setTextSize(20);
        t.setGravity(Gravity.CENTER);t.setBackgroundColor(0xff333333);
        root.addView(t,-1,Overlay.dp(200));
        t.setId(getResources().getIdentifier("player_view","id",getPackageName()));
        t.setOnClickListener(v->Main.open(this,false));
        setContentView(root);
        Player.start=SystemClock.elapsedRealtime();
        if(getIntent().getBooleanExtra("locale_test",false)){
            UiLanguage.choose("en",false,()->{});
            if(!"Voice-over translation".equals(Main.label()))throw new AssertionError("English");
            try{
                UiLanguage.verified("fr","{}","00000000000000000000000000000000");
                throw new AssertionError("corrupt locale accepted");
            }catch(java.io.IOException expected){}catch(Exception e){throw new AssertionError(e);}
            UiLanguage.choose("fr",true,()->{
                String title=UiLanguage.t("Перевести видео","Translate video","translateVideo");
                if(title.equals("Translate video") || title.isEmpty() || !"fr".equals(UiLanguage.locale().getLanguage()))
                    throw new AssertionError("language download");
                UiLanguage.init();
                if(!title.equals(UiLanguage.t("Перевести видео","Translate video","translateVideo")))throw new AssertionError("cache");
                UiLanguage.choose("ru",false,()->{});
                if(!"Закадровый перевод".equals(Main.label()))throw new AssertionError("Russian");
                Main.log("DEMO English + French download + hash + cache + Russian restore PASS");
                Main.open(this,true);
            });
            return;
        }
        if(getIntent().getBooleanExtra("oauth_test",false)){
            Account.logout();
            try{new java.io.File(getFilesDir(),"simulate-login").createNewFile();}
            catch(Exception e){throw new AssertionError(e);}
            Main.ui.post(()->Account.login(this));
            checkLogin(0);
            return;
        }
        if(getIntent().getBooleanExtra("login",false)){
            String expected=OAuth.state();
            android.net.Uri uri=android.net.Uri.parse(OAuth.SITE+"/auth/callback#access_token=local-only-sample-123&expires_in=3600&state="+expected);
            if(OAuth.response(uri,expected)==null || OAuth.response(uri,OAuth.state())!=null ||
                OAuth.response(uri.buildUpon().authority("example.org").build(),expected)!=null ||
                OAuth.response(uri.buildUpon().path("/my/profile").build(),expected)!=null ||
                LoginActivity.allowed(android.net.Uri.parse("https://oauth.yandex.ru.example.org/authorize")) ||
                LoginActivity.allowed(android.net.Uri.parse("http://oauth.yandex.ru/authorize")))throw new AssertionError();
            Main.log("DEMO OAuth callback validation pass");
            Main.ui.post(()->Account.login(this));
            return;
        }
        if(getIntent().getBooleanExtra("host",false) || getIntent().getBooleanExtra("quick",false)){
            try{HostFixture.run(this);}
            catch(Exception e){throw new AssertionError(e);}
            if(getIntent().getBooleanExtra("quick",false))return;
        }
        if(getIntent().getBooleanExtra("run",false)){
            try{
                String sample="local-only-fixture-token";
                Account.store("access_token="+sample+"&expires_in=90");
                if(!Account.linked() || !sample.equals(Account.token()) || Main.str("account","").contains(sample))throw new AssertionError();
                Account.logout();
                if(Account.linked() || Account.token()!=null)throw new AssertionError();
                String json=Sub.youtubeLines("{events:[{tStartMs:500,dDurationMs:1000,segs:[{utf8:'Test'}]}]}");
                if(!json.contains("Test"))throw new AssertionError();
                Main.log("DEMO Keystore + JSON3 pass");
                if(!CaptionLanguages.matches("iw","he") || !CaptionLanguages.matches("zh-Hans","zh-CN")
                    || CaptionLanguages.matches("zh-Hans","zh-TW") || !CaptionLanguages.matches("zh-Hant","zh-TW")
                    || !CaptionLanguages.matches("en","en-US") || CaptionLanguages.matches("ru","en"))throw new AssertionError();
                for(String lang:CaptionLanguages.sorted().split(" "))if(Panel.name(lang).isEmpty())throw new AssertionError();
                Engine.waiting(65);
                if(!Engine.displayStatus().endsWith("1:05"))throw new AssertionError(Engine.displayStatus());
                Engine.stop();
                if(!Engine.displayStatus().isEmpty())throw new AssertionError();
                Main.log("DEMO caption locale variants + ETA cancellation pass");
            }catch(Exception e){throw new AssertionError(e);}
            if(getIntent().getBooleanExtra("lively",false)){
                if(Account.linked())throw new AssertionError("Account should be absent");
                Main.prefs.edit().putBoolean("useLivelyVoice",true).apply();
                Main.log("DEMO requested lively voices without an account");
            }
            Engine.newVideo();
            Engine.start(false);
            Engine.toggleSub();
            check(0);
        }
        Main.open(this,getIntent().getBooleanExtra("settings",false));
    }
    void checkLogin(int n){
        Main.ui.postDelayed(()->{
            if(isDestroyed())return;
            if(!Account.linked() && n<24){checkLogin(n+1);return;}
            try {
                if(!Account.linked() || !"vot-test-123456789".equals(Account.token()) || !Main.yes("useLivelyVoice"))
                    throw new AssertionError("Login result not stored");
                Account.logout();
                Main.log("DEMO cross-process OAuth return + encryption + live voice toggle + logout PASS");
            } catch(Exception e){throw new AssertionError(e);}
        },500);
    }
    void check(int n){
        Main.ui.postDelayed(()->{
            if(isDestroyed() || isFinishing())return;
            if(Engine.ready && Sub.available()){
                Main.log("DEMO selected voice: "+Engine.status);
                Main.log("DEMO audio + subs "+Sub.lines.size());
                for(String f:new String[]{"srt","vtt","json","ass"}){
                    String s=Sub.render(f,Sub.lines,Sub.json);
                    if(!s.contains(Sub.lines.get(0).text))throw new AssertionError(f);
                }
                Player.paused=true;
                Main.ui.postDelayed(()->{
                    if(Player.gain!=1)throw new AssertionError("restore");
                    Main.log("DEMO pause/restoration pass");
                    Player.start=SystemClock.elapsedRealtime()-4000;
                    Player.rate=1.5f;
                    Player.paused=false;
                    Main.ui.postDelayed(()->verifySound(),1800);
                },1000);
            }else if(n<50)check(n+1);else Main.log("DEMO timeout "+Engine.status+" "+Sub.info);
        },1000);
    }
    void verifySound(){
        if(isDestroyed() || isFinishing())return;
        try {
            java.lang.reflect.Field field=Engine.class.getDeclaredField("audio");
            field.setAccessible(true);
            android.media.MediaPlayer audio=(android.media.MediaPlayer)field.get(null);
            long delta=Math.abs(Player.position()-audio.getCurrentPosition());
            if(!audio.isPlaying() || delta>450 || Math.abs(audio.getPlaybackParams().getSpeed()-1.5f)>.01)
                throw new AssertionError("Playback drift "+delta);
            Main.log("DEMO seek + 1.5x pass, drift "+delta+" ms");
            Player.ad=true;
            Main.ui.postDelayed(()->{
                if(isDestroyed() || isFinishing())return;
                if(audio.isPlaying() || Player.gain!=1)throw new AssertionError("Ad");
                Player.ad=false;
                Player.rate=1;
                Player.start=SystemClock.elapsedRealtime()-3000;
                Main.log("DEMO ad pause + restoration pass");
                Main.ui.postDelayed(()->{
                    if(isDestroyed() || isFinishing())return;
                    if(!audio.isPlaying() || Math.abs(Player.position()-audio.getCurrentPosition())>450)
                        throw new AssertionError("Resume");
                    if(Player.gain>=1)throw new AssertionError("RMS gain");
                    Main.log("DEMO return from ad + gain pass");
                },1300);
            },600);
        }catch(Exception e){throw new AssertionError(e);}
    }
}
final class Player {
    static long start,durationMs=19000;
    static String title="Me at the zoo", videoId="jNQXAC9IVRw",language="en";
    static boolean live=false,paused=false,ad=false;
    static float rate=1;
    static float gain=1;
    static boolean ad(){return ad;}
    static String audioSource(String id){return null;}
    static String captionSource(String id,String lang){return null;}
    static boolean playing(){return !paused;}
    static long position(){return (long)((SystemClock.elapsedRealtime()-start)*rate)%19000;}
    static float speed(){return rate;}
    static void volume(float g){gain=g;}
}
