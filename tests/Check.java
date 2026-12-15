package ru.vot;

import java.util.Arrays;
import java.io.IOException;

public class Check {
    public static void main(String[] args) throws Exception {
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
