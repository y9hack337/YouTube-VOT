package ru.vot;

import android.app.*;
import android.graphics.*;
import android.os.SystemClock;
import android.view.*;
import android.widget.*;
import static ru.vot.Main.*;

final class Overlay {
    static TextView subtitle,button,pip,segment;
    static LinearLayout shortcuts;
    static FrameLayout layer;
    static View anchor,controls;
    static long hideAt;
    static boolean visible(){return layer!=null;}
    static void detach(){
        if(layer!=null && layer.getParent() instanceof ViewGroup)((ViewGroup)layer.getParent()).removeView(layer);
        layer=null;subtitle=button=pip=segment=null;anchor=controls=null;shortcuts=null;
    }
    static int dp(float v){return Math.round(v*app.getResources().getDisplayMetrics().density);}
    static TextView shortcut(Activity a,String title,String description,View.OnClickListener click){
        TextView view=new TextView(a);
        view.setText(title);view.setTextColor(Color.WHITE);
        view.setContentDescription(description);
        view.setBackground(Panel.bg(0xba181818,20));
        view.setGravity(Gravity.CENTER);
        view.setPadding(dp(14),0,dp(14),0);
        view.setOnClickListener(click);
        return view;
    }
    static View named(Activity a,String... names){
        for(String name:names){
            int id=a.getResources().getIdentifier(name,"id",a.getPackageName());
            View v=id==0?null:a.findViewById(id);
            if(v!=null && v.isShown() && v.getWidth()>dp(145))return v;
        }
        return null;
    }
    static void tick(){
        Activity a=activity();
        String pos=str("buttonPos","default");
        boolean shortcut=!pos.equals("default") || yes("showPiPButton");
        String action=SponsorBlock.action();
        if(a==null || a.isDestroyed() || Player.videoId==null || Player.ad() || (!Engine.captions && !shortcut && action==null)){
            if(layer!=null)detach();return;
        }
        FrameLayout root=(FrameLayout)a.getWindow().getDecorView();
        if(anchor==null || !anchor.isShown() || anchor.getRootView()!=root){
            detach();
            anchor=named(a,"player_overlays","player_view","watch_player","player_container","player_view_container");
            if(anchor==null)return;
            layer=new FrameLayout(a);
            layer.setClipChildren(true);
            subtitle=new TextView(a);
            subtitle.setGravity(Gravity.CENTER);
            subtitle.setTextColor(Color.WHITE);
            subtitle.setShadowLayer(dp(3),0,1,Color.BLACK);
            subtitle.setPadding(dp(6),dp(2),dp(6),dp(2));
            shortcuts=new LinearLayout(a);
            button=shortcut(a,"VOT",UiLanguage.t("Закадровый перевод","Voice-over translation"),v->open(a,false));
            pip=shortcut(a,"PiP",UiLanguage.t("Картинка в картинке","Picture in picture"),v->{
                try {
                    if(!a.enterPictureInPictureMode(new PictureInPictureParams.Builder().build()))
                        toast(UiLanguage.t("Режим недоступен","Mode unavailable"));
                } catch(Exception ignored){toast(UiLanguage.t("Режим недоступен","Mode unavailable"));}
            });
            LinearLayout.LayoutParams space=new LinearLayout.LayoutParams(-2,-1);
            space.setMarginEnd(dp(6));
            shortcuts.addView(button,space);
            shortcuts.addView(pip,-2,-1);
            layer.addView(subtitle,new FrameLayout.LayoutParams(-2,-2,Gravity.CENTER_HORIZONTAL|Gravity.BOTTOM));
            layer.addView(shortcuts,new FrameLayout.LayoutParams(-2,dp(40)));
            segment=shortcut(a,"","SponsorBlock",v->SponsorBlock.click());
            segment.setTypeface(Typeface.create("sans-serif-medium",0));
            segment.setTextSize(14);
            segment.setBackground(Panel.bg(0xeb1f1f1f,22));
            FrameLayout.LayoutParams chip=new FrameLayout.LayoutParams(-2,dp(44),Gravity.BOTTOM|Gravity.END);
            chip.setMarginEnd(dp(12));
            layer.addView(segment,chip);
            root.addView(layer,new FrameLayout.LayoutParams(-1,-1,Gravity.TOP|Gravity.LEFT));
            int id=a.getResources().getIdentifier("player_control_play_pause_replay_button","id",a.getPackageName());
            controls=id==0?null:a.findViewById(id);
            hideAt=SystemClock.elapsedRealtime()+num("autoHideButtonDelay",1000);
        }
        Rect bounds=new Rect();
        if(!anchor.getGlobalVisibleRect(bounds)){layer.setVisibility(View.GONE);return;}
        layer.setVisibility(View.VISIBLE);
        FrameLayout.LayoutParams box=(FrameLayout.LayoutParams)layer.getLayoutParams();
        if(box.width!=bounds.width() || box.height!=bounds.height() || box.leftMargin!=bounds.left || box.topMargin!=bounds.top){
            box.width=bounds.width();box.height=bounds.height();box.leftMargin=bounds.left;box.topMargin=bounds.top;layer.setLayoutParams(box);
        }
        boolean shown=controls!=null && controls.isShown() && controls.getAlpha()>.1f;
        segment.setVisibility(action!=null && !a.isInPictureInPictureMode()?View.VISIBLE:View.GONE);
        if(action!=null){
            if(!action.contentEquals(segment.getText())){
                segment.setText(action);
                segment.setContentDescription("SponsorBlock · "+action);
            }
            FrameLayout.LayoutParams chip=(FrameLayout.LayoutParams)segment.getLayoutParams();
            int margin=dp(shown?54:14)+(Engine.captions?dp(42):0);
            if(chip.bottomMargin!=margin){chip.bottomMargin=margin;segment.setLayoutParams(chip);}
        }
        long now=SystemClock.elapsedRealtime();
        if(shown)hideAt=now+num("autoHideButtonDelay",1000);
        boolean showButton=shortcut && !a.isInPictureInPictureMode() && (now<hideAt || !Player.playing());
        shortcuts.setVisibility(showButton?View.VISIBLE:View.GONE);
        if(showButton){
            button.setVisibility(pos.equals("default")?View.GONE:View.VISIBLE);
            pip.setVisibility(yes("showPiPButton")?View.VISIBLE:View.GONE);
            FrameLayout.LayoutParams b=(FrameLayout.LayoutParams)shortcuts.getLayoutParams();
            boolean left=pos.endsWith("left") || pos.equals("leftCenter");
            int gravity=(left?Gravity.LEFT:Gravity.RIGHT)|(pos.endsWith("Center")?Gravity.CENTER_VERTICAL:
                pos.startsWith("bottom")?Gravity.BOTTOM:Gravity.TOP);
            if(b.gravity!=gravity){b.gravity=gravity;b.setMargins(dp(12),dp(44),dp(12),dp(44));shortcuts.setLayoutParams(b);}
        }
        CharSequence s=Engine.captions?Sub.at(Player.position()):"";
        subtitle.setVisibility(s.length()==0?View.GONE:View.VISIBLE);
        if(s.length()==0)return;
        subtitle.setText(s);
        subtitle.setTextSize(num("subtitlesFontSize",20));
        subtitle.setMaxWidth((int)(box.width*.92));
        subtitle.setBreakStrategy(yes("subtitlesSmartLayout")?2:0);
        subtitle.setTypeface(Typeface.create(str("subtitlesFontFamily","sans-serif"),Typeface.NORMAL));
        subtitle.setBackgroundColor(Color.argb(num("subtitlesOpacity",20)*255/100,0,0,0));
        FrameLayout.LayoutParams l=(FrameLayout.LayoutParams)subtitle.getLayoutParams();
        int bottom=shown?dp(54):Math.max(dp(10),box.height/14);
        if(l.bottomMargin!=bottom){l.bottomMargin=bottom;subtitle.setLayoutParams(l);}
    }
}
