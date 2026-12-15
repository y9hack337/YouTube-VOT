package ru.vot;

import android.media.*;
import java.net.*;
import java.io.*;
import java.nio.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.*;

/**
 * Shared, seekable translation audio for MediaPlayer and the RMS decoder.
 * Bounded memory and no copies on disk. No audio from the microphone or other apps.
 */
final class Narration {
    private static final int PAGE=128*1024;
    private static final Pattern RANGE=Pattern.compile("bytes (\\d+)-(\\d+)/(\\d+)");
    private final URL url;
    private long length;
    private final Map<Long,byte[]> cache=new LinkedHashMap<Long,byte[]>(32,.75f,true){
        protected boolean removeEldestEntry(Map.Entry<Long,byte[]> eldest){return size()>24;}
    };
    private final Map<Long,Float> rms=new ConcurrentHashMap<>();
    private volatile long position;
    private volatile boolean closed;
    private volatile HttpURLConnection pending;
    private Future<?> decoder;
    Narration(String path) throws IOException {
        url=new URL(path);
        String host=url.getHost().toLowerCase(Locale.ROOT);
        if(!"https".equals(url.getProtocol()) || url.getUserInfo()!=null ||
            !(host.endsWith(".yandex.net")||host.endsWith(".yandex.ru")))throw new IOException();
        page(0);
    }
    private synchronized byte[] page(long offset)throws IOException{
        if(closed)throw new InterruptedIOException();
        byte[] found=cache.get(offset);
        if(found!=null)return found;
        HttpURLConnection c=(HttpURLConnection)url.openConnection();
        c.setConnectTimeout(5000);c.setReadTimeout(6000);c.setInstanceFollowRedirects(false);
        c.setRequestProperty("Accept-Encoding","identity");
        c.setRequestProperty("Range","bytes="+offset+"-"+(offset+PAGE-1));
        pending=c;
        try {
            if(closed || c.getResponseCode()!=206)throw new IOException();
            Matcher header=RANGE.matcher(String.valueOf(c.getHeaderField("Content-Range")));
            if(!header.matches() || Long.parseLong(header.group(1))!=offset)throw new IOException();
            long size=Long.parseLong(header.group(3));
            if(size<=offset || (length!=0 && size!=length))throw new IOException();
            length=size;
            byte[] data=new byte[(int)Math.min(PAGE,length-offset)];
            if(Long.parseLong(header.group(2))!=offset+data.length-1)throw new IOException();
            try(DataInputStream in=new DataInputStream(c.getInputStream())){in.readFully(data);}
            cache.put(offset,data);
            return data;
        }finally{pending=null;c.disconnect();}
    }
    MediaDataSource reader(){
        return new MediaDataSource(){
            public long getSize(){return length;}
            public int readAt(long pos,byte[] buf,int off,int count)throws IOException{
                if(count==0)return 0;
                if(pos<0 || pos>=length || closed)return -1;
                int start=(int)(pos%PAGE);
                byte[] data=page(pos-start);
                int n=Math.min(count,data.length-start);
                System.arraycopy(data,start,buf,off,n);
                return n;
            }
            public void close(){}
        };
    }
    void close(){
        closed=true;
        if(decoder!=null)decoder.cancel(true);
        HttpURLConnection c=pending;
        if(c!=null)Main.pool.execute(c::disconnect);
    }
    float level(long ms){
        position=ms;
        if(decoder==null && !closed)decoder=Main.pool.submit(this::analyze);
        return rms.getOrDefault(ms/50,Float.NaN);
    }
    private void analyze(){
        MediaExtractor extractor=new MediaExtractor();
        MediaCodec codec=null;
        try{
            extractor.setDataSource(reader());
            if(extractor.getTrackCount()==0)return;
            MediaFormat format=extractor.getTrackFormat(0);
            String mime=format.getString(MediaFormat.KEY_MIME);
            if(mime==null || !mime.startsWith("audio/"))return;
            extractor.selectTrack(0);
            codec=MediaCodec.createDecoderByType(mime);
            codec.configure(format,null,null,0);
            codec.start();
            MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
            long last=0,previous=0;
            boolean eos=false,done=false;
            while(!closed && !Thread.currentThread().isInterrupted()){
                long now=position;
                if(now<previous-100 || now-last>2300 && !done){
                    extractor.seekTo(Math.max(0,now-300)*1000,MediaExtractor.SEEK_TO_PREVIOUS_SYNC);
                    codec.flush();rms.clear();eos=done=false;last=now;
                }
                previous=now;
                if(last>now+1300 || done){Thread.sleep(90);continue;}
                if(!eos){
                    int slot=codec.dequeueInputBuffer(5000);
                    if(slot>=0){
                        ByteBuffer input=codec.getInputBuffer(slot);
                        int size=extractor.readSampleData(input,0);
                        if(size<0){codec.queueInputBuffer(slot,0,0,0,MediaCodec.BUFFER_FLAG_END_OF_STREAM);eos=true;}
                        else{
                            codec.queueInputBuffer(slot,0,size,extractor.getSampleTime(),0);
                            extractor.advance();
                        }
                    }
                }
                int slot=codec.dequeueOutputBuffer(info,5000);
                if(slot<0)continue;
                try{
                    done=(info.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0;
                    if(info.size<2)continue;
                    ByteBuffer out=codec.getOutputBuffer(slot).order(ByteOrder.nativeOrder());
                    out.position(info.offset);out.limit(info.offset+info.size);
                    double sum=0;int samples=0;
                    while(out.remaining()>=2){
                        double v=out.getShort()/32768d;
                        sum+=v*v;samples++;
                    }
                    last=info.presentationTimeUs/1000;
                    float value=(float)Math.sqrt(sum/Math.max(1,samples));
                    if(rms.isEmpty())Main.log("Narration RMS ready");
                    rms.merge(last/50,value,Math::max);
                    if(rms.size()>160)rms.keySet().removeIf(t->t<now/50-32);
                } finally{codec.releaseOutputBuffer(slot,false);}
            }
        } catch(Exception e){
            if(!closed)Main.log("RMS unavailable: "+e.getClass().getSimpleName());
        } finally{
            if(codec!=null)codec.release();
            extractor.release();
        }
    }
}
