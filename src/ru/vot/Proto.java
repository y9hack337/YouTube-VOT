package ru.vot;

import java.io.*;
import java.util.*;
import static java.nio.charset.StandardCharsets.UTF_8;

/** Wire types used by the VOT 1.11.12.3 messages. */
final class Proto {
    private final ByteArrayOutputStream out = new ByteArrayOutputStream();
    private final Map<Integer,List<Object>> fields = new HashMap<>();

    private Proto var(long n) {
        while ((n & ~127L) != 0) { out.write(128 | (int)(n & 127)); n >>>= 7; }
        out.write((int)n);
        return this;
    }
    Proto num(int key, int n) { return n == 0 ? this : var(key*8).var(n); }
    Proto decimal(int key, double n) {
        var(key*8+1);
        long bits = Double.doubleToRawLongBits(n);
        for (int i=0; i<8; i++) out.write((int)(bits >>> (8*i)));
        return this;
    }
    Proto str(int key, String s) { return s==null || s.isEmpty() ? this : data(key,s.getBytes(UTF_8)); }
    Proto data(int key, byte[] bytes) {
        var(key*8+2).var(bytes.length);
        out.write(bytes,0,bytes.length);
        return this;
    }
    byte[] bytes() { return out.toByteArray(); }

    private static long read(ByteArrayInputStream in) throws IOException {
        long result=0;
        for(int shift=0; shift<64; shift+=7) {
            int b=in.read();
            if(b<0) throw new EOFException();
            result |= (long)(b & 127) << shift;
            if(b<128) return result;
        }
        throw new IOException("Некорректное число protobuf");
    }
    static Proto parse(byte[] bytes) throws IOException {
        Proto result=new Proto();
        ByteArrayInputStream in=new ByteArrayInputStream(bytes);
        int fields=0;
        while(in.available()>0) {
            int tag=(int)read(in);
            if(tag<8 || ++fields>10000) throw new IOException("Некорректный ответ VOT");
            Object value;
            switch(tag&7) {
                case 0: value=(int)read(in); break;
                case 1: case 5:
                    int fixed=(tag&7)==1 ? 8:4;
                    if(in.skip(fixed)!=fixed) throw new EOFException();
                    continue;
                case 2:
                    long n=read(in);
                    if(n<0 || n>in.available()) throw new EOFException();
                    byte[] buf=new byte[(int)n];
                    if(n>0 && in.read(buf)!=(int)n) throw new EOFException();
                    value=buf;
                    break;
                default: throw new IOException("Неизвестный тип protobuf");
            }
            result.fields.computeIfAbsent(tag>>>3,k->new ArrayList<>()).add(value);
        }
        return result;
    }
    private Object last(int key) {
        List<Object> all=fields.get(key);
        return all==null ? null : all.get(all.size()-1);
    }
    int number(int key) { Object v=last(key); return v instanceof Integer ? (int)v : 0; }
    String text(int key) { Object v=last(key); return v instanceof byte[] ? new String((byte[])v,UTF_8):""; }
    List<Proto> list(int key) throws IOException {
        List<Proto> result=new ArrayList<>();
        for(Object obj:fields.getOrDefault(key,Collections.emptyList()))
            if(obj instanceof byte[]) result.add(parse((byte[])obj));
        return result;
    }
}
