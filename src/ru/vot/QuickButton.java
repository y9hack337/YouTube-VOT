package ru.vot;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.SystemClock;
import android.view.*;
import android.widget.*;
import java.lang.ref.WeakReference;

/** One native-sized action in YouTube's animated Cast / captions row. */
final class QuickButton extends ImageButton {
    private static final String TAG="ru.vot.youtube.quick";
    private static WeakReference<QuickButton> current=new WeakReference<>(null);
    private static long nextSearch;
    private static int container;
    private static boolean reported;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint clock=new Paint(Paint.ANTI_ALIAS_FLAG);
    private int remaining;
    private String countdown="";
    private float baseline;
    private final float dp;
    private int state=-1;
    private String locale;

    static int resource(Context c,String type,String name){
        return c.getResources().getIdentifier(name,type,"com.google.android.youtube");
    }
    static void tick(){
        Activity activity=Main.activity();
        if(activity==null || activity.isDestroyed() || activity.isFinishing())return;
        try{
            QuickButton button=current.get();
            if(button==null || !button.isAttachedToWindow() || button.getRootView()!=activity.getWindow().getDecorView()){
                long now=SystemClock.elapsedRealtime();
                if(now<nextSearch || Player.videoId==null || !Main.yes("quickButton"))return;
                nextSearch=now+800;
                if(container==0)container=resource(activity,"id","player_additional_view_container");
                if(container==0)return;
                button=attach(activity.findViewById(container));
            }
            if(button!=null)button.sync();
        }catch(RuntimeException | LinkageError e){
            nextSearch=SystemClock.elapsedRealtime()+5000;
            if(!reported){reported=true;Main.log("quick action: "+e.getClass().getSimpleName());}
        }
    }
    static QuickButton attach(View row){
        if(!(row instanceof LinearLayout) || ((LinearLayout)row).getOrientation()!=LinearLayout.HORIZONTAL)return null;
        LinearLayout group=(LinearLayout)row;
        Context c=row.getContext();
        QuickButton button=group.findViewWithTag(TAG);
        if(button==null){
            Drawable icon=NativeRows.icon(c);
            if(icon==null)return null;
            int dimen=resource(c,"dimen","controls_overlay_action_button_size");
            int size=dimen==0?Math.round(48*c.getResources().getDisplayMetrics().density):c.getResources().getDimensionPixelSize(dimen);
            button=new QuickButton(c,icon,size);
            int cc=resource(c,"id","player_subtitle_button");
            int index=cc==0?-1:group.indexOfChild(group.findViewById(cc));
            group.addView(button,index<0?group.getChildCount():index,new LinearLayout.LayoutParams(size,size));
            Main.log("quick action attached to player controls");
        }
        current=new WeakReference<>(button);
        button.sync();
        return button;
    }
    private QuickButton(Context c,Drawable glyph,int size){
        super(c,null,0);
        dp=getResources().getDisplayMetrics().density;
        setTag(TAG);setId(View.generateViewId());
        setScaleType(ScaleType.FIT_CENTER);
        int inset=Math.max(0,(size-Math.round(24*dp))/2);
        setPadding(inset,inset,inset,inset);
        glyph.setTint(Color.WHITE);setImageDrawable(glyph);
        GradientDrawable mask=new GradientDrawable();mask.setShape(GradientDrawable.OVAL);mask.setColor(Color.WHITE);
        setBackground(new RippleDrawable(ColorStateList.valueOf(0x44ffffff),null,mask));
        paint.setColor(Color.WHITE);paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(2*dp);
        clock.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        clock.setTextAlign(Paint.Align.CENTER);clock.setColor(Color.WHITE);
        clock.setFontFeatureSettings("tnum");
        clock.setShadowLayer(1.5f*dp,0,.5f*dp,0xb3000000);
        setFocusable(true);
        setOnClickListener(v->{
            if(!Player.ad() && Main.yes("quickButton")){
                Engine.toggle();sync();
            }
        });
        setOnLongClickListener(v->{
            Activity a=Main.activity();
            if(a==null || a.isDestroyed())return false;
            Main.open(a,false);return true;
        });
    }
    void sync(){
        boolean visible=Main.yes("quickButton") && !Player.ad() && Player.videoId!=null;
        setVisibility(visible?VISIBLE:GONE);
        int mode=!Engine.active()?0:Engine.ready?2:1;
        int seconds=mode==1?Engine.remainingSeconds():0;
        if(seconds!=remaining){
            remaining=seconds;
            countdown=Engine.timerText(seconds);
            if(seconds>0){
                clock.setTextSize(10.5f*dp);
                float width=clock.measureText(countdown);
                if(width>38*dp)clock.setTextSize(clock.getTextSize()*38*dp/width);
                baseline=17*dp-(clock.ascent()+clock.descent())/2;
            }
            invalidate();
        }
        String lang=UiLanguage.locale().getLanguage();
        if(mode==state && lang.equals(locale))return;
        state=mode;locale=lang;
        setSelected(mode==2);
        setContentDescription(mode==0?UiLanguage.t("Включить закадровый перевод","Start voice-over translation","translateVideo"):
            mode==1?UiLanguage.t("Отменить перевод","Cancel translation"):
            UiLanguage.t("Выключить закадровый перевод","Stop voice-over translation","disableTranslate"));
        setStateDescription(mode==1?UiLanguage.t("Подготовка","Preparing"):mode==2?UiLanguage.t("Вкл.","On"):UiLanguage.t("Выкл.","Off"));
        invalidate();
    }
    @Override protected void onDraw(Canvas canvas){
        float x=getWidth()/2f,y=getHeight()/2f;
        // Keep the glyph aligned with Cast and CC in every state.
        super.onDraw(canvas);
        if(state==1 && remaining>0){
            canvas.drawText(countdown,x,y+baseline,clock);
            return;
        }
        if(state==2)canvas.drawLine(x-5*dp,y+16*dp,x+5*dp,y+16*dp,paint);
        if(state==1){
            float radius=16*dp;
            canvas.drawArc(x-radius,y-radius,x+radius,y+radius,(SystemClock.uptimeMillis()%1100)*360f/1100,100,false,paint);
            if(isShown() && getWindowVisibility()==VISIBLE && getParent() instanceof View && ((View)getParent()).getAlpha()>0)postInvalidateDelayed(32);
        }
    }
}
