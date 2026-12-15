package ru.vot;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.security.keystore.*;
import android.util.Base64;
import android.view.*;
import android.widget.*;
import java.security.*;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;
import static java.nio.charset.StandardCharsets.UTF_8;
import static ru.vot.Main.*;

final class Account {
    static final String SITE=OAuth.SITE;
    private static volatile int loginGeneration;
    private static final String ALIAS="ru.vot.voice.oauth.v1";
    static boolean linked(){return prefs.contains("account") && prefs.getLong("expires",0)>System.currentTimeMillis();}
    private static synchronized Key key() throws Exception {
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        if(ks.containsAlias(ALIAS)) return ks.getKey(ALIAS,null);
        KeyGenerator g=KeyGenerator.getInstance("AES","AndroidKeyStore");
        g.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
        return g.generateKey();
    }
    static String token() throws Exception {
        if(!linked())return null;
        String[] parts=str("account","").split(":");
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE,key(),new GCMParameterSpec(128,Base64.decode(parts[0],Base64.NO_WRAP)));
        return new String(c.doFinal(Base64.decode(parts[1],Base64.NO_WRAP)),UTF_8);
    }
    static synchronized void store(String raw) throws Exception {
        long ttl=31536000;
        if(raw.startsWith("access_token=")){
            Uri u=Uri.parse("https://localhost/?"+raw);
            String seconds=u.getQueryParameter("expires_in");
            if(seconds!=null) ttl=Long.parseLong(seconds);
            raw=u.getQueryParameter("access_token");
        }
        if(raw==null || !raw.matches("[A-Za-z0-9._~+/=-]{16,2048}") || ttl<=0 || ttl>315360000L)
            throw new IllegalArgumentException();
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE,key());
        String value=Base64.encodeToString(c.getIV(),Base64.NO_WRAP)+":"+Base64.encodeToString(c.doFinal(raw.getBytes(UTF_8)),Base64.NO_WRAP);
        prefs.edit().putString("account",value).putLong("expires",System.currentTimeMillis()+ttl*1000)
            .putBoolean("useLivelyVoice",true).apply();
    }
    static synchronized void logout(){
        loginGeneration++;
        Engine.stop();
        Engine.clearCache();
        prefs.edit().remove("account").remove("expires").putBoolean("useLivelyVoice",false).apply();
    }
    static void login(Activity a){
        int generation=++loginGeneration;
        long start=SystemClock.elapsedRealtime();
        ResultReceiver result=new ResultReceiver(ui){
            private boolean used;
            @Override protected void onReceiveResult(int code,Bundle bundle){
                if(used || generation!=loginGeneration || SystemClock.elapsedRealtime()-start>600000)return;
                used=true;
                if(code!=Activity.RESULT_OK || bundle==null)return;
                String answer=bundle.getString("response");
                if(answer==null)return;
                pool.execute(()->{
                    try{
                        synchronized(Account.class){
                            if(generation!=loginGeneration)return;
                            store(answer);
                        }
                        ui.post(()->{
                            if(generation!=loginGeneration)return;
                            Engine.clearCache();
                            toast(UiLanguage.t("Яндекс ID привязан · Живые голоса включены","Yandex ID linked · Live voices enabled"));
                            if((Engine.active() || Engine.loginNeeded) && !Engine.live && Engine.to().equals("ru"))Engine.start(false);
                        });
                    }catch(Exception e){toast(UiLanguage.t("Не удалось сохранить вход. Повторите попытку","Could not save your sign-in. Try again"));}
                });
            }
        };
        String target="ru.vot.test".equals(a.getPackageName())?"ru.vot.test":"ru.vot.youtube";
        Intent intent=new Intent().setClassName(target,"ru.vot.LoginActivity");
        intent.putExtra("receiver",result);
        try{a.startActivityForResult(intent,0x564f);}
        catch(RuntimeException e){toast(UiLanguage.t("Не удалось открыть окно входа VOT","Unable to open VOT sign-in"));}
    }
    static void more(Activity a,Runnable after){
        new AlertDialog.Builder(a).setTitle(UiLanguage.t("Другие способы входа","Other sign-in methods"))
            .setItems(new String[]{UiLanguage.t("Открыть сайт VOT в браузере","Open VOT in browser"),UiLanguage.t("Ввести свой токен VOT","Enter your VOT token")},(d,i)->{
                if(i==1){enter(a,after);return;}
                new AlertDialog.Builder(a).setTitle(UiLanguage.t("Сайт VOT","VOT website"))
                    .setMessage(UiLanguage.t("Браузер сохранит вход на сайте. Для автоматической привязки используйте «Войти через Яндекс» в модуле.","The browser signs you in to the website. For automatic linking, select “Sign in with Yandex” in the module."))
                    .setPositiveButton(UiLanguage.t("Открыть","Open"),(x,j)->browser(a)).setNegativeButton(UiLanguage.t("Отмена","Cancel"),null).show();
            }).show();
    }
    private static void browser(Activity a){
        Intent i=new Intent(Intent.ACTION_VIEW,Uri.parse(SITE+"/v1/auth/handle"));
        i.addCategory(Intent.CATEGORY_BROWSABLE);
        try {a.startActivity(i);}catch(ActivityNotFoundException e){toast(UiLanguage.t("Браузер не найден","No browser found"));}
    }
    static void enter(Activity a,Runnable after) {
        EditText field=new EditText(a);
        field.setSingleLine();
        field.setHint(UiLanguage.t("Токен Яндекс OAuth","Yandex OAuth token"));
        field.setInputType(129);
        field.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        AlertDialog d=new AlertDialog.Builder(a).setTitle(UiLanguage.t("Привязать Яндекс ID","Link Yandex ID"))
            .setMessage(UiLanguage.t("Вставьте свой токен VOT. Он будет сохранён в зашифрованном виде и отправлен только Яндексу при запросе живых голосов.","Paste your VOT token. It is encrypted on this device and sent only to Yandex when requesting live voices."))
            .setView(field).setPositiveButton(UiLanguage.t("Привязать","Link"),null).setNegativeButton(UiLanguage.t("Отмена","Cancel"),null).create();
        d.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        d.show();
        d.getButton(-1).setOnClickListener(v->{
            String raw=field.getText().toString().trim();
            field.setText("");
            v.setEnabled(false);
            pool.execute(()->{
                try {store(raw); ui.post(()->{Engine.clearCache();d.dismiss();after.run();toast(UiLanguage.t("Токен сохранён. Проверка при переводе","Token saved. It will be checked on translation"));});}
                catch(Exception e){ui.post(()->{v.setEnabled(true);field.setError(UiLanguage.t("Проверьте токен и срок действия","Check the token and expiry"));});}
            });
        });
    }
}
