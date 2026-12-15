package ru.vot;

/** Same gate and attack/release constants as VOT SMART_DUCKING_DEFAULT_CONFIG. */
final class Ducking {
    private double envelope;
    private boolean gate;
    private long tick, sound, missing;
    private float level=1;
    void reset(){envelope=0;gate=false;tick=sound=missing=0;level=1;}
    float step(long now, float rms, float target, boolean audible){
        long dt=tick==0?0:Math.max(0,Math.min(250,now-tick));
        tick=now;
        boolean known=Float.isFinite(rms);
        double input=audible && known?Math.min(1,Math.max(0,rms)):0;
        envelope+=(input-envelope)*-Math.expm1(-dt/(input>envelope?60d:240d));
        if(!audible){
            missing=0;gate=gate && now-sound<=520;
        }else if(!known){
            if(missing==0)missing=now;
            if(gate || now-missing>=200){gate=true;sound=now;}
        }else {
            missing=0;
            if(envelope>=(gate?.009:.012)){gate=true;sound=now;}
            else if(now-sound>520)gate=false;
        }
        double wanted=gate?target:1;
        double delta=(wanted-level)*-Math.expm1(-dt/(wanted<level?110d:600d));
        double next=level+Math.max(-3.5*dt/1000,Math.min(.9*dt/1000,delta));
        level=(float)(wanted<level?Math.max(wanted,Math.floor(next*100+1e-5)/100):
            Math.min(wanted,Math.ceil(next*100-1e-5)/100));
        return level;
    }
}
