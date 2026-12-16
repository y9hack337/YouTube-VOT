package ru.vot;

import java.lang.reflect.*;
import java.util.*;

final class HostApi {
    final ClassLoader loader;
    final Map<String,String> names;
    HostApi(ClassLoader loader,Map<String,String> index){
        this.loader=loader;
        names=new HashMap<>(index);
    }
    String key(String name){
        String value=names.get(name);
        if(value==null)throw new IllegalArgumentException("Unresolved "+name);
        return value;
    }
    Class<?> type(String name)throws ClassNotFoundException{return loader.loadClass(key(name));}
    static String field(Class<?> owner,Class<?> value)throws ReflectiveOperationException{
        String result=null;
        for(Field f:owner.getDeclaredFields()){
            if(f.getType()!=value || Modifier.isStatic(f.getModifiers()))continue;
            if(result!=null)throw new NoSuchFieldException("Multiple "+value.getName());
            result=f.getName();
        }
        if(result==null)throw new NoSuchFieldException(value.getName());
        return result;
    }
    private static Method method(Class<?> cls,String name,Class<?> ret,Class<?>... params)throws ReflectiveOperationException{
        Method m=cls.getDeclaredMethod(name,params);
        if(m.getReturnType()!=ret || Modifier.isStatic(m.getModifiers()))throw new NoSuchMethodException(name);
        return m;
    }
    Method[] player()throws ReflectiveOperationException{
        Class<?> local=type("director"),single=type("single"),stage=type("stageType");
        names.put("stageField",field(local,stage));
        if(!stage.isEnum() || Arrays.stream(stage.getEnumConstants()).noneMatch(e->"VIDEO_PLAYING".equals(((Enum<?>)e).name())))throw new NoSuchFieldException("stage");
        method(local,key("position"),long.class);
        method(local,key("content"),single);
        Class<?> state=single.getDeclaredMethod("x").getReturnType();
        if(state.getDeclaredField("l").getType()!=int.class || state.getDeclaredField("f").getType()!=long.class ||
           state.getDeclaredField("e").getType()!=float.class)throw new NoSuchFieldException("state");
        Class<?> model=single.getDeclaredMethod("f").getReturnType();
        method(model,"M",String.class);method(model,"L",String.class);method(model,"d",long.class);
        return new Method[]{
            method(local,key("progress"),void.class,single,int.class,long.class,long.class,long.class,long.class),
            "4".equals(key("stateArgs"))?method(local,key("state"),void.class,single,int.class,int.class,boolean.class)
                :method(local,key("state"),void.class,single,int.class,int.class),
            method(local,key("stage"),void.class,stage),
            method(local,key("rate"),void.class,float.class)
        };
    }
    Object seekReason()throws ReflectiveOperationException{
        Class<?> reason=type("reason");
        method(type("director"),key("seek"),boolean.class,long.class,reason);
        for(Object value:reason.getEnumConstants())if("SEEK_SOURCE_UNKNOWN".equals(((Enum<?>)value).name()))return value;
        throw new NoSuchFieldException("Seek source");
    }
    void media()throws ReflectiveOperationException{
        Class<?> media=type("media");
        names.put("mediaField",field(type("director"),media));
        method(media,key("actualRate"),float.class);
        method(media,key("volume"),void.class,float.class);
        method(media,key("load"),void.class,type("loadArg"));
        method(type("loadArg"),"b",float.class);
    }
    Class<?> action()throws ReflectiveOperationException{
        Class<?> result=null;
        for(Constructor<?> ctor:type("entry").getDeclaredConstructors()){
            Class<?>[] params=ctor.getParameterTypes();
            if(params.length==2 && params[0]==String.class && params[1].isInterface()){
                if(result!=null)throw new NoSuchMethodException("Ambiguous menu action");
                result=params[1];
            }
        }
        if(result==null)throw new NoSuchMethodException("Menu action");
        method(result,"a",void.class);
        return result;
    }
    void menu()throws ReflectiveOperationException{
        Class<?> builder=type("builder"),entry=type("entry"),base=entry.getSuperclass();
        action();
        if(!builder.getDeclaredMethod(key("build")).getReturnType().getName().equals("j$.util.Optional")
            || builder.getDeclaredField("e").getType()!=android.content.Context.class
            || builder.getDeclaredField("s").getType()!=Map.class
            || !List.class.isAssignableFrom(type("rows"))
            || type("wrapper").getDeclaredField("a").getType()!=type("section")
            || base.getField("i").getType()!=Runnable.class || base.getField("f").getType()!=boolean.class
            || base.getField("c").getType()!=android.graphics.drawable.Drawable.class)throw new NoSuchFieldException("menu");
        base.getField("b");
        base.getDeclaredField("o");base.getDeclaredField("n");
        method(builder,key("dismiss"),void.class);
        type("adapter").getDeclaredMethod(key("bind"),int.class,type("section"),boolean.class);
    }
}
