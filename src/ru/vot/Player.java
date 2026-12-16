package ru.vot;

import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;

import java.lang.ref.WeakReference;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Locale;
import java.util.WeakHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import static de.robv.android.xposed.XposedHelpers.*;

/** YouTube player adapter. No player response, URL, or user data leaves these callbacks. */
final class Player {
    private static HostApi api;
    private static Object reason;
    static volatile String videoId, title, language;
    static volatile long durationMs;
    static volatile boolean live;
    // Only the player's existing direct audio URL. Never replay YouTube cookies or headers.
    static String audioSource(String id) {
        Object model=response.get();
        if (model==null || !id.equals(videoId) || interstitial || live) return null;
        try {
            if (!id.equals(callMethod(model,"M"))) return null;
            Object stream=callMethod(model,"g");
            String best=null;
            long size=Long.MAX_VALUE;
            for(Object format:(List<?>)getObjectField(stream,"t")){
                if ((Boolean)callMethod(format,"J")) continue;
                String mime=(String)callMethod(format,"z");
                if(mime==null || !mime.startsWith("audio/"))continue;
                String lang=code(callMethod(format,"v"));
                if(language!=null && lang!=null && !language.equals(lang))continue;
                String url=String.valueOf(getObjectField(format,"e"));
                long length=(Long)callMethod(format,"j");
                if(length>0 && length<size && url.startsWith("https://")){
                    best=url;size=length;
                }
            }
            return best;
        }catch(Throwable ignored){return null;}
    }

    private static volatile WeakReference<Object> director = new WeakReference<>(null);
    private static volatile WeakReference<Object> response = new WeakReference<>(null);
    static String captionSource(String id, String desired) {
        Object model=response.get();
        if(model==null || !id.equals(videoId))return null;
        try {
            if(!id.equals(callMethod(model,"M")))return null;
            Object captions=callMethod(model,"B");
            if(captions==null)return null;
            String fallback=null;
            for(Object track:(List<?>)getObjectField(captions,"b")){
                Object lang=getObjectField(track,"f");
                if(!"auto".equals(desired) && (!(lang instanceof String) || !CaptionLanguages.matches(desired,(String)lang)))continue;
                String url=(String)getObjectField(track,"c");
                if(url==null || !url.startsWith("https://"))continue;
                if(!"asr".equals(getObjectField(track,"g")))return url;
                fallback=url;
            }
            return fallback;
        }catch(Throwable ignored){return null;}
    }
    private static volatile boolean running, interstitial;
    private static volatile long sampleMs, sampleAt;
    private static volatile float rate = 1;
    private static final Handler main = new Handler(Looper.getMainLooper());
    private static final Pattern CODE = Pattern.compile("^([a-zA-Z]{2,3})(?:[-_.].*)?$");
    private static final String TAG = "VOT.Player";
    private static boolean reported;

    static boolean playing() {
        return running && !interstitial && director.get() != null
                && SystemClock.elapsedRealtime() - sampleAt < 3000;
    }
    static boolean ad() { return interstitial; }
    static boolean seek(String id,long ms){
        Object owner=director.get();
        if(owner==null || id==null || !id.equals(videoId) || interstitial || live ||
            ms<0 || ms>=durationMs || Looper.myLooper()!=main.getLooper())return false;
        try{
            Object content=callMethod(owner,api.key("content"));
            if(!id.equals(callMethod(callMethod(content,"f"),"M")) ||
                !"VIDEO_PLAYING".equals(((Enum<?>)getObjectField(owner,api.key("stageField"))).name()))return false;
            return reason!=null && Boolean.TRUE.equals(callMethod(owner,api.key("seek"),ms,reason));
        }catch(Throwable e){
            Log.w(TAG,"SponsorBlock seek: "+e.getClass().getSimpleName());
            return false;
        }
    }
    static float speed() {
        Object owner = director.get();
        if (setter!=null && owner != null && !interstitial && Looper.myLooper() == main.getLooper()) {
            try {
                // MedialibPlayer's effective rate can differ from the content's saved speed.
                float current = (Float)callMethod(getObjectField(owner,api.key("mediaField")),api.key("actualRate"));
                if (current >= .25f && current <= 4f) return current;
            } catch (Throwable ignored) { }
        }
        return rate;
    }

    static long position() {
        Object owner = director.get();
        if (owner != null && !interstitial && Looper.myLooper() == main.getLooper()) {
            try {
                // LocalDirector.getCurrentPositionMillis uses the player's own seek/stream clock.
                long value = (Long) callMethod(owner,api.key("position"));
                if (value >= 0) return value;
            } catch (Throwable ignored) { }
        }
        long elapsed = playing() ? SystemClock.elapsedRealtime() - sampleAt : 0;
        return sampleMs + Math.round(elapsed * rate);
    }

    private static String code(Object raw) {
        if (!(raw instanceof String)) return null;
        Matcher m = CODE.matcher((String) raw);
        return m.matches() && !"und".equalsIgnoreCase(m.group(1))
                ? m.group(1).toLowerCase(Locale.ROOT) : null;
    }

    private static String originalLanguage(Object model, Object stream) {
        String fallback = null;
        if (stream != null) {
            for (Object format : (List<?>) getObjectField(stream, "t")) {
                if ((Boolean) callMethod(format, "J")) continue; // automatic dub
                String track = (String) callMethod(format, "v");
                String lang = code(track);
                if (lang == null) continue;
                if (track.endsWith(".4")) return lang;
                if (fallback == null || (Boolean) callMethod(format, "N")) fallback = lang;
            }
        }
        // ASR language works even when the sole audio format has an empty track ID.
        Object captions = callMethod(model, "B");
        if (captions != null) {
            for (Object track : (List<?>) getObjectField(captions, "b")) {
                if ("asr".equals(getObjectField(track, "g"))) {
                    String lang = code(getObjectField(track, "f"));
                    if (lang != null) return lang;
                }
            }
        }
        return fallback;
    }

