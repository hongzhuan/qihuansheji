package com.hongzhuan.qihuansheji.probe;

import android.content.*;
import java.io.*;
import java.util.*;

final class Local implements Snapshots.Store {
    private final SharedPreferences prefs;
    private final File file;
    Local(Context ctx){
        String name=ctx.getPackageName();
        prefs=ctx.getSharedPreferences(name,Context.MODE_PRIVATE);
        file=new File(ctx.getApplicationInfo().dataDir,"shared_prefs/"+name+".xml");
    }
    public Map<String,Object> current()throws Exception{
        Map<String,Object> values=new TreeMap<>();
        for(Map.Entry<String,?> e:prefs.getAll().entrySet())
            if(Save.allowed(e.getKey()))values.put(e.getKey(),e.getValue());
        Save.require(!new File(file.getPath()+".bak").exists(),"系统正在恢复偏好文件，请重启应用");
        if(file.exists()){
            try(FileInputStream in=new FileInputStream(file)){
                Save.require(Save.parse(Save.bytes(in)).equals(values),"磁盘进度和内存不一致，请退出游戏重试");
            }
        }else Save.require(values.isEmpty(),"本地进度尚未写入");
        return values;
    }
    public void replace(Map<String,Object> values)throws Exception{
        SharedPreferences.Editor editor=prefs.edit();
        for(String key:prefs.getAll().keySet())if(Save.allowed(key))editor.remove(key);
        for(Map.Entry<String,Object> e:values.entrySet()){
            String k=e.getKey();Object v=e.getValue();
            if(v instanceof Integer)editor.putInt(k,(Integer)v);
            else if(v instanceof Float)editor.putFloat(k,(Float)v);
            else if(v instanceof String)editor.putString(k,(String)v);
            else throw new IOException("不支持的数据类型");
        }
        Save.require(editor.commit(),"写入进度失败");
    }
}
