package ru.vot;

import android.app.Application;
import de.robv.android.xposed.*;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public final class Entry implements IXposedHookLoadPackage {
    @Override public void handleLoadPackage(XC_LoadPackage.LoadPackageParam p) {
        if(!"com.google.android.youtube".equals(p.packageName) || !p.packageName.equals(p.processName))return;
        XposedHelpers.findAndHookMethod(Application.class,"attach",android.content.Context.class,new XC_MethodHook(){
            protected void afterHookedMethod(MethodHookParam param) {
                Application app=(Application)param.thisObject;
                if(!p.packageName.equals(app.getPackageName()) || Main.app!=null)return;
                Main.init(app);
                ClassLoader cl=app.getClassLoader();
                try { Player.install(cl); } catch(Throwable t){ Main.log("Player: "+t); }
                try { Menus.install(cl); } catch(Throwable t){ Main.log("Menus: "+t); }
                XposedHelpers.findAndHookMethod(android.app.Activity.class,"dispatchKeyEvent",android.view.KeyEvent.class,new XC_MethodHook(){
                    protected void beforeHookedMethod(MethodHookParam call) {
                        if(Main.shortcut((android.view.KeyEvent)call.args[0])) call.setResult(true);
                    }
                });
            }
        });
    }
}
