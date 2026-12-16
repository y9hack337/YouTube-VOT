package ru.vot;

import android.app.Activity;
import android.content.Context;
import android.content.pm.*;
import android.content.res.*;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.view.*;
import android.widget.*;
import dalvik.system.PathClassLoader;
import java.io.File;
import java.lang.reflect.*;
import java.util.*;

/** Emulator-only checks. Loads resources and menu types from the copied, unchanged APK. */
final class HostFixture {
    static final String PKG="com.google.android.youtube";
    static int id(Context c,String type,String name) {
        int value=c.getResources().getIdentifier(name,type,PKG);
        if(value==0)throw new AssertionError(name);
        return value;
    }
    static void run(Activity a)throws Exception {
        File host=new File(a.getFilesDir(),"base.apk");
        PackageManager pm=a.getPackageManager();
        PackageInfo info=pm.getPackageArchiveInfo(host.getPath(),0);
        if(info==null || !PKG.equals(info.packageName))
            throw new AssertionError("Wrong YouTube package");
        ApplicationInfo app=info.applicationInfo;
        app.sourceDir=app.publicSourceDir=host.getPath();
        String ru=new File(a.getFilesDir(),"split_config.ru.apk").getPath();
        File density=new File(a.getFilesDir(),"split_config.xxxhdpi.apk");
        app.splitPublicSourceDirs=app.splitSourceDirs=density.isFile()?new String[]{ru,density.getPath()}:new String[]{ru};
        ClassLoader loader=new PathClassLoader(host.getPath(),a.getClassLoader());
        HostApi api=new HostApi(loader,HostIndex.scan(host));
        api.player();api.media();api.seekReason();api.menu();
        new Timeline(api,true);new Timeline(api,false);
        Main.log("HOST "+info.versionName+" inline + classic timeline bindings PASS");
        Main.log("HOST "+info.versionName+" player + seek + menu discovery PASS");
        Resources resources=pm.getResourcesForApplication(app);
        Configuration conf=new Configuration(resources.getConfiguration());
        conf.setLocale(new Locale("ru"));
        resources.updateConfiguration(conf,resources.getDisplayMetrics());
        for(String mode:new String[]{"Dark","Light"}){
            ContextThemeWrapper context=new ContextThemeWrapper(a,0) {
                public Resources getResources(){return resources;}
                public ClassLoader getClassLoader(){return loader;}
                public AssetManager getAssets(){return resources.getAssets();}
            };
            Resources.Theme theme=resources.newTheme();
            theme.applyStyle(id(context,"style","Theme.YouTube."+mode),true);
            context.setTheme(theme);
            if(a.getIntent().getBooleanExtra("quick",false)){
                checkControls(a,context);
                return;
            }
            checkModel(context,api);
            // Custom YouTube navigation components require its Application. Supply
            // inert substitutes for those two children, keeping the APK's layout.
            LayoutInflater inflater=LayoutInflater.from(a).cloneInContext(context);
            inflater.setFactory((name,c,attrs)->name.contains(".")?new FrameLayout(c,attrs):null);
            View layout=inflater.inflate(id(context,"layout","new_settings_with_toolbar"),null,false);
            LinearLayout root=layout.findViewById(id(context,"id","settings_root_container"));
            int oldCount=root.getChildCount();
            int[] n={0};
            NativeRows.attach(root,()->n[0]++);
            NativeRows.attach(root,()->n[0]++);
            TextView inserted=(TextView)root.getChildAt(1);
            if(root.getChildCount()!=oldCount+1 || !inserted.performClick() || n[0]!=1 ||
                inserted.getCompoundDrawablesRelative()[0]==null)throw new AssertionError("settings row");
            checkIcon(context,inserted.getCompoundDrawablesRelative()[0]);
            if(inserted.getCompoundDrawableTintList().getDefaultColor()!=inserted.getCurrentTextColor())
                throw new AssertionError("Icon does not use settings text color");
            Main.log("HOST "+mode+" settings pass "+Integer.toHexString(inserted.getCurrentTextColor()));
        }
    }
    static Bitmap render(Drawable d){
        Bitmap result=Bitmap.createBitmap(120,120,Bitmap.Config.ARGB_8888);
        // Compare geometry independently of the theme's foreground tint.
        d=d.getConstantState().newDrawable().mutate();
        d.setTint(android.graphics.Color.WHITE);
        d.setBounds(0,0,120,120);
        d.draw(new Canvas(result));
        return result;
    }
    static void checkIcon(Context c,Drawable actual){
        Drawable expected=c.getDrawable(id(c,"drawable","yt_outline_experimental_translate_vd_theme_24")).mutate();
        Drawable old=c.getDrawable(id(c,"drawable","yt_outline_translate_vd_theme_24")).mutate();
        Bitmap image=render(actual);
        if(!image.sameAs(render(expected)) || image.sameAs(render(old)))throw new AssertionError("Wrong outline style");
        Main.log("HOST rounded translation icon matched YouTube 24 dp drawable PASS");
    }
    static void checkControls(Activity a,Context c){
        LayoutInflater inflater=LayoutInflater.from(a).cloneInContext(c);
        inflater.setFactory((name,ctx,attrs)->{
            if(name.endsWith("InterceptingLinearLayout"))return new LinearLayout(ctx,attrs);
            if(name.endsWith("TouchImageView"))return new ImageView(ctx,attrs);
            if(name.endsWith("YouTubeTextView"))return new TextView(ctx,attrs);
            return name.contains(".")?new FrameLayout(ctx,attrs):null;
        });
        RelativeLayout host=(RelativeLayout)inflater.inflate(id(c,"layout","youtube_controls_layout"),null,false);
        LinearLayout row=host.findViewById(id(c,"id","player_additional_view_container"));
        ImageView gear=host.findViewById(id(c,"id","player_overflow_button"));
        for(int i=0;i<host.getChildCount();i++){
            View child=host.getChildAt(i);
            if(child!=gear && child!=row && child.getId()!=id(c,"id","ads_additional_view_container"))child.setVisibility(View.GONE);
        }
        gear.setImageResource(id(c,"drawable","yt_outline_experimental_gear_vd_theme_24"));
        gear.setColorFilter(-1);
        int size=c.getResources().getDimensionPixelSize(id(c,"dimen","controls_overlay_action_button_size"));
        int inset=c.getResources().getDimensionPixelSize(id(c,"dimen","controls_overlay_action_button_padding"));
        ImageView cast=new ImageView(c);
        cast.setImageResource(id(c,"drawable","yt_outline_experimental_chromecast_vd_theme_24"));
        cast.setColorFilter(-1);cast.setPadding(inset,inset,inset,inset);
        row.addView(cast,size,size);
        ImageView cc=(ImageView)inflater.inflate(id(c,"layout","youtube_controls_overlay_subtitle_button"),row,false);
        cc.setImageResource(id(c,"drawable","yt_fill_experimental_closed_captions_vd_theme_24"));
        cc.setScaleType(ImageView.ScaleType.FIT_CENTER);cc.setPadding(inset,inset,inset,inset);cc.setColorFilter(-1);
        row.addView(cc);
        QuickButton button=QuickButton.attach(row);
        checkIcon(c,button.getDrawable());
        if(button==null || QuickButton.attach(row)!=button || row.getChildCount()!=3 || row.indexOfChild(button)!=1)
            throw new AssertionError("Duplicate or misplaced action");
        Player.ad=true;button.sync();
        if(button.getVisibility()!=View.GONE)throw new AssertionError("Ad");
        Player.ad=false;button.sync();
        FrameLayout root=new FrameLayout(a);
        root.setBackgroundColor(0xff171717);
        host.setBackgroundColor(0xff32383f);
        root.addView(host,-1,Overlay.dp(218));
        if(a.getIntent().getBooleanExtra("icons",false)){
            LinearLayout sheet=new LinearLayout(c);
            sheet.setOrientation(LinearLayout.VERTICAL);
            sheet.setBackground(Panel.bg(0xff212121,18));
            TextView more=(TextView)NativeRows.row(c,"Ещё",v->{});
            more.setCompoundDrawablesRelativeWithIntrinsicBounds(c.getDrawable(id(c,"drawable","yt_outline_experimental_gear_vd_theme_24")),null,null,null);
            sheet.addView(more);
            sheet.addView(NativeRows.row(c,Main.label(),v->{}));
            FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(-1,-2);
            lp.setMargins(Overlay.dp(10),Overlay.dp(82),Overlay.dp(10),0);
            root.addView(sheet,lp);
        }
        a.setContentView(root);
        host.post(()->{
            if(button.getWidth()!=size || !button.isShown() || button.getLeft()<cast.getRight() ||
                button.getRight()>cc.getLeft() || row.getRight()>gear.getLeft())throw new AssertionError("Control layout");
            Main.log("HOST Cast / VOT / captions / settings order + size + no duplicate + ad hide PASS");
            if(a.getIntent().getBooleanExtra("guard",false)){
                checkLanguages(button);
                return;
            }
            if(a.getIntent().getBooleanExtra("timer",false)){
                checkCountdown(button);
                return;
            }
            if(!button.performClick() || !Engine.active())throw new AssertionError("start");
            waitReady(button,0);
        });
    }
    static void checkLanguages(QuickButton b){
        Main.prefs.edit().putBoolean("enabledDontTranslateLanguages",false).putString("source","auto").apply();
        for(String target:new String[]{"ru","en","kk"}){
            Player.language=target;
            Main.prefs.edit().putString("responseLanguage",target).apply();
            Engine.start(true);
            if(Engine.active() || Engine.ready || !Engine.status.isEmpty())throw new AssertionError("auto "+target);
        }
        Player.language="en";
        Main.prefs.edit().putString("source","ru").putString("responseLanguage","ru").apply();
        Engine.start(true);
        if(Engine.active() || !Engine.sameLanguage("ru-RU","ru") || Engine.sameLanguage("en","ru"))
            throw new AssertionError("manual source");
        Player.language=null;
        Main.prefs.edit().putString("source","auto").apply();
        if(Engine.sameLanguage(Engine.from(),"ru"))throw new AssertionError("unknown source");
        Player.language="ru";
        if(!b.performClick() || Engine.active() || b.isSelected() || Engine.remainingSeconds()!=0)
            throw new AssertionError("same language click");
        Main.log("HOST same-language rejection ru/en/kk + manual source + unknown + quick click PASS");
        Main.ui.postDelayed(()->{
            if(!b.isAttachedToWindow())return;
            Main.prefs.edit().remove("enabledDontTranslateLanguages").remove("source").remove("responseLanguage").apply();
            Player.language="en";
            if(!b.performClick() || !Engine.active())throw new AssertionError("different language");
            waitReady(b,0);
        },3500);
    }
    // Simulate the server's waiting state for a cached video, then request the actual track.
    static void checkCountdown(QuickButton b){
        Engine.newVideo();
        try{
            Field job=Engine.class.getDeclaredField("job");job.setAccessible(true);
            job.set(null,new java.util.concurrent.CompletableFuture<Void>());
        }catch(Exception e){throw new AssertionError(e);}
        if(!"0:01".equals(Engine.timerText(1)) || !"1:00".equals(Engine.timerText(60)) ||
            !"1:00:05".equals(Engine.timerText(3605)) || !Engine.timerText(0).isEmpty())throw new AssertionError("format");
        Engine.waiting(65);b.sync();
        assertTimer(b,"1:05");
        Main.ui.postDelayed(()->{
            if(!b.isAttachedToWindow())return;
            assertTimer(b,"1:04");
            Main.log("HOST timer tick 1:05 to 1:04 PASS");
        },1450);
        Main.ui.postDelayed(()->{
            if(!b.isAttachedToWindow())return;
            Engine.waiting(1);b.sync();assertTimer(b,"0:01");
            Main.ui.postDelayed(()->{
                if(!b.isAttachedToWindow())return;
                assertTimer(b,"");
                Engine.waiting(0);b.sync();assertTimer(b,"");
                Engine.waiting(3700);b.sync();assertTimer(b,"1:01:40");
                if(!b.performClick() || Engine.active() || Engine.remainingSeconds()!=0)throw new AssertionError("cancel timer");
                assertTimer(b,"");
                Main.log("HOST revised ETA + expiry + missing ETA + hour + cancel PASS");
                if(!b.performClick() || !Engine.active())throw new AssertionError("restart");
                waitReady(b,0);
            },1500);
        },8500);
    }
    static void assertTimer(QuickButton b,String expected){
        try{
            Field text=QuickButton.class.getDeclaredField("countdown");text.setAccessible(true);
            if(!expected.equals(text.get(b)))throw new AssertionError("timer expected "+expected+" got "+text.get(b));
        }catch(Exception e){throw new AssertionError(e);}
    }
    static void waitReady(QuickButton b,int retry){
        Main.ui.postDelayed(()->{
            if(!b.isAttachedToWindow())return;
            if(!Engine.ready && retry<35){waitReady(b,retry+1);return;}
            b.sync();
            if(!b.isSelected())throw new AssertionError("translation unavailable");
            Main.log("HOST quick action click + playback + active indicator PASS");
            Main.ui.postDelayed(()->{
                if(!b.isAttachedToWindow())return;
                if(!b.performClick() || Engine.active() || b.isSelected())throw new AssertionError("stop");
                if(!b.performLongClick())throw new AssertionError("long click");
                Main.log("HOST quick action stop + long press handler PASS");
            },6000);
        },500);
    }
    @SuppressWarnings("unchecked")
    static void checkModel(Context c,HostApi api)throws Exception{
        Class<?> entry=api.type("entry"),action=api.action(),item=entry.getSuperclass().getSuperclass();
        Constructor<?> ctor=entry.getDeclaredConstructor(String.class,action);
        ctor.setAccessible(true);
        Constructor<?> section=api.type("rows").getDeclaredConstructor();
        section.setAccessible(true);
        List<Object> rows=(List<Object>)section.newInstance();
        String quality=c.getString(id(c,"string","quality_title"));
        rows.add(ctor.newInstance(quality,null));
        rows.add(ctor.newInstance("Extra",null));
        int[] clicks={0};
        Method dispatch=entry.getDeclaredMethod("a");dispatch.setAccessible(true);
        if(!NativeRows.insert(c,rows,false,entry,action,item,()->clicks[0]++,model->{
            try{dispatch.invoke(model);}catch(Exception e){throw new AssertionError(e);}
        }))throw new AssertionError("missing entry");
        Object inserted=rows.get(1);
        if(rows.size()!=3 || !Main.label().equals(item.getField("b").get(inserted))
            || item.getField("c").get(inserted)==null)throw new AssertionError("wrong order");
        checkIcon(c,(Drawable)item.getField("c").get(inserted));
        dispatch.invoke(inserted);
        ((Runnable)entry.getSuperclass().getField("i").get(inserted)).run();
        if(clicks[0]!=2)throw new AssertionError("clicks");
        Main.log("HOST "+quality+" → "+item.getField("b").get(inserted)+" native model + clicks pass");
    }
}
