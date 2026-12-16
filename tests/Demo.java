package ru.vot;

import android.app.*;
import android.os.*;
import android.widget.*;
import android.view.*;
import android.graphics.*;
import java.lang.reflect.Field;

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
        if(getIntent().getBooleanExtra("timeline_test",false)){
            testTimeline();
            return;
        }
        if(getIntent().getBooleanExtra("sponsor_sync",false)){
            Main.prefs.edit().putBoolean("sbEnabled",false).putString("source","en").putString("responseLanguage","ru")
                .putBoolean("useLivelyVoice",false).putBoolean("enabledSmartDucking",true).apply();
            Engine.start(false);
            waitForSegment(0);
            return;
        }
        if(getIntent().getBooleanExtra("sponsor_test",false)){
            try{
                SkipPlan plan=SponsorBlock.parse("correct","[{videoID:'wrong',segments:[{category:'sponsor',actionType:'skip',segment:[1,9]}]},"+
                    "{videoID:'correct',segments:[{category:'sponsor',actionType:'mute',segment:[1,9]},"+
                    "{category:'sponsor',actionType:'skip',segment:[2,4.125]}]}]");
                if(plan.segments.size()!=1 || plan.segments.get(0).end!=4125)throw new AssertionError("Invalid segment filter");
            }catch(Exception e){throw new AssertionError(e);}
            Player.videoId="aQp-iM0bCs4";Player.durationMs=361000;Player.ad=true;
            Main.prefs.edit().putBoolean("sbEnabled",true).putInt("sb.sponsor",SkipPlan.AUTO).apply();
            SponsorBlock.tick();
            if(SponsorBlock.action()!=null || Player.seeks!=0)throw new AssertionError("Ad");
            Player.ad=false;
            checkSponsor(0);
            return;
        }
        if(getIntent().getBooleanExtra("hold_test",false)){
            Main.prefs.edit().putString("source","en").putString("responseLanguage","ru")
                .putBoolean("useLivelyVoice",false).putBoolean("enabledSmartDucking",false).apply();
            Engine.start(false);
            waitForHold(0);
            return;
        }
        if(getIntent().getBooleanExtra("speech_test",false)){
            String generic="Возникла ошибка при переводе, попробуйте позже";
            if(Engine.noSpeech(generic) || !Engine.standardFallback(generic) ||
                Engine.noSpeech("Живые голоса недоступны") || Engine.noSpeech("Нет аудиодорожки") ||
                Engine.noSpeech("Не удалось определить язык речи") ||
                !Engine.noSpeech("Не удалось перевести видео — похоже, в нём нет речи") ||
                !Engine.noSpeech("NO_SPEECH_DETECTED"))
                throw new AssertionError("Speech error classification");
            Main.prefs.edit().putString("source","auto").putString("responseLanguage","ru")
                .putBoolean("useLivelyVoice",false).putBoolean("autoTranslate",false).apply();
            Player.language="zxx";
            Engine.start(true);
            if(Engine.active() || !Engine.noSpeechMessage().equals(Engine.status))
                throw new AssertionError("zxx");
            Player.language="en";
            Player.videoId="YE7VzlLtp-4";
            Player.title="Big Buck Bunny";
            Player.durationMs=596000;
            Main.log("DEMO no speech + generic error + zxx PASS");
            Main.ui.post(()->{Main.open(this,false);Engine.toggle();});
            return;
        }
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
    void testTimeline(){
        Player.durationMs=100000;
        Player.paused=true;
        SkipPlan plan=new SkipPlan();
        for(int i=0;i<SkipPlan.KEYS.length;i++)plan.add(SkipPlan.KEYS[i],10*i+1,10*i+8,100);
        plan.add("sponsor",91,91.3,100);
        plan.add("intro",94,98,300);
        plan.sort();
        for(int width:new int[]{300,900}){
            Bitmap bitmap=Bitmap.createBitmap(width+24,40,Bitmap.Config.ARGB_8888);
            Canvas canvas=new Canvas(bitmap);
            canvas.drawColor(Color.RED);
            Rect bounds=new Rect(12,17,12+width,23);
            int thumb=12+width*55/100;
            Timeline.paintSegments(canvas,bounds,thumb,1,Player.durationMs,plan);
            for(int i=0;i<SkipPlan.KEYS.length;i++){
                if(bitmap.getPixel(12+width*(10*i+3)/100,20)!=Timeline.COLORS[i])
                    throw new AssertionError("Wrong color for "+SkipPlan.KEYS[i]);
            }
            if(bitmap.getPixel(thumb,20)!=Color.RED || bitmap.getPixel(12+width*96/100,20)!=Color.RED
                || bitmap.getPixel(12+width*91/100,20)==Color.RED || bitmap.getPixel(12+width*3/100,16)!=Color.RED
                || !canvas.getClipBounds().equals(new Rect(0,0,width+24,40)))throw new AssertionError("Timeline clipping");
            bitmap.recycle();
        }
        try{
            Field video=SponsorBlock.class.getDeclaredField("video");video.setAccessible(true);
            Field data=SponsorBlock.class.getDeclaredField("plan");data.setAccessible(true);
            video.set(null,Player.videoId);data.set(null,plan);
        }catch(Exception e){throw new AssertionError(e);}
        Main.prefs.edit().putBoolean("sbEnabled",true).remove("sbTimeline").putInt("sb.sponsor",SkipPlan.AUTO).apply();
        SponsorBlock.configure();
        if(SponsorBlock.markers()!=plan)throw new AssertionError("Missing timeline");
        Player.ad=true;
        if(SponsorBlock.markers()!=null)throw new AssertionError("Ad");
        Player.ad=false;Player.live=true;
        if(SponsorBlock.markers()!=null)throw new AssertionError("Live");
        Player.live=false;
        String old=Player.videoId;Player.videoId="other";
        if(SponsorBlock.markers()!=null)throw new AssertionError("Stale timeline");
        Player.videoId=old;
        Panel panel=new Panel(this,true);panel.show();panel.go(9);
        Player.start=SystemClock.elapsedRealtime()-3000;
        Player.paused=false;
        SponsorBlock.tick();SponsorBlock.tick();
        if(Player.seeks!=1 || SponsorBlock.action()==null)throw new AssertionError("Skip before toggle");
        panel.body.getChildAt(1).performClick();
        if(SponsorBlock.markers()!=null || !Main.yes("sbEnabled"))throw new AssertionError("Hide timeline");
        SponsorBlock.click();
        if(Player.seeks!=2 || Player.position()>4000)throw new AssertionError("Undo after toggle");
        Player.paused=true;
        panel.body.getChildAt(1).performClick();
        if(SponsorBlock.markers()!=plan)throw new AssertionError("Restore timeline");
        Main.log("DEMO timeline 300/900, colors, thumb, duration, ad/live, switch + undo PASS");
    }
    void waitForSegment(int n){
        Main.ui.postDelayed(()->{
            if(isDestroyed())return;
            if(!Engine.ready){
                if(n>=60)throw new AssertionError("No audio "+Engine.status);
                waitForSegment(n+1);return;
            }
            try{
                Field video=SponsorBlock.class.getDeclaredField("video");video.setAccessible(true);
                Field data=SponsorBlock.class.getDeclaredField("plan");data.setAccessible(true);
                SkipPlan plan=new SkipPlan();plan.add("sponsor",0,10,19);
                video.set(null,Player.videoId);data.set(null,plan);
                Main.prefs.edit().putBoolean("sbEnabled",true).putInt("sb.sponsor",SkipPlan.AUTO).apply();
                SponsorBlock.configure();
                Main.ui.postDelayed(()->checkSegmentSync(false),1300);
            }catch(Exception e){throw new AssertionError(e);}
        },250);
    }
    void checkSegmentSync(boolean back){
        try{
            Field field=Engine.class.getDeclaredField("audio");field.setAccessible(true);
            android.media.MediaPlayer audio=(android.media.MediaPlayer)field.get(null);
            long drift=Math.abs(audio.getCurrentPosition()-Player.position());
            if(!audio.isPlaying() || Player.seeks!=(back?2:1) || drift>350)throw new AssertionError("Drift "+drift);
            Main.log("DEMO "+(back?"undo":"skip")+" narration sync "+drift+" ms PASS");
            if(!back){
                Overlay.segment.performClick();
                Main.ui.postDelayed(()->checkSegmentSync(true),1200);
            }else{
                Main.prefs.edit().putBoolean("sbEnabled",false).apply();
                Engine.stop();
            }
        }catch(Exception e){throw new AssertionError(e);}
    }
    void checkSponsor(int n){
        Main.ui.postDelayed(()->{
            if(isDestroyed())return;
            if(SponsorBlock.action()==null || Overlay.segment==null){
                if(n>=60)throw new AssertionError("Missing undo: "+SponsorBlock.summary());
                checkSponsor(n+1);return;
            }
            if(Player.seeks!=1 || Player.position()<30000)throw new AssertionError("Automatic skip");
            Main.log("DEMO SponsorBlock real lookup + automatic skip PASS");
            Main.ui.postDelayed(()->{
                if(!Overlay.segment.performClick() || Player.seeks!=2 || Player.position()>25000)throw new AssertionError("Undo");
                Main.ui.postDelayed(()->{
                    if(Player.seeks!=2)throw new AssertionError("Loop");
                    Main.log("DEMO SponsorBlock undo + replay PASS");
                    SponsorBlock.reset();
                    Main.prefs.edit().putInt("sb.sponsor",SkipPlan.ASK).apply();
                    checkManual(0);
                },850);
            },1400);
        },250);
    }
    void checkManual(int n){
        Main.ui.postDelayed(()->{
            if(isDestroyed())return;
            if(SponsorBlock.action()==null || Overlay.segment==null){
                if(n>=60)throw new AssertionError("Missing manual button");
                checkManual(n+1);return;
            }
            if(Player.seeks!=2 || !Overlay.segment.performClick() || Player.seeks!=3 || Player.position()<30000)
                throw new AssertionError("Manual skip");
            Main.prefs.edit().putBoolean("sbEnabled",false).remove("sb.sponsor").apply();
            SponsorBlock.configure();
            if(SponsorBlock.action()!=null)throw new AssertionError("Disable");
            Main.log("DEMO SponsorBlock manual skip + disable PASS");
            Panel panel=new Panel(this,true);panel.show();panel.go(9);
            panel.body.getChildAt(0).performClick();
        },250);
    }
    void waitForHold(int n){
        Main.ui.postDelayed(()->{
            if(isDestroyed())return;
            if(!Engine.ready){
                if(n>=60)throw new AssertionError("No audio "+Engine.status);
                waitForHold(n+1);return;
            }
            Main.ui.postDelayed(()->checkHold(true),1200);
        },250);
    }
    void checkHold(boolean down){
        try{
            java.lang.reflect.Field field=Engine.class.getDeclaredField("audio");
            field.setAccessible(true);
            android.media.MediaPlayer audio=(android.media.MediaPlayer)field.get(null);
            java.lang.reflect.Field seeks=Engine.class.getDeclaredField("lastSeek");
            seeks.setAccessible(true);
            long before=seeks.getLong(null);
            long position=Player.position();
            // Advance the video clock without changing the speed reported by the host.
            Player.clockRate=down?2:1;
            Player.start=SystemClock.elapsedRealtime()-Math.round(position/Player.clockRate);
            Main.ui.postDelayed(()->{
                if(isDestroyed())return;
                long drift=Math.abs(audio.getCurrentPosition()-Player.position());
                float rate=audio.getPlaybackParams().getSpeed();
                try{
                    if(!audio.isPlaying() || rate!=Player.clockRate || drift>350 || before!=seeks.getLong(null))
                        throw new AssertionError("rate="+rate+" drift="+drift+" seek="+(before!=seeks.getLong(null)));
                }catch(IllegalAccessException e){throw new AssertionError(e);}
                Main.log("DEMO hold "+rate+"x drift="+drift+" ms, no seeks PASS");
                if(down)checkHold(false);else Engine.stop();
            },down?2700:1400);
        }catch(Exception e){throw new AssertionError(e);}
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
    static int seeks;
    static long start,durationMs=19000;
    static String title="Me at the zoo", videoId="jNQXAC9IVRw",language="en";
    static boolean live=false,paused=false,ad=false;
    static float rate=1,clockRate;
    static float gain=1;
    static boolean ad(){return ad;}
    static String audioSource(String id){return null;}
    static String captionSource(String id,String lang){return null;}
    static boolean playing(){return !paused;}
    static long position(){return (long)((SystemClock.elapsedRealtime()-start)*(clockRate>0?clockRate:rate))%durationMs;}
    static float speed(){return rate;}
    static boolean seek(String id,long ms){
        if(!id.equals(videoId) || live || ad || ms<0 || ms>=durationMs)return false;
        seeks++;
        start=SystemClock.elapsedRealtime()-Math.round(ms/(clockRate>0?clockRate:rate));
        return true;
    }
    static void volume(float g){gain=g;}
}
