package com.hongzhuan.qihuansheji.probe;

import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.*;
import java.io.*;
import java.util.*;
import java.text.SimpleDateFormat;

/** The launcher lives in the game APK. Never replace prefs under a running Unity instance. */
public final class Vault extends Page {
    static final String GAME="com.skycarpenter.fantashooting.MainActivity";
    static boolean unityStarted;
    private static final String ASSISTANT="com.hongzhuan.qihuansheji.probe";
    private static final Object LOCK=new Object();
    private Snapshots vault;
    private Map<String,Object> local;
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        if(!isTaskRoot() && Intent.ACTION_MAIN.equals(getIntent().getAction())){finish();return;}
        if(unityStarted){
            begin("请先退出游戏","奇幻射击");
            line("请从游戏主菜单退出，再重新打开修复版管理存档。",16,SUB,16);
            button("返回",true,v->finish());return;
        }
        vault=new Snapshots(new File(getFilesDir(),"progress-backups"),new Local(this));
        refresh();
        Intent handoff=getIntent();
        if(state==null && !vault.pending.exists() && local!=null &&
                "com.hongzhuan.qihuansheji.PREVIEW".equals(handoff.getAction()) &&
                ASSISTANT.equals(getCallingPackage()) &&
                getPackageManager().checkSignatures(ASSISTANT,getPackageName())==PackageManager.SIGNATURE_MATCH){
            byte[] data=handoff.getByteArrayExtra("snapshot");
            handoff.removeExtra("snapshot");
            work("正在验证迁移文件…",()->{
                Map<String,Object> m=Save.unpack(data);Save.validate(m);return m;
            },this::imported);
        }
    }
    @Override protected void onRestart(){
        super.onRestart();
        if(unityStarted){finish();return;}
        if(vault!=null&&!busy)refresh();
    }
    private void refresh(){
        synchronized(LOCK){render();}
    }
    private void render(){
        try{
            boolean rolledBack=vault.recover();
            local=vault.store.current();
            begin("奇幻射击","修复版     /     存档管理");
            if(rolledBack)notice("上次操作中断，已自动恢复原进度。");
            card(Save.summary(local));
            button("进入游戏",true,v->{
                try{
                    Intent game=new Intent().setClassName(this,GAME);
                    synchronized(LOCK){
                        Save.require(!unityStarted&&!vault.pending.exists(),"请先退出游戏或恢复进度。");
                        unityStarted=true;
                    }
                    startActivity(game);finish();
                }catch(Exception e){if(!(e instanceof IOException))unityStarted=false;failure(e);}
            });
            button("导入存档",false,v->choose());
            if(!local.isEmpty())button("导出存档",false,v->export(local));
            else line("首次迁移请直接导入助手保存的 .qhsave 文件。开始新游戏并正常退出后即可导出。",14,SUB,12);
            button("恢复本机备份  ·  "+vault.list().length,false,v->history());
            line("导入前自动备份。卸载会删除本机备份，请先导出到手机文件夹。",14,SUB,14);
        }catch(Exception e){
            begin("进度需要恢复","奇幻射击");
            card(message(e));
            button("重试恢复",true,v->refresh());
            line("请保留应用及其数据，检查剩余空间后重试。",14,SUB,12);
        }
    }
    @Override void failure(Exception e){
        if(vault.pending.exists())refresh();
        super.failure(e);
    }
    @Override void imported(Map<String,Object> incoming){
        confirm(incoming,false);
    }
    void confirm(Map<String,Object> incoming,boolean backup){
        if(local.equals(incoming)){alert("无需替换","所选进度与当前进度相同。");return;}
        Map<String,Object> before=new TreeMap<>(local);
        String preview="当前进度\n"+Save.summary(before)+"\n\n"+(backup?"本机备份":"所选存档")+
            "\n"+Save.summary(incoming)+"\n\n将自动备份当前进度，再整份替换。金币和道具不会叠加。";
        new AlertDialog.Builder(this).setTitle(backup?"恢复这份备份？":"确认导入存档？")
            .setMessage(preview).setNegativeButton("取消",null)
            .setPositiveButton(backup?"备份并恢复":"备份并导入",(dialog,which)->
                work("正在备份并校验新进度…",()->{
                    synchronized(LOCK){
                        Save.require(!unityStarted,"请先退出游戏。");
                        vault.apply(before,incoming,backup);
                    }
                    return true;
                },ok->{refresh();alert("已完成","进度已保存并读回校验。可以进入游戏，或在「恢复本机备份」中撤销本次操作。");})).show();
    }
    void history(){
        File[] files=vault.list();
        if(files.length==0){alert("暂无备份","每次替换进度前，游戏会自动在本机保留一份备份。");return;}
        String[] labels=new String[files.length];
        for(int i=0;i<files.length;i++)
            labels[i]=new SimpleDateFormat("yyyy-MM-dd   HH:mm:ss",Locale.US).format(new Date(files[i].lastModified()));
        new AlertDialog.Builder(this).setTitle("选择要恢复的备份")
            .setItems(labels,(d,i)->work("正在校验备份…",()->Snapshots.read(files[i]),m->confirm(m,true)))
            .setNegativeButton("返回",null).show();
    }
}
