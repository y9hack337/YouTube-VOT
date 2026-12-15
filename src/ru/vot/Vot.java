package ru.vot;

import java.io.*;
import java.net.*;
import java.util.*;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import static java.nio.charset.StandardCharsets.UTF_8;

/** Android/JVM port of @vot.js/core YandexProvider and VOTWorkerProvider. */
final class Vot {
    static final String DIRECT="api.browser.yandex.ru", WORKER="vot-worker.vtrans.eu.cc";
    static final String UA="Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/150.0.0.0 YaBrowser/26.8.0.0 Safari/537.36";
    final String host;
    private String uuid, key;
    private long expires;
    Vot(String host) {
        if(!host.matches("(?i)[a-z0-9][a-z0-9.-]*\\.[a-z]{2,}")) throw new IllegalArgumentException("Проверьте адрес прокси");
        this.host=host;
    }
    static String sign(byte[] data) throws Exception {
        Mac mac=Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec("bt8xH3VOlb4mqf0nqAibnDOoiPlXsisf".getBytes(UTF_8),"HmacSHA256"));
        StringBuilder s=new StringBuilder();
        for(byte b:mac.doFinal(data)) s.append(Integer.toHexString((b&255)|256).substring(1));
        return s.toString();
    }
    static byte[] read(String url, String method, Map<String,String> headers, byte[] body, int limit) throws IOException {
        URL target=new URL(url);
        if(!"https".equals(target.getProtocol()) || target.getUserInfo()!=null) throw new IOException("Ожидался HTTPS");
        HttpURLConnection c=(HttpURLConnection)target.openConnection();
        try {
            c.setInstanceFollowRedirects(false);
            c.setUseCaches(false);
            c.setConnectTimeout(9000);
            c.setReadTimeout(18000);
            c.setRequestMethod(method);
            for(Map.Entry<String,String> e:headers.entrySet()) c.setRequestProperty(e.getKey(),e.getValue());
            if(body!=null) {
                c.setDoOutput(true);
                c.setFixedLengthStreamingMode(body.length);
                try(OutputStream o=c.getOutputStream()){o.write(body);}
            }
            int code=c.getResponseCode();
            if(code!=200) throw new IOException("HTTP "+code+" · "+target.getHost());
            try(InputStream in=c.getInputStream(); ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] buf=new byte[16384];
                for(int n;(n=in.read(buf))!=-1;) {
                    if(Thread.currentThread().isInterrupted()) throw new InterruptedIOException();
                    if(out.size()+n>limit) throw new IOException("Слишком большой ответ");
                    out.write(buf,0,n);
                }
                return out.toByteArray();
            }
        } finally { c.disconnect(); }
    }
    static String get(String url) throws IOException {
        return new String(read(url,"GET",Collections.emptyMap(),null,12*1024*1024),UTF_8);
    }
    private static String quote(String s) {
        return "\""+s.replace("\\","\\\\").replace("\"","\\\"").replace("\n","\\n").replace("\r","\\r")+"\"";
    }
    private byte[] request(String path, byte[] body, String token, String method) throws Exception {
        boolean json=path.endsWith("fail-audio-js");
        String prefix=path.startsWith("/video-subtitles")?"Vsubs":"Vtrans";
        Map<String,String> h=new LinkedHashMap<>();
        h.put("User-Agent",UA);
        h.put("Content-Type",json?"application/json":"application/x-protobuf");
        h.put("Accept",h.get("Content-Type"));
        h.put("Accept-Language","en");
        h.put("Pragma","no-cache");
        h.put("Cache-Control","no-cache");
        if(!json) h.put(prefix+"-Signature",sign(body));
        if(!json && !path.equals("/session/create")) {
            if(key==null || System.currentTimeMillis()>=expires) session();
            String value=uuid+":"+path+":26.8.1.1024";
            h.put("Sec-"+prefix+"-Sk",key);
            h.put("Sec-"+prefix+"-Token",sign(value.getBytes(UTF_8))+":"+value);
        }
        if(token!=null && !token.isEmpty()) {
            if(!DIRECT.equals(host) || !path.equals("/video-translation/translate")) throw new IOException("Для входа отключите прокси");
            h.put("Authorization","OAuth "+token);
        }
        if(!DIRECT.equals(host)) {
            StringBuilder s=new StringBuilder("{\"headers\":{");
            for(Map.Entry<String,String> e:h.entrySet()) {
                if(s.length()>12)s.append(',');
                s.append(quote(e.getKey())).append(':').append(quote(e.getValue()));
            }
            s.append("},\"body\":");
            if(json) s.append(quote(new String(body,UTF_8)));
            else {
                s.append('[');
                for(int i=0;i<body.length;i++) {if(i>0)s.append(','); s.append(body[i]&255);}
                s.append(']');
            }
            body=s.append('}').toString().getBytes(UTF_8);
            h.clear();
            h.put("Content-Type","application/json");
        }
        return read("https://"+host+path,method,h,body,1024*1024);
    }
    void session() throws Exception {
        uuid=UUID.randomUUID().toString().replace("-","").toUpperCase(Locale.ROOT);
        Proto p=Proto.parse(request("/session/create",new Proto().str(1,uuid).str(2,"video-translation").bytes(),null,"POST"));
        key=p.text(1);
        if(key.isEmpty()) throw new IOException("Не удалось создать сеанс Яндекса");
        expires=System.currentTimeMillis()+Math.max(1,p.number(2)-5)*1000L;
    }
    static String link(String id) {
        if(id==null || !id.matches("[A-Za-z0-9_-]{11}")) throw new IllegalArgumentException("Откройте видео");
        return "https://youtu.be/"+id;
    }
    static byte[] videoBody(String id,int seconds,String title,String from,String to,boolean lively) {
        return new Proto().str(3,link(id)).num(5,1).decimal(6,seconds>0?seconds:310).num(7,1).str(8,from)
            .str(14,to).num(15,1).num(16,2).num(18,lively?1:0).str(19,title).bytes();
    }
    Proto video(String id,int seconds,String title,String from,String to,boolean lively,String token) throws Exception {
        return Proto.parse(request("/video-translation/translate",videoBody(id,seconds,title,from,to,lively),lively?token:null,"POST"));
    }
    void serverAudio(String id,String job) throws Exception {
        String url=link(id);
        request("/video-translation/fail-audio-js",("{\"video_url\":"+quote(url)+"}").getBytes(UTF_8),null,"PUT");
        Proto info=new Proto().str(1,"fallback-empty-audio:video-translation:"+id);
        audio(id,job,info);
    }
    void audio(String id,String job,Proto info) throws Exception {
        request("/video-translation/audio",new Proto().str(1,job).str(2,link(id)).data(6,info.bytes()).bytes(),null,"PUT");
    }
    void upload(String id,String job,String source) throws Exception {
        URL url=new URL(source);
        if(!DIRECT.equals(host) || !"https".equals(url.getProtocol()) || !url.getHost().endsWith(".googlevideo.com")
            || url.getUserInfo()!=null || !url.getPath().equals("/videoplayback")) throw new IOException();
        HttpURLConnection c=(HttpURLConnection)url.openConnection();
        c.setConnectTimeout(9000);c.setReadTimeout(20000);c.setInstanceFollowRedirects(false);
        try {
            if(c.getResponseCode()!=200 || c.getContentType()==null || !c.getContentType().startsWith("audio/"))throw new IOException();
            long left=c.getContentLengthLong();
            if(left<=0)throw new IOException();
            String file="random-android_api-"+UUID.randomUUID();
            try(InputStream in=c.getInputStream()){
                for(int index=0;left>0;index++){
                    byte[] bytes=new byte[(int)Math.min(left,5295308)];
                    for(int offset=0;offset<bytes.length;){
                        if(Thread.currentThread().isInterrupted())throw new InterruptedException();
                        int n=in.read(bytes,offset,bytes.length-offset);
                        if(n<0)throw new EOFException();
                        offset+=n;
                    }
                    left-=bytes.length;
                    byte[] body=part(id,job,file,index,left==0,bytes);
                    for(int retry=0;;retry++){
                        if(Thread.currentThread().isInterrupted())throw new InterruptedException();
                        try{request("/video-translation/audio",body,null,"PUT");break;}
                        catch(IOException err){if(retry>=2)throw err;Thread.sleep(1500);}
                    }
                }
            }
        } finally {c.disconnect();}
    }
    static byte[] part(String id,String job,String file,int index,boolean last,byte[] bytes){
        Proto data=new Proto().data(2,bytes).num(1,index);
        Proto chunk=new Proto().data(1,data.bytes()).num(2,last?index+1:0).str(3,file).num(4,1);
        return new Proto().str(1,job).str(2,link(id)).data(4,chunk.bytes()).bytes();
    }
    Proto subtitles(String id,String from) throws Exception {
        return Proto.parse(request("/video-subtitles/get-subtitles",new Proto().str(1,link(id)).str(2,from).bytes(),null,"POST"));
    }
    Proto stream(String id,String from,String to) throws Exception {
        return Proto.parse(request("/stream-translation/translate-stream",new Proto().str(1,link(id)).str(2,from).str(3,to).num(5,1).bytes(),null,"POST"));
    }
    void ping(int ping) throws Exception {
        request("/stream-translation/ping-stream",new Proto().num(1,ping).bytes(),null,"POST");
    }
}
