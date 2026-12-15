package ru.vot;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.os.Looper;
import android.view.View;
import android.widget.LinearLayout;

import java.util.Map;
import java.util.Set;

import de.robv.android.xposed.XC_MethodHook;

import static de.robv.android.xposed.XposedHelpers.*;
import static ru.vot.NativeRows.*;

/** YouTube 21.49.127. The menu model is shared by the popup and the bottom sheet. */
final class Menus {
    private static final String SETTINGS = "com.google.android.apps.youtube.app.settings.SettingsActivity";
    private static final String MAIN_SHEET = "ru.vot.playerMenu";
    private static final ThreadLocal<Sheet> building = new ThreadLocal<>();

    static void install(ClassLoader cl) {
        try {
            Class<?> controls=findClass("ory",cl);
            if(controls.getDeclaredField("p").getType()==View.class && controls.getDeclaredMethod("H").getReturnType()==void.class){
                findAndHookMethod(controls,"H",new XC_MethodHook(){
                    @Override protected void afterHookedMethod(MethodHookParam p){
                        if(p.hasThrowable())return;
                        View root=(View)getObjectField(p.thisObject,"p");
                        if(root==null)return;
                        root.post(()->{
                            try{
                                int id=QuickButton.resource(root.getContext(),"id","player_additional_view_container");
                                if(id!=0 && Main.yes("quickButton"))QuickButton.attach(root.findViewById(id));
                            }catch(RuntimeException | LinkageError e){Main.log("quick action layout: "+e.getClass().getSimpleName());}
                        });
                    }
                });
                Main.log("player quick action hook installed");
            }
        }catch(Throwable t){ Main.log("quick action hook: "+t.getClass().getSimpleName()); }
        try {
            findAndHookMethod(SETTINGS, cl, "onResume", new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam p) {
                    Activity a = (Activity) p.thisObject;
                    a.getWindow().getDecorView().post(() -> {
                        try { addSettings(a); }
                        catch (Throwable t) { Main.log("settings row: " + t); }
                    });
                }
            });
        } catch (Throwable t) { Main.log("settings hook: " + t); }

        try {
            Class<?> builder = findClass("rbx", cl);
            // Obfuscated names are version-specific. Do not bind a different type by accident.
            if (!builder.getDeclaredMethod("a").getReturnType().getName().equals("j$.util.Optional")
                    || builder.getDeclaredField("e").getType() != Context.class
                    || builder.getDeclaredField("s").getType() != Map.class) return;
            try {
                // Both gear click handlers pass type 2 to rcj.l. Server-supplied items
                // can replace the local quality provider, so recognize the type too.
                findAndHookMethod("rby", cl, "a", String.class, "blar", Set.class, int.class,
                    new XC_MethodHook() {
                        @Override protected void afterHookedMethod(MethodHookParam p) {
                            if (builder.isInstance(p.getResult()) && Integer.valueOf(2).equals(p.args[3]))
                                setAdditionalInstanceField(p.getResult(), MAIN_SHEET, Boolean.TRUE);
                        }
                    });
            } catch (Throwable t) { Main.log("menu type: " + t); }
            findAndHookMethod(builder, "a", new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam p) {
                    if (Looper.myLooper() != Looper.getMainLooper()) return;
                    Context c = (Context) getObjectField(p.thisObject, "e");
                    Activity a = activity(c);
                    if (a == null || a.isFinishing() || a.isDestroyed()) return;
                    Map<?, ?> providers = (Map<?, ?>) getObjectField(p.thisObject, "s");
                    if (providers.containsKey("menu_item_video_quality")
                            || Boolean.TRUE.equals(getAdditionalInstanceField(p.thisObject, MAIN_SHEET))) {
                        building.set(new Sheet(a, c, p.thisObject));
                    }
                }

                @Override protected void afterHookedMethod(MethodHookParam p) {
                    Sheet sheet = building.get();
                    if (sheet == null || sheet.owner != p.thisObject) return;
                    building.remove();
                    if (p.hasThrowable() || sheet.added || p.getResult() == null) return;
                    // A server-rendered sheet may have no native item models. Preserve its
                    // original View (including RecyclerView/Litho) and put the row above it.
                    try {
                        Object optional = p.getResult();
                        if (!Boolean.TRUE.equals(callMethod(optional, "isPresent"))) return;
                        View body = (View) callMethod(optional, "get");
                        if (body.getParent() != null) return;
                        LinearLayout panel = new LinearLayout(sheet.context);
                        panel.setOrientation(LinearLayout.VERTICAL);
                        panel.addView(row(sheet.context, Main.label(), v -> {
                            try { callMethod(sheet.owner, "aV"); }
                            catch (Throwable t) { Main.log("close sheet: " + t); }
                            open(sheet.activity, false);
                        }), -1, -2);
                        Object result = callStaticMethod(optional.getClass(), "of", panel);
                        panel.addView(body, new LinearLayout.LayoutParams(-1, -2, 1));
                        p.setResult(result);
                        Main.log("player sheet: view");
                    } catch (Throwable t) { Main.log("sheet fallback: " + t); }
                }
            });

            // avus.l attaches the two sections in rbx.a. Insert before binding so that
            // ListView positions, RecyclerView IDs, scrolling and accessibility stay native.
            Class<?> entry = findClass("ofz", cl);
            Class<?> action = findClass("ofx", cl);
            Class<?> item = findClass("aawj", cl);
            entry.getDeclaredConstructor(String.class, action);
            findAndHookMethod("avus", cl, "l", int.class, "avtw", boolean.class, new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam p) {
                    Sheet s = building.get();
                    if (s == null || s.added) return;
                    Object section = p.args[1];
                    try {
                        boolean last = section.getClass().getName().equals("avtq");
                        if (last) section = getObjectField(section, "a");
                        if (!section.getClass().getName().equals("avvx")) return;
                        s.insert(section, last, entry, action, item);
                    } catch (Throwable t) { Main.log("menu item: " + t); }
                }
            });
            Main.log("player sheet hooks installed");
        } catch (Throwable t) { Main.log("player sheet hooks: " + t); }
    }

    private static final class Sheet {
        final Activity activity;
        final Context context;
        final Object owner;
        boolean added;

        Sheet(Activity a, Context c, Object builder) {
            activity = a;
            context = c;
            owner = builder;
        }

        void insert(Object section, boolean last, Class<?> entry, Class<?> action, Class<?> item)
                throws ReflectiveOperationException {
            added = NativeRows.insert(context, section, last, entry, action, item,
                () -> open(activity, false), model -> {
                    try { callMethod(owner, "e", model); }
                    catch (Throwable t) { Main.log("menu action: " + t); open(activity, false); }
                });
        }
    }

    private static Activity activity(Context c) {
        for (int i = 0; i < 12 && c instanceof ContextWrapper; i++) {
            if (c instanceof Activity) return (Activity)c;
            c = ((ContextWrapper)c).getBaseContext();
        }
        return Main.activity();
    }

}
