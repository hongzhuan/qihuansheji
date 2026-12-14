package com.hongzhuan.qihuansheji.probe;

import android.app.Activity;
import android.content.*;
import android.content.pm.*;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.security.MessageDigest;
import java.util.*;
import rikka.shizuku.Shizuku;

public final class Main extends Activity {
    static final String ORIGINAL="f5ac23e2dfd743034bccc267f16c4388a04ea92a3bd23c59914d0c8f82d7faa9";
    static final String REPAIR="24481bda8aa01ff8d6022e8ea493def4c63792c4a532b9142a875589de0c2dc8";
    LinearLayout column;
    TextView status;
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
                    String report=b.containsKey("error")?b.getString("error"):preview(b);
                    runOnUiThread(()->finishCheck(report));
                }catch(Exception e){runOnUiThread(()->finishCheck("读取失败，请检查系统限制和游戏存档。"));}
                finally{in.recycle();out.recycle();}
            }).start();
        }
    };
    int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    TextView line(String text,int size,int color,int top){
        TextView v=new TextView(this); v.setText(text);v.setTextSize(size);v.setTextColor(color);
        v.setLineSpacing(dp(4),1);v.setPadding(0,dp(top),0,0);column.addView(v);return v;
    }
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        getWindow().setStatusBarColor(0xff13233a);
        ScrollView scroll=new ScrollView(this);scroll.setBackgroundColor(0xff13233a);
        column=new LinearLayout(this);column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(dp(24),dp(20),dp(24),dp(32));scroll.addView(column);setContentView(scroll);
        line("奇幻射击    /    1.3 共存测试",14,0xff74d6c4,8);
        line("存档迁移检测",28,0xffffffff,10);
        line("此工具只检查原版进度能否读取。不会更改两个游戏的存档，也不会上传数据。",16,0xffd0dce8,12);
        line("1   打开原版游戏，保存进度后退出。\n2   安装修复版，并通过无线调试启动 Shizuku。\n3   点击下方按钮，按系统提示授权。",15,0xffd0dce8,22);
        check=new Button(this);check.setText("检测原版存档");check.setTextSize(17);check.setTextColor(0xff10263a);
        GradientDrawable bg=new GradientDrawable();bg.setCornerRadius(dp(12));bg.setColor(0xff74d6c4);check.setBackground(bg);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(52));lp.topMargin=dp(24);column.addView(check,lp);
        status=line("等待检测",16,0xffffdf9c,22);
        line("检测结束后可撤销授权并关闭无线调试。请保留原版游戏，检测结果不能用作备份。",14,0xffb0c2d6,28);
        Shizuku.addRequestPermissionResultListener(permission);
        check.setOnClickListener(v->startCheck());
    }
    void verify(String pkg,boolean source) throws Exception{
        PackageInfo p;
        try{p=getPackageManager().getPackageInfo(pkg,PackageManager.GET_SIGNING_CERTIFICATES);}
        catch(PackageManager.NameNotFoundException e){throw new Exception(source?"未找到原版游戏或 1.2。":"请先安装 1.3 共存测试版。");}
        Signature[] certs=p.signingInfo.getApkContentsSigners();
        if(certs.length!=1)throw new Exception("签名数量异常");
        StringBuilder h=new StringBuilder();
        for(byte n:MessageDigest.getInstance("SHA-256").digest(certs[0].toByteArray()))h.append(String.format("%02x",n&255));
        if(!REPAIR.equals(h.toString())&&!(source&&ORIGINAL.equals(h.toString())))throw new Exception("游戏签名不匹配，已停止。");
        if(source && (p.applicationInfo.flags&ApplicationInfo.FLAG_DEBUGGABLE)==0)throw new Exception("此渠道的原版未开启调试，无法读取。");
    }
    void startCheck(){
        try{
            verify(ReaderService.SOURCE,true);verify(ReaderService.TARGET,false);
            if(!Shizuku.pingBinder())throw new Exception("已检测到两个版本。请通过无线调试启动 Shizuku 后重试。");
            if(Shizuku.checkSelfPermission()!=PackageManager.PERMISSION_GRANTED){Shizuku.requestPermission(7);return;}
            if(Shizuku.getUid()!=2000)throw new Exception("请使用无线调试模式。");
            check.setEnabled(false);status.setText("正在检查…");
            args=new Shizuku.UserServiceArgs(new ComponentName(this,ReaderService.class)).daemon(false).processNameSuffix("check").version(1);
            handler.postDelayed(timeout,15000);
            Shizuku.bindUserService(args,connection);
        }catch(Exception e){finishCheck(e.getMessage());}
    }
    static String value(Bundle b,String k,String mirror){
        return b.get(k) instanceof Integer && b.get(mirror) instanceof String ? String.valueOf(b.getInt(k)):"未找到完整记录";
    }
    static String preview(Bundle b){
        String roles=b.getString("25","");
        String heroes=b.containsKey("6")&&roles.matches("([0-9]+;-?[0-9]+,)+")?String.valueOf(roles.split(",").length):"未找到完整记录";
        return "已读取 "+b.size()+" 个进度字段\n普通金币    "+value(b,"2","22")+"\n累计击杀（普通）    "+value(b,"1","24")+"\n英雄记录    "+heroes+"\n\n仅读取预览，未写入修复版。";
    }
    void stopServiceCheck(){
        handler.removeCallbacks(timeout);
        if(args!=null){try{Shizuku.unbindUserService(args,connection,true);}catch(Exception ignored){}args=null;}
    }
    void finishCheck(String text){stopServiceCheck();check.setEnabled(true);status.setText(text);}
    @Override protected void onDestroy(){Shizuku.removeRequestPermissionResultListener(permission);stopServiceCheck();super.onDestroy();}
}
