package ru.vot;

import android.app.*;
import android.content.res.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import static ru.vot.Main.*;

final class Panel {
    static final String[] SOURCE={"auto","ru","en","zh","ko","lt","lv","ar","fr","it","es","de","ja"};
    static final String[] TARGET={"ru","en","kk"};
    final Activity a;
    final Dialog dialog;
    final LinearLayout body,wrap;
    final ScrollView scroll;
    final int surface,ink,muted,soft,accent;
    int page;
    int sponsorParent=1;
    TextView liveStatus;
    String last="";
    final Map<String,SeekBar> volumes=new HashMap<>();
    static int dp(float v){return Overlay.dp(v);}
    static GradientDrawable bg(int color,int radius){
        GradientDrawable b=new GradientDrawable(); b.setColor(color); b.setCornerRadius(dp(radius));return b;
    }
    Panel(Activity activity,boolean settings){
        a=activity;
        page=settings?1:0;
        int attr=a.getResources().getIdentifier("ytTextPrimary","attr",a.getPackageName());
        TypedArray array=a.obtainStyledAttributes(new int[]{attr==0?android.R.attr.textColorPrimary:attr});
        boolean dark=Color.luminance(array.getColor(0,0xff121212))>.5;array.recycle();
        surface=dark?0xff212121:Color.WHITE; ink=dark?0xfff1f1f1:0xff0f0f0f;
        muted=dark?0xffb5b5b5:0xff606060;soft=dark?0xff383838:0xfff2f2f2;
        accent=dark?0xff65b8ff:0xff065fd4;
        dialog=new Dialog(a,dark?android.R.style.Theme_Material_Dialog_NoActionBar:android.R.style.Theme_Material_Light_Dialog_NoActionBar);
        dialog.setCanceledOnTouchOutside(true);
        wrap=column();body=column();scroll=new ScrollView(a);scroll.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        scroll.addView(body);wrap.setBackground(bg(surface,22));wrap.setClipToOutline(true);
        wrap.setPadding(0,dp(9),0,dp(16));
        dialog.setContentView(wrap);
        dialog.setOnKeyListener((d,code,e)->{
            if(code==KeyEvent.KEYCODE_BACK && page>1){if(e.getAction()==KeyEvent.ACTION_UP)back();return true;}
            return false;
        });
    }
    void show(){
        if(a.isFinishing() || a.isDestroyed())return;
        build();
        Window w=dialog.getWindow();
        w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));w.setGravity(Gravity.BOTTOM);
        w.setDimAmount(.42f);
        dialog.show();
        int width=Math.min(dp(520),a.getWindowManager().getCurrentWindowMetrics().getBounds().width()-dp(16));
        w.setLayout(width,-2);
        WindowManager.LayoutParams p=w.getAttributes();p.y=dp(8);w.setAttributes(p);
        update();
    }
    void update(){
        if(!dialog.isShowing())return;
        String s=page==2?"account"+Account.linked():Engine.status+Engine.active()+Engine.ready+Engine.captions+Sub.info+Player.videoId+yes("useLivelyVoice")+Account.linked();
        if(page==0)s+=SponsorBlock.summary();
        if((page==0 || page==2) && !s.equals(last))build();
        if(page==0 && liveStatus!=null)liveStatus.setText(Engine.displayStatus());
        last=s;
        ui.postDelayed(this::update,500);
    }
    LinearLayout column(){LinearLayout l=new LinearLayout(a);l.setOrientation(LinearLayout.VERTICAL);return l;}
    TextView text(String value,int sp,int color,boolean bold){
        TextView t=new TextView(a);t.setText(value);t.setTextSize(sp);t.setTextColor(color);
        t.setTypeface(Typeface.create(bold?"sans-serif-medium":"sans-serif",0));
        t.setGravity(Gravity.CENTER_VERTICAL);return t;
    }
    void go(int n){if(n==9)sponsorParent=page;page=n;build();scroll.scrollTo(0,0);}
    void back(){go(page==9?sponsorParent:1);}
    void build(){
        wrap.removeAllViews();body.removeAllViews();volumes.clear();liveStatus=null;
        View grip=new View(a);grip.setBackground(bg(0x55888888,3));
        LinearLayout.LayoutParams gripParams=new LinearLayout.LayoutParams(dp(38),dp(4));gripParams.gravity=Gravity.CENTER;
        wrap.addView(grip,gripParams);
        String[] titles={"Закадровый перевод","Настройки перевода","Яндекс ID","Перевод","Звук","Субтитры","Управление","Сеть и сервисы",UiLanguage.t("Язык меню","Menu language","VOTMenuLanguage"),"SponsorBlock"};
        LinearLayout header=new LinearLayout(a);header.setGravity(Gravity.CENTER_VERTICAL);header.setPadding(dp(6),0,dp(8),0);
        if(page>1){
            TextView back=text("‹",32,ink,false);back.setGravity(17);back.setContentDescription(UiLanguage.t("Назад","Back"));back.setOnClickListener(v->back());header.addView(back,dp(40),dp(48));
        }
        TextView title=text(titles[page],19,ink,true);title.setPadding(page>1?0:dp(14),0,0,0);
        header.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        TextView close=text("×",25,ink,false);close.setGravity(17);close.setContentDescription(UiLanguage.t("Закрыть","Close","VOTClose"));close.setOnClickListener(v->dialog.dismiss());header.addView(close,dp(44),dp(48));
        wrap.addView(header,-1,dp(58));wrap.addView(scroll,new LinearLayout.LayoutParams(-1,-2,1));
        switch(page){
            case 0: quick();break;
            case 1:
                route(UiLanguage.t("Яндекс ID","Yandex ID"),Account.linked()?UiLanguage.t("Токен сохранён","Signed in"):UiLanguage.t("Вход для живых голосов","Sign in for live voices"),2);
                divider();route(UiLanguage.t("Перевод","Translation"),UiLanguage.t("Языки, голоса и автоперевод","Languages, voices and automatic translation"),3);
                route(UiLanguage.t("Звук","Audio"),UiLanguage.t("Громкость и приглушение оригинала","Volume and ducking"),4);
                route(UiLanguage.t("Субтитры","Subtitles","VOTSubtitles"),UiLanguage.t("Язык, оформление и сохранение","Language, style and downloads"),5);
                route(UiLanguage.t("Управление","Controls"),UiLanguage.t("Кнопки и уведомления","Buttons and notifications"),6);
                route("SponsorBlock",UiLanguage.t("Пропуск спонсорских вставок","Skip sponsored segments"),9);
                route(UiLanguage.t("Сеть и сервисы","Network and services"),UiLanguage.t("Подключение и прокси","Connection and proxy"),7);
                route(titles[8],UiLanguage.name(str("localeLangOverride","ru")),8);
                divider();row(UiLanguage.t("Сбросить настройки","Reset settings","resetSettings"),"",null,()->new AlertDialog.Builder(a).setMessage(UiLanguage.t("Сбросить настройки и отвязать Яндекс ID?","Reset settings and unlink Yandex ID?"))
                    .setPositiveButton(UiLanguage.t("Сбросить","Reset"),(d,i)->{Account.logout();Engine.captions=false;Sub.reset();prefs.edit().clear().apply();UiLanguage.init();build();}).setNegativeButton(UiLanguage.t("Отмена","Cancel"),null).show());
                break;
            case 2:
                if(Account.linked()){
                    note(UiLanguage.t("Токен сохранён. Яндекс проверит его при запросе перевода с живыми голосами.","Sign-in saved. Yandex will check it when you request live voices."));
                    toggle(UiLanguage.t("Живые голоса","Live voices","VOTLiveVoicesTitle"),UiLanguage.t("Для перевода на русский","For translation into Russian"),"useLivelyVoice");
                    row(UiLanguage.t("Отвязать аккаунт","Unlink account"),UiLanguage.t("Удалить токен с устройства","Remove the token from this device"),null,()->{Account.logout();build();});
                }else{
                    note(UiLanguage.t("Для живых голосов войдите в Яндекс ID. Если ключ доступа недоступен, выберите на странице Яндекса другой способ входа.","Sign in with Yandex ID for live voices. If your passkey is unavailable, choose another sign-in method on the Yandex page."));
                    primary(UiLanguage.t("Войти через Яндекс","Sign in with Yandex"),()->Account.login(a));
                    note(UiLanguage.t("Яндекс запросит доступ для Text2Morse — сервиса входа VOT. После подтверждения вы вернётесь в YouTube.","Yandex will request access for Text2Morse, the VOT sign-in service. You’ll return to YouTube after approval."));
                }
                if(!Account.linked())row(UiLanguage.t("Другие способы входа","Other sign-in methods"),"", "›",()->Account.more(a,this::build));
                break;
            case 3:
                languages();toggle(UiLanguage.t("Живые голоса","Live voices","VOTLiveVoicesTitle"),UiLanguage.t("Доступны для перевода на русский","Available for translation into Russian"),"useLivelyVoice");
                toggle(UiLanguage.t("Автоперевод","Auto-translate","VOTAutoTranslate"),UiLanguage.t("Запускать при смене видео","Start when the video changes"),"autoTranslate");
                toggle(UiLanguage.t("Исключать языки","Skip languages","DontTranslateSelectedLanguages"),UiLanguage.t("Только для автоперевода","Automatic translation only"),"enabledDontTranslateLanguages");
                if(yes("enabledDontTranslateLanguages"))row(UiLanguage.t("Не переводить","Excluded languages"),str("dontTranslateLanguages",Engine.to()),"›",this::excluded);
                toggle(UiLanguage.t("Уведомлять о готовности","Notify when ready","VOTSendNotifyOnComplete"),"","sendNotifyOnComplete");
                break;
            case 4:
                toggle(UiLanguage.t("Усилитель","Boost volume","VOTAudioBooster"),UiLanguage.t("Громкость озвучки до 200 %","Increase voice volume up to 200%"),"audioBooster");
                sound(true);
                toggle(UiLanguage.t("Приглушать оригинал","Lower original volume","VOTAutoReduceVolume"),"","enabledAutoVolume");
                if(yes("enabledAutoVolume"))toggle(UiLanguage.t("Умное приглушение","Adaptive volume","smartDucking"),UiLanguage.t("Возвращать громкость в паузах озвучки","Restore volume between phrases"),"enabledSmartDucking");
                toggle(UiLanguage.t("Новый аудиоплеер","New audio player","VOTNewAudioPlayer"),UiLanguage.t("Определять паузы по уровню звука перевода. Для следующего запуска.","Detect pauses in the translated track. Applies to the next playback."),"newAudioPlayer");
                toggle(UiLanguage.t("Связать громкость","Link volume sliders","VOTSyncVolume"),UiLanguage.t("Сдвигать оба регулятора вместе","Adjust both sliders together"),"syncVolume");
                toggle(UiLanguage.t("Регулятор оригинала","Video volume slider","VOTShowVideoSlider"),UiLanguage.t("Показывать в плеере","Show in player"),"showVideoSlider");
                slider(UiLanguage.t("Сдвиг озвучки","Audio offset"),"offset",-3000,3000,0,50,UiLanguage.t(" мс"," ms"));
                break;
            case 5:
                toggle(UiLanguage.t("Автосубтитры","Automatic subtitles","VOTAutoSubtitles"),"","autoSubtitles");
                choice(UiLanguage.t("Язык","Language","VOTDefaultSubtitlesLanguage"),"responseLanguageSubtitles","auto",CaptionLanguages.sorted());
                toggle(UiLanguage.t("Умный перенос строк","Smart line breaks","subtitlesSmartLayout"),"","subtitlesSmartLayout");
                toggle(UiLanguage.t("Подсветка слов","Highlight words","VOTHighlightWords"),UiLanguage.t("Без точных меток время определяется примерно","Timing is estimated when word timestamps are unavailable"),"highlightWords");
                slider(UiLanguage.t("Размер шрифта","Font size","VOTSubtitlesFontSize"),"subtitlesFontSize",8,50,20,1,"");
                slider(UiLanguage.t("Непрозрачность фона","Background opacity"),"subtitlesOpacity",0,100,20,1," %");
                slider(UiLanguage.t("Символов в реплике","Characters per caption","VOTSubtitlesMaxLength"),"subtitlesMaxLength",20,500,300,1,"");
                choice(UiLanguage.t("Шрифт","Font","VOTSubtitlesFont"),"subtitlesFontFamily","sans-serif","sans-serif sans-serif-medium sans-serif-condensed sans-serif-light serif monospace");
                choice(UiLanguage.t("Формат файла","File format","VOTSubtitlesDownloadFormat"),"subtitlesDownloadFormat","srt","srt vtt ass json");
                break;
            case 6:
                toggle(UiLanguage.t("Быстрый перевод","Quick translation"),UiLanguage.t("В верхнем ряду плеера. Удерживайте, чтобы открыть панель.","In the top row of player controls. Hold to open the panel."),"quickButton");
                choice(UiLanguage.t("Кнопка VOT поверх видео","VOT overlay position","buttonPosition"),"buttonPos","default","default top-left top-right leftCenter rightCenter bottom-left bottom-right");
                slider(UiLanguage.t("Скрывать через","Hide after","autoHideButtonDelay"),"autoHideButtonDelay",100,3000,1000,100,UiLanguage.t(" мс"," ms"));
                toggle(UiLanguage.t("Кнопка «Картинка в картинке»","Picture-in-picture button","VOTShowPiPButton"),UiLanguage.t("Показывать на видео","Show over video"),"showPiPButton");
                toggle(UiLanguage.t("Название видео в имени файла","Include video title in filenames","VOTDownloadWithName"),"","downloadWithName");
                toggle(UiLanguage.t("Уведомлять о готовности","Notify when ready","VOTSendNotifyOnComplete"),"","sendNotifyOnComplete");
                hotkey(UiLanguage.t("Клавиша перевода","Translation shortcut"),"translationHotkey");hotkey(UiLanguage.t("Клавиша субтитров","Subtitle shortcut"),"subtitlesHotkey");
                break;
            case 7:
                String[] proxies={UiLanguage.t("Напрямую","Direct"),"VOT Worker",UiLanguage.t("Свой сервер","Custom server")};
                row(UiLanguage.t("Прокси перевода","Translation proxy","VOTTranslateProxyStatus"),proxies[num("translateProxyEnabled",0)],"›",()->new AlertDialog.Builder(a).setTitle(UiLanguage.t("Прокси перевода","Translation proxy","VOTTranslateProxyStatus"))
                    .setItems(proxies,(d,i)->{prefs.edit().putInt("translateProxyEnabled",i).putBoolean("translateProxyEnabledDefault",false).apply();build();}).show());
                toggle(UiLanguage.t("Автовыбор прокси","Automatic proxy selection"),UiLanguage.t("Для регионов UA, LT и LV","For UA, LT and LV regions"),"translateProxyEnabledDefault");
                if(num("translateProxyEnabled",0)==2)address(UiLanguage.t("Сервер VOT","VOT server"),"proxyWorkerHost","vot-worker.eu.cc");
                address(UiLanguage.t("Прокси HLS","HLS proxy"),"m3u8ProxyHost","");
                note(UiLanguage.t("Прокси получает ссылку на видео. Запросы с токеном Яндекс ID всегда идут напрямую в Яндекс.","The proxy receives the video URL. Requests with your Yandex ID token always go directly to Yandex."));
                toggle(UiLanguage.t("Помогать Яндексу получить звук","Send audio on request"),UiLanguage.t("По запросу сервиса скачивать оригинальную дорожку и отправлять её Яндексу. Только при прямом подключении. Расходует трафик.","Download and send original audio to Yandex when requested. Direct connection only. Uses data."),"useAudioDownload");
                toggle(UiLanguage.t("Определять язык по названию","Detect language from title"),UiLanguage.t("Передать название сервису, если язык дорожки неизвестен","Send the title to the service when the track language is unknown"),"detectByTitle");
                choice(UiLanguage.t("Определение языка","Language detection","VOTDetectService"),"detectService","yandexbrowser","yandexbrowser msedge rust-server");
                toggle(UiLanguage.t("Переводить сообщения об ошибках","Translate error messages","VOTTranslateAPIErrors"),UiLanguage.t("Текст ошибки передаётся сервису перевода","Error text is sent to the translation service"),"translateAPIErrors");
                choice(UiLanguage.t("Перевод текста","Text translation","VOTTranslationTextService"),"translationService","yandexbrowser","yandexbrowser msedge");
                break;
            case 9:
                sponsors();
                break;
            case 8:
                String choice=str("localeLangOverride","ru");
                String lang=UiLanguage.resolve(choice);
                row(titles[8],UiLanguage.name(choice),"›",()->{
                    String[] codes=UiLanguage.LANGS.split(" "),labels=new String[codes.length];
                    for(int i=0;i<codes.length;i++)labels[i]=UiLanguage.name(codes[i]);
                    new AlertDialog.Builder(a).setTitle(titles[8]).setSingleChoiceItems(labels,Arrays.asList(codes).indexOf(choice),(d,i)->{
                        d.dismiss();UiLanguage.choose(codes[i],false,this::refreshLanguage);
                    }).show();
                });
                note(UiLanguage.t("Русский и английский встроены. Остальные языки загружаются с GitHub проекта VOT. Для отдельных пунктов Android используется английский.","Russian and English are built in. Other languages come from VOT on GitHub. Some Android controls use English."));
                if(!lang.equals("ru") && !lang.equals("en")){
                    long updated=prefs.getLong("localeUpdatedAt",0);
                    String date=updated>0 && lang.equals(str("localeLang",""))?java.text.DateFormat.getDateTimeInstance().format(new Date(updated)):"";
                    row(UiLanguage.t("Обновить перевод меню","Update translations","VOTUpdateLocaleFiles"),date,"›",()->UiLanguage.choose(choice,true,this::refreshLanguage));
                }
                break;
        }
    }
    void sponsors(){
        toggle(UiLanguage.t("Пропуск вставок","Skip segments"),UiLanguage.t("Работает и без озвучки","Works without voice-over too"),"sbEnabled");
        if(yes("sbEnabled")){
            toggle(UiLanguage.t("Цветные отметки","Colored segments"),
                UiLanguage.t("Показывать все категории на шкале времени, даже без пропуска","Show all categories on the timeline, even when skipping is off"),"sbTimeline");
            divider();
            String[] options={UiLanguage.t("Не пропускать","Do not skip"),UiLanguage.t("Показать кнопку","Show button"),UiLanguage.t("Пропускать автоматически","Skip automatically")};
            for(int i=0;i<SkipPlan.KEYS.length;i++){
                int index=i;
                String label=SponsorBlock.category(i);
                LinearLayout categoryRow=row(label,options[SponsorBlock.mode(i)],"›",()->new AlertDialog.Builder(a).setTitle(label)
                    .setSingleChoiceItems(options,SponsorBlock.mode(index),(d,choice)->{
                        prefs.edit().putInt(SponsorBlock.key(index),choice).apply();
                        SponsorBlock.configure();d.dismiss();
                        int y=scroll.getScrollY();build();scroll.post(()->scroll.scrollTo(0,y));
                    }).show());
                if(yes("sbTimeline")){
                    View dot=new View(a);
                    dot.setBackground(bg(Timeline.COLORS[i],6));
                    LinearLayout.LayoutParams size=new LinearLayout.LayoutParams(dp(11),dp(11));
                    size.setMarginEnd(dp(15));
                    categoryRow.addView(dot,0,size);
                }
            }
            divider();
        }
        note(UiLanguage.t("Разметку добавляют участники SponsorBlock. Для поиска отправляются первые 4 символа SHA-256 идентификатора видео.",
            "Segments are marked by SponsorBlock contributors. Lookups send the first 4 characters of the video ID’s SHA-256 hash."));
        row("SponsorBlock","sponsor.ajay.app · CC BY-NC-SA 4.0","↗",()->{
            try{a.startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW,android.net.Uri.parse("https://sponsor.ajay.app/")));}
            catch(android.content.ActivityNotFoundException e){toast(UiLanguage.t("Браузер недоступен","Browser unavailable"));}
        });
    }
    void refreshLanguage(){
        if(dialog.isShowing() && !a.isFinishing() && !a.isDestroyed())build();
    }
    void quick(){
        if(Player.videoId==null)note(UiLanguage.t("Откройте видео, чтобы запустить перевод.","Open a video to start translating."));
        else{
            primary(Engine.active()?(Engine.ready?UiLanguage.t("Выключить перевод","Stop translation","disableTranslate"):UiLanguage.t("Отменить перевод","Cancel translation")):UiLanguage.t("Перевести видео","Translate video","translateVideo"),()->{Engine.toggle();build();});
            if(!Engine.status.isEmpty())liveStatus=note(Engine.displayStatus());
            if(Engine.loginNeeded)row(UiLanguage.t("Войти в Яндекс ID","Sign in with Yandex ID"),UiLanguage.t("Для живых голосов","For live voices"),"›",()->Account.login(a));
        }
        languages();
        if("ru".equals(Engine.to()) && !Player.live)
            toggle(UiLanguage.t("Живые голоса","Live voices","VOTLiveVoicesTitle"),Account.linked()?"":UiLanguage.t("Яндекс может запросить вход","Yandex may ask you to sign in"),"useLivelyVoice");
        row(UiLanguage.t("Субтитры VOT","VOT subtitles","VOTSubtitles"),Engine.captions?Sub.info:"",Engine.captions?UiLanguage.t("Вкл.","On"):UiLanguage.t("Выкл.","Off"),()->{Engine.toggleSub();build();});
        if(Engine.ready){divider();sound(false);if(!Engine.live)row(UiLanguage.t("Скачать озвучку","Download audio","VOTDownloadTranslation"),"MP3","↓",Sub::saveAudio);}
        if(Sub.available())row(UiLanguage.t("Скачать субтитры","Download subtitles","VOTDownloadSubtitles"),str("subtitlesDownloadFormat","srt").toUpperCase(),"↓",Sub::save);
        divider();route("SponsorBlock",SponsorBlock.summary(),9);
        route(UiLanguage.t("Настройки перевода","Translation settings","translationSettings"),"",1);
    }
    void languages(){
        choice(UiLanguage.t("Язык видео","Video language","videoLanguage"),"source","auto",String.join(" ",SOURCE));
        choice(UiLanguage.t("Перевести на","Translate to","translationLanguage"),"responseLanguage","ru",String.join(" ",TARGET));
    }
    void sound(boolean all){
        slider(UiLanguage.t("Озвучка","Voice-over","VOTVolumeTranslation"),"defaultVolume",0,yes("audioBooster")?200:100,100,1," %");
        if(all || yes("showVideoSlider"))slider(UiLanguage.t("Оригинал","Original"),"autoVolume",0,100,15,1," %");
    }
    void primary(String label,Runnable action){
        TextView t=text(label,15,surface,true);t.setGravity(17);t.setBackground(bg(ink,28));t.setOnClickListener(v->action.run());
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(46));p.setMargins(dp(18),dp(3),dp(18),dp(9));body.addView(t,p);
    }
    TextView note(String label){
        TextView t=text(label,14,muted,false);t.setPadding(dp(20),dp(8),dp(20),dp(12));t.setLineSpacing(dp(2),1);body.addView(t);
        return t;
    }
    void divider(){View v=new View(a);v.setBackgroundColor(soft);body.addView(v,-1,dp(1));}
    void route(String title,String summary,int n){row(title,summary,"›",()->go(n));}
    LinearLayout row(String title,String sub,String hint,Runnable action){
        LinearLayout r=new LinearLayout(a);r.setGravity(Gravity.CENTER_VERTICAL);r.setMinimumHeight(dp(52));r.setPadding(dp(20),dp(10),dp(20),dp(10));
        r.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33888888),null,new ColorDrawable(Color.WHITE)));
        LinearLayout labels=column();labels.addView(text(title,16,ink,false));
        if(sub!=null && !sub.isEmpty()){TextView detail=text(sub,13,muted,false);detail.setPadding(0,dp(3),dp(8),0);labels.addView(detail);}
        r.addView(labels,new LinearLayout.LayoutParams(0,-2,1));
        if(hint!=null){TextView end=text(hint,hint.equals("›")?24:14,muted,false);end.setPadding(dp(8),0,0,0);r.addView(end);}
        r.setFocusable(true);r.setOnClickListener(v->action.run());body.addView(r,-1,-2);return r;
    }
    void toggle(String title,String sub,String key){
        boolean on=yes(key);
        LinearLayout r=row(title,sub,null,()->{
            prefs.edit().putBoolean(key,!on).apply();
            if(key.equals("sbEnabled"))SponsorBlock.configure();
            if(key.equals("sbTimeline"))SponsorBlock.configureTimeline();
            if(key.equals("audioBooster") && on){prefs.edit().putInt("defaultVolume",Math.min(num("defaultVolume",100),100)).apply();Engine.mix();}
            if(key.equals("useLivelyVoice") && Engine.active())Engine.start(false);
            build();
        });
        Switch sw=new Switch(a);sw.setChecked(on);sw.setClickable(false);sw.setFocusable(false);
        sw.setThumbTintList(ColorStateList.valueOf(on?ink:muted));sw.setTrackTintList(ColorStateList.valueOf(on?0x99888888:0x44888888));r.addView(sw);
    }
    void slider(String label,String key,int min,int max,int def,int step,String unit){
        LinearLayout box=column();box.setPadding(dp(20),dp(10),dp(20),0);
        TextView t=text("",15,ink,false);box.addView(t);
        SeekBar bar=new SeekBar(a);bar.setContentDescription(label);bar.setMax((max-min)/step);
        bar.setProgressTintList(ColorStateList.valueOf(ink));bar.setThumbTintList(ColorStateList.valueOf(ink));
        bar.setProgressBackgroundTintList(ColorStateList.valueOf(0x50888888));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar s,int progress,boolean user){
                int value=min+step*progress;t.setText(label+"   "+value+unit);
                if(!user)return;
                if(volumes.containsKey(key)){
                    Engine.changeVolume(key,value);
                    for(String k:volumes.keySet())if(!k.equals(key))volumes.get(k).setProgress(num(k,k.equals("autoVolume")?15:100));
                }else prefs.edit().putInt(key,value).apply();
            }
            public void onStartTrackingTouch(SeekBar b){}
            public void onStopTrackingTouch(SeekBar b){}
        });
        if(key.equals("autoVolume")||key.equals("defaultVolume"))volumes.put(key,bar);
        bar.setProgress((num(key,def)-min)/step);t.setText(label+"   "+(min+bar.getProgress()*step)+unit);
        box.addView(bar,-1,dp(42));body.addView(box);
    }
    static String name(String code){
        switch(code){
            case "auto":return UiLanguage.t("Автоматически","Automatic");
            case "original":return UiLanguage.t("Оригинал","Original");
            case "default":return UiLanguage.t("Скрыта","Hidden");
            case "top-left":return UiLanguage.t("Сверху слева","Top left");
            case "top-right":return UiLanguage.t("Сверху справа","Top right");
            case "leftCenter":return UiLanguage.t("По центру слева","Center left");
            case "rightCenter":return UiLanguage.t("По центру справа","Center right");
            case "bottom-left":return UiLanguage.t("Снизу слева","Bottom left");
            case "bottom-right":return UiLanguage.t("Снизу справа","Bottom right");
            case "yandexbrowser":return UiLanguage.t("Яндекс Браузер","Yandex Browser");
            case "msedge":return "Microsoft Edge";
            case "rust-server":return "Rust Server";
            default:
                if(code.matches("[a-z]{2,3}(-Hant|-Hans)?") && !code.equals("srt") && !code.equals("vtt") && !code.equals("ass"))return CaptionLanguages.label(code);
                return code.toUpperCase(Locale.ROOT);
        }
    }
    void choice(String label,String key,String def,String codes){
        String[] values=codes.split(" "),names=new String[values.length];
        for(int i=0;i<values.length;i++)names[i]=name(values[i]);
        String value=str(key,def);
        String hint=name(value);
        if(key.equals("source") && value.equals("auto") && Player.language!=null)hint=name(Player.language)+UiLanguage.t(" · авто"," · auto");
        row(label,"",hint,()->new AlertDialog.Builder(a).setTitle(label).setSingleChoiceItems(names,Arrays.asList(values).indexOf(value),(d,i)->{
            prefs.edit().putString(key,values[i]).apply();d.dismiss();
            if(key.equals("responseLanguage") || key.equals("source") || key.equals("responseLanguageSubtitles")){
                Sub.reset();
                if(Engine.captions)Sub.load(Player.videoId,Engine.from(),true);
                if(Engine.active() && !key.equals("responseLanguageSubtitles"))Engine.start(false);
            }
            build();
        }).show());
    }
    void excluded(){
        String[] names=new String[SOURCE.length-1];boolean[] state=new boolean[names.length];
        for(int i=0;i<names.length;i++){names[i]=name(SOURCE[i+1]);state[i]=Engine.blocked(SOURCE[i+1]);}
        new AlertDialog.Builder(a).setTitle(UiLanguage.t("Не переводить","Excluded languages")).setMultiChoiceItems(names,state,(d,i,on)->state[i]=on)
            .setPositiveButton(UiLanguage.t("Готово","Done"),(d,index)->{List<String> items=new ArrayList<>();for(int i=0;i<state.length;i++)if(state[i])items.add(SOURCE[i+1]);prefs.edit().putString("dontTranslateLanguages",String.join(",",items)).apply();build();}).show();
    }
    void hotkey(String title,String key){
        int code=num(key,0);
        row(title,code==0?UiLanguage.t("Не назначена","Not assigned"):KeyEvent.keyCodeToString(code),"›",()->{
            AlertDialog d=new AlertDialog.Builder(a).setTitle(title).setMessage(UiLanguage.t("Нажмите букву или функциональную клавишу на клавиатуре","Press a letter or function key"))
                .setNeutralButton(UiLanguage.t("Сбросить","Reset"),(x,i)->{prefs.edit().remove(key).apply();build();}).create();
            d.setOnKeyListener((x,k,e)->{
                if(e.getAction()!=KeyEvent.ACTION_DOWN || !(k>=29 && k<=54 || k>=131 && k<=142))return false;
                prefs.edit().putInt(key,k).apply();d.dismiss();build();return true;
            });d.show();
        });
    }
    void address(String title,String key,String def){
        row(title,str(key,def).isEmpty()?UiLanguage.t("Напрямую","Direct"):str(key,def),"›",()->{
            EditText field=new EditText(a);field.setSingleLine();field.setText(str(key,def));
            new AlertDialog.Builder(a).setTitle(title).setView(field).setPositiveButton(UiLanguage.t("Сохранить","Save"),(d,i)->{
                String value=field.getText().toString().trim().replaceFirst("^https://","");
                if(value.isEmpty())prefs.edit().remove(key).apply();
                else if(value.matches("[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,}"+(key.equals("m3u8ProxyHost")?"(/[a-zA-Z0-9._/-]*)?":"")))prefs.edit().putString(key,value).apply();
                else toast(UiLanguage.t("Проверьте адрес HTTPS","Check the HTTPS address"));
                build();
            }).show();
        });
    }
}
