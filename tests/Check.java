package ru.vot;

import java.util.Arrays;
import java.io.IOException;

public class Check {
    static void checkSegments(){
        SkipPlan plan=new SkipPlan();
        int[] modes=new int[SkipPlan.KEYS.length];
        modes[0]=SkipPlan.AUTO;modes[1]=SkipPlan.ASK;
        plan.add("sponsor",8,15,30);
        plan.add("sponsor",5,9,30);
        plan.add("selfpromo",2,6,0);
        plan.add("intro",0,20,30);
        plan.add("sponsor",1,28,40);
        plan.add("sponsor",-1,4,30);
        plan.add("sponsor",Double.NaN,3,30);
        plan.add("sponsor",20,18,30);
        plan.add("unknown",0,29,30);
        plan.sort();
        if(plan.segments.size()!=5 || plan.at(1000,30000,modes)!=null ||
                plan.at(2000,30000,modes).category!=1 || plan.at(5000,30000,modes).end!=15000 ||
                plan.at(14950,30000,modes)!=null || plan.at(15000,30000,modes)!=null ||
                plan.at(6000,0,modes)!=null)throw new AssertionError("Skip plan");
    }
    static void checkHold(){
        PlaybackRate clock=new PlaybackRate();
        for(float base:new float[]{.75f,1f,1.25f,1.5f}){
            clock.reset();
            long pos=2000;
            for(int t=0;t<=5000;t+=50){
                if(t>0)pos+=t>1000 && t<=4000?100:Math.round(base*50);
                float speed=clock.update(t,pos,base);
                if(t<=1000 && speed!=base || t>=1200 && t<=4000 && speed!=2 || t>=4100 && speed!=base)
                    throw new AssertionError("Hold "+base+" at "+t+": "+speed);
            }
        }
        clock.reset();
        if(clock.update(0,0,1)!=1 || clock.update(100,200,1)!=1 || clock.update(200,300,1)!=1 ||
            clock.update(300,13000,1)!=1 || clock.update(400,200,1)!=1 || clock.update(500,400,2)!=2 ||
            clock.update(550,450,1)!=1)throw new AssertionError("Seek or explicit rate");
    }
    public static void main(String[] args) throws Exception {
        checkHold();
        checkSegments();
        String id="jNQXAC9IVRw";
        byte[] bytes=Vot.videoBody(id,19,"Me at the zoo","en","ru",true);
        Proto p=Proto.parse(bytes);
        if(!p.text(3).equals(Vot.link(id)) || p.number(18)!=1 || p.number(16)!=2 || !p.text(19).equals("Me at the zoo")) throw new AssertionError();
        try {Proto.parse(Arrays.copyOf(bytes,bytes.length-1)); throw new AssertionError();}catch(IOException ok){}
        System.out.println("Request "+java.util.Base64.getEncoder().encodeToString(bytes)+" "+Vot.sign(bytes));
        System.out.println("Chunk "+java.util.Base64.getEncoder().encodeToString(Vot.part(id,"job","file",1,true,new byte[]{1,2,-1})));
        if(args.length==0){
            Ducking duck=new Ducking();
            for(int t=0;t<270;t++){
                float rms=t>=200 && t<220?Float.NaN:t>=5 && t<38 || t>=90 && t<115?.09f:0;
                float level=duck.step(1000+t*50,rms,.15f,true);
                System.out.println(Math.round(level*100));
            }
            return;
        }
        Vot client=new Vot(Vot.DIRECT);
        client.session();
        System.out.println("Session OK");
        Proto result=client.video(id,19,"Me at the zoo","en","ru",false,null);
        System.out.println("Translation status="+result.number(4)+" lang="+result.text(8)+" audio="+result.text(1).startsWith("https://")+" message="+result.text(9));
        if(!result.text(1).isEmpty()) System.out.println("Audio host "+new java.net.URL(result.text(1)).getHost());
        Proto sub=client.subtitles(id,"en");
        System.out.println("Subtitles="+sub.list(2).size());
        for(Proto track:sub.list(2))System.out.println(track.text(1)+" "+track.text(4));
    }
}
