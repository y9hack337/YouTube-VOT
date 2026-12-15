package ru.vot;

import android.app.*;
import android.content.pm.ApplicationInfo;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import androidx.webkit.WebSettingsCompat;
import androidx.webkit.WebViewFeature;
import java.util.concurrent.*;

/** Dedicated VOT origin and cookie store, detached from YouTube and the system browser. */
public final class LoginActivity extends Activity {
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private WebView web;
    private TextView host,notice;
    private ProgressBar progress;
    private LinearLayout root;
    private ResultReceiver receiver;
    private String state;
    private long started;
    private boolean done;
    private int dp(int d){return Math.round(d*getResources().getDisplayMetrics().density);}

    @Override protected void onCreate(Bundle saved){
        super.onCreate(saved);
        boolean demo="ru.vot.test".equals(getPackageName()) && (getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE)!=0;
        if(!"com.google.android.youtube".equals(getCallingPackage()) && !(demo && getPackageName().equals(getCallingPackage()))){
            finish();return;
        }
        receiver=getIntent().getParcelableExtra("receiver");
        if(receiver==null){finish();return;}
        if(!demo)getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.WHITE);
        root.setOnApplyWindowInsetsListener((v,insets)->{
            Insets safe=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
            v.setPadding(safe.left,safe.top,safe.right,safe.bottom);return insets;
        });
        LinearLayout bar=new LinearLayout(this);bar.setGravity(Gravity.CENTER_VERTICAL);
        TextView close=new TextView(this);close.setText("×");close.setTextSize(26);close.setGravity(Gravity.CENTER);
        close.setContentDescription("Закрыть");close.setOnClickListener(v->cancel());
        bar.addView(close,dp(54),dp(54));
        host=new TextView(this);host.setTextColor(0xff171717);host.setTextSize(16);host.setSingleLine(true);
        bar.addView(host,new LinearLayout.LayoutParams(0,-2,1));
        root.addView(bar,-1,dp(54));
        progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        progress.setIndeterminate(true);
        root.addView(progress,-1,dp(3));
        notice=new TextView(this);notice.setGravity(Gravity.CENTER);notice.setTextSize(16);
        notice.setPadding(dp(24),dp(28),dp(24),dp(28));notice.setTextColor(0xff363636);
        root.addView(notice,-1,-2);setContentView(root);
        try{
            web=new WebView(this);
            web.setVisibility(View.GONE);
            web.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_YES);
            WebSettings settings=web.getSettings();
            settings.setJavaScriptEnabled(true);
            settings.setDomStorageEnabled(true);
            settings.setAllowFileAccess(false);
            settings.setAllowContentAccess(false);
            settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
            settings.setCacheMode(WebSettings.LOAD_NO_CACHE);
            boolean enabled=enablePasskeys(settings);
            android.util.Log.i("VOT-YouTube",enabled?"WebAuthn: browser mode enabled":"WebAuthn: unavailable");
            if(!enabled){
                TextView hint=new TextView(this);
                hint.setText("Ключи доступа недоступны. Обновите Android System WebView или выберите другой способ входа.");
                hint.setTextSize(14);hint.setTextColor(0xff454545);
                hint.setPadding(dp(16),dp(8),dp(16),dp(12));root.addView(hint,-1,-2);
            }
            CookieManager.getInstance().setAcceptThirdPartyCookies(web,false);
            web.setWebViewClient(new WebViewClient(){
                @Override public boolean shouldOverrideUrlLoading(WebView w,WebResourceRequest r){
                    return r.isForMainFrame() && route(r.getUrl());
                }
                @Override public void onPageStarted(WebView w,String url,Bitmap favicon){
                    Uri u=Uri.parse(url);
                    if(route(u)){w.stopLoading();return;}
                    host.setText(u.getHost());progress.setVisibility(View.VISIBLE);
                }
                @Override public void doUpdateVisitedHistory(WebView w,String url,boolean reload){
                    Uri u=Uri.parse(url);
                    if(OAuth.callback(u))route(u);
                }
                @Override public void onPageFinished(WebView w,String url){
                    if(!done && allowed(Uri.parse(url)))progress.setVisibility(View.INVISIBLE);
                }
                @Override public void onReceivedError(WebView w,WebResourceRequest r,WebResourceError e){
                    if(r.isForMainFrame() && !done)error("Страница входа недоступна");
                }
            });
            root.addView(web,new LinearLayout.LayoutParams(-1,0,1));
            startLogin();
        }catch(RuntimeException unavailable){
            notice.setText("Для входа нужен Android System WebView. Обновите компонент и повторите попытку.");
            progress.setVisibility(View.GONE);
        }
    }
    // The relying party is the HTTPS site, not the package signing this WebView.
    static boolean enablePasskeys(WebSettings settings){
        try{
            if(!WebViewFeature.isFeatureSupported(WebViewFeature.WEB_AUTHENTICATION))return false;
            int mode=WebSettingsCompat.WEB_AUTHENTICATION_SUPPORT_FOR_BROWSER;
            WebSettingsCompat.setWebAuthenticationSupport(settings,mode);
            return WebSettingsCompat.getWebAuthenticationSupport(settings)==mode;
        }catch(RuntimeException | LinkageError unsupported){
            android.util.Log.w("VOT-YouTube","WebAuthn setup: "+unsupported.getClass().getSimpleName());
            return false;
        }
    }
    private void startLogin(){
        done=false;
        notice.setOnClickListener(null);
        notice.setText("Подключаемся к сервису входа VOT…");
        notice.setVisibility(View.VISIBLE);progress.setVisibility(View.VISIBLE);
        host.setText("Яндекс ID");state=OAuth.state();
        started=SystemClock.elapsedRealtime();
        final String expected=state;
        worker.submit(()->{
            try{
                Uri auth=OAuth.start(expected);
                runOnUiThread(()->{
                    if(done || isFinishing() || isDestroyed() || !expected.equals(state))return;
                    notice.setVisibility(View.GONE);
                    web.setVisibility(View.VISIBLE);web.loadUrl(auth.toString());
                });
            }catch(Exception e){
                runOnUiThread(()->{if(!done && expected.equals(state))error("Сервис входа VOT недоступен");});
            }
        });
    }
    static boolean allowed(Uri uri){
        if(!"https".equals(uri.getScheme()) || uri.getUserInfo()!=null || uri.getPort()!=-1)return false;
        String host=uri.getHost();
        return host!=null && host.matches("(?i)([a-z0-9-]+\\.)*yandex\\.(ru|com|kz|by|uz|com\\.tr)");
    }
    private boolean route(Uri uri){
        if(done || isFinishing())return true;
        if(!OAuth.callback(uri)){
            if(allowed(uri))return false;
            if("https".equals(uri.getScheme()))error("Ссылка ведёт за пределы Яндекс ID");
            return true;
        }
        if(SystemClock.elapsedRealtime()-started>600000){cancel();return true;}
        String value=OAuth.response(uri,state);
        if(value==null){error("Вход отменён или срок подтверждения истёк");return true;}
        done=true;state=null;
        Bundle bundle=new Bundle();bundle.putString("response",value);
        receiver.send(RESULT_OK,bundle);
        finish();return true;
    }
    private void error(String msg){
        if(isDestroyed() || isFinishing())return;
        done=true;
        web.stopLoading();web.setVisibility(View.GONE);
        notice.setText(msg+"\n\nНажмите, чтобы повторить");
        notice.setOnClickListener(v->startLogin());
        notice.setVisibility(View.VISIBLE);progress.setVisibility(View.GONE);
    }
    private void cancel(){
        done=true;state=null;receiver.send(RESULT_CANCELED,null);finish();
    }
    @Override public void onBackPressed(){cancel();}
    @Override protected void onDestroy(){
        done=true;state=null;worker.shutdownNow();
        if(web!=null){
            root.removeView(web);web.stopLoading();web.clearHistory();
            web.destroy();web=null;
            CookieManager.getInstance().removeAllCookies(null);
            WebStorage.getInstance().deleteAllData();
        }
        super.onDestroy();
    }
}
