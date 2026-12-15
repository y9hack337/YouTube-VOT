package ru.vot;

import java.io.IOException;
import java.security.MessageDigest;
import java.util.*;
import org.json.JSONObject;
import static java.nio.charset.StandardCharsets.UTF_8;
import static ru.vot.Main.*;

/** VOT menu strings only. Does not change the YouTube process locale. */
final class UiLanguage {
    static final String LANGS="auto en ru af am ar az bg bn bs ca cs cy da de el es et eu fa fi fr gl hi hr hu hy id it ja jv kk km kn ko lo mk ml mn ms mt my ne nl pa pl pt ro si sk sl sq sr su sv sw tr uk ur uz vi zh zu";
    private static final String BASE="https://raw.githubusercontent.com/ilyhalight/voice-over-translation/master/src/localization/";
    private static final String VERSION="1.11.12.3";
    private static final List<String> supported=Arrays.asList(LANGS.split(" "));
    private static int request;
    private static volatile UiLanguage current=new UiLanguage("ru",Collections.emptyMap());
    final Locale locale;
    final Map<String,String> strings;
    private UiLanguage(String code,Map<String,String> map){
        locale=Locale.forLanguageTag(code);
        strings=map;
    }
    static Locale locale(){return current.locale;}
    static String t(String ru,String en){return "ru".equals(current.locale.getLanguage())?ru:en;}
    static String t(String ru,String en,String key){
        UiLanguage lang=current;
        if("ru".equals(lang.locale.getLanguage()))return ru;
        return lang.strings.getOrDefault(key,en);
    }
    static String resolve(String choice){
        String code="auto".equals(choice)?Locale.getDefault().getLanguage():choice;
        return supported.contains(code) && !"auto".equals(code)?code:"en";
    }
    static String name(String code){
        if("auto".equals(code))return t("Как в системе","System language");
        Locale l=Locale.forLanguageTag(code);
        String label=l.getDisplayLanguage(l);
        return label.isEmpty()?code:label.substring(0,1).toUpperCase(l)+label.substring(1);
    }
    static void init(){
        request++;
        String code=resolve(str("localeLangOverride","ru"));
        current=new UiLanguage(code,Collections.emptyMap());
        if(code.equals(str("localeLang","")) && !str("localePhrases","").isEmpty()){
            try{current=parse(code,str("localePhrases",""));}catch(Exception ignored){}
        }
    }
    private static UiLanguage parse(String code,String json)throws Exception {
        JSONObject data=new JSONObject(json);
        if(!data.has("translateVideo") || !data.has("VOTMenuLanguage"))throw new IOException();
        Map<String,String> entries=new HashMap<>();
        for(Iterator<String> it=data.keys();it.hasNext();){
            String key=it.next();
            Object value=data.opt(key);
            if(!(value instanceof String))continue;
            String s=((String)value).trim();
            if(!s.isEmpty() && s.length()<=160 && !s.matches("(?s).*[\\p{Cntrl}\\u202a-\\u202e\\u2066-\\u2069].*"))entries.put(key,s);
        }
        return new UiLanguage(code,Collections.unmodifiableMap(entries));
    }
    // MD5 is the upstream catalog's content version, not an authentication method.
    static UiLanguage verified(String code,String raw,String hash)throws Exception{
        byte[] digest=MessageDigest.getInstance("MD5").digest(raw.getBytes(UTF_8));
        StringBuilder actual=new StringBuilder();
        for(byte b:digest)actual.append(Integer.toHexString((b&255)|256).substring(1));
        if(!actual.toString().equals(hash))throw new IOException();
        return parse(code,raw);
    }
    private static String get(String path)throws IOException{
        return new String(Vot.read(BASE+path,"GET",Collections.emptyMap(),null,131072),UTF_8);
    }
    static void choose(String choice,boolean refresh,Runnable done){
        if(!supported.contains(choice))return;
        int serial=++request;
        String code=resolve(choice);
        if(code.equals("ru") || code.equals("en") || !refresh && code.equals(str("localeLang","")) && VERSION.equals(str("localeVersion",""))){
            prefs.edit().putString("localeLangOverride",choice).apply();
            init();done.run();return;
        }
        toast(t("Загружаем язык меню VOT…","Downloading VOT menu language…"));
        pool.submit(()->{
            try{
                String hash=new JSONObject(get("hashes.json")).getString(code);
                String raw=get("locales/"+code+".json");
                UiLanguage loaded=verified(code,raw,hash);
                ui.post(()->{
                    if(request!=serial)return;
                    prefs.edit().putString("localeLangOverride",choice).putString("localeLang",code)
                        .putString("localePhrases",raw).putString("localeHash",hash).putString("localeVersion",VERSION)
                        .putLong("localeUpdatedAt",System.currentTimeMillis()).apply();
                    current=loaded;done.run();
                });
            }catch(Exception e){
                ui.post(()->{if(request==serial)toast(t("Не удалось загрузить язык. Сохранены прежние настройки","Could not load language. Previous settings kept"));});
            }
        });
    }
}
