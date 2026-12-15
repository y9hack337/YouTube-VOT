package ru.vot;

import android.app.DownloadManager;
import android.content.*;
import android.net.Uri;
import android.os.Environment;
import android.provider.MediaStore;
import android.text.*;
import android.text.style.*;
import java.util.*;
import java.io.*;
import java.util.concurrent.*;
import org.json.*;
import static ru.vot.Main.*;

final class Sub {
    static final class Line {
        final long start,end;
        final String text;
        final JSONArray tokens;
        Line(JSONObject o){
            start=o.optLong("startMs");
            end=start+o.optLong("durationMs");
            text=o.optString("text");
            tokens=o.optJSONArray("tokens");
        }
    }
    static String json, selection="", info="";
    static List<Line> lines=Collections.emptyList();
    private static Future<?> request;
    private static int version;
    static boolean available(){return !lines.isEmpty();}
    static void reset(){
        version++;
        if(request!=null)request.cancel(true);
        lines=Collections.emptyList(); selection=""; info=""; json=null; request=null;
    }
    static void load(String video,String from,boolean visible){
        if(video==null){if(visible)toast(UiLanguage.t("Сначала запустите видео","Play a video first"));return;}
        String to=str("responseLanguageSubtitles","auto");
        String target=to.equals("auto")?Engine.to():to;
        String key=video+":"+from+":"+target;
        if(key.equals(selection) && (available() || request!=null))return;
        reset();
        selection=key;
        info=UiLanguage.t("Загрузка…","Loading…");
        int serial=version;
        request=pool.submit(()->{
            try {
                Vot api=new Vot(Engine.host());
                String url="";
                try { for(int n=0;n<6;n++){
                    Proto res=api.subtitles(video,from);
                    for(Proto item:res.list(2)){
                        if(target.equals("original") && (CaptionLanguages.matches(from,item.text(1)) || from.equals("auto")) && !item.text(2).isEmpty()){url=item.text(2);break;}
                        if(CaptionLanguages.matches(target,item.text(4)) && !item.text(5).isEmpty()){url=item.text(5);break;}
                        if(CaptionLanguages.matches(target,item.text(1)) && !item.text(2).isEmpty())url=item.text(2);
                    }
                    if(!url.isEmpty() || res.number(1)==0)break;
                    Thread.sleep(5000);
                }} catch(IOException unavailable){url="";}
                if(Thread.currentThread().isInterrupted())return;
                String payload=url.isEmpty()?youtube(video,target.equals("original")?from:target):Vot.get(url);
                JSONArray array=new JSONObject(payload).getJSONArray("subtitles");
                List<Line> result=new ArrayList<>();
                for(int i=0;i<array.length();i++)result.add(new Line(array.getJSONObject(i)));
                if(result.isEmpty())throw new IOException();
                result.sort(Comparator.comparingLong(l->l.start));
                ui.post(()->{if(version==serial){lines=result;json=payload;info=UiLanguage.t("Доступны","Available");request=null;log("Captions ready");}});
            } catch(Exception e){
                ui.post(()->{if(version==serial){request=null;info=UiLanguage.t("Нет субтитров для этого языка","No subtitles available for this language");if(Engine.captions)toast(info);}});
            }
        });
    }
    static String youtube(String id,String language)throws Exception{
        String source=Player.captionSource(id,language);
        if(source==null)throw new IOException();
        Uri uri=Uri.parse(source);
        String host=uri.getHost();
        if(host==null || !(host.equals("youtube.com") || host.endsWith(".youtube.com")) ||
            !"/api/timedtext".equals(uri.getPath()))throw new IOException();
        String url=source.replaceAll("([?&])fmt=[^&]*","$1fmt=json3");
        if(uri.getQueryParameter("fmt")==null)url=uri.buildUpon().appendQueryParameter("fmt","json3").build().toString();
        return youtubeLines(Vot.get(url));
    }
    static String youtubeLines(String raw)throws JSONException{
        JSONArray events=new JSONObject(raw).getJSONArray("events"),out=new JSONArray();
        for(int i=0;i<events.length();i++){
            JSONObject item=events.getJSONObject(i);
            JSONArray segments=item.optJSONArray("segs");
            if(segments==null)continue;
            StringBuilder text=new StringBuilder();JSONArray tokens=new JSONArray();
            long start=item.optLong("tStartMs"),duration=item.optLong("dDurationMs",2000);
            for(int j=0;j<segments.length();j++){
                JSONObject segment=segments.getJSONObject(j);
                String value=segment.optString("utf8");text.append(value);
                long offset=segment.optLong("tOffsetMs");
                long next=j+1<segments.length()?segments.getJSONObject(j+1).optLong("tOffsetMs",duration):duration;
                if(segments.length()>1)tokens.put(new JSONObject().put("text",value).put("startMs",start+offset).put("durationMs",Math.max(1,next-offset)));
            }
            if(text.toString().trim().isEmpty())continue;
            out.put(new JSONObject().put("text",text.toString()).put("startMs",start).put("durationMs",duration).put("tokens",tokens));
        }
        return new JSONObject().put("subtitles",out).toString();
    }
    static int find(long time){
        int l=0,r=lines.size();
        while(l<r){int m=(l+r)>>>1;if(lines.get(m).start<=time)l=m+1;else r=m;}
        return l-1;
    }
    static boolean speech(long pos){
        int i=find(pos+280);
        return i>=0 && pos<lines.get(i).end+380;
    }
    static CharSequence at(long pos){
        int i=find(pos);
        if(i<0 || lines.get(i).end<=pos)return "";
        Line l=lines.get(i);
        int limit=num("subtitlesMaxLength",300);
        String s=l.text;
        int mark=(int)((pos-l.start)*s.length()/Math.max(1,l.end-l.start));
        if(l.tokens!=null)for(int j=0,from=0;j<l.tokens.length();j++){
            JSONObject t=l.tokens.optJSONObject(j);
            if(t==null)continue;
            String word=t.optString("text"); int offset=s.indexOf(word,from);
            if(offset<0)continue;
            if(pos>=t.optLong("startMs") && pos<t.optLong("startMs")+t.optLong("durationMs")){mark=offset;break;}
            from=offset+word.length();
        }
        int begin=0,end=s.length();
        while(end-begin>limit){
            int cut=s.lastIndexOf(' ',begin+limit);
            if(cut<=begin)cut=begin+limit;
            if(mark<cut){end=cut;break;}
            begin=cut;
        }
        SpannableString display=new SpannableString(s.substring(begin,end));
        if(yes("highlightWords") && mark<end){
            int a=mark,b=mark;
            while(a>begin && !Character.isWhitespace(s.charAt(a-1)))a--;
            while(b<end && !Character.isWhitespace(s.charAt(b)))b++;
            if(b>a)display.setSpan(new ForegroundColorSpan(0xffffd747),a-begin,b-begin,33);
        }
        return display;
    }
    static String base(){
        String name=yes("downloadWithName")?Player.title:null;
        if(name==null || name.isEmpty())name=Player.videoId;
        if(name==null)name="VOT";
        return name.substring(0,Math.min(64,name.length())).replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]","_")+" - VOT";
    }
    static void saveAudio(){
        if(Engine.audioUrl==null || Engine.live)return;
        try{
            DownloadManager.Request r=new DownloadManager.Request(Uri.parse(Engine.audioUrl));
            r.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS,base()+".mp3");
            r.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            app.getSystemService(DownloadManager.class).enqueue(r);
            toast(UiLanguage.t("Загрузка перевода началась","Translation download started"));
        }catch(Exception e){toast(UiLanguage.t("Не удалось скачать дорожку","Unable to download audio"));}
    }
    static String time(long ms, String fmt){
        if(fmt.equals("ass"))return String.format(Locale.US,"%d:%02d:%02d.%02d",ms/3600000,ms/60000%60,ms/1000%60,ms%1000/10);
        return String.format(Locale.US,"%02d:%02d:%02d%s%03d",ms/3600000,ms/60000%60,ms/1000%60,fmt.equals("srt")?",":".",ms%1000);
    }
    static String render(String fmt,List<Line> items,String raw){
        if(fmt.equals("json"))return raw;
        boolean ass=fmt.equals("ass");
        StringBuilder s=new StringBuilder(ass?"[Script Info]\nScriptType: v4.00+\n[V4+ Styles]\nFormat: Name, Fontname, Fontsize, PrimaryColour, SecondaryColour, OutlineColour, BackColour, Bold, Italic, Underline, StrikeOut, ScaleX, ScaleY, Spacing, Angle, BorderStyle, Outline, Shadow, Alignment, MarginL, MarginR, MarginV, Encoding\nStyle: Default,Arial,24,&HFFFFFF,&HFFFFFF,&H000000,&H000000,0,0,0,0,100,100,0,0,1,1,0,2,10,10,10,1\n[Events]\nFormat: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text\n":fmt.equals("vtt")?"WEBVTT\n\n":"");
        int i=0;
        for(Line l:items){
            String a=time(l.start,fmt),b=time(l.end,fmt);
            if(ass)s.append("Dialogue: 0,").append(a).append(",").append(b).append(",Default,,0,0,0,,").append(l.text.replace("\n","\\N")).append("\n");
            else s.append(++i).append('\n').append(a).append(" --> ").append(b).append('\n').append(l.text).append("\n\n");
        }
        return s.toString();
    }
    static void save(){
        if(!available()){toast(UiLanguage.t("Сначала включите субтитры","Enable subtitles first"));return;}
        String fmt=str("subtitlesDownloadFormat","srt"), file=base()+"."+fmt,raw=json;
        List<Line> items=lines;
        pool.submit(()->{
            ContentResolver cr=app.getContentResolver();
            Uri uri=null;
            try{
                ContentValues values=new ContentValues();
                values.put("_display_name",file);values.put("is_pending",1);
                values.put("mime_type",fmt.equals("json")?"application/json":"text/plain");
                uri=cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,values);
                try(OutputStream out=cr.openOutputStream(uri)){out.write(render(fmt,items,raw).getBytes("UTF-8"));}
                values.clear();values.put("is_pending",0);cr.update(uri,values,null,null);
                toast(UiLanguage.t("Сохранено в «Загрузки»","Saved to Downloads"));
            }catch(Exception e){if(uri!=null)cr.delete(uri,null,null);toast(UiLanguage.t("Ошибка сохранения","Unable to save"));}
        });
    }
}
