package com.hongzhuan.qihuansheji.probe;

import android.content.*;
import android.content.pm.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.security.MessageDigest;
import java.util.*;
import rikka.shizuku.Shizuku;

public final class Main extends Page {
    static final String ORIGINAL="f5ac23e2dfd743034bccc267f16c4388a04ea92a3bd23c59914d0c8f82d7faa9";
    static final String REPAIR="24481bda8aa01ff8d6022e8ea493def4c63792c4a532b9142a875589de0c2dc8";
    Map<String,Object> progress;
    Button check;
    Shizuku.UserServiceArgs args;
    final Handler handler=new Handler(Looper.getMainLooper());
    final Runnable timeout=()->finishCheck("连接超时，请检查 Shizuku 是否正在运行。");
    final Shizuku.OnRequestPermissionResultListener permission=(code,result)->{
        if(code!=7)return;
        if(result==PackageManager.PERMISSION_GRANTED) startCheck();
        else finishCheck("未获得授权，未读取存档。");
    };
    final ServiceConnection connection=new ServiceConnection(){
        public void onServiceDisconnected(ComponentName name){}
        public void onServiceConnected(ComponentName name, IBinder binder){
            if(args==null)return;
            new Thread(()->{
                Parcel in=Parcel.obtain(),out=Parcel.obtain();
                try {
                    in.writeInterfaceToken(ReaderService.DESCRIPTOR);
                    if(!binder.transact(ReaderService.CHECK,in,out,0))throw new Exception();
                    out.readException();
                    Bundle b=out.readBundle(getClassLoader());
                    if(b.containsKey("error")){runOnUiThread(()->finishCheck(b.getString("error")));return;}
                    Map<String,Object> sample=Save.unpack(b.getByteArray("save"));
                    Save.validate(sample);
                    runOnUiThread(()->{if(args!=null){stopServiceCheck();progress=sample;showProgress();}});
                }catch(Exception e){runOnUiThread(()->finishCheck("读取失败，请检查系统限制和游戏存档。"));}
                finally{in.recycle();out.recycle();}
            }).start();
        }
    };
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        Shizuku.addRequestPermissionResultListener(permission);
        home();
    }
    void home(){
        progress=null;
        begin("迁移助手","奇幻射击     /     第一步");
        card("从原版或 1.2 复制游戏进度。不会改动旧版，也不会上传存档。");
        line("1   正常退出旧版，让游戏保存进度。",16,WHITE,20);
        line("2   打开 Shizuku，通过无线调试启动服务。",16,WHITE,12);
        line("3   读取进度并保存文件，再到修复版导入。",16,WHITE,12);
        check=button("授权并读取旧版存档",true,v->startCheck());
        button("打开 Shizuku",false,v->openApp("moe.shizuku.privileged.api"));
        line("仅支持已知签名的可调试版本。完成后请撤销授权并关闭无线调试。",14,SUB,14);
    }
    void openApp(String pkg){
        try{
            Intent i=getPackageManager().getLaunchIntentForPackage(pkg);
            if(i==null)throw new Exception();
            startActivity(i);
        }catch(Exception e){alert("无法打开",pkg.equals(ReaderService.TARGET)?"请安装带存档管理的修复版。":"请先从 Shizuku 官网安装应用。");}
    }
    void showProgress(){
        begin("确认旧版进度","奇幻射击     /     第二步");
        card(Save.summary(progress));
        line("已核对金币、击杀、英雄及道具记录。共读取 "+progress.size()+" 项游戏数据。",16,WHITE,14);
        line("请将 .qhsave 存入下载或文档文件夹。此文件包含个人游戏进度，请妥善保管。",15,SUB,12);
        button("保存迁移文件",true,v->export(progress));
        button("返回重新读取",false,v->home());
    }
    @Override void exported(){
        begin("备份已保存","奇幻射击     /     第三步");
        card(exportedName);
        line("点击下方按钮，在修复版中核对新旧进度。也可以稍后从修复版启动页手动导入。",17,WHITE,14);
        line("请保留旧版和备份，直到确认游戏进度完整。现在可以撤销 Shizuku 授权并关闭无线调试。",14,SUB,14);
        button("在修复版中预览导入",true,v->{
            try{
                verify(ReaderService.TARGET,false);
                Intent send=new Intent("com.hongzhuan.qihuansheji.PREVIEW")
                    .setClassName(ReaderService.TARGET,"com.hongzhuan.qihuansheji.probe.Vault")
                    .putExtra("snapshot",Save.pack(progress));
                startActivityForResult(send,83);
            }catch(Exception e){
                alert("请手动导入","请打开 1.3.1 或更高版本的修复版，选择「导入存档」，再选取已保存的文件。");
            }
        });
        button("再保存一份",false,v->export(progress));
    }
    void verify(String pkg,boolean source) throws Exception{
        PackageInfo p;
        try{p=getPackageManager().getPackageInfo(pkg,PackageManager.GET_SIGNING_CERTIFICATES);}
        catch(PackageManager.NameNotFoundException e){throw new Exception(source?"未找到原版游戏或 1.2。":"请安装 1.3.1 或更高版本的修复版。");}
        Signature[] certs=p.signingInfo.getApkContentsSigners();
        if(certs.length!=1)throw new Exception("签名数量异常");
        StringBuilder h=new StringBuilder();
        for(byte n:MessageDigest.getInstance("SHA-256").digest(certs[0].toByteArray()))h.append(String.format("%02x",n&255));
        if(!REPAIR.equals(h.toString())&&!(source&&ORIGINAL.equals(h.toString())))throw new Exception("游戏签名不匹配，已停止。");
        if(!source && p.getLongVersionCode()<131)throw new Exception("请先升级修复版到 1.3.1。");
        if(source && (p.applicationInfo.flags&ApplicationInfo.FLAG_DEBUGGABLE)==0)throw new Exception("此渠道的原版未开启调试，无法读取。");
    }
    void startCheck(){
        try{
            verify(ReaderService.SOURCE,true);
            if(!Shizuku.pingBinder())throw new Exception("已检测到旧版。请通过无线调试启动 Shizuku 后重试。");
            if(Shizuku.checkSelfPermission()!=PackageManager.PERMISSION_GRANTED){Shizuku.requestPermission(7);return;}
            if(Shizuku.getUid()!=2000)throw new Exception("请使用无线调试模式。");
            check.setEnabled(false);notice("正在读取旧版进度…");
            args=new Shizuku.UserServiceArgs(new ComponentName(this,ReaderService.class)).daemon(false).processNameSuffix("check").version(2);
            handler.postDelayed(timeout,15000);
            Shizuku.bindUserService(args,connection);
        }catch(Exception e){finishCheck(e.getMessage());}
    }
    void stopServiceCheck(){
        handler.removeCallbacks(timeout);
        if(args!=null){try{Shizuku.unbindUserService(args,connection,true);}catch(Exception ignored){}args=null;}
    }
    void finishCheck(String text){stopServiceCheck();check.setEnabled(true);notice(text==null?"无法读取，请重试。":text);}
    @Override protected void onDestroy(){Shizuku.removeRequestPermissionResultListener(permission);stopServiceCheck();super.onDestroy();}
}
