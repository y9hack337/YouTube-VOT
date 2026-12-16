package ru.vot;

import android.os.SystemClock;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.Future;
import org.json.*;
import static ru.vot.Main.*;
import static ru.vot.UiLanguage.t;

final class SponsorBlock {
    private static final String[] RU={"Спонсорские вставки","Самореклама","Просьбы подписаться","Заставки","Концовки",
        "Фрагменты из следующих сцен","Вставки без музыки в клипах","Отступления от темы","Завязка в начале видео"};
    private static final String[] EN={"Sponsors","Self-promotion","Interaction reminders","Intros","End cards",
        "Previews","Non-music sections","Tangents","Hooks"};
    private static final int[] modes=new int[SkipPlan.KEYS.length];
    private static String video;
    private static int generation;
    private static Future<?> request;
    private static SkipPlan plan;
    private static SkipPlan.Segment prompt,skipped;
    private static long undoUntil,returnTo,waitingUntil,target;
    private static boolean undo,failed;
    private static boolean showMarkers;
    static SkipPlan markers(){
        if(!showMarkers || plan==null || plan.segments.isEmpty() || Player.live || Player.ad()
                || !Objects.equals(video,Player.videoId))return null;
        return plan;
    }
    private static String label;
    static String category(int index){return t(RU[index],EN[index]);}
    static String key(int index){return "sb."+SkipPlan.KEYS[index];}
    static int mode(int index){return Math.max(0,Math.min(2,num(key(index),index==0?SkipPlan.AUTO:SkipPlan.OFF)));}
    static String action(){return label;}
    static boolean waiting(){return waitingUntil>SystemClock.elapsedRealtime() && Objects.equals(video,Player.videoId);}
    static boolean tracking(){return plan!=null && !plan.segments.isEmpty() && Player.playing();}
    static String summary(){
        if(!yes("sbEnabled"))return t("Выключено","Off");
        if(Player.live)return t("Недоступно в прямом эфире","Unavailable on live streams");
        if(video==null)return t("Включено","On");
        if(failed)return t("Не удалось загрузить разметку","Could not load segments");
        if(plan==null)return t("Загрузка разметки…","Loading segments…");
        int count=0;
        for(SkipPlan.Segment s:plan.segments)if(s.valid(Player.durationMs) && (showMarkers || modes[s.category]!=0))count++;
        return count==0?t("Нет выбранных вставок","No matching segments"):t("Вставок в видео · ","Segments in video · ")+count;
    }

