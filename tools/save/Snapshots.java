package com.hongzhuan.qihuansheji.probe;

import java.io.*;
import java.util.*;

/** Single writer, called before Unity starts. The pending record is the old save. */
final class Snapshots {
    interface Store {
        Map<String,Object> current() throws Exception;
        void replace(Map<String,Object> values) throws Exception;
    }
    final Store store;
    final File dir, pending;
    Snapshots(File dir,Store store){
        this.dir=dir;this.store=store;
        pending=new File(dir,"pending");
    }
    static Map<String,Object> read(File file)throws Exception{
        try(InputStream in=new FileInputStream(file)){return Save.unpack(Save.bytes(in));}
    }
    void persist(File file,Map<String,Object> values)throws Exception{
        Save.require(dir.isDirectory()||dir.mkdirs(),"无法创建备份目录");
        File tmp=File.createTempFile("stage-",".tmp",dir);
        try{
            byte[] data=Save.pack(values);
            try(FileOutputStream out=new FileOutputStream(tmp)){
                out.write(data);out.getFD().sync();
            }
            Save.require(read(tmp).equals(values),"备份验证失败");
            Save.require(!file.exists()&&tmp.renameTo(file),"无法保存备份，已停止");
        }finally{if(tmp.exists())tmp.delete();}
    }
    File backup(Map<String,Object> values)throws Exception{
        File file=new File(dir,System.currentTimeMillis()+"-"+UUID.randomUUID()+".snap");
        persist(file,values);
        return file;
    }
    File[] list(){
        File[] files=dir.listFiles((d,n)->n.endsWith(".snap"));
        if(files==null)return new File[0];
        Arrays.sort(files,Collections.reverseOrder());
        return files;
    }
    boolean recover()throws Exception{
        if(!pending.exists())return false;
        Map<String,Object> before=read(pending);
        store.replace(before);
        Save.require(store.current().equals(before),"回滚校验失败，原备份保留");
        Save.require(pending.delete(),"待恢复标记未清除");
        return true;
    }
    void apply(Map<String,Object> expected,Map<String,Object> next,boolean history)throws Exception{
        Save.require(!pending.exists(),"请先恢复上次中断的操作");
        if(!history)Save.validate(next);
        Map<String,Object> old=store.current();
        Save.require(old.equals(expected),"当前进度有变化，请重新选择存档");
        Save.require(!next.equals(old),"存档与当前进度相同，无需导入");
        backup(old);
        persist(pending,old);
        try{
            store.replace(next);
            Save.require(store.current().equals(next),"写入后读回不一致");
            Save.require(pending.delete(),"无法完成提交");
        }catch(Exception failure){
            try{recover();}
            catch(Exception second){
                throw new IOException("恢复尚未完成。请保留应用数据，腾出空间后重试恢复。",second);
            }
            throw new IOException("导入未完成，已恢复原进度。",failure);
        }
    }
}
