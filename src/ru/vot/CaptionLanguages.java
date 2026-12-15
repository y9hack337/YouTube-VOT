package ru.vot;

import java.text.Collator;
import java.util.*;

/** Languages offered by VOT's subtitle picker, independent of the TTS targets. */
final class CaptionLanguages {
    static final String CODES="af ak sq am ar hy as ay az bn eu be bho bs bg my ca ceb zh zh-Hans zh-Hant co hr cs da dv nl en eo et ee fil fi fr gl lg ka de el gn gu ht ha haw iw hi hmn hu is ig id ga it ja jv kn kk km rw ko kri ku ky lo la lv ln lt lb mk mg ms ml mt mi mr mn ne nso no ny or om ps fa pl pt pa qu ro ru sm sa gd sr sn sd si sk sl so st es su sw sv tg ta tt te th ti ts tr tk uk ur ug uz vi cy fy xh yi yo zu";
    private static Locale sortedLocale;
    private static String sortedTags;
    static String label(String tag){
        Locale locale=UiLanguage.locale();
        if("zh-Hans".equals(tag))return Locale.forLanguageTag(tag).getDisplayName(locale);
        if("zh-Hant".equals(tag))return Locale.forLanguageTag(tag).getDisplayName(locale);
        String s=Locale.forLanguageTag(tag).getDisplayLanguage(locale);
        if(s.isEmpty() || s.equalsIgnoreCase(tag))return tag.toUpperCase(Locale.ROOT);
        return Character.toUpperCase(s.charAt(0))+s.substring(1);
    }
    static String sorted(){
        Locale locale=UiLanguage.locale();
        if(!locale.equals(sortedLocale)){
            String[] tags=CODES.split(" ");
            Collator order=Collator.getInstance(locale);
            Arrays.sort(tags,Comparator.comparing(CaptionLanguages::label,order));
            sortedTags="auto original "+String.join(" ",tags);
            sortedLocale=locale;
        }
        return sortedTags;
    }
    static boolean matches(String wanted,String offered){
        if(wanted==null || offered==null || offered.isEmpty())return false;
        if(wanted.equalsIgnoreCase(offered))return true;
        String tag=offered.replace('_','-').toLowerCase(Locale.ROOT);
        if(wanted.equals("zh-Hans"))return tag.matches("zh-(hans|cn|sg)(-.*)?");
        if(wanted.equals("zh-Hant"))return tag.matches("zh-(hant|tw|hk|mo)(-.*)?");
        String lang=tag.split("[-.]",2)[0];
        return wanted.equals(lang) || wanted.equals("iw") && lang.equals("he")
            || wanted.equals("fil") && lang.equals("tl");
    }
}
