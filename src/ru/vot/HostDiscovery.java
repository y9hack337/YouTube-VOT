package ru.vot;

import android.app.Application;
import android.content.SharedPreferences;
import java.io.File;
import java.util.*;
import android.graphics.Canvas;
import android.view.View;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

final class HostDiscovery {
    static void start(Application app,ClassLoader loader){
        File apk=new File(app.getApplicationInfo().sourceDir);
        String stamp="2:"+apk.getPath().hashCode()+":"+apk.length()+":"+apk.lastModified();
        SharedPreferences cache=app.getSharedPreferences("ru.vot.host",0);
        if(stamp.equals(cache.getString("stamp",null))){
            Map<String,String> index=new HashMap<>();
            for(Map.Entry<String,?> entry:cache.getAll().entrySet())index.put(entry.getKey(),entry.getValue().toString());
            attach(loader,index);
            return;
        }
        Main.pool.execute(()->{
            try{
                Map<String,String> index=HostIndex.scan(apk);
                if(index.containsKey("director")){
                    SharedPreferences.Editor editor=cache.edit().clear().putString("stamp",stamp);
                    for(Map.Entry<String,String> entry:index.entrySet())editor.putString(entry.getKey(),entry.getValue());
                    editor.apply();
                }
                Main.ui.post(()->attach(loader,index));
            }catch(Exception | LinkageError e){Main.log("YouTube analysis: "+e.getClass().getSimpleName());}
        });
    }
    static void attach(ClassLoader loader,Map<String,String> index){
        HostApi api=new HostApi(loader,index);
        try{Player.install(api);}catch(Throwable e){Main.log("Player unavailable: "+e.getClass().getSimpleName());}
        try{Menus.install(api);}catch(Throwable e){Main.log("Menu unavailable: "+e.getClass().getSimpleName());}
        for(boolean inline:new boolean[]{true,false}){
            String kind=inline?"inline":"classic";
            try{
                Timeline bar=new Timeline(api,inline);
                XposedBridge.hookMethod(bar.draw,new XC_MethodHook(){
                    boolean failed;
                    @Override protected void afterHookedMethod(MethodHookParam p){
                        if(failed || p.hasThrowable())return;
                        try{bar.render((View)p.thisObject,(Canvas)p.args[0]);}
                        catch(Exception | LinkageError e){
                            failed=true;
                            Main.log("Timeline "+kind+" draw: "+e.getClass().getSimpleName());
                        }
                    }
                });
                Main.log("Timeline "+kind+" installed");
            }catch(Throwable e){Main.log("Timeline "+kind+" unavailable: "+e.getClass().getSimpleName());}
        }
    }
}
