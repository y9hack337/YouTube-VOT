package ru.vot;

import java.lang.reflect.*;
import java.util.*;

public final class Bindings {
    static Class<?> cls(String s)throws Exception{return Class.forName(s,false,Bindings.class.getClassLoader());}
    static void method(String name,String method,Class<?>... params)throws Exception{
        System.out.println(cls(name).getDeclaredMethod(method,params));
    }
    static void field(String name,String field,Class<?> type)throws Exception{
        Field f=cls(name).getDeclaredField(field);
        if(f.getType()!=type)throw new AssertionError(f);
        System.out.println(f);
    }
    public static void main(String[] args)throws Exception{
        method("auel","aX",cls("auia"),int.class,long.class,long.class,long.class,long.class);
        method("auel","aV",cls("auia"),int.class,int.class);
        method("auel","aK",cls("atmr"));
        method("auel","W",float.class);
        method("auel","d");method("auel","m");
        method("aqav","c");
        method("aqav","B",float.class);method("aqav","l",cls("aqed"));
        method("com.google.android.apps.youtube.app.settings.SettingsActivity","onResume");
        method("rby","a",String.class,cls("blar"),Set.class,int.class);
        method("avus","l",int.class,cls("avtw"),boolean.class);
        method("rbx","a");
        field("rbx","e",android.content.Context.class);field("rbx","s",Map.class);
        if(!List.class.isAssignableFrom(cls("avvx")))throw new AssertionError("not a list");
        if(!cls("ofx").isInterface())throw new AssertionError();
        Constructor<?> c=cls("ofz").getDeclaredConstructor(String.class,cls("ofx"));
        c.setAccessible(true);
        boolean[] called={false};
        Object action=Proxy.newProxyInstance(cls("ofx").getClassLoader(),new Class<?>[]{cls("ofx")},(o,m,p)->{called[0]=m.getName().equals("a");return null;});
        Object entry=c.newInstance("VOT",action);
        if(!cls("aawj").isInstance(entry))throw new AssertionError();
        field("awoy","i",Runnable.class);field("awoy","f",boolean.class);
        field("aawj","c",android.graphics.drawable.Drawable.class);
        field("amcg","e",android.net.Uri.class);
        Constructor<?> listCtor=cls("avvx").getDeclaredConstructor();listCtor.setAccessible(true);
        List<Object> section=(List<Object>)listCtor.newInstance();
        section.add(0,entry);
        if(section.get(0)!=entry)throw new AssertionError();
        Method click=cls("ofz").getDeclaredMethod("a");click.setAccessible(true);click.invoke(entry);
        if(!called[0])throw new AssertionError();
        System.out.println("Bindings & native model click PASS");
    }
}
