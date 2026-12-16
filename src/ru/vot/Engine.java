package ru.vot;

import android.media.*;
import android.media.audiofx.LoudnessEnhancer;
import android.os.SystemClock;
import java.util.concurrent.*;
import java.util.*;
import java.io.*;
import java.net.*;
import org.json.*;
import static ru.vot.Main.*;

final class Engine {
    static String id, status="", audioUrl, lang;
    static boolean ready, captions, live, loginNeeded;
    private static long etaDeadline;
    private static volatile int generation;
    private static Future<?> job;
    private static MediaPlayer audio;
    private static Narration source;
    private static final Ducking duck=new Ducking();
    private static final PlaybackRate playbackRate=new PlaybackRate();
    private static LoudnessEnhancer boost;
    private static float speed, gain=1;
    private static long lastSeek, lastRateChange, changed;
    private static boolean attempted, manualMix;
    private static final Map<String,String> cache=new LinkedHashMap<String,String>() {
        protected boolean removeEldestEntry(Map.Entry<String,String> eldest){return size()>16;}
    };
    static boolean active(){return job!=null || audio!=null;}
    static void clearCache(){synchronized(cache){cache.clear();}}
    static String from(){
        String f=str("source","auto");
        if(f.equals("auto") && Player.language!=null && Arrays.asList(Panel.SOURCE).contains(Player.language))return Player.language;
        return f;
    }
    static String to(){return str("responseLanguage","ru");}
    static boolean sameLanguage(String source,String target){
        return CaptionLanguages.matches(target,"auto".equals(source)?Player.language:source);
    }
    static String noSpeechMessage(){
        return UiLanguage.t("В ролике не обнаружена речь для перевода","No speech detected in this video");
    }
    static boolean noSpeech(String error){
        String text=error.toLowerCase(Locale.ROOT).replace('_',' ').replaceAll("\\s+"," ").trim();
        return text.contains("нет речи") || text.contains("речь не обнаружена") ||
            text.contains("не обнаружено речи") || text.contains("не удалось обнаружить речь") ||
            text.contains("не нашли речи") || text.contains("отсутствует речь") ||
            text.equals("no speech") || text.contains("no speech detected") ||
            text.contains("no speech was detected") || text.contains("speech not detected") ||
            text.contains("no speech in") || text.contains("does not contain speech") ||
            text.contains("doesn't contain speech") || text.contains("contains no speech");
    }
    static boolean standardFallback(String error){
        String text=error.trim().toLowerCase(Locale.ROOT);
        return text.contains("обычная озвучка") ||
            text.startsWith("возникла ошибка при переводе, попробуйте позже");
    }
    static String sameLanguageMessage(String target){
        switch(target){
            case "ru":return UiLanguage.t("Видео уже на русском языке","This video is already in Russian");
            case "en":return UiLanguage.t("Видео уже на английском языке","This video is already in English");
            case "kk":return UiLanguage.t("Видео уже на казахском языке","This video is already in Kazakh");
            default:return UiLanguage.t("Язык видео совпадает с языком перевода","The video and translation languages match");
        }
    }
    static boolean blocked(String source){
        String list=str("dontTranslateLanguages",to());
        return yes("enabledDontTranslateLanguages") && Arrays.asList(list.split(",")).contains(source);
    }
    static void toggle(){if(active())stop();else start(false);}
    static void toggleSub(){
        captions=!captions;
        if(captions) Sub.load(Player.videoId,from(),true);
    }
    static void status(String message){
        etaDeadline=0;
        status=message;
        log("State: "+(ready?"ready":active()?"pending":"idle"));
    }
    static void waiting(int seconds){
        status(UiLanguage.t("Яндекс готовит перевод…","Preparing translation…","videoBeingTranslated"));
        if(seconds>0)etaDeadline=SystemClock.elapsedRealtime()+seconds*1000L;
    }
    static int remainingSeconds(){
        return etaDeadline==0?0:(int)Math.max(0L,(etaDeadline-SystemClock.elapsedRealtime()+999)/1000);
    }
    static String timerText(int seconds){
        if(seconds<=0)return "";
        int minutes=seconds/60;
        String prefix=minutes<60?Integer.toString(minutes):minutes/60+":"+(minutes%60<10?"0":"")+minutes%60;
        return prefix+":"+(seconds%60<10?"0":"")+seconds%60;
    }
    static String displayStatus(){
        if(etaDeadline==0)return status;
        int seconds=remainingSeconds();
        if(seconds<=0)return UiLanguage.t("Перевод задерживается…","Translation is taking longer than expected…","TranslationDelayed");
        return UiLanguage.t("Осталось около ","Time remaining · ")+timerText(seconds);
    }
    static void stop(){
        ++generation;
        if(job!=null)job.cancel(true);
        job=null;
        release();
        status="";
        etaDeadline=0;
        loginNeeded=false;
        audioUrl=null;
        manualMix=false;
    }
    private static void release(){
        ready=false;
        playbackRate.reset();
        if(source!=null){source.close();source=null;}
        duck.reset();
        if(boost!=null){try{boost.release();}catch(Exception ignored){} boost=null;}
        if(audio!=null){MediaPlayer old=audio; audio=null; old.release();}
        gain=1;
        Player.volume(1);
    }
    private static void post(int g,Runnable task){ui.post(()->{if(g==generation && Objects.equals(id,Player.videoId))task.run();});}
    private static void fail(int g,String message){
        post(g,()->{stop();status(message);toast(message);});
    }
    private static void requireLogin(int g,String account){
        post(g,()->{
            stop();
            if(account!=null && account.equals(str("account",""))){
                prefs.edit().remove("account").remove("expires").apply();
                clearCache();
            }
            if(Account.linked()){status(UiLanguage.t("Аккаунт изменился. Запустите перевод ещё раз","Account changed. Start translation again"));return;}
            loginNeeded=true;
            status(account==null?UiLanguage.t("Яндекс запрашивает вход","Yandex requires sign-in"):UiLanguage.t("Срок действия входа истёк. Войдите снова","Sign-in expired. Sign in again"));
            toast(status);
        });
    }
    static String host(){
        int proxy=num("translateProxyEnabled",0);
        if(proxy==0 && yes("translateProxyEnabledDefault") && Arrays.asList("UA","LT","LV").contains(Locale.getDefault().getCountry()))proxy=2;
        return proxy==1?Vot.WORKER:proxy==2?str("proxyWorkerHost","vot-worker.eu.cc"):Vot.DIRECT;
    }
    static void newVideo(){
        stop();
        Sub.reset();
        id=Player.videoId;
        lang=from();
        attempted=false;
        captions=false;
        changed=SystemClock.elapsedRealtime();
    }
    static void start(boolean automatic){
        if(!Objects.equals(id,Player.videoId))newVideo();
        if(id==null){toast(UiLanguage.t("Сначала запустите видео","Play a video first"));return;}
        stop();
        attempted=true;
        live=Player.live;
        String video=id, source=from(), target=to(), title=Player.title;
        if("auto".equals(source) && "zxx".equals(Player.language)){
            log("No speech: audio language zxx");
            status(noSpeechMessage());
            if(!automatic)toast(status);
            return;
        }
        // Check before scheduling a request, even if language exclusions are disabled.
        if(sameLanguage(source,target)){
            if(!automatic)toast(sameLanguageMessage(target));
            return;
        }
        int duration=(int)(Player.durationMs/1000), g=generation;
        boolean stream=live;
        status(UiLanguage.t("Подключение к Яндексу…","Connecting to Yandex…"));
        job=pool.submit(()->{
            try {
                String src=source;
                if(src.equals("auto") && title!=null && !title.isEmpty() && yes("detectByTitle"))src=detect(title);
                if(sameLanguage(src,target)){
                    post(g,()->{stop();if(!automatic)toast(sameLanguageMessage(target));});
                    return;
                }
                if(!Arrays.asList(Panel.SOURCE).contains(src))src="auto";
                if(automatic && blocked(src)){post(g,Engine::stop);return;}
                boolean lively=!stream && yes("useLivelyVoice") && target.equals("ru");
                if(lively && src.equals("auto")) src="en";
                String account=lively && Account.linked()?str("account",""):null;
                String token=lively?Account.token():null;
                Vot api=new Vot(token!=null?Vot.DIRECT:host());
                final String requestLang=src;
                post(g,()->lang=requestLang);
                if(stream){stream(api,g,video,src,target);return;}
                boolean fallback=false,requested=false;
                int errors=0;
                for(int attempt=0;g==generation && attempt<180;attempt++){
                    String lookup=video+":"+src+":"+target+":"+lively;
                    String cached;
                    synchronized(cache){cached=cache.get(lookup);}
                    if(cached!=null){
                        final boolean voice=lively;
                        final boolean cachedFallback=fallback;
                        post(g,()->prepare(g,cached,voice,lookup,cachedFallback));
                        return;
                    }
                    Proto p;
                    try {
                        p=api.video(video,duration,title,src,target,lively,token);
                        errors=0;
                    } catch(IOException e){
                        if(lively && (e.getMessage()!=null && e.getMessage().matches("HTTP 40[13].*"))){
                            lively=false;fallback=true;continue;
                        }
                        if(++errors>2)throw e;
                        Thread.sleep(errors*2500L);continue;
                    }
                    int state=p.number(4);
                    if(state==7){
                        if(lively)requireLogin(g,account);
                        else fail(g,UiLanguage.t("Яндекс запрашивает авторизацию","Yandex requires authorization"));
                        return;
                    }
                    if(state==0){
                        String error=p.text(9);
                        if(noSpeech(error)){
                            log("No speech: translation service");
                            fail(g,noSpeechMessage());return;
                        }
                        if(lively && standardFallback(error)){
                            log("Live voices failed, trying standard voices");
                            lively=false;fallback=true;requested=false;continue;
                        }
                    }
                    if(state==1 || state==5){
                        String url=p.text(1);
                        if(!url.startsWith("https://"))throw new IOException(UiLanguage.t("Яндекс не вернул аудио","Yandex did not return audio"));
                        final boolean voice=p.number(10)==1;
                        final boolean useFallback=fallback || (lively && !voice);
                        if(state==1 && voice==lively)synchronized(cache){cache.put(lookup,url);}
                        post(g,()->prepare(g,url,voice,lookup,useFallback));
                        if(state==1)return;
                        Thread.sleep(15000);continue;
                    }
                    if(state==6 && !requested){
                        requested=true;
                        boolean uploaded=false;
                        if(yes("useAudioDownload") && api.host.equals(Vot.DIRECT)){
                            String url=Player.audioSource(video);
                            if(url!=null && generation==g){
                                post(g,()->status(UiLanguage.t("Отправка звука в Яндекс…","Sending audio to Yandex…")));
                                try{api.upload(video,p.text(7),url);uploaded=true;}
                                catch(IOException e){log("Audio source unavailable");}
                            }
                        }
                        if(generation!=g)return;
                        if(!uploaded)api.serverAudio(video,p.text(7));
                        continue;
                    }
                    if(state!=2 && state!=3 && state!=6){
                        String error=p.text(9);
                        log("Translation failed: state="+state+" lively="+lively+" retry="+p.number(12));
                        fail(g,error.isEmpty()?UiLanguage.t("Яндекс не смог перевести это видео","Yandex could not translate this video"):translateError(error));return;
                    }
                    int eta=p.number(5);
                    post(g,()->waiting(eta));
                    Thread.sleep(1000L*(attempt==0 && eta>0?(eta>180?120:eta):30));
                }
                fail(g,UiLanguage.t("Время ожидания истекло","Translation timed out"));
            } catch(InterruptedException ignored) {Thread.currentThread().interrupt();}
              catch(Exception e){fail(g,describe(e));}
        });
    }
    static String describe(Exception e){
        if(e instanceof UnknownHostException || e instanceof SocketTimeoutException)return UiLanguage.t("Нет соединения с сервисом перевода","Translation service unavailable");
        String message=e.getMessage();
        if(message!=null && message.startsWith("HTTP "))return message;
        return UiLanguage.t("Не удалось получить перевод · ","Translation failed · ")+e.getClass().getSimpleName();
    }
    static String detect(String title){
        String service=str("detectService","yandexbrowser");
        try {
            String result;
            if(service.equals("rust-server")) result=new String(Vot.read(Account.SITE+"/detect","POST",Collections.emptyMap(),
                title.getBytes("UTF-8"),1024),"UTF-8").trim();
            else result=new JSONObject(Vot.get("https://translate-backend.transly.eu.cc/v2/detect?text="+URLEncoder.encode(title,"UTF-8")+"&service="+service)).getString("lang");
            if(Arrays.asList(Panel.SOURCE).contains(result) || Arrays.asList(Panel.TARGET).contains(result))return result;
        }catch(Exception ignored){}
        return "auto";
    }
    static String translateError(String msg){
        if(!yes("translateAPIErrors") || msg.length()>400 || msg.contains("://"))return msg;
        try {
            return new JSONObject(Vot.get("https://translate-backend.transly.eu.cc/v2/translate?lang="+UiLanguage.locale().getLanguage()+"&service="+
                str("translationService","yandexbrowser")+"&text="+URLEncoder.encode(msg,"UTF-8"))).getJSONArray("translations").getString(0);
        } catch(Exception e){return msg;}
    }
    static void stream(Vot api,int g,String video,String src,String target)throws Exception{
        for(int n=0;n<60 && generation==g;n++){
            Proto p=api.stream(video,src,target);
            if(p.number(1)==20){
                String link=p.list(2).get(0).text(1);
                if(!link.startsWith("https://"))throw new IOException();
                String proxy=str("m3u8ProxyHost","");
                String url=proxy.isEmpty()?link:"https://"+proxy+"?url="+URLEncoder.encode(link,"UTF-8");
                post(g,()->prepare(g,url,false,"",false));
                while(generation==g){Thread.sleep(15000);api.ping(p.number(3));}
                return;
            }
            post(g,()->status(UiLanguage.t("Подготовка перевода эфира…","Preparing stream translation…"))); Thread.sleep(10000);
        }
        fail(g,UiLanguage.t("Не удалось подключиться к эфиру","Unable to connect to stream"));
    }
    static void prepare(int g,String url,boolean voice,String lookup,boolean fallback){
        if(url.equals(audioUrl))return;
        release();
        audioUrl=url;
        status(UiLanguage.t("Загрузка звука…","Loading audio…"));
        if(!live && yes("newAudioPlayer")){
            pool.submit(()->{
                try{
                    Narration track=new Narration(url);
                    ui.post(()->{
                        if(g!=generation || !url.equals(audioUrl) || !Objects.equals(id,Player.videoId)){track.close();return;}
                        begin(g,url,voice,lookup,fallback,track);
                    });
                }catch(Exception e){
                    post(g,()->{if(url.equals(audioUrl))begin(g,url,voice,lookup,fallback,null);});
                }
            });
        }else begin(g,url,voice,lookup,fallback,null);
    }
    static void begin(int g,String url,boolean voice,String lookup,boolean fallback,Narration track){
        source=track;
        try {
            MediaPlayer m=audio=new MediaPlayer();
            m.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
            m.setOnErrorListener((mp,what,extra)->{
                if(audio!=mp)return true;
                if(track!=null){
                    release();begin(g,url,voice,lookup,fallback,null);
                    return true;
                }
                synchronized(cache){cache.remove(lookup);}
                if(audio==mp)fail(g,UiLanguage.t("Не удалось воспроизвести дорожку · ","Unable to play audio · ")+extra);
                return true;
            });
            m.setOnPreparedListener(mp->{
                if(audio!=mp)return;
                ready=true;
                lastSeek=lastRateChange=0;speed=1;
                status(voice?UiLanguage.t("Живые голоса","Live voices","VOTLiveVoicesTitle"):fallback?UiLanguage.t("Живые голоса недоступны · Обычные голоса","Live voices unavailable · Standard voices"):UiLanguage.t("Обычные голоса","Standard voices","VOTStandardVoicesTitle"));
                if(yes("sendNotifyOnComplete") || fallback)toast(UiLanguage.t("Перевод готов · ","Translation ready · ")+status);
                if(!live && (captions || track==null && yes("enabledSmartDucking")))Sub.load(id,lang,captions);
                if(track!=null && yes("enabledSmartDucking"))track.level(Player.position());
                mix();
                log("Audio prepared");
            });
            if(track!=null)m.setDataSource(track.reader());else m.setDataSource(url);
            m.prepareAsync();
        }catch(Exception e){
            if(track!=null){release();begin(g,url,voice,lookup,fallback,null);}
            else fail(g,UiLanguage.t("Ошибка запуска звука","Unable to start audio"));
        }
    }
    static void mix(){
        if(!ready)return;
        try {
            int volume=num("defaultVolume",100);
            float level=Math.min(100,volume)/100f;
            audio.setVolume(level,level);
            if(volume>100 && yes("audioBooster")){
                if(boost==null)boost=new LoudnessEnhancer(audio.getAudioSessionId());
                boost.setTargetGain((int)(2000*Math.log10(volume/100.0)));boost.setEnabled(true);
            }else if(boost!=null)boost.setEnabled(false);
        }catch(Exception ignored){}
    }
    static void changeVolume(String key,int value){
        boolean original=key.equals("autoVolume");
        String other=original?"defaultVolume":"autoVolume";
        int delta=value-num(key,original?15:100);
        android.content.SharedPreferences.Editor edit=prefs.edit().putInt(key,value);
        if(yes("syncVolume"))edit.putInt(other,Math.max(0,Math.min(100,num(other,original?100:15)+delta)));
        edit.apply();
        if(original || yes("syncVolume"))manualMix=true;
        mix();
    }
    static void onSegmentSeek(){
        lastSeek=lastRateChange=0;
        playbackRate.reset();
    }
    static void tick(){
        if(!Objects.equals(Player.videoId,id))newVideo();
        if(id==null)return;
        long now=SystemClock.elapsedRealtime();
        if(!attempted && Player.playing() && now-changed>1100){
            attempted=true;
            if(yes("autoSubtitles") && !captions)toggleSub();
            if(yes("autoTranslate") && !blocked(from()))start(true);
        }
        if(!ready)return;
        try {
            boolean play=Player.playing() && !Player.ad() && !SponsorBlock.waiting();
            long videoPos=Player.position();
            long pos=videoPos+num("offset",0);
            if(!live && (pos<0 || (audio.getDuration()>0 && pos>=audio.getDuration())))play=false;
            if(!play){
                playbackRate.reset();
                if(audio.isPlaying())audio.pause();
                duck.reset();
                if(gain!=1){Player.volume(1);gain=1;}
                return;
            }
            float rate=live?1:playbackRate.update(now,videoPos,Player.speed());
            if(rate!=speed){
                audio.setPlaybackParams(new PlaybackParams().setSpeed(rate).setPitch(1));
                speed=rate;
                lastRateChange=now;
                log("Narration speed "+rate+"x");
            }
            // MediaPlayer's audio clock takes a few buffers to reflect a speed change.
            if(!live && Math.abs(audio.getCurrentPosition()-pos)>(now-lastRateChange<600?800:350) && now-lastSeek>700){
                audio.seekTo(Math.max(0,pos),MediaPlayer.SEEK_CLOSEST);
                lastSeek=now;
            }
            if(!audio.isPlaying())audio.start();
            float target=manualMix || yes("enabledAutoVolume")?num("autoVolume",15)/100f:1;
            if(!manualMix && yes("enabledAutoVolume") && yes("enabledSmartDucking")){
                float rms=source==null?Float.NaN:source.level(pos);
                if(!Float.isFinite(rms) && Sub.available())rms=Sub.speech(pos)?.1f:0;
                gain=duck.step(now,rms,target,num("defaultVolume",100)>0);
            }else{duck.reset();gain=target;}
            Player.volume(gain);
        }catch(Exception e){stop();status(UiLanguage.t("Сбой синхронизации звука","Audio sync failed"));toast(status);}
    }
}
