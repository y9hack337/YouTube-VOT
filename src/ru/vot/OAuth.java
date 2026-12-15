package ru.vot;

import android.net.Uri;
import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.SecureRandom;
import java.util.Base64;

/** Login endpoint and callback used by VOT 1.11.12.3. Never log these URIs. */
final class OAuth {
    static final String SITE="https://rust-server-531j.onrender.com";
    private static final String CLIENT="331eef9fe3fd4382a051897d5275170e";
    static String state(){
        byte[] bytes=new byte[32];
        new SecureRandom().nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
    static Uri start(String state)throws IOException{
        HttpURLConnection c=(HttpURLConnection)new URL(SITE+"/v1/auth/handle").openConnection();
        c.setInstanceFollowRedirects(false);
        c.setUseCaches(false);
        c.setConnectTimeout(12000);
        c.setReadTimeout(25000);
        try{
            int code=c.getResponseCode();
            if(code<300 || code>=400)throw new IOException();
            return authorize(c.getHeaderField("Location"),state);
        }finally{c.disconnect();}
    }
    static Uri authorize(String location,String state)throws IOException{
        if(location==null)throw new IOException();
        Uri u=Uri.parse(location);
        if(!"https".equals(u.getScheme()) || !"oauth.yandex.ru".equals(u.getEncodedAuthority()) ||
            !"/authorize".equals(u.getEncodedPath()) || !CLIENT.equals(u.getQueryParameter("client_id")) ||
            !"token".equals(u.getQueryParameter("response_type")) || u.getQueryParameter("state")!=null ||
            u.getQueryParameter("redirect_uri")!=null || u.getFragment()!=null)throw new IOException();
        return u.buildUpon().appendQueryParameter("state",state).build();
    }
    static boolean callback(Uri uri){
        return "https".equals(uri.getScheme()) && "rust-server-531j.onrender.com".equals(uri.getEncodedAuthority())
            && "/auth/callback".equals(uri.getEncodedPath());
    }
    static String response(Uri uri,String expected){
        if(!callback(uri) || expected==null || expected.isEmpty() || uri.getEncodedFragment()==null)return null;
        Uri params=Uri.parse("https://localhost/?"+uri.getEncodedFragment());
        if(!expected.equals(params.getQueryParameter("state")))return null;
        String token=params.getQueryParameter("access_token"),seconds=params.getQueryParameter("expires_in");
        if(token==null || !token.matches("[A-Za-z0-9._~+/=-]{16,2048}") || seconds==null || !seconds.matches("[1-9][0-9]{0,8}"))return null;
        return "access_token="+Uri.encode(token)+"&expires_in="+seconds;
    }
}
