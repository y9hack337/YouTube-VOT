package ru.vot;

import java.lang.reflect.*;
import java.util.*;

public final class Bindings {
    public static void main(String[] args) {
        try{check(args[0]);}catch(Throwable e){e.printStackTrace(System.out);System.exit(1);}
    }
    static void check(String file)throws Exception{
        long start=System.currentTimeMillis();
        HostApi api=new HostApi(Bindings.class.getClassLoader(),HostIndex.scan(new java.io.File(file)));
        System.out.println(file+" discovery "+(System.currentTimeMillis()-start)+"ms");
        System.out.println(Arrays.toString(api.player()));
        api.media();api.seekReason();api.menu();
        api.type("controls").getDeclaredMethod(api.key("inflate"));
        api.type("controls").getDeclaredField(api.key("root"));
        api.type("factory").getDeclaredMethod(api.key("create"),String.class,api.type("model"),Set.class,int.class);
        Class<?> entry=api.type("entry"),action=api.action();
        Constructor<?> c=entry.getDeclaredConstructor(String.class,action);
        c.setAccessible(true);
        boolean[] called={false};
        Object callback=Proxy.newProxyInstance(action.getClassLoader(),new Class<?>[]{action},(o,m,p)->{called[0]=m.getName().equals("a");return null;});
        Object item=c.newInstance("VOT",callback);
        Method click=entry.getDeclaredMethod("a");click.setAccessible(true);click.invoke(item);
        if(!called[0])throw new AssertionError();
        System.out.println("Player, seek, audio, controls, sheet and menu click PASS");
    }
}
