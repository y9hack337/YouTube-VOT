package ru.vot;

import java.io.*;
import java.util.*;
import java.util.function.Predicate;
import java.util.zip.*;

/** Read class/member names from the installed YouTube DEX files. Never loads downloaded code. */
final class HostIndex {
    static final String[] MARKERS={
        "Attempting to seek during an ad or non-seekable video",
        "MedialibPlayer.%s() called from event callback, delaying.",
        "player_overlay_playback_controls",
        "Text missing for BottomSheetListMenuItem."
    };
    static Map<String,String> scan(File apk)throws IOException{
        Map<String,String> result=new TreeMap<>();
        boolean[] found=new boolean[MARKERS.length];
        try(ZipFile zip=new ZipFile(apk)){
            Enumeration<? extends ZipEntry> files=zip.entries();
            while(files.hasMoreElements()){
                ZipEntry entry=files.nextElement();
                if(!entry.getName().matches("classes[0-9]*\\.dex") || entry.getSize()>64*1024*1024)continue;
                byte[] data=new byte[(int)entry.getSize()];
                try(DataInputStream input=new DataInputStream(zip.getInputStream(entry))){input.readFully(data);}
                HostIndex dex=new HostIndex(data);
                dex.index(result,found);
                try{dex.timeline(result);}catch(RuntimeException ignored){ /* Optional player layout. */ }
            }
        }
        return result;
    }
    private final byte[] bytes;
    private final int strings,types,fields,methods,protos;
    private int cursor;
    private HostIndex(byte[] data){
        bytes=data;
        strings=i(60); types=i(68); protos=i(76); fields=i(84); methods=i(92);
    }
    private int u(int p){return (bytes[p]&255)|((bytes[p+1]&255)<<8);}
    private int i(int p){return u(p)|(u(p+2)<<16);}
    private int leb(){
        int value=0;
        for(int shift=0;shift<35;shift+=7){
            int b=bytes[cursor++]&255;
            value|=(b&127)<<shift;
            if(b<128)return value;
        }
        throw new IllegalArgumentException("Invalid DEX length");
    }
    private String string(int id){
        int p=i(strings+4*id);
        while(bytes[p++]<0){}
        int end=p;
        while(bytes[end]!=0)end++;
        return new String(bytes,p,end-p,java.nio.charset.StandardCharsets.UTF_8);
    }
    private int lookup(String text){
        int low=0,high=i(56)-1;
        while(low<=high){
            int mid=(low+high)>>>1;
            int order=string(mid).compareTo(text);
            if(order==0)return mid;
            if(order<0)low=mid+1;else high=mid-1;
        }
        return -1;
    }
    private String type(int id){return string(i(types+4*id));}
    private static String name(String descriptor){
        if(!descriptor.startsWith("L"))throw new IllegalArgumentException("Expected class");
        return descriptor.substring(1,descriptor.length()-1).replace('/','.');
    }
    private final class Method {
        final String owner,key,ret;
        final List<String> args=new ArrayList<>();
        final int code,size,access,ownerId;
        Method(int id,int flags,int offset){
            int p=methods+8*id,proto=protos+12*u(p+2);
            ownerId=u(p);owner=type(ownerId);key=string(i(p+4));ret=type(i(proto+4));
            int params=i(proto+8);
            if(params!=0)for(int n=0;n<i(params);n++)args.add(type(u(params+4+n*2)));
            code=offset+16;size=offset==0?0:i(offset+12);access=flags;
        }
        boolean isPublic(){return (access&9)==1;}
        boolean has(String text){return contains(code,size,lookup(text));}
        List<Method> calls(){
            List<Method> list=new ArrayList<>();
            for(int p=code;p<code+size*2-4;p+=2){
                int op=bytes[p]&255;
                if((op>=0x6e && op<=0x72 || op>=0x74 && op<=0x78) && u(p+2)<i(88))
                    list.add(new Method(u(p+2),0,0));
            }
            return list;
        }
    }
    private boolean contains(int start,int count,int id){
        if(id<0)return false;
        for(int p=start;p<start+count*2-2;p+=2){
            if(bytes[p]==26 && u(p+2)==id || bytes[p]==27 && i(p+2)==id)return true;
        }
        return false;
    }
    // The inline bar is the custom child of InlineTimeBarWrapper. Resolve its
    // obfuscated type and track from the actual Canvas implementation.
    private void timeline(Map<String,String> result){
        int wrapper=lookup("Lcom/google/android/apps/youtube/app/common/player/overlay/InlineTimeBarWrapper;");
        int classic=lookup("Lcom/google/android/libraries/youtube/player/features/overlay/timebar/TimeBar;");
        if(wrapper<0 && classic<0)return;
        Set<Integer> inline=new HashSet<>();
        if(wrapper>=0)for(int n=0;n<i(80);n++){
            int f=fields+8*n;
            if(i(types+4*u(f))==wrapper && type(u(f+2)).startsWith("L"))inline.add(u(f+2));
        }
        for(int n=0;n<i(96);n++){
            int def=i(100)+32*n,owner=i(def);
            boolean modern=inline.contains(owner);
            if(!modern && i(types+4*owner)!=classic)continue;
            cursor=i(def+24);
            if(cursor==0)continue;
            int count=leb()+leb(),direct=leb(),virtual=leb();
            for(int j=0;j<count;j++){leb();leb();}
            int id=0;
            for(int j=0;j<direct+virtual;j++){
                if(j==direct)id=0;
                id+=leb();int access=leb(),offset=leb();
                if(offset==0 || j<direct)continue;
                Method m=new Method(id,access,offset);
                if(!m.key.equals(modern?"onDraw":"draw") || !m.args.equals(List.of("Landroid/graphics/Canvas;")))continue;
                List<String> rects=new ArrayList<>();
                String thumb=null;
                for(int p=m.code;p<m.code+m.size*2-8;p+=2){
                    int op=bytes[p]&255;
                    if((op!=0x54 && op!=0x52) || u(p+2)>=i(80))continue;
                    int f=fields+8*u(p+2);
                    if(u(f)!=owner)continue;
                    if(op==0x54 && type(u(f+2)).equals("Landroid/graphics/Rect;"))rects.add(string(i(f+4)));
                    if(op==0x52 && bytes[p+4]==0x71 && u(p+6)<i(88) && type(u(f+2)).equals("I")){
                        Method call=new Method(u(p+6),0,0);
                        if(call.owner.equals("Ljava/lang/Math;") && call.key.equals("max") && call.ret.equals("I"))
                            thumb=string(i(f+4));
                    }
                }
                if(rects.size()<4 || rects.get(0).equals(rects.get(1)))continue;
                // Inline draws a height-adjusted track using the full bounds twice.
                // The classic bar draws the full, buffered and played rectangles in order.
                if(modern && (!rects.get(0).equals(rects.get(2)) || thumb==null))continue;
                if(!modern && (!rects.get(2).equals(rects.get(3)) || rects.get(0).equals(rects.get(2))))continue;
                String prefix=modern?"inline":"classic";
                result.put(prefix+"Bar",name(m.owner));
                result.put(prefix+"Track",rects.get(modern?1:0));
                result.put(prefix+"Thumb",modern?thumb:rects.get(2));
            }
        }
    }
    private void index(Map<String,String> result,boolean[] found){
        int[] ids=new int[MARKERS.length];
        boolean any=false;
        for(int k=0;k<ids.length;k++){ids[k]=lookup(MARKERS[k]);any|=ids[k]>=0;}
        if(!any)return;
        for(int c=0;c<i(96);c++){
            int def=i(100)+32*c;
            cursor=i(def+24);
            if(cursor==0)continue;
            int fieldCount=leb()+leb(),direct=leb(),virtual=leb();
            for(int f=0;f<fieldCount;f++){leb();leb();}
            int first=cursor;
            for(int j=0;j<direct+virtual;j++){
                leb();leb();int offset=leb();
                if(offset==0)continue;
                for(int k=0;k<ids.length;k++){
                    if(!contains(offset+16,i(offset+12),ids[k]))continue;
                    int saved=cursor;
                    try{
                        cursor=first;
                        List<Method> list=new ArrayList<>();
                        int index=0;
                        for(int n=0;n<direct+virtual;n++){
                            if(n==direct)index=0;
                            index+=leb();
                            list.add(new Method(index,leb(),leb()));
                        }
                        Map<String,String> group=resolve(k,list,list.get(j));
                        if(found[k])for(String key:group.keySet())result.remove(key);
                        else result.putAll(group);
                        found[k]=true;
                    }catch(IllegalArgumentException ignored){
                        // Ignore unrelated classes that happen to reference the same string.
                    }finally{cursor=saved;}
                }
            }
        }
    }
    private static Method one(List<Method> list,Predicate<Method> test){
        Method match=null;
        for(Method m:list)if(test.test(m)){
            if(match!=null && (!match.key.equals(m.key)||!match.owner.equals(m.owner)||!match.args.equals(m.args)))
                throw new IllegalArgumentException("Ambiguous member");
            match=m;
        }
        if(match==null)throw new IllegalArgumentException("Missing member");
        return match;
    }
    private Map<String,String> resolve(int kind,List<Method> list,Method anchor){
        Map<String,String> r=new HashMap<>();
        String owner=name(anchor.owner);
        if(kind==0){
            if(!anchor.ret.equals("Z") || anchor.args.size()!=2 || !anchor.args.get(0).equals("J"))throw new IllegalArgumentException();
            r.put("director",owner);r.put("seek",anchor.key);r.put("reason",name(anchor.args.get(1)));
            Method progress=one(list,m->m.isPublic() && m.args.size()==6 && m.args.subList(1,6).equals(Arrays.asList("I","J","J","J","J")));
            String single=progress.args.get(0);
            r.put("progress",progress.key);r.put("single",name(single));
            Method state=one(list,m->m.isPublic() && (m.args.equals(Arrays.asList(single,"I","I")) || m.args.equals(Arrays.asList(single,"I","I","Z"))));
            r.put("state",state.key);r.put("stateArgs",Integer.toString(state.args.size()));
            r.put("content",one(list,m->m.isPublic() && m.args.isEmpty() && m.ret.equals(single)).key);
            r.put("position",one(list,m->m.isPublic() && m.args.isEmpty() && m.ret.equals("J")).key);
            r.put("rate",one(list,m->m.isPublic() && m.args.equals(List.of("F")) && m.ret.equals("V")).key);
            String stage=one(list,m->(m.access&128)!=0 && m.ret.equals("Z") && m.args.size()==1 && m.args.get(0).startsWith("[L")).args.get(0).substring(1);
            r.put("stageType",name(stage));
            r.put("stage",one(list,m->m.isPublic() && m.ret.equals("V") && m.args.equals(List.of(stage))).key);
        }else if(kind==1){
            r.put("media",owner);
            r.put("volume",one(list,m->m.args.equals(List.of("F")) && m.has("setVolume")).key);
            Method load=one(list,m->m.args.size()==1 && m.has("loadVideo"));
            r.put("load",load.key);r.put("loadArg",name(load.args.get(0)));
            r.put("actualRate",one(list,m->m.isPublic() && m.args.isEmpty() && m.ret.equals("F")).key);
        }else if(kind==2){
            r.put("controls",owner);
            Method inflate=one(list,m->m.isPublic() && m.ret.equals("V") && m.args.isEmpty() && m.size>1800);
            r.put("inflate",inflate.key);
            for(int p=inflate.code;p<inflate.code+80;p+=2){
                if(bytes[p]!=0x54 || u(p+2)>=i(80))continue;
                int f=fields+8*u(p+2);
                if(type(u(f)).equals(anchor.owner) && type(u(f+2)).equals("Landroid/view/View;")){
                    r.put("root",string(i(f+4)));break;
                }
            }
            if(!r.containsKey("root"))throw new IllegalArgumentException();
        }else{
            if(!anchor.ret.equals("Lj$/util/Optional;") || !anchor.args.isEmpty())throw new IllegalArgumentException();
            r.put("builder",owner);r.put("build",anchor.key);
            r.put("dismiss",one(list,m->m.isPublic() && m.ret.equals("V") && m.args.isEmpty() && m.size==8).key);
            String entry=one(list,m->(m.access&2)!=0 && m.args.size()==1 && m.ret.startsWith("L")).ret;
            r.put("entry",name(entry));
            List<Method> calls=anchor.calls();
            Method binder=one(calls,m->m.args.size()==3 && m.args.get(0).equals("I") && m.args.get(1).startsWith("L") && m.args.get(2).equals("Z") && m.ret.startsWith("L"));
            String section=binder.args.get(1);
            r.put("adapter",name(binder.owner));r.put("bind",binder.key);r.put("section",name(section));
            r.put("wrapper",name(one(calls,m->m.key.equals("<init>") && m.args.equals(List.of(section))).owner));
            r.put("rows",name(one(calls,m->m.key.equals("add") && !m.owner.contains("/") && m.args.equals(List.of("Ljava/lang/Object;"))).owner));
            for(int id=0;id<i(88);id++){
                int proto=protos+12*u(methods+id*8+2);
                if(i(proto+4)!=anchor.ownerId)continue;
                Method f=new Method(id,0,0);
                if(f.args.size()==4 && f.args.get(0).equals("Ljava/lang/String;") && f.args.get(2).equals("Ljava/util/Set;") && f.args.get(3).equals("I")){
                    if(r.containsKey("factory"))throw new IllegalArgumentException();
                    r.put("factory",name(f.owner));r.put("create",f.key);r.put("model",name(f.args.get(1)));
                }
            }
        }
        return r;
    }
}
