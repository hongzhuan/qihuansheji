package com.hongzhuan.qihuansheji.probe;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.text.SimpleDateFormat;
import java.util.*;

abstract class Page extends Activity {
    static final int SEA=0xff81e5cc, INK=0xff0d2030, WHITE=0xfff4f9ff, SUB=0xffb8cdd9, GOLD=0xffffd788;
    static final int EXPORT=81, IMPORT=82;
    LinearLayout column;
    TextView status;
    boolean busy;
    byte[] exporting;
    String exportedName;
    interface Job<T>{T run()throws Exception;}
    interface Done<T>{void done(T v)throws Exception;}
    int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    GradientDrawable shape(int color,int radius){
        GradientDrawable bg=new GradientDrawable();bg.setColor(color);bg.setCornerRadius(dp(radius));return bg;
    }
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        if(Build.VERSION.SDK_INT>=21){getWindow().setStatusBarColor(INK);getWindow().setNavigationBarColor(INK);}
        if(Build.VERSION.SDK_INT>=26)getWindow().getDecorView().setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
    }
    void begin(String title,String label){
        ScrollView screen=new ScrollView(this);
        screen.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{0xff163649,INK}));
        screen.setFillViewport(true);
        column=new LinearLayout(this);column.setOrientation(LinearLayout.VERTICAL);
        int pad=Math.max(dp(20),(getResources().getDisplayMetrics().widthPixels-dp(460))/2);
        column.setPadding(pad,dp(12),pad,dp(24));
        screen.addView(column);setContentView(screen);
        line(label,13,SEA,6).setTypeface(Typeface.DEFAULT_BOLD);
        line(title,26,WHITE,5).setTypeface(Typeface.DEFAULT_BOLD);
        status=line("",15,GOLD,8);status.setVisibility(View.GONE);
    }
    TextView line(String text,int size,int color,int margin){
        TextView v=new TextView(this);v.setText(text);v.setTextSize(size);v.setTextColor(color);
        v.setLineSpacing(dp(3),1);v.setPadding(0,dp(margin),0,0);column.addView(v);return v;
    }
    TextView card(String text){
        TextView v=line(text,16,WHITE,0);
        v.setBackground(shape(0xff24465a,14));v.setPadding(dp(14),dp(13),dp(14),dp(13));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(14);v.setLayoutParams(p);return v;
    }
    Button button(String text,boolean primary,View.OnClickListener click){
        Button b=new Button(this);b.setText(text);b.setAllCaps(false);b.setTextSize(16);
        b.setTextColor(primary?INK:WHITE);b.setBackground(shape(primary?SEA:0xff295064,12));
        b.setOnClickListener(v->{if(!busy)click.onClick(v);});
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(48));lp.topMargin=dp(10);
        column.addView(b,lp);return b;
    }
    void notice(String s){status.setVisibility(View.VISIBLE);status.setText(s);}
    static String message(Exception e){
        return e instanceof IOException && e.getMessage()!=null ? e.getMessage() : "操作未完成，请检查存档格式和文件访问权限。";
    }
    void alert(String title,String text){
        if(!isFinishing())new AlertDialog.Builder(this).setTitle(title).setMessage(text).setPositiveButton("知道了",null).show();
    }
    void failure(Exception e){alert("操作未完成",message(e));}
    <T> void work(String msg,Job<T> job,Done<T> done){
        if(busy)return;
        busy=true;notice(msg);
        new Thread(()->{
            try{
                T value=job.run();
                runOnUiThread(()->{
                    if(isDestroyed())return;
                    busy=false;status.setVisibility(View.GONE);
                    try{done.done(value);}catch(Exception e){failure(e);}
                });
            }catch(Exception e){runOnUiThread(()->{
                if(isDestroyed())return;
                busy=false;status.setVisibility(View.GONE);failure(e);
            });}
        }).start();
    }
    @Override public void onBackPressed(){if(!busy)super.onBackPressed();}
    void export(Map<String,Object> values){
        try{
            Save.validate(values);exporting=Save.pack(values);
            exportedName="FantasyShooter-"+new SimpleDateFormat("yyyyMMdd-HHmmss",Locale.US).format(new Date())+".qhsave";
            Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("application/octet-stream").putExtra(Intent.EXTRA_TITLE,exportedName);
            startActivityForResult(i,EXPORT);
        }catch(Exception e){failure(e);}
    }
    void choose(){
        try{startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),IMPORT);}
        catch(Exception e){failure(e);}
    }
    void imported(Map<String,Object> m)throws Exception{}
    void exported(){alert("导出成功","文件已读回并通过校验。换机前请把 .qhsave 文件另存到新手机或可信的备份位置。");}
    byte[] read(Uri uri)throws Exception{
        try(InputStream in=getContentResolver().openInputStream(uri)){return Save.bytes(in);}
    }
    @Override protected void onActivityResult(int request,int result,Intent intent){
        super.onActivityResult(request,result,intent);
        final byte[] snapshot=exporting;exporting=null;
        if(result!=RESULT_OK||intent==null||intent.getData()==null)return;
        Uri uri=intent.getData();
        if(!"content".equals(uri.getScheme())){alert("无法打开","请使用系统文件选择器。");return;}
        if(request==EXPORT){
            if(snapshot==null){alert("请重新导出","导出流程已中断。");return;}
            work("正在保存并读回校验…",()->{
                try(OutputStream out=getContentResolver().openOutputStream(uri,"wt")){
                    Save.require(out!=null,"无法创建文件");out.write(snapshot);
                }
                Save.require(Arrays.equals(snapshot,read(uri)),"无法验证导出结果，请换到本机文件夹重试。");
                return true;
            },ok->exported());
        }else if(request==IMPORT){
            work("正在检查文件和进度…",()->{
                Map<String,Object> m=Save.unpack(read(uri));Save.validate(m);return m;
            },this::imported);
        }
    }
}
