package ru.vot;

import android.app.Activity;
import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.drawable.Drawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.lang.reflect.Proxy;
import java.util.List;
import java.lang.reflect.Constructor;
import java.util.function.Consumer;

/** The same menu adapter runs against the installed package and the APK fixture. */
final class NativeRows {
    private static final String ROW_TAG = "ru.vot.settings";

    @SuppressWarnings("unchecked")
    static boolean insert(Context context, Object section, boolean last, Class<?> entry,
                          Class<?> action, Class<?> item, Runnable open, Consumer<Object> select)
            throws ReflectiveOperationException {
        List<Object> rows = (List<Object>)section;
        Class<?> base = entry.getSuperclass();
        int qualityId = id(context, "string", "quality_title");
        String quality = qualityId == 0 ? "Качество" : context.getString(qualityId);
        int index = -1;
        Object example = null;
        for (int i=0; i<rows.size(); i++) {
            Object other=rows.get(i);
            if (!item.isInstance(other)) continue;
            example=other;
            if (quality.equals(item.getField("b").get(other))) {
                index=i+1;
                break;
            }
        }
        if (index<0 && !last) return false;
        Object callback=Proxy.newProxyInstance(action.getClassLoader(), new Class<?>[]{action},
            (proxy,method,args)->{
                switch (method.getName()) {
                    case "hashCode": return System.identityHashCode(proxy);
                    case "equals": return proxy==args[0];
                    case "toString": return "VOT";
                    case "a": open.run(); break;
                }
                return null;
            });
        Constructor<?> ctor=entry.getDeclaredConstructor(String.class,action);
        ctor.setAccessible(true);
        Object model=ctor.newInstance(Main.label(),callback);
        item.getField("c").set(model,icon(context));
        base.getField("f").setBoolean(model,true);
        if (example!=null && base.isInstance(example)) {
            for(String flag:new String[]{"o","n"}) {
                java.lang.reflect.Field field=base.getDeclaredField(flag);
                field.setAccessible(true);
                field.setBoolean(model,field.getBoolean(example));
            }
        }
        base.getField("i").set(model,(Runnable)()->select.accept(model));
        rows.add(Math.max(index,0),model);
        Main.log("player sheet: native item");
        return true;
    }

    static void open(Activity a, boolean settings) {
        // Let YouTube dismiss its popup first.
        a.getWindow().getDecorView().post(() -> {
            if (a.isFinishing() || a.isDestroyed()) return;
            try { Main.open(a, settings); }
            catch (Throwable t) { Main.log("open VOT: " + t); }
        });
    }

    static void addSettings(Activity a) {
        if (a.isFinishing() || a.isDestroyed()) return;
        attach(a.findViewById(id(a, "id", "settings_root_container")), () -> open(a,true));
    }

    static void attach(View root, Runnable click) {
        if (!(root instanceof LinearLayout) || root.findViewWithTag(ROW_TAG) != null) return;
        LinearLayout group = (LinearLayout)root;
        View toolbar = group.findViewById(id(group.getContext(), "id", "settings_toolbar_layout"));
        int at = group.indexOfChild(toolbar);
        if (at < 0 || group.getOrientation() != LinearLayout.VERTICAL) return;
        View link = row(root.getContext(), UiLanguage.t("Закадровый перевод","Voice-over translation"), v -> click.run());
        link.setTag(ROW_TAG);
        group.addView(link, at + 1, new LinearLayout.LayoutParams(-1, -2));
        Main.log("settings row attached");
    }

    private static int id(Context c, String type, String name) {
        return c.getResources().getIdentifier(name, type, "com.google.android.youtube");
    }

    // Same 24 dp, round-ended, 2 dp outline family as the current Cast and gear buttons.
    static Drawable icon(Context c) {
        int res = id(c, "drawable", "yt_outline_experimental_translate_vd_theme_24");
        if (res == 0) res = id(c, "drawable", "yt_outline_translate_vd_theme_24");
        return res == 0 ? null : c.getDrawable(res).mutate();
    }

    static View row(Context c, String title, View.OnClickListener action) {
        float dp = c.getResources().getDisplayMetrics().density;
        TextView text = new TextView(c);
        text.setText(title);
        text.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        text.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        text.setMinHeight(Math.round(52*dp));
        int x = Math.round(16*dp), y = Math.round(10*dp);
        text.setPaddingRelative(x, y, x, y);
        text.setCompoundDrawablePadding(x);
        text.setCompoundDrawablesRelativeWithIntrinsicBounds(icon(c), null, null, null);
        int attr = id(c, "attr", "ytTextPrimary");
        TypedArray attrs = c.obtainStyledAttributes(new int[]{
            android.R.attr.selectableItemBackground,
            attr == 0 ? android.R.attr.textColorPrimary : attr
        });
        try {
            text.setBackground(attrs.getDrawable(0));
            text.setTextColor(attrs.getColor(1, text.getCurrentTextColor()));
            text.setCompoundDrawableTintList(text.getTextColors());
        } finally { attrs.recycle(); }
        text.setFocusable(true);
        text.setOnClickListener(action);
        return text;
    }
}
