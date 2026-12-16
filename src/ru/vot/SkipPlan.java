package ru.vot;

import java.util.*;

/** Times are milliseconds. Only skip actions for the current video enter this list. */
final class SkipPlan {
    static final int OFF=0, ASK=1, AUTO=2;
    static final String[] KEYS={"sponsor","selfpromo","interaction","intro","outro","preview","music_offtopic","filler","hook"};
    static final class Segment {
        final int category;
        final long start,end,duration;
        Segment(int category,long start,long end,long duration){
            this.category=category;this.start=start;this.end=end;this.duration=duration;
        }
        boolean valid(long length){
            return length>0 && start<length && end<=length+1500 && (duration==0 || Math.abs(length-duration)<=2000);
        }
    }

    final List<Segment> segments=new ArrayList<>();
    void add(String category,double start,double end,double duration){
        int index=Arrays.asList(KEYS).indexOf(category);
        if(index<0 || !Double.isFinite(start) || !Double.isFinite(end) || !Double.isFinite(duration)
            || duration<0 || start<0 || end-start<.25 || end>604800)return;
        segments.add(new Segment(index,Math.round(start*1000),Math.round(end*1000),Math.round(duration*1000)));
    }
    void sort(){segments.sort(Comparator.comparingLong(s->s.start));}

    Segment at(long pos,long length,int[] modes){
        Segment first=null;
        long end=0;
        for(Segment s:segments){
            if(s.start>Math.max(pos,end))break;
            if(!s.valid(length) || s.end<=pos || modes[s.category]==OFF)continue;
            if(first==null || (s.start<=pos && modes[first.category]==ASK && modes[s.category]==AUTO)){
                first=s;
                end=s.end;
            }
            if(modes[s.category]==AUTO)end=Math.max(end,s.end);
        }
        if(first==null || end-pos<200)return null;
        return end==first.end?first:new Segment(first.category,first.start,end,length);
    }
}