    static SkipPlan fetch(String id)throws Exception{
        byte[] hash=MessageDigest.getInstance("SHA-256").digest(id.getBytes(StandardCharsets.UTF_8));
        String prefix=String.format(Locale.ROOT,"%02x%02x",hash[0]&255,hash[1]&255);
        String categories=URLEncoder.encode(new JSONArray(Arrays.asList(SkipPlan.KEYS)).toString(),"UTF-8");
        String url="https://sponsor.ajay.app/api/skipSegments/"+prefix+"?categories="+categories+"&actionType=skip";
        try{
            byte[] data=Vot.read(url,"GET",Collections.singletonMap("User-Agent","YouTube-VOT/1.5.0"),null,1024*1024);
            return parse(id,new String(data,StandardCharsets.UTF_8));
        }catch(IOException e){
            if(("HTTP 404 · sponsor.ajay.app").equals(e.getMessage()))return new SkipPlan();
            throw e;
        }
    }
    static SkipPlan parse(String id,String json)throws JSONException{
        JSONArray videos=new JSONArray(json);
        SkipPlan result=new SkipPlan();
        for(int i=0;i<videos.length();i++){
            JSONObject item=videos.optJSONObject(i);
            if(item==null || !id.equals(item.optString("videoID")))continue;
            JSONArray list=item.optJSONArray("segments");
            if(list==null)continue;
            for(int j=0;j<list.length();j++){
                JSONObject entry=list.optJSONObject(j);
                if(entry==null || !"skip".equals(entry.optString("actionType")))continue;
                JSONArray times=entry.optJSONArray("segment");
                if(times==null || times.length()!=2)continue;
                result.add(entry.optString("category"),times.optDouble(0),times.optDouble(1),entry.optDouble("videoDuration",0));
            }
            break;
        }
        result.sort();
        return result;
    }
    static void reset(){
        generation++;
        if(request!=null)request.cancel(true);
        request=null;video=null;plan=null;failed=false;
        prompt=skipped=null;undoUntil=waitingUntil=0;label=null;
        Timeline.refresh();
    }
    static void configureTimeline(){
        showMarkers=yes("sbTimeline");
        Timeline.refresh();
    }
    static void configure(){
        if(!yes("sbEnabled")){reset();return;}
        for(int i=0;i<modes.length;i++)modes[i]=mode(i);
        configureTimeline();
        prompt=null;label=null;undoUntil=0;
    }
    private static void load(String id){
        configure();
        video=id;
        int version=generation;
        request=pool.submit(()->{
            SkipPlan data=null;
            try{data=fetch(id);}catch(Exception e){if(!Thread.currentThread().isInterrupted())log("SponsorBlock: "+e.getClass().getSimpleName());}
            SkipPlan result=data;
            ui.post(()->{
                if(version!=generation || !id.equals(Player.videoId) || !yes("sbEnabled"))return;
                request=null;plan=result;failed=result==null;
                Timeline.refresh();
            });
        });
    }
    static void tick(){
        String id=Player.videoId;
        if(!yes("sbEnabled") || id==null || Player.live){if(video!=null)reset();return;}
        if(!id.equals(video)){
            if(video!=null)reset();
            if(Player.playing() && !Player.ad())load(id);
            return;
        }
        if(plan==null || Player.ad()){label=null;return;}
        long now=SystemClock.elapsedRealtime(),pos=Player.position();
        if(waitingUntil!=0){
            if(now<waitingUntil && Math.abs(pos-target)>650)return;
            waitingUntil=0;
        }
        if(skipped!=null && pos<skipped.start-400){skipped=null;undoUntil=0;}
        if(undoUntil>now && skipped!=null && pos>=skipped.end-650){
            if(!undo || label==null)label=t("Вернуть","Undo")+" · "+Engine.timerText((int)((skipped.end-returnTo+999)/1000));
            undo=true;return;
        }
        undoUntil=0;undo=false;
        if(skipped!=null && pos>=skipped.start && pos<skipped.end){label=null;return;}
        SkipPlan.Segment next=plan.at(pos,Player.durationMs,modes);
        if(next==null){prompt=null;label=null;return;}
        if(modes[next.category]==SkipPlan.AUTO && Player.playing()){
            skip(next,pos);
        }else if(modes[next.category]==SkipPlan.ASK){
            if(prompt==null || prompt.end!=next.end || label==null)
                label=t("Пропустить","Skip")+" · "+Engine.timerText((int)((next.end-next.start+999)/1000));
            prompt=next;
        }else label=null;
    }
    private static void skip(SkipPlan.Segment s,long pos){
        prompt=null;label=null;skipped=s;undo=false;
        if(!seek(Math.min(s.end,Player.durationMs-1)))return;
        returnTo=pos;
        undoUntil=SystemClock.elapsedRealtime()+6000;
    }
    private static boolean seek(long ms){
        if(!Player.seek(video,ms)){
            toast(t("Не удалось перемотать видео","Could not seek video"));
            return false;
        }
        target=ms;
        waitingUntil=SystemClock.elapsedRealtime()+1600;
        Engine.onSegmentSeek();
        return true;
    }
    static void click(){
        if(label==null || !Objects.equals(video,Player.videoId) || Player.ad() || Player.live || !yes("sbEnabled"))return;
        long pos=Player.position();
        if(undo && SystemClock.elapsedRealtime()<undoUntil){
            undoUntil=0;label=null;undo=false;
            seek(returnTo);
        }else if(prompt!=null && pos>=prompt.start && pos<prompt.end)skip(prompt,pos);
    }
}
