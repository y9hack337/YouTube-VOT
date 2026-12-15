package ru.vot;

/** Reconcile the player's reported speed with a temporary 2x hold. */
final class PlaybackRate {
    private long at=-1, position;
    private float reported;
    private int doubleSamples;
    private boolean held;

    void reset(){
        at=-1;
        doubleSamples=0;
        held=false;
    }

    float update(long now,long pos,float rate){
        long elapsed=now-at, advanced=pos-position;
        if(at<0 || rate!=reported || elapsed<0 || elapsed>450 || advanced<0 || advanced>elapsed*4+100){
            reset();
            reported=rate;
        }else if(elapsed<45){
            return held?2f:rate;
        }else{
            // A single seek or a batched timestamp must not be interpreted as a hold.
            if(rate<1.9f && Math.abs(advanced-2*elapsed)<=elapsed*.14f){
                if(++doubleSamples>=2)held=true;
            }else{
                doubleSamples=0;
                if(Math.abs(advanced-2*elapsed)>elapsed*.23f)held=false;
            }
        }
        at=now;
        position=pos;
        return held?2f:rate;
    }
}
