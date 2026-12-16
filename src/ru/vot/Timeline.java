package ru.vot;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.view.View;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.WeakHashMap;

/** Draw directly on the player's existing Canvas. No additional touch targets. */
final class Timeline {
    // Same order as SkipPlan.KEYS and the category legend.
    static final int[] COLORS={0xff00d65f,0xffffcf32,0xffd675ff,0xff00d5f7,0xff398aff,
        0xff3ce1ad,0xffff79b7,0xff916bff,0xffff8c38};
    private static final WeakHashMap<View,Boolean> bars=new WeakHashMap<>();
    private static final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private static SkipPlan visible;
    private static long duration;
    final Method draw;
    private final Field track,thumb;
    private final boolean inline;

    Timeline(HostApi api,boolean inline)throws ReflectiveOperationException{
        this.inline=inline;
        String prefix=inline?"inline":"classic";
        Class<?> bar=api.type(prefix+"Bar");
        draw=bar.getDeclaredMethod(inline?"onDraw":"draw",Canvas.class);
        track=bar.getDeclaredField(api.key(prefix+"Track"));
        thumb=bar.getDeclaredField(api.key(prefix+"Thumb"));
        if(!View.class.isAssignableFrom(bar) || draw.getReturnType()!=void.class ||
                track.getType()!=Rect.class || thumb.getType()!=(inline?int.class:Rect.class))
            throw new NoSuchFieldException(prefix+"Bar");
        track.setAccessible(true);
        thumb.setAccessible(true);
    }

    static void refresh(){
        SkipPlan next=SponsorBlock.markers();
        long length=next==null?0:Player.durationMs;
        if(next==visible && duration==length)return;
        visible=next;duration=length;
        for(View bar:bars.keySet())if(bar!=null && bar.isAttachedToWindow())bar.postInvalidateOnAnimation();
    }

    void render(View bar,Canvas canvas)throws IllegalAccessException{
        if(!bars.containsKey(bar))bars.put(bar,Boolean.TRUE);
        SkipPlan plan=SponsorBlock.markers();
        if(plan==null || !bar.isShown() || bar.getAlpha()<=0)return;
        Rect bounds=(Rect)track.get(bar);
        if(bounds==null || bounds.isEmpty() || bounds.left<0 || bounds.right>bar.getWidth() ||
                bounds.top<0 || bounds.bottom>bar.getHeight() || bounds.width()<bounds.height()*4)return;
        float dp=bar.getResources().getDisplayMetrics().density;
        Rect progress=inline?null:(Rect)thumb.get(bar);
        if(!inline && progress==null)return;
        int x=inline?thumb.getInt(bar):progress.right;
        paintSegments(canvas,bounds,x,dp,Player.durationMs,plan);
    }

    static void paintSegments(Canvas canvas,Rect bounds,int thumbX,float dp,long length,SkipPlan plan){
        if(length<=0 || bounds.isEmpty())return;
        int saved=canvas.save();
        try{
            canvas.clipRect(bounds);
            float margin=Math.max(5*dp,bounds.height()*.75f);
            if(thumbX>=bounds.left && thumbX<=bounds.right)
                canvas.clipOutRect(thumbX-margin,bounds.top,thumbX+margin,bounds.bottom);
            float radius=bounds.height()*.5f;
            float scale=(float)bounds.width()/length;
            float minimum=Math.max(2f,dp*1.5f);
            for(int i=0;i<plan.segments.size();i++){
                SkipPlan.Segment segment=plan.segments.get(i);
                if(!segment.valid(length))continue;
                float left=bounds.left+segment.start*scale;
                float right=Math.min(bounds.right,bounds.left+segment.end*scale);
                if(right-left<minimum){
                    left=Math.max(bounds.left,Math.min(bounds.right-minimum,(left+right-minimum)*.5f));
                    right=left+minimum;
                }
                paint.setColor(COLORS[segment.category]);
                float corner=Math.min(radius,(right-left)*.5f);
                canvas.drawRoundRect(left,bounds.top,right,bounds.bottom,corner,corner,paint);
            }
        }finally{canvas.restoreToCount(saved);}
    }
}