    private static void metadata(Object model) {
        if (response.get() == model) return;
        String id = (String) callMethod(model, "M");
        if (id == null || !id.matches("[A-Za-z0-9_-]{11}")) return;
        if (videoId==null) Log.i(TAG,"Video identified");
        Object stream = callMethod(model, "g");
        String source = null;
        try { source = originalLanguage(model, stream); }
        catch (Throwable ignored) { }
        title = (String) callMethod(model, "L");
        durationMs = Math.max(0, (Long) callMethod(model, "d"));
        live = stream != null && (Boolean) callMethod(stream, "C");
        language = source;
        response = new WeakReference<>(model);
        videoId = id;
    }

    private static void observe(Object owner, Object component, Long progress) {
        String stage = ((Enum<?>) getObjectField(owner,api.key("stageField"))).name();
        Object content = callMethod(owner,api.key("content"));
        if (content == null || (component != null && component != content)) return;
        boolean inAd = stage.startsWith("INTERSTITIAL_");
        boolean video = stage.equals("VIDEO_PLAYING");
        Object previous = director.get();
        if (!video && !inAd && !stage.equals("VIDEO_REQUESTED")) {
            if (owner == previous) running = false;
            return;
        }
        Object state = callMethod(content, "x");
        int status = getIntField(state, "l");
        if (previous != null && previous != owner && playing() && status != 2) return;
        Object model = callMethod(content, "f");
        if (model == null) return;
        if (owner != previous) {
            volume(1);
            director = new WeakReference<>(owner);
        }
        metadata(model);
        interstitial = inAd;
        rate = Math.min(4, Math.max(.25f, getFloatField(state, "e")));
        long pos = progress != null ? progress : getLongField(state, "f");
        if (!inAd && pos >= 0) {
            sampleMs = pos;
            sampleAt = SystemClock.elapsedRealtime();
        }
        // asjb.m(2) == PLAYING. Buffering, pause, seek and terminal states stop narration.
        running = video && status == 2;
    }

    private static void error(Throwable e) {
        if (!reported) {
            reported = true;
            Log.w(TAG, "Player integration unavailable: " + e.getClass().getName());
        }
    }

    static void install(HostApi host)throws ReflectiveOperationException {
            api=host;
            Method[] methods=api.player();
            try{reason=api.seekReason();}catch(Exception | LinkageError e){Log.w(TAG,"SponsorBlock seek unavailable");}
            try{api.media();hookVolume();}catch(Exception | LinkageError e){Log.w(TAG,"Volume unavailable");}
            XC_MethodHook events = new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam p) {
                    if (p.hasThrowable()) return;
                    try {
                        int n = p.args.length;
                        // aX(single, reason, utcMs, positionMs, bufferedMs, latencyMs)
                        observe(p.thisObject, n == 1 ? null : p.args[0], n == 6 ? (Long) p.args[3] : null);
                    } catch (Throwable e) { error(e); }
                }
            };
            for(Method method:methods)XposedBridge.hookMethod(method,events);
            Log.i(TAG,"Player hooks installed, seek="+(reason!=null));
    }

    // MedialibPlayer volume is local to YouTube. Keep its own gain (including mute
    // and audio-focus changes) separate from the user's narration mix.
    private static final WeakHashMap<Object, Float> levels = new WeakHashMap<>();
    private static Method setter;
    private static float gain = 1;
    private static WeakReference<Object> mixed = new WeakReference<>(null);

    private static void hookVolume() throws Exception {
        Class<?> media = api.type("media");
        setter = media.getDeclaredMethod(api.key("volume"), float.class);
        setter.setAccessible(true);
        XC_MethodHook remember = new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam p) {
                if (p.hasThrowable()) return;
                try {
                    float base = p.args[0] instanceof Float ? (Float) p.args[0]
                            : (Float) callMethod(p.args[0], "b");
                    if (Float.isNaN(base)) return;
                    levels.put(p.thisObject, Math.min(1, Math.max(0, base)));
                    if (mixed.get() == p.thisObject) {
                        main.post(() -> {
                            if (mixed.get() == p.thisObject) apply(p.thisObject, gain);
                        });
                    }
                } catch (Throwable e) { error(e); }
            }
        };
        XposedBridge.hookMethod(setter, remember);
        findAndHookMethod(media,api.key("load"),api.type("loadArg"),remember);
    }

    private static void apply(Object media, float factor) {
        Float base = levels.get(media);
        if (base == null || setter == null) return;
        try {
            XposedBridge.invokeOriginalMethod(setter, media, new Object[]{base * factor});
        } catch (Throwable e) { error(e); }
    }

    static void volume(float factor) {
        if(setter==null)return;
        if (Looper.myLooper() != main.getLooper()) {
            main.post(() -> volume(factor));
            return;
        }
        try {
            float next = Float.isNaN(factor) ? 1 : Math.max(0, Math.min(1, factor));
            Object owner = director.get();
            Object media = next < 1 && owner != null ? getObjectField(owner,api.key("mediaField")) : null;
            Object old = mixed.get();
            if (old == media && gain == next) return;
            if (old != null && old != media) apply(old, 1);
            mixed = new WeakReference<>(media);
            gain = next;
            if (media != null) apply(media, gain);
        } catch (Throwable e) { error(e); }
    }
}
